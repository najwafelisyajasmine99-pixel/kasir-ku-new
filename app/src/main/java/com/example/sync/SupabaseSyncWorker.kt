package com.example.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.KasirDatabase
import com.example.data.local.SessionPreferences
import com.example.data.remote.KasirRepository
import kotlinx.coroutines.flow.first
import java.io.IOException

/**
 * WorkManager background worker that keeps local Room data synchronized with Supabase
 * even when the app is minimized, backgrounded, or closed.
 */
class SupabaseSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val sessionPrefs = SessionPreferences(applicationContext)
        val session = sessionPrefs.sessionFlow.first()
        if (!session.isDatabaseConnected ||
            session.databaseId.isBlank() ||
            session.isDemoMode ||
            session.databaseId == KasirRepository.DEMO_DB_ID
        ) {
            return Result.success()
        }

        val syncResult = SyncCoordinator.runSyncInternal(applicationContext)
        if (syncResult.isSuccess) {
            val dao = KasirDatabase.getInstance(applicationContext).kasirDao()
            val repo = KasirRepository(
                context = applicationContext,
                dao = dao,
                sessionPrefs = sessionPrefs
            )
            return if (repo.hasPendingLocalChanges()) Result.retry() else Result.success()
        }

        val error = syncResult.exceptionOrNull()
        return if (error is IOException || error?.cause is IOException || runAttemptCount < 10) {
            Result.retry()
        } else {
            Result.retry()
        }
    }
}
