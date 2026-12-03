package com.example.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.KasirDatabase
import com.example.data.local.SessionPreferences
import com.example.data.remote.KasirRepository
import com.example.data.remote.SupabaseSyncClient
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class SyncStatus {
    data object Idle : SyncStatus()
    data object Syncing : SyncStatus()
    data class Synced(val message: String, val timestampLabel: String) : SyncStatus()
    data class OfflinePending(val pendingCount: Int, val failureCount: Int = 0) : SyncStatus()
    data class Error(val message: String, val failureCount: Int = 0) : SyncStatus()
}

/**
 * Coordinates lifecycle-aware and continuous Supabase synchronization:
 * - Foreground (onStart/onResume): debounced bidirectional sync + double-sync prevention.
 * - Background/Minimize/Exit (onStop): non-blocking sync + WorkManager retry + periodic background sync.
 * - Auto-retry loop: retries continuously until sync succeeds; notifies user every 5 repeated failures.
 */
object SyncCoordinator {

    private const val FOREGROUND_DEBOUNCE_MS = 12_000L
    private const val AUTO_RETRY_INTERVAL_MS = 8_000L
    private const val WORK_UNIQUE_NAME = "kasir_ku_supabase_sync"
    private const val PERIODIC_WORK_NAME = "kasir_ku_supabase_periodic_sync"
    const val NETWORK_WARNING_FAILURE_STEP = 5

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncLock = Mutex()
    private var autoRetryJob: Job? = null

    @Volatile
    private var lastForegroundSyncMs: Long = 0L

    @Volatile
    private var hasQueuedFollowUpSync: Boolean = false

    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _syncAlertEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val syncAlertEvents: SharedFlow<String> = _syncAlertEvents.asSharedFlow()

    fun shouldShowNetworkWarning(failureCount: Int): Boolean =
        failureCount > 0 && failureCount % NETWORK_WARNING_FAILURE_STEP == 0

    fun onAppForeground(context: Context, force: Boolean = false) {
        val appContext = context.applicationContext
        ensurePeriodicBackgroundSync(appContext)
        val now = System.currentTimeMillis()
        if (!force && (now - lastForegroundSyncMs) < FOREGROUND_DEBOUNCE_MS) {
            return
        }
        if (syncLock.isLocked) {
            hasQueuedFollowUpSync = true
            return
        }
        lastForegroundSyncMs = now
        scope.launch {
            runSyncInternal(appContext)
        }
    }

    /**
     * Dipanggil segera setelah penyimpanan lokal selesai agar data langsung tersinkronisasi
     * otomatis ke Supabase secara asinkron tanpa menahan UI, disertai WorkManager fallback.
     */
    fun triggerBackgroundSync(context: Context) {
        val appContext = context.applicationContext
        scheduleBackgroundSyncWorker(appContext)
        if (syncLock.isLocked) {
            hasQueuedFollowUpSync = true
            return
        }
        scope.launch {
            runSyncInternal(appContext)
        }
    }

    fun onAppBackground(context: Context) {
        val appContext = context.applicationContext
        scheduleBackgroundSyncWorker(appContext)
        ensurePeriodicBackgroundSync(appContext)
        if (syncLock.isLocked) {
            hasQueuedFollowUpSync = true
        } else {
            scope.launch {
                runSyncInternal(appContext)
            }
        }
    }

