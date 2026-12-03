package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.KasirDatabase
import com.example.data.local.SessionPreferences
import com.example.data.remote.AiGeneratedProductDraft
import com.example.data.remote.AiProductGenerator
import com.example.data.remote.KasirRepository
import com.example.data.remote.OpnameDraftEntry
import com.example.data.remote.StartupDestination
import com.example.data.remote.SupabaseSyncClient
import com.example.domain.model.CartItem
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.Customer
import com.example.domain.model.FinancialSummary
import com.example.domain.model.PaymentOrderMode
import com.example.domain.model.Product
import com.example.domain.model.SessionState
import com.example.domain.model.StockMovement
import com.example.domain.model.StockOpnameRecord
import com.example.domain.model.StoreSettings
import com.example.domain.model.Supplier
import com.example.domain.model.TransactionRecord
import com.example.domain.model.UserAccount
import com.example.domain.model.WarehouseSummary
import com.example.sync.SyncCoordinator
import com.example.sync.SyncStatus
import com.example.util.EscPosPrinterManager
import com.example.util.ExcelManager
import com.example.util.Formatters
import com.example.util.NetworkConnectivityMonitor
import com.example.util.WhatsAppManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AiProductUiState {
    data object Idle : AiProductUiState
    data object GeneratingMetadata : AiProductUiState
    data class GeneratingImage(val draft: AiGeneratedProductDraft) : AiProductUiState
    data class Ready(
        val draft: AiGeneratedProductDraft,
        val bitmap: Bitmap?,
        val localImageUri: String,
        val imageError: String? = null
    ) : AiProductUiState
    data class Error(val message: String) : AiProductUiState
}

class KasirViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val sessionPrefs = SessionPreferences(context)
    private val db = KasirDatabase.getInstance(context)
    private val networkMonitor = NetworkConnectivityMonitor(context)
    private val aiProductGenerator by lazy { AiProductGenerator(context) }
    val repository = KasirRepository(
        context = context,
        dao = db.kasirDao(),
        sessionPrefs = sessionPrefs,
        networkMonitor = networkMonitor
    )

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val sessionState: StateFlow<SessionState> = repository.sessionFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SessionState())

    val users: StateFlow<List<UserAccount>> = repository.usersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val customers: StateFlow<List<Customer>> = repository.customersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val products: StateFlow<List<Product>> = repository.productsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val transactions: StateFlow<List<TransactionRecord>> = repository.transactionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val cashFlows: StateFlow<List<CashFlowRecord>> = repository.cashFlowsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val suppliers: StateFlow<List<Supplier>> = repository.suppliersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val stockMovements: StateFlow<List<StockMovement>> = repository.stockMovementsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val stockOpnames: StateFlow<List<StockOpnameRecord>> = repository.stockOpnamesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val warehouseSummary: StateFlow<WarehouseSummary> = products
        .map { KasirRepository.computeWarehouseSummary(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WarehouseSummary())

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCountFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val syncStatus: StateFlow<SyncStatus> = SyncCoordinator.syncStatus

    val supabaseUrl: StateFlow<String> = sessionPrefs.supabaseUrlFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SupabaseSyncClient.DEFAULT_SUPABASE_URL)

    val supabaseAnonKey: StateFlow<String> = sessionPrefs.supabaseAnonKeyFlow
        .map { saved -> saved.ifBlank { SupabaseSyncClient.normalizeAnonKey(BuildConfig.SUPABASE_ANON_KEY) } }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            SupabaseSyncClient.normalizeAnonKey(BuildConfig.SUPABASE_ANON_KEY)
        )

    private val _aiProductState = MutableStateFlow<AiProductUiState>(AiProductUiState.Idle)
    val aiProductState: StateFlow<AiProductUiState> = _aiProductState.asStateFlow()

    val storeSettings: StateFlow<StoreSettings> = repository.storeSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, StoreSettings())

    val currentUser: StateFlow<UserAccount?> = combine(sessionState, users) { sess, list ->
        list.firstOrNull { it.id == sess.loggedInUserId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val financialSummary: StateFlow<FinancialSummary> = combine(transactions, cashFlows) { trxList, kasList ->
        computeSummary(trxList, kasList)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FinancialSummary())

    private val _cart = MutableStateFlow<List<CartItem>>(emptyList())
    val cart: StateFlow<List<CartItem>> = _cart.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyMessage = MutableStateFlow("")
    val busyMessage: StateFlow<String> = _busyMessage.asStateFlow()

    private val _lastCompletedTransaction = MutableStateFlow<TransactionRecord?>(null)
    val lastCompletedTransaction: StateFlow<TransactionRecord?> = _lastCompletedTransaction.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var wasOfflineSinceLaunch = false

    init {
        viewModelScope.launch {
            SyncCoordinator.syncAlertEvents.collect { alertMsg ->
                emitMessage(alertMsg)
            }
        }
        viewModelScope.launch {
            combine(sessionState, isOnline) { sess, online ->
                (sess.isDatabaseConnected &&
                    sess.databaseId.isNotBlank() &&
                    !sess.isDemoMode &&
                    sess.databaseId != KasirRepository.DEMO_DB_ID) to online
            }.collect { (isConnected, online) ->
                if (!online) {
                    wasOfflineSinceLaunch = true
                } else if (isConnected) {
                    val hasPending = repository.hasPendingLocalChanges()
                    val hasPastFailures = sessionPrefs.getConsecutiveSyncFailures() > 0
                    if (wasOfflineSinceLaunch || hasPending || hasPastFailures) {
                        wasOfflineSinceLaunch = false
                        SyncCoordinator.triggerBackgroundSync(context)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        networkMonitor.unregister()
        super.onCleared()
    }

    fun emitMessage(msg: String) {
        _events.tryEmit(msg)
    }

    fun connectSupabaseOneClick(
        rawUrl: String,
        rawAnonKey: String,
        clipboardSnippet: String = "",
        onFieldsResolved: (String, String) -> Unit = { _, _ -> },
        onNeedsCredentials: () -> Unit = {},
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val fallbackUrl = rawUrl.trim().trimEnd('/').ifBlank {
                sessionPrefs.getSupabaseUrl().ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL }
            }
            val (typedUrl, typedKey) = SupabaseSyncClient.parseQuickConfigInput(
                rawInput = rawAnonKey,
                fallbackUrl = fallbackUrl
            )
            val (clipUrl, clipKey) = SupabaseSyncClient.parseQuickConfigInput(
                rawInput = clipboardSnippet,
                fallbackUrl = typedUrl
            )
            val finalUrl = when {
                rawUrl.trim().isNotBlank() && !SupabaseSyncClient.isManagementToken(typedKey) ->
                    rawUrl.trim().trimEnd('/')
                typedUrl != SupabaseSyncClient.DEFAULT_SUPABASE_URL -> typedUrl
                else -> clipUrl
            }
            val savedKey = sessionPrefs.getSupabaseAnonKey()
            val finalKey = SupabaseSyncClient.normalizeAnonKey(typedKey)
                .ifBlank { SupabaseSyncClient.normalizeAnonKey(clipKey) }
                .ifBlank { SupabaseSyncClient.normalizeAnonKey(savedKey) }
                .ifBlank { SupabaseSyncClient.normalizeAnonKey(BuildConfig.SUPABASE_ANON_KEY) }

            if (finalKey.isBlank()) {
                emitMessage("Tempel Access Token Supabase (sbp_...) atau Anon Key untuk konfig 1 klik.")
                onNeedsCredentials()
                return@launch
            }

            _isBusy.value = true
            _busyMessage.value = if (SupabaseSyncClient.isManagementToken(finalKey)) {
                "Mengambil Supabase URL & Anon Key otomatis..."
            } else {
                "Menghubungkan & menyinkronkan Supabase..."
            }
            val res = repository.connectSupabaseDatabase(finalUrl, finalKey) { step ->
                _busyMessage.value = step
            }
            _isBusy.value = false
            res.onSuccess { session ->
                val resolvedUrl = session.supabaseUrl.ifBlank { finalUrl }
                val resolvedKey = sessionPrefs.getSupabaseAnonKey().ifBlank { finalKey }
                onFieldsResolved(resolvedUrl, resolvedKey)
                emitMessage("Supabase URL & Anon Key otomatis terkonfigurasi dan tersinkronisasi!")
                onSuccess()
            }.onFailure { err ->
                val resolvedSavedUrl = sessionPrefs.getSupabaseUrl().ifBlank { finalUrl }
                val resolvedSavedKey = sessionPrefs.getSupabaseAnonKey()
                if (resolvedSavedKey.isNotBlank() && !SupabaseSyncClient.isManagementToken(resolvedSavedKey)) {
                    onFieldsResolved(resolvedSavedUrl, resolvedSavedKey)
                }
                emitMessage("Koneksi Supabase gagal: ${SupabaseSyncClient.extractReadableError(err)}")
            }
        }
    }

    fun saveSupabaseManualCredentials(
        rawUrl: String,
        rawAnonKey: String,
        onSaved: (savedUrl: String, savedKey: String, syncedOnline: Boolean) -> Unit = { _, _, _ -> }
    ) {
        viewModelScope.launch {
            val cleanUrl = SupabaseSyncClient.extractSupabaseUrl(rawUrl)
                .ifBlank { rawUrl.trim().trimEnd('/') }
                .ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL }
            val cleanKey = SupabaseSyncClient.extractAnonKeyOnly(rawAnonKey)
                .ifBlank { SupabaseSyncClient.normalizeAnonKey(rawAnonKey) }

            _isBusy.value = true
            _busyMessage.value = "Menyimpan kode Supabase URL & Anon Key..."
            val saveRes = repository.saveSupabaseManualCredentials(cleanUrl, cleanKey)
            if (saveRes.isFailure) {
                _isBusy.value = false
                emitMessage(saveRes.exceptionOrNull()?.message ?: "Gagal menyimpan kode Supabase.")
                return@launch
            }
            val (savedUrl, savedKey) = saveRes.getOrThrow()

            var syncedOnline = false
            if (networkMonitor.isCurrentlyOnline()) {
                _busyMessage.value = "Menguji koneksi & menyinkronkan Supabase..."
                syncedOnline = SyncCoordinator.runSyncInternal(context).isSuccess
            }
            _isBusy.value = false

            if (syncedOnline) {
                emitMessage("Kode Supabase URL & Anon Key tersimpan dan tersinkronisasi!")
            } else {
                emitMessage("Kode Supabase URL & Anon Key tersimpan! Bagikan ke Kasir atau tekan Masuk.")
            }
            onSaved(savedUrl, savedKey, syncedOnline)
        }
    }

    fun completeRoleOnboarding(role: String, onDone: () -> Unit) {
        viewModelScope.launch {
            sessionPrefs.completeRoleOnboarding(role)
            onDone()
        }
    }

    fun connectSupabaseForKasir(
        rawUrl: String,
        rawAnonKey: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val cleanUrl = SupabaseSyncClient.extractSupabaseUrl(rawUrl)
                .ifBlank { rawUrl.trim().trimEnd('/') }
            val cleanKey = SupabaseSyncClient.extractAnonKeyOnly(rawAnonKey)
                .ifBlank { SupabaseSyncClient.normalizeAnonKey(rawAnonKey) }

            if (cleanUrl.isBlank() || !cleanUrl.startsWith("https://")) {
                emitMessage("Masukkan atau tempel URL Supabase yang valid (diawali https://).")
                return@launch
            }
            if (cleanKey.isBlank()) {
                emitMessage("Masukkan atau tempel Kode Anon Key Supabase dari Owner.")
                return@launch
            }

            _isBusy.value = true
            _busyMessage.value = "Menghubungkan perangkat Kasir ke Supabase..."
            val res = repository.connectSupabaseDatabase(cleanUrl, cleanKey) { step ->
                _busyMessage.value = step
            }
            _isBusy.value = false
            res.onSuccess {
                sessionPrefs.completeRoleOnboarding("KASIR")
                emitMessage("Perangkat Kasir terhubung! Silakan login dengan akun Kasir Anda.")
                onSuccess()
            }.onFailure { err ->
                emitMessage("Gagal menghubungkan Supabase: ${SupabaseSyncClient.extractReadableError(err)}")
            }
        }
    }

    fun syncDatabase() {
        if (sessionState.value.isDemoMode) {
            emitMessage("Mode Demo berjalan penuh secara lokal (data terhapus saat keluar aplikasi).")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyinkronkan data dengan Supabase..."
            val res = SyncCoordinator.runSyncInternal(context)
            _isBusy.value = false
            res.onSuccess { synced ->
                val msg = if (synced > 0) {
                    "Sinkronisasi Supabase berhasil ($synced perubahan diperbarui)."
                } else {
                    "Data sudah sinkron dengan Supabase."
                }
                emitMessage(msg)
            }.onFailure { err ->
                emitMessage("Sinkronisasi gagal: ${SupabaseSyncClient.extractReadableError(err)}")
            }
        }
    }

    fun syncPendingOfflineData() {
        if (sessionState.value.isDemoMode) {
            emitMessage("Mode Demo tidak memerlukan sinkronisasi cloud.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mengunggah data offline ke Supabase..."
            val res = SyncCoordinator.runSyncInternal(context)
            _isBusy.value = false
            res.onSuccess { count ->
                if (count > 0) {
                    emitMessage("$count perubahan offline berhasil disinkronkan ke Supabase.")
                } else {
                    emitMessage("Semua data sudah sinkron dengan Supabase.")
                }
            }.onFailure { err ->
                emitMessage("Gagal sinkron data offline: ${SupabaseSyncClient.extractReadableError(err)}")
            }
        }
    }

    suspend fun resolveStartupDestination(): StartupDestination =
        repository.resolveStartupDestination()

    fun enterDemoMode(autoLoginRole: String?, onReady: (StartupDestination) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyiapkan Mode Demo Full Akses..."
            clearCart()
            val res = repository.startDemoDatabase(autoLoginRole)
            _isBusy.value = false
            res.onSuccess { destination ->
                emitMessage("Mode Demo Full Akses aktif! Data lokal otomatis terhapus saat keluar aplikasi.")
                onReady(destination)
            }.onFailure { err ->
                emitMessage("Gagal membuka Mode Demo: ${err.message}")
            }
        }
    }

    fun resetDemo(onDone: () -> Unit = {}) {
        if (!sessionState.value.isDemoMode) return
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mereset data Mode Demo..."
            clearCart()
            _lastCompletedTransaction.value = null
            val res = repository.resetDemoData()
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Data Demo berhasil di-reset ke awal (Full Akses).")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal reset demo: ${err.message}")
            }
        }
    }

    fun exitDemoToSetup(onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menghapus data demo & keluar..."
            clearCart()
            _lastCompletedTransaction.value = null
            repository.exitDemoMode()
            _isBusy.value = false
            emitMessage("Data Demo dibersihkan. Kembali ke Setup Database.")
            onDone()
        }
    }

    fun login(username: String, password: String, onSuccess: (UserAccount) -> Unit) {
        viewModelScope.launch {
            if (username.isBlank() || password.isBlank()) {
                emitMessage("Username dan kata sandi wajib diisi.")
                return@launch
            }
            _isBusy.value = true
            _busyMessage.value = "Memverifikasi akun..."
            // Try syncing latest Users from Supabase first (skip in Demo mode; fallback to Room if offline)
            if (!sessionState.value.isDemoMode) {
                runCatching { repository.syncAll() }
            }
            val currentUsers = users.value.ifEmpty {
                db.kasirDao().getUsersOnce().map { it.toDomain() }
            }
            val matched = currentUsers.firstOrNull {
                it.username.equals(username.trim(), ignoreCase = false) && it.password == password
            }
            _isBusy.value = false

            if (matched != null) {
                sessionPrefs.setLoggedInUserId(matched.id, matched.role)
                emitMessage("Selamat datang, ${matched.nama} (${matched.role})")
                onSuccess(matched)
            } else {
                emitMessage("Username atau kata sandi tidak sesuai.")
            }
        }
    }

    fun logout(onDone: () -> Unit) {
        viewModelScope.launch {
            clearCart()
            sessionPrefs.clearUserSession()
            onDone()
        }
    }

    fun disconnectDatabase(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Memutuskan hubungan dengan database..."
            clearCart()
            _lastCompletedTransaction.value = null
            val res = repository.disconnectDatabase()
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Hubungan dengan database berhasil diputuskan.")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal memutuskan database: ${err.message}")
            }
        }
    }

    // --- Cart & POS Operations ---

    fun addToCart(product: Product) {
        if (product.stok <= 0) {
            emitMessage("Stok ${product.namaProduk} habis!")
            return
        }
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == product.id }
        if (idx >= 0) {
            val item = current[idx]
            if (item.qty >= product.stok) {
                emitMessage("Stok ${product.namaProduk} hanya tersisa ${product.stok}.")
                return
            }
            current[idx] = item.copy(qty = item.qty + 1)
        } else {
            current.add(
                CartItem(
                    productId = product.id,
                    kodeBarcode = product.kodeBarcode,
                    namaProduk = product.namaProduk,
                    hargaJual = product.hargaJual,
                    qty = 1,
                    satuan = product.satuan,
                    fotoUrl = product.fotoUrl
                )
            )
        }
        _cart.value = current
    }

    fun incrementCartItem(productId: String) {
        val product = products.value.firstOrNull { it.id == productId }
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == productId }
        if (idx >= 0) {
            val item = current[idx]
            val maxStock = product?.stok ?: Int.MAX_VALUE
            if (item.qty >= maxStock) {
                emitMessage("Stok maksimal tercapai ($maxStock).")
                return
            }
            current[idx] = item.copy(qty = item.qty + 1)
            _cart.value = current
        }
    }

    fun decrementCartItem(productId: String) {
        val current = _cart.value.toMutableList()
        val idx = current.indexOfFirst { it.productId == productId }
        if (idx >= 0) {
            val item = current[idx]
            if (item.qty <= 1) {
                current.removeAt(idx)
            } else {
                current[idx] = item.copy(qty = item.qty - 1)
            }
            _cart.value = current
        }
    }

    fun removeCartItem(productId: String) {
        _cart.value = _cart.value.filterNot { it.productId == productId }
    }

    fun clearCart() {
        _cart.value = emptyList()
    }

    fun scanBarcodeAddToCart(code: String): Product? {
        val trimmed = code.trim()
        val match = products.value.firstOrNull {
            it.kodeBarcode.equals(trimmed, ignoreCase = true) || it.id.equals(trimmed, ignoreCase = true)
        }
        if (match != null) {
            addToCart(match)
            emitMessage("Ditambahkan: ${match.namaProduk}")
        } else {
            emitMessage("Produk dengan kode '$trimmed' tidak ditemukan.")
        }
        return match
    }

    fun checkoutOrder(
        mode: PaymentOrderMode,
        paymentMethod: String,
        paidAmount: Long,
        customerName: String,
        customerPhone: String = "",
        saveNewCustomer: Boolean = true,
        mergeOrderIds: Set<String>,
        onSuccess: (TransactionRecord) -> Unit
    ) {
        val items = _cart.value
        if (items.isEmpty() && mode != PaymentOrderMode.GABUNGKAN_PESANAN) {
            emitMessage("Keranjang masih kosong.")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan transaksi..."
            val cashierName = currentUser.value?.nama ?: "Kasir"

            if (mode == PaymentOrderMode.GABUNGKAN_PESANAN) {
                if (mergeOrderIds.isEmpty()) {
                    _isBusy.value = false
                    emitMessage("Pilih minimal 1 pesanan yang ingin digabungkan.")
                    return@launch
                }
                val selectedOrders = transactions.value.filter { it.idTransaksi in mergeOrderIds }
                val combinedMap = linkedMapOf<String, CartItem>()
                (selectedOrders.flatMap { it.parseItems() } + items).forEach { ci ->
                    val prev = combinedMap[ci.productId]
                    combinedMap[ci.productId] = if (prev == null) ci else prev.copy(qty = prev.qty + ci.qty)
                }
                val combinedItems = combinedMap.values.toList()
                val total = combinedItems.sumOf { it.subtotal }
                val labelCustomer = customerName.ifBlank {
                    selectedOrders.mapNotNull { it.parseCustomerName().takeIf(String::isNotBlank) }
                        .distinct().joinToString(" + ").ifBlank { "Pesanan Gabungan" }
                }
                val mergedTrx = TransactionRecord(
                    idTransaksi = Formatters.generateId("TRX"),
                    tanggal = Formatters.todayDate(),
                    waktu = Formatters.currentTime(),
                    kasir = cashierName,
                    metodePesanan = mode.label,
                    metodeBayar = "-",
                    totalHarga = total,
                    bayar = 0L,
                    kembalian = 0L,
                    status = "Pending",
                    detailItemJson = TransactionRecord.encodeDetailJson(combinedItems, labelCustomer, customerPhone)
                )
                val updatedOld = selectedOrders.map { it.copy(status = "Digabung") }
                repository.updateTransactionsBatch(updatedOld)
                val res = repository.saveTransaction(
                    transaction = mergedTrx,
                    deductStock = items.isNotEmpty(),
                    saveNewCustomer = saveNewCustomer
                )
                _isBusy.value = false
                res.onSuccess {
                    clearCart()
                    _lastCompletedTransaction.value = mergedTrx
                    emitMessage("Pesanan berhasil digabungkan!")
                    onSuccess(mergedTrx)
                }.onFailure { emitMessage("Gagal menyimpan: ${SupabaseSyncClient.extractReadableError(it)}") }
                return@launch
            }

            val total = items.sumOf { it.subtotal }
            val (status, bayarVal, kembalianVal, methodVal) = when (mode) {
                PaymentOrderMode.BAYAR_LANGSUNG -> {
                    val paid = if (paymentMethod == "Non-Tunai" && paidAmount < total) total else paidAmount
                    if (paid < total) {
                        _isBusy.value = false
                        emitMessage("Nominal pembayaran kurang dari total belanja.")
                        return@launch
                    }
                    Quad("Selesai", paid, (paid - total).coerceAtLeast(0L), paymentMethod)
                }
                PaymentOrderMode.HUTANG -> Quad("Hutang", 0L, 0L, "-")
                PaymentOrderMode.BUAT_PESANAN -> Quad("Pending", 0L, 0L, "-")
                PaymentOrderMode.GABUNGKAN_PESANAN -> Quad("Pending", 0L, 0L, "-")
            }

            val trx = TransactionRecord(
                idTransaksi = Formatters.generateId("TRX"),
                tanggal = Formatters.todayDate(),
                waktu = Formatters.currentTime(),
                kasir = cashierName,
                metodePesanan = mode.label,
                metodeBayar = methodVal,
                totalHarga = total,
                bayar = bayarVal,
                kembalian = kembalianVal,
                status = status,
                detailItemJson = TransactionRecord.encodeDetailJson(items, customerName, customerPhone)
            )
            val res = repository.saveTransaction(
                transaction = trx,
                deductStock = true,
                saveNewCustomer = saveNewCustomer
            )
            _isBusy.value = false
            res.onSuccess {
                clearCart()
                _lastCompletedTransaction.value = trx
                emitMessage("Transaksi $status berhasil disimpan!")
                onSuccess(trx)
            }.onFailure {
                emitMessage("Gagal menyimpan transaksi: ${GoogleApiFactory.extractReadableError(it)}")
            }
        }
    }

    fun updateTransactionOwnerOnly(
        updated: TransactionRecord,
        onDone: () -> Unit = {}
    ) {
        if (currentUser.value?.isOwner != true) {
            emitMessage("Hanya Owner yang dapat mengedit transaksi/pesanan.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Memperbarui transaksi..."
            val res = repository.updateTransactionsBatch(listOf(updated))
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Data transaksi '${updated.idTransaksi}' diperbarui!")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal memperbarui transaksi: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    fun deleteTransactionsOwnerOnly(
        transactionIds: Set<String>,
        onDone: () -> Unit = {}
    ) {
        deleteHistoryEntriesOwnerOnly(transactionIds = transactionIds, cashFlowIds = emptySet(), onDone = onDone)
    }

    fun updateCashFlowOwnerOnly(
        updated: CashFlowRecord,
        onDone: () -> Unit = {}
    ) {
        if (currentUser.value?.isOwner != true) {
            emitMessage("Hanya Owner yang dapat mengedit catatan kas.")
            return
        }
        if (updated.nominal <= 0L) {
            emitMessage("Nominal kas harus lebih dari Rp 0.")
            return
        }
        viewModelScope.launch {
            val res = repository.updateCashFlow(updated)
            res.onSuccess {
                emitMessage("Catatan kas '${updated.idKas}' diperbarui!")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal memperbarui catatan kas: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    fun deleteHistoryEntriesOwnerOnly(
        transactionIds: Set<String>,
        cashFlowIds: Set<String>,
        onDone: () -> Unit = {}
    ) {
        if (currentUser.value?.isOwner != true) {
            emitMessage("Hanya Owner yang dapat menghapus riwayat transaksi & kas.")
            return
        }
        val totalCount = transactionIds.size + cashFlowIds.size
        if (totalCount == 0) {
            emitMessage("Pilih minimal 1 item untuk dihapus.")
            return
        }
        viewModelScope.launch {
            val trxRes = if (transactionIds.isNotEmpty()) {
                repository.deleteTransactionsBatch(transactionIds)
            } else {
                Result.success(Unit)
            }
            val kasRes = if (cashFlowIds.isNotEmpty()) {
                repository.deleteCashFlowsBatch(cashFlowIds)
            } else {
                Result.success(Unit)
            }
            val firstFailure = trxRes.exceptionOrNull() ?: kasRes.exceptionOrNull()
            if (firstFailure == null) {
                emitMessage("$totalCount riwayat berhasil dihapus!")
                onDone()
            } else {
                emitMessage("Gagal menghapus riwayat: ${GoogleApiFactory.extractReadableError(firstFailure)}")
            }
        }
    }

    fun settlePendingOrder(
        order: TransactionRecord,
        paymentMethod: String,
        paidAmount: Long,
        onSuccess: (TransactionRecord) -> Unit
    ) {
        viewModelScope.launch {
            val total = order.totalHarga
            val paid = if (paymentMethod == "Non-Tunai" && paidAmount < total) total else paidAmount
            if (paid < total) {
                emitMessage("Nominal pembayaran kurang dari total pesanan.")
                return@launch
            }
            _isBusy.value = true
            _busyMessage.value = "Menyelesaikan pembayaran pesanan..."
            val settled = order.copy(
                metodeBayar = paymentMethod,
                bayar = paid,
                kembalian = (paid - total).coerceAtLeast(0L),
                status = "Selesai"
            )
            val res = repository.updateTransactionsBatch(listOf(settled))
            _isBusy.value = false
            res.onSuccess {
                _lastCompletedTransaction.value = settled
                emitMessage("Pesanan ${order.idTransaksi} lunas!")
                onSuccess(settled)
            }.onFailure { emitMessage("Gagal melunasi pesanan: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun mergePendingOrdersOnly(orderIds: Set<String>) {
        if (orderIds.size < 2) {
            emitMessage("Pilih minimal 2 pesanan untuk digabungkan.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menggabungkan pesanan..."
            val selected = transactions.value.filter { it.idTransaksi in orderIds }
            val combinedMap = linkedMapOf<String, CartItem>()
            selected.flatMap { it.parseItems() }.forEach { ci ->
                val prev = combinedMap[ci.productId]
                combinedMap[ci.productId] = if (prev == null) ci else prev.copy(qty = prev.qty + ci.qty)
            }
            val items = combinedMap.values.toList()
            val total = items.sumOf { it.subtotal }
            val names = selected.mapNotNull { it.parseCustomerName().takeIf(String::isNotBlank) }
                .distinct().joinToString(" + ").ifBlank { "Gabungan Pesanan" }
            val merged = TransactionRecord(
                idTransaksi = Formatters.generateId("TRX"),
                tanggal = Formatters.todayDate(),
                waktu = Formatters.currentTime(),
                kasir = currentUser.value?.nama ?: "Kasir",
                metodePesanan = "Gabungkan Pesanan",
                metodeBayar = "-",
                totalHarga = total,
                bayar = 0L,
                kembalian = 0L,
                status = "Pending",
                detailItemJson = TransactionRecord.encodeDetailJson(items, names)
            )
            val oldUpdated = selected.map { it.copy(status = "Digabung") }
            val res = repository.updateTransactionsBatch(oldUpdated + merged)
            _isBusy.value = false
            res.onSuccess { emitMessage("${selected.size} pesanan berhasil digabungkan!") }
                .onFailure { emitMessage("Gagal menggabungkan pesanan: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    // --- Cash Flow & Reset Saldo ---

    fun addCashFlow(
        metode: String,
        nominal: Long,
        jenisTransaksi: String,
        tanggal: String,
        waktu: String,
        keterangan: String,
        onDone: () -> Unit
    ) {
        if (nominal <= 0L) {
            emitMessage("Nominal harus lebih dari Rp 0.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan arus kas..."
            val record = CashFlowRecord(
                idKas = Formatters.generateId("KAS"),
                tanggal = tanggal,
                waktu = waktu,
                jenisTransaksi = jenisTransaksi,
                metode = metode,
                nominal = nominal,
                keterangan = keterangan.ifBlank { "Kas $jenisTransaksi ($metode)" },
                inputOleh = currentUser.value?.nama ?: "Owner"
            )
            val res = repository.appendCashFlow(record)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Catatan kas $jenisTransaksi berhasil disimpan!")
                onDone()
            }.onFailure { emitMessage("Gagal menyimpan kas: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun resetSaldoWithOwnerVerification(
        username: String,
        password: String,
        onSuccess: () -> Unit
    ) {
        val owner = users.value.firstOrNull { it.isOwner }
        if (owner == null || owner.username != username.trim() || owner.password != password) {
            emitMessage("Verifikasi gagal! Username atau kata sandi Owner salah.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mereset seluruh data transaksi & arus kas..."
            val res = repository.resetSaldo()
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Saldo berhasil di-reset menjadi Rp 0.")
                onSuccess()
            }.onFailure { emitMessage("Gagal reset saldo: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    // --- Product CRUD & Excel Import ---

    fun saveProduct(
        existingId: String?,
        kodeBarcode: String,
        namaProduk: String,
        kategori: String,
        hargaBeli: Long,
        hargaJual: Long,
        stok: Int,
        satuan: String,
        fotoUrl: String,
        onDone: () -> Unit
    ) {
        if (namaProduk.isBlank()) {
            emitMessage("Nama produk wajib diisi.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan produk lokal..."
            val product = Product(
                id = existingId ?: Formatters.generateId("PRD"),
                kodeBarcode = kodeBarcode.ifBlank { Formatters.generateBarcodeNumber() },
                namaProduk = namaProduk.trim(),
                kategori = kategori.ifBlank { "Umum" }.trim(),
                hargaBeli = hargaBeli,
                hargaJual = hargaJual,
                stok = stok,
                satuan = satuan.ifBlank { "pcs" }.trim(),
                fotoUrl = fotoUrl
            )
            val res = repository.upsertProduct(product)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Produk '${product.namaProduk}' tersimpan!")
                onDone()
            }.onFailure { emitMessage("Gagal menyimpan produk: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun saveProductsBatch(newProducts: List<Product>, onDone: () -> Unit) {
        if (newProducts.isEmpty()) {
            emitMessage("Pilih minimal 1 produk.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan ${newProducts.size} produk ke database..."
            val res = repository.insertProductsBatch(newProducts)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("${newProducts.size} produk berhasil ditambahkan!")
                onDone()
            }.onFailure { emitMessage("Gagal menyimpan produk: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menghapus produk..."
            val res = repository.deleteProduct(product.id)
            _isBusy.value = false
            res.onSuccess { emitMessage("Produk '${product.namaProduk}' dihapus.") }
                .onFailure { emitMessage("Gagal menghapus produk: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun deleteProductsBatch(productIds: Set<String>, onDone: () -> Unit = {}) {
        if (productIds.isEmpty()) {
            emitMessage("Pilih minimal 1 produk untuk dihapus.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menghapus ${productIds.size} produk..."
            val res = repository.deleteProductsBatch(productIds)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("${productIds.size} produk berhasil dihapus!")
                onDone()
            }.onFailure {
                emitMessage("Gagal menghapus produk: ${GoogleApiFactory.extractReadableError(it)}")
            }
        }
    }

    fun importProductsFromExcelUri(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Membaca file Excel / CSV..."
            val parsed = ExcelManager.importProductsFromUri(context, uri)
            parsed.onSuccess { imported ->
                _busyMessage.value = "Menyimpan ${imported.size} produk ke database lokal..."
                val res = repository.insertProductsBatch(imported)
                _isBusy.value = false
                res.onSuccess { emitMessage("${imported.size} produk berhasil di-import!") }
                    .onFailure { emitMessage("Gagal sinkron import: ${GoogleApiFactory.extractReadableError(it)}") }
            }.onFailure { err ->
                _isBusy.value = false
                emitMessage("Gagal import file: ${err.message}")
            }
        }
    }

    fun uploadImage(uri: Uri, prefix: String, onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mengunggah gambar..."
            val res = repository.uploadImageToDrive(uri, prefix)
            _isBusy.value = false
            res.onSuccess { url ->
                emitMessage("Foto berhasil diunggah!")
                onUploaded(url)
            }.onFailure { err ->
                emitMessage("Gagal unggah foto: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    // --- AI Produk (Gemini Metadata JSON + Gemini Image Generation via Firebase AI Logic) ---

    fun resetAiProductState() {
        _aiProductState.value = AiProductUiState.Idle
    }

    fun generateAiProduct(prompt: String, referenceUri: Uri? = null) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            emitMessage("Masukkan deskripsi produk yang ingin dibuat AI.")
            return
        }
        viewModelScope.launch {
            _aiProductState.value = AiProductUiState.GeneratingMetadata
            try {
                val draft = aiProductGenerator.generateProductMetadata(cleanPrompt, referenceUri)
                _aiProductState.value = AiProductUiState.GeneratingImage(draft)
                try {
                    val (bmp, file) = aiProductGenerator.generateProductImage(draft.imagePrompt, referenceUri)
                    _aiProductState.value = AiProductUiState.Ready(
                        draft = draft,
                        bitmap = bmp,
                        localImageUri = Uri.fromFile(file).toString(),
                        imageError = null
                    )
                } catch (imgTimeout: TimeoutCancellationException) {
                    Log.e("KasirViewModel", "AI image timed out", imgTimeout)
                    _aiProductState.value = AiProductUiState.Ready(
                        draft = draft,
                        bitmap = null,
                        localImageUri = "",
                        imageError = "Pembuatan gambar AI melebihi batas waktu 60 detik. Anda dapat mencoba ulang atau langsung menyimpan produk."
                    )
                } catch (imgCancel: CancellationException) {
                    throw imgCancel
                } catch (imgErr: Exception) {
                    Log.e("KasirViewModel", "AI image generation failed", imgErr)
                    _aiProductState.value = AiProductUiState.Ready(
                        draft = draft,
                        bitmap = null,
                        localImageUri = "",
                        imageError = imgErr.localizedMessage ?: "Gagal membuat foto produk dengan AI."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("KasirViewModel", "AI product generation timed out", e)
                _aiProductState.value = AiProductUiState.Error("Pembuatan detail produk AI habis waktu. Coba lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("KasirViewModel", "AI product metadata generation failed", e)
                _aiProductState.value = AiProductUiState.Error(
                    e.localizedMessage ?: "Gagal membuat produk dengan AI."
                )
            }
        }
    }

    fun regenerateAiProductImage(
        currentDraft: AiGeneratedProductDraft,
        customImagePrompt: String,
        referenceUri: Uri? = null
    ) {
        viewModelScope.launch {
            _aiProductState.value = AiProductUiState.GeneratingImage(currentDraft)
            try {
                val (bmp, file) = aiProductGenerator.generateProductImage(
                    customImagePrompt.ifBlank { currentDraft.imagePrompt },
                    referenceUri
                )
                _aiProductState.value = AiProductUiState.Ready(
                    draft = currentDraft,
                    bitmap = bmp,
                    localImageUri = Uri.fromFile(file).toString(),
                    imageError = null
                )
            } catch (e: TimeoutCancellationException) {
                Log.e("KasirViewModel", "AI image regeneration timed out", e)
                _aiProductState.value = AiProductUiState.Ready(
                    draft = currentDraft,
                    bitmap = null,
                    localImageUri = "",
                    imageError = "Pembuatan gambar AI melebihi batas waktu 60 detik. Coba lagi."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("KasirViewModel", "AI image regeneration failed", e)
                _aiProductState.value = AiProductUiState.Ready(
                    draft = currentDraft,
                    bitmap = null,
                    localImageUri = "",
                    imageError = e.localizedMessage ?: "Gagal membuat ulang foto produk AI."
                )
            }
        }
    }

    fun addAiProductToCatalog(
        namaProduk: String,
        kategori: String,
        hargaBeli: Long,
        hargaJual: Long,
        stok: Int,
        satuan: String,
        kodeBarcode: String,
        localImageUri: String,
        onDone: () -> Unit
    ) {
        if (namaProduk.isBlank()) {
            emitMessage("Nama produk wajib diisi.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menambahkan produk AI ke daftar produk..."
            val resolvedPhotoUrl = if (localImageUri.isNotBlank()) {
                val parsedUri = Uri.parse(localImageUri)
                repository.uploadImageToDrive(parsedUri, "ai_prd").getOrDefault(localImageUri)
            } else {
                ""
            }
            val cleanStok = stok.coerceAtLeast(0)
            val product = Product(
                id = Formatters.generateId("PRD"),
                kodeBarcode = kodeBarcode.ifBlank { Formatters.generateBarcodeNumber() },
                namaProduk = namaProduk.trim(),
                kategori = kategori.ifBlank { "Umum" }.trim(),
                hargaBeli = hargaBeli,
                hargaJual = hargaJual,
                stok = 0,
                satuan = satuan.ifBlank { "pcs" }.trim(),
                fotoUrl = resolvedPhotoUrl
            )
            val saveRes = if (cleanStok > 0) {
                repository.upsertProduct(product).fold(
                    onSuccess = {
                        repository.recordStockInbound(
                            product = product,
                            qtyMasuk = cleanStok,
                            hargaBeliBaru = hargaBeli,
                            supplier = null,
                            noReferensi = "AI-INIT",
                            catatan = "Stok awal produk dari AI Produk",
                            petugas = currentUser.value?.nama ?: "Owner",
                            catatKasKeluar = false
                        )
                    },
                    onFailure = { Result.failure(it) }
                )
            } else {
                repository.upsertProduct(product)
            }
            _isBusy.value = false
            saveRes.onSuccess {
                emitMessage("Produk AI '${product.namaProduk}' berhasil ditambahkan ke katalog!")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal menambahkan produk AI: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    // --- Gudang (Warehouse Management: Supplier, Masuk, Keluar, Stock Opname) ---

    fun saveSupplier(
        existingId: String?,
        nama: String,
        kontak: String,
        noTelepon: String,
        alamat: String,
        kategoriPasokan: String,
        catatan: String,
        onDone: () -> Unit = {}
    ) {
        if (nama.isBlank()) {
            emitMessage("Nama supplier wajib diisi.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan data supplier..."
            val supplier = Supplier(
                id = existingId ?: Formatters.generateId("SUP"),
                nama = nama.trim(),
                kontak = kontak.trim(),
                noTelepon = noTelepon.trim(),
                alamat = alamat.trim(),
                kategoriPasokan = kategoriPasokan.trim(),
                catatan = catatan.trim(),
                updatedAtMs = System.currentTimeMillis()
            )
            val res = repository.upsertSupplier(supplier)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Supplier '${supplier.nama}' tersimpan!")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal menyimpan supplier: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    fun deleteSupplier(supplier: Supplier) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menghapus supplier..."
            val res = repository.deleteSupplier(supplier.id)
            _isBusy.value = false
            res.onSuccess { emitMessage("Supplier '${supplier.nama}' dihapus.") }
                .onFailure { emitMessage("Gagal menghapus supplier: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun submitStockInbound(
        product: Product,
        qtyMasuk: Int,
        hargaBeliBaru: Long?,
        supplier: Supplier?,
        noReferensi: String,
        catatan: String,
        catatKasKeluar: Boolean,
        metodeKas: String = "Tunai",
        onDone: () -> Unit = {}
    ) {
        if (qtyMasuk <= 0) {
            emitMessage("Jumlah barang masuk harus lebih dari 0.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mencatat barang masuk gudang..."
            val res = repository.recordStockInbound(
                product = product,
                qtyMasuk = qtyMasuk,
                hargaBeliBaru = hargaBeliBaru,
                supplier = supplier,
                noReferensi = noReferensi,
                catatan = catatan,
                petugas = currentUser.value?.nama ?: "Owner",
                catatKasKeluar = catatKasKeluar,
                metodeKas = metodeKas
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Stok '${product.namaProduk}' bertambah +$qtyMasuk ${product.satuan}!")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal mencatat barang masuk: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    fun submitStockOutbound(
        product: Product,
        qtyKeluar: Int,
        alasan: String,
        catatan: String,
        onDone: () -> Unit = {}
    ) {
        if (qtyKeluar <= 0) {
            emitMessage("Jumlah stok keluar harus lebih dari 0.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mencatat stok keluar gudang..."
            val res = repository.recordStockOutbound(
                product = product,
                qtyKeluar = qtyKeluar,
                alasan = alasan,
                catatan = catatan,
                petugas = currentUser.value?.nama ?: "Owner"
            )
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Stok '${product.namaProduk}' dikurangi $qtyKeluar ${product.satuan} ($alasan).")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal mencatat stok keluar: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    fun submitStockOpname(
        entries: List<OpnameDraftEntry>,
        catatanUmum: String,
        onDone: () -> Unit = {}
    ) {
        if (entries.isEmpty()) {
            emitMessage("Isi minimal 1 produk untuk Stock Opname.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan hasil Stock Opname..."
            val res = repository.applyStockOpname(
                entries = entries,
                catatanUmum = catatanUmum,
                petugas = currentUser.value?.nama ?: "Owner"
            )
            _isBusy.value = false
            res.onSuccess { adjusted ->
                emitMessage("Stock Opname tersimpan! $adjusted SKU disesuaikan.")
                onDone()
            }.onFailure { err ->
                emitMessage("Gagal menyimpan opname: ${GoogleApiFactory.extractReadableError(err)}")
            }
        }
    }

    // --- Customer CRUD (Offline-First + Google Sheets Sync) ---

    fun saveCustomer(
        existingId: String?,
        nama: String,
        noTelepon: String,
        alamat: String = "",
        catatan: String = "",
        totalHutang: Long = 0L,
        onDone: () -> Unit = {}
    ) {
        val cleanName = nama.trim()
        val cleanPhone = noTelepon.trim()
        if (cleanName.isBlank()) {
            emitMessage("Nama pelanggan wajib diisi.")
            return
        }
        val duplicate = customers.value.firstOrNull { c ->
            c.id != existingId && (
                c.nama.equals(cleanName, ignoreCase = true) ||
                    (cleanPhone.isNotBlank() && c.noTelepon.equals(cleanPhone, ignoreCase = true))
                )
        }
        if (duplicate != null) {
            emitMessage("Pelanggan '${duplicate.nama}' sudah terdaftar. Gunakan Edit untuk memperbarui.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan data pelanggan..."
            val existing = existingId?.let { id -> customers.value.firstOrNull { it.id == id } }
            val customer = Customer(
                id = existingId ?: Formatters.generateId("CST"),
                nama = cleanName,
                noTelepon = cleanPhone,
                alamat = alamat.trim(),
                catatan = catatan.trim(),
                totalTransaksi = existing?.totalTransaksi ?: 0,
                totalBelanja = existing?.totalBelanja ?: 0L,
                totalHutang = totalHutang
            )
            val res = repository.upsertCustomer(customer)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Pelanggan '${customer.nama}' tersimpan!")
                onDone()
            }.onFailure { emitMessage("Gagal menyimpan pelanggan: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun deleteCustomer(customer: Customer) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menghapus data pelanggan..."
            val res = repository.deleteCustomer(customer.id)
            _isBusy.value = false
            res.onSuccess { emitMessage("Pelanggan '${customer.nama}' dihapus.") }
                .onFailure { emitMessage("Gagal menghapus pelanggan: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun deleteCustomersBatch(customerIds: Set<String>, onDone: () -> Unit = {}) {
        if (customerIds.isEmpty()) {
            emitMessage("Pilih minimal 1 pelanggan untuk dihapus.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menghapus ${customerIds.size} pelanggan..."
            val res = repository.deleteCustomersBatch(customerIds)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("${customerIds.size} pelanggan berhasil dihapus!")
                onDone()
            }.onFailure { emitMessage("Gagal menghapus pelanggan: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    // --- Cashier CRUD ---

    fun saveCashier(
        existingId: String?,
        nama: String,
        username: String,
        password: String,
        fotoUrl: String,
        onDone: () -> Unit
    ) {
        if (nama.isBlank() || username.isBlank() || password.isBlank()) {
            emitMessage("Nama, username, dan kata sandi wajib diisi.")
            return
        }
        val duplicate = users.value.any {
            it.username.equals(username.trim(), ignoreCase = true) && it.id != existingId
        }
        if (duplicate) {
            emitMessage("Username '$username' sudah digunakan.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan data kasir..."
            val user = UserAccount(
                id = existingId ?: Formatters.generateId("USR"),
                nama = nama.trim(),
                username = username.trim(),
                password = password,
                role = "Kasir",
                email = sessionState.value.connectionLabel,
                fotoUrl = fotoUrl
            )
            val res = repository.upsertUser(user)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Akun kasir '${user.nama}' tersimpan!")
                onDone()
            }.onFailure { emitMessage("Gagal menyimpan kasir: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun deleteCashier(user: UserAccount) {
        if (user.isOwner) return
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menghapus akun kasir..."
            val res = repository.deleteUser(user.id)
            _isBusy.value = false
            res.onSuccess { emitMessage("Kasir '${user.nama}' dihapus.") }
                .onFailure { emitMessage("Gagal menghapus kasir: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    // --- Owner Profile, Password & Store/Printer Settings ---

    fun updateOwnerProfile(nama: String, fotoUrl: String, onDone: () -> Unit) {
        val owner = currentUser.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Memperbarui profil Owner..."
            val res = repository.upsertUser(owner.copy(nama = nama.trim(), fotoUrl = fotoUrl))
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Profil Owner berhasil diperbarui!")
                onDone()
            }.onFailure { emitMessage("Gagal memperbarui profil: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun changeOwnerPassword(oldPass: String, newPass: String, onDone: () -> Unit) {
        val owner = currentUser.value ?: return
        if (owner.password != oldPass) {
            emitMessage("Kata sandi lama tidak sesuai.")
            return
        }
        if (newPass.length < 4) {
            emitMessage("Kata sandi baru minimal 4 karakter.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mengubah kata sandi Owner..."
            val res = repository.upsertUser(owner.copy(password = newPass))
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Kata sandi berhasil diubah!")
                onDone()
            }.onFailure { emitMessage("Gagal mengubah kata sandi: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun saveStoreSettings(settings: StoreSettings, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Menyimpan pengaturan toko & printer..."
            val res = repository.saveStoreSettings(settings)
            _isBusy.value = false
            res.onSuccess {
                emitMessage("Pengaturan berhasil disimpan!")
                onDone()
            }.onFailure { emitMessage("Gagal menyimpan pengaturan: ${GoogleApiFactory.extractReadableError(it)}") }
        }
    }

    fun testPrint(settings: StoreSettings) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mengirim tes cetak ke printer..."
            val res = EscPosPrinterManager.testPrint(context, settings)
            _isBusy.value = false
            res.onSuccess { emitMessage(it) }
                .onFailure { emitMessage("Tes Print gagal: ${it.message}") }
        }
    }

    fun printTransactionReceipt(transaction: TransactionRecord) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyMessage.value = "Mencetak struk..."
            val res = EscPosPrinterManager.printReceipt(context, transaction, storeSettings.value)
            _isBusy.value = false
            res.onSuccess { emitMessage(it) }
                .onFailure { emitMessage("Gagal cetak struk: ${it.message}") }
        }
    }

    fun sendReceiptViaWhatsApp(
        transaction: TransactionRecord,
        customerPhone: String,
        asImage: Boolean
    ) {
        val settings = storeSettings.value
        val res = if (asImage) {
            WhatsAppManager.sendReceiptImage(context, transaction, settings, customerPhone, settings.waPreferBusiness)
        } else {
            WhatsAppManager.sendReceiptText(context, transaction, settings, customerPhone, settings.waPreferBusiness)
        }
        res.onSuccess { emitMessage(it) }
            .onFailure { emitMessage("Gagal membuka WhatsApp: ${it.message}") }
    }

    fun saveWhatsAppConfig(storeNumber: String, preferBusiness: Boolean) {
        viewModelScope.launch {
            sessionPrefs.saveWhatsAppConfig(storeNumber, preferBusiness)
            emitMessage("Pengaturan WhatsApp berhasil disimpan!")
        }
    }

    fun testWhatsAppConnection(phone: String, preferBusiness: Boolean) {
        val storeName = storeSettings.value.namaWarung.ifBlank { "Kasir KU" }
        val res = WhatsAppManager.openDirectWhatsAppChat(
            context = context,
            phone = phone,
            message = "Halo, ini adalah pesan tes koneksi WhatsApp dari aplikasi POS *$storeName* (Kasir KU).",
            preferBusiness = preferBusiness
        )
        res.onSuccess { emitMessage(it) }
            .onFailure { emitMessage("Tes WhatsApp gagal: ${it.message}") }
    }

    companion object {
        fun computeSummary(
            transactions: List<TransactionRecord>,
            cashFlows: List<CashFlowRecord>
        ): FinancialSummary {
            val completed = transactions.filter {
                it.status.equals("Selesai", ignoreCase = true) || it.status.equals("Lunas", ignoreCase = true)
            }
            val pemasukanPenjualan = completed.sumOf { it.totalHarga }
            val tunaiPenjualan = completed.filter { it.metodeBayar.equals("Tunai", ignoreCase = true) }
                .sumOf { it.totalHarga }
            val nonTunaiPenjualan = completed.filter { !it.metodeBayar.equals("Tunai", ignoreCase = true) }
                .sumOf { it.totalHarga }

            val kasMasuk = cashFlows.filter { it.jenisTransaksi.equals("Masuk", ignoreCase = true) }
            val kasKeluar = cashFlows.filter { it.jenisTransaksi.equals("Keluar", ignoreCase = true) }

            val tunaiMasuk = kasMasuk.filter { it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }
            val nonTunaiMasuk = kasMasuk.filter { !it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }

            val tunaiKeluar = kasKeluar.filter { it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }
            val nonTunaiKeluar = kasKeluar.filter { !it.metode.equals("Tunai", ignoreCase = true) }.sumOf { it.nominal }

            val totalMasukLain = kasMasuk.sumOf { it.nominal }
            val totalKeluar = kasKeluar.sumOf { it.nominal }

            val saldoTunai = tunaiPenjualan + tunaiMasuk - tunaiKeluar
            val saldoNonTunai = nonTunaiPenjualan + nonTunaiMasuk - nonTunaiKeluar

            return FinancialSummary(
                totalSaldo = saldoTunai + saldoNonTunai,
                saldoTunai = saldoTunai,
                saldoNonTunai = saldoNonTunai,
                pemasukanPenjualan = pemasukanPenjualan,
                kasMasukLain = totalMasukLain,
                kasKeluar = totalKeluar,
                labaBersih = pemasukanPenjualan + totalMasukLain - totalKeluar,
                totalTransaksiSelesai = completed.size
            )
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