    fun scheduleBackgroundSyncWorker(context: Context, replace: Boolean = true) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SupabaseSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 15_000L, TimeUnit.MILLISECONDS)
            .addTag(WORK_UNIQUE_NAME)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                WORK_UNIQUE_NAME,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    fun ensurePeriodicBackgroundSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<SupabaseSyncWorker>(
            15,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30_000L, TimeUnit.MILLISECONDS)
            .addTag(PERIODIC_WORK_NAME)
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        }
    }

    private fun startContinuousRetryLoop(appContext: Context) {
        if (autoRetryJob?.isActive == true) return
        autoRetryJob = scope.launch {
            while (isActive) {
                delay(AUTO_RETRY_INTERVAL_MS)
                val sessionPrefs = SessionPreferences(appContext)
                val session = sessionPrefs.sessionFlow.first()
                if (!session.isDatabaseConnected ||
                    session.databaseId.isBlank() ||
                    session.isDemoMode ||
                    session.databaseId == KasirRepository.DEMO_DB_ID
                ) {
                    break
                }
                val result = runSyncInternal(appContext)
                if (result.isSuccess) {
                    val dao = KasirDatabase.getInstance(appContext).kasirDao()
                    val repo = KasirRepository(
                        context = appContext,
                        dao = dao,
                        sessionPrefs = sessionPrefs
                    )
                    if (!repo.hasPendingLocalChanges()) {
                        break
                    }
                }
            }
        }
    }

    internal suspend fun recordSyncSuccess(
        appContext: Context,
        sessionPrefs: SessionPreferences,
        syncedChanges: Int
    ) {
        sessionPrefs.resetConsecutiveSyncFailures()
        SyncNotificationHelper.dismissNetworkWarningNotification(appContext)
        val timeLabel = Formatters.currentTime()
        val label = if (syncedChanges > 0) {
            "Tersinkron ($syncedChanges perubahan)"
        } else {
            "Tersinkron $timeLabel"
        }
        _syncStatus.value = SyncStatus.Synced(label, timeLabel)
    }

    internal suspend fun recordSyncFailure(
        appContext: Context,
        sessionPrefs: SessionPreferences,
        pendingCount: Int,
        err: Throwable
    ): Int {
        val failureCount = sessionPrefs.incrementConsecutiveSyncFailures()
        if (shouldShowNetworkWarning(failureCount)) {
            SyncNotificationHelper.showNetworkWarningNotification(appContext, failureCount)
            _syncAlertEvents.tryEmit(
                "Sinkronisasi gagal ${failureCount}x berturut-turut. Periksa jaringan internet Anda — tetap mencoba sinkron otomatis."
            )
        }
        val isNetworkFailure = err is IOException || err.cause is IOException
        _syncStatus.value = if (isNetworkFailure && pendingCount > 0) {
            SyncStatus.OfflinePending(pendingCount, failureCount)
        } else {
            SyncStatus.Error(SupabaseSyncClient.extractReadableError(err), failureCount)
        }
        return failureCount
    }

    suspend fun runSyncInternal(context: Context): Result<Int> {
        return syncLock.withLock {
            val appContext = context.applicationContext
            val sessionPrefs = SessionPreferences(appContext)
            val session = sessionPrefs.sessionFlow.first()

            if (!session.isDatabaseConnected ||
                session.databaseId.isBlank() ||
                session.isDemoMode ||
                session.databaseId == KasirRepository.DEMO_DB_ID
            ) {
                hasQueuedFollowUpSync = false
                autoRetryJob?.cancel()
                return@withLock Result.success(0)
            }

            val dao = KasirDatabase.getInstance(appContext).kasirDao()
            val repo = KasirRepository(
                context = appContext,
                dao = dao,
                sessionPrefs = sessionPrefs
            )

            var totalSyncedChanges = 0
            var lastResult: Result<Int> = Result.success(0)
            do {
                hasQueuedFollowUpSync = false
                _syncStatus.value = SyncStatus.Syncing
                val res = repo.syncBidirectional()
                lastResult = res
                res.onSuccess { syncedChanges ->
                    totalSyncedChanges += syncedChanges
                }.onFailure { err ->
                    hasQueuedFollowUpSync = false
                    val pending = repo.pendingSyncCountFlow.first()
                    recordSyncFailure(appContext, sessionPrefs, pending, err)
                    scheduleBackgroundSyncWorker(appContext, replace = false)
                    startContinuousRetryLoop(appContext)
                }
            } while (hasQueuedFollowUpSync && lastResult.isSuccess)

            if (lastResult.isSuccess) {
                recordSyncSuccess(appContext, sessionPrefs, totalSyncedChanges)
                if (repo.hasPendingLocalChanges()) {
                    scheduleBackgroundSyncWorker(appContext)
                    startContinuousRetryLoop(appContext)
                } else {
                    autoRetryJob?.cancel()
                }
                Result.success(totalSyncedChanges)
            } else {
                lastResult
            }
        }
    }
}
