package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.BuildConfig
import com.example.KasirApplication
import com.example.data.local.CashFlowEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.KasirDao
import com.example.data.local.ProductEntity
import com.example.data.local.SessionPreferences
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockOpnameEntity
import com.example.data.local.StoreSettingsEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionItemEntity
import com.example.data.local.UserEntity
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.Customer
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
import com.example.util.Formatters
import com.example.util.NetworkConnectivityMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

enum class StartupDestination {
    WELCOME_ROLE,
    SETUP,
    KASIR_SETUP,
    LOGIN,
    OWNER_MAIN,
    KASIR_MAIN
}

data class OpnameDraftEntry(
    val product: Product,
    val stokFisik: Int,
    val catatan: String = ""
)

/**
 * Unified offline-first repository backed by Room (local SQLite),
 * Supabase PostgreSQL + Storage (cloud sync), and Ephemeral Demo Mode.
 */
class KasirRepository(
    private val context: Context,
    private val dao: KasirDao,
    private val sessionPrefs: SessionPreferences,
    private val networkMonitor: NetworkConnectivityMonitor = NetworkConnectivityMonitor(context)
) {
    companion object {
        private val syncMutex = Mutex()
        const val DEV_ACTIVATION_CODE = "130592"

        const val DEMO_DB_ID = "DEMO_MODE_DB"
        const val DEMO_OWNER_ID = "USR-OWNER"
        const val DEMO_KASIR_ID = "USR-KASIR-DEMO"
        const val MAX_DEMO_PRODUCTS = Int.MAX_VALUE
        const val MAX_DEMO_CATEGORIES = Int.MAX_VALUE
        const val MAX_DEMO_TRANSACTIONS = Int.MAX_VALUE

        fun countDistinctCategories(products: List<Product>): Int =
            products.map { it.kategori.trim().ifBlank { "Umum" }.lowercase() }.toSet().size

        fun validateDemoProductSave(
            @Suppress("UNUSED_PARAMETER") existingProducts: List<Product>,
            @Suppress("UNUSED_PARAMETER") editingProductId: String?,
            @Suppress("UNUSED_PARAMETER") category: String
        ): String? = null // Mode Demo memiliki akses penuh; data terhapus saat keluar aplikasi

        fun validateDemoBatchProducts(
            @Suppress("UNUSED_PARAMETER") existingProducts: List<Product>,
            @Suppress("UNUSED_PARAMETER") incomingProducts: List<Product>
        ): String? = null

        fun validateDemoNewTransaction(
            @Suppress("UNUSED_PARAMETER") existingTransactionsCount: Int
        ): String? = null

        fun computeWarehouseSummary(
            products: List<Product>,
            lowStockThreshold: Int = 5
        ): WarehouseSummary {
            val totalUnit = products.sumOf { it.stok.coerceAtLeast(0) }
            val totalAssetModal = products.sumOf { it.hargaBeli * it.stok.coerceAtLeast(0) }
            val totalAssetJual = products.sumOf { it.hargaJual * it.stok.coerceAtLeast(0) }
            val outOfStock = products.count { it.stok <= 0 }
            val lowStock = products.count { it.stok in 1..lowStockThreshold }
            return WarehouseSummary(
                totalSku = products.size,
                totalUnit = totalUnit,
                totalAssetModal = totalAssetModal,
                totalAssetJual = totalAssetJual,
                outOfStockCount = outOfStock,
                lowStockCount = lowStock
            )
        }
    }

    val sessionFlow: Flow<SessionState> = sessionPrefs.sessionFlow
    val usersFlow: Flow<List<UserAccount>> = dao.observeUsers().map { list -> list.map { it.toDomain() } }
    val customersFlow: Flow<List<Customer>> = dao.observeCustomers().map { list -> list.map { it.toDomain() } }
    val productsFlow: Flow<List<Product>> = dao.observeProducts().map { list -> list.map { it.toDomain() } }
    val transactionsFlow: Flow<List<TransactionRecord>> = dao.observeTransactions().map { list -> list.map { it.toDomain() } }
    val cashFlowsFlow: Flow<List<CashFlowRecord>> = dao.observeCashFlows().map { list -> list.map { it.toDomain() } }
    val suppliersFlow: Flow<List<Supplier>> = dao.observeSuppliers().map { list -> list.map { it.toDomain() } }
    val stockMovementsFlow: Flow<List<StockMovement>> = dao.observeStockMovements().map { list -> list.map { it.toDomain() } }
    val stockOpnamesFlow: Flow<List<StockOpnameRecord>> = dao.observeStockOpnames().map { list -> list.map { it.toDomain() } }

    val pendingSyncCountFlow: Flow<Int> = combine(
        listOf(
            dao.observePendingSyncProducts(),
            dao.observePendingSyncTransactions(),
            dao.observePendingSyncCustomers(),
            dao.observePendingSyncCashFlows(),
            dao.observePendingSyncUsers(),
            dao.observePendingSyncSuppliers(),
            dao.observePendingSyncStockMovements(),
            dao.observePendingSyncStockOpnames()
        )
    ) { lists ->
        lists.sumOf { it.size }
    }

    fun searchProductsFlow(query: String): Flow<List<Product>> =
        dao.searchProducts(query).map { list -> list.map { it.toDomain() } }

    fun searchCustomersFlow(query: String): Flow<List<Customer>> =
        dao.searchCustomers(query).map { list -> list.map { it.toDomain() } }

    val storeSettingsFlow: Flow<StoreSettings> = combine(
        dao.observeStoreSettings(),
        sessionPrefs.printerConfigFlow,
        sessionPrefs.waConfigFlow
    ) { entity, printerCfg, waCfg ->
        val (printerAddr, printerName, showLogo) = printerCfg
        val (waNumber, waBusiness) = waCfg
        entity?.toDomain(showLogo, printerAddr, printerName)?.copy(
            waStoreNumber = waNumber,
            waPreferBusiness = waBusiness
        ) ?: StoreSettings(
            tampilLogo = showLogo,
            printerAddress = printerAddr,
            printerName = printerName,
            waStoreNumber = waNumber,
            waPreferBusiness = waBusiness
        )
    }

    /**
     * Validates and immediately persists manual Supabase URL + Anon Key credentials locally,
     * ensuring the Owner can copy/share them to Kasir devices and enter login right away.
     */
    suspend fun saveSupabaseManualCredentials(
        rawUrl: String,
        rawAnonKey: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = rawUrl.trim().trimEnd('/').ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL }
            if (!cleanUrl.startsWith("https://")) {
                throw IllegalArgumentException("URL Supabase harus diawali https:// (contoh: ${SupabaseSyncClient.DEFAULT_SUPABASE_URL})")
            }
            val cleanKey = SupabaseSyncClient.normalizeAnonKey(rawAnonKey)
            if (cleanKey.isBlank()) {
                throw IllegalArgumentException("Supabase Anon / Publishable Key wajib diisi terlebih dahulu.")
            }
            if (SupabaseSyncClient.isManagementToken(cleanKey)) {
                throw IllegalArgumentException("Kode berawalan 'sbp_' adalah Access Token. Gunakan tombol 'Konfig & Hubungkan 1 Klik' untuk mengubahnya menjadi Anon Key.")
            }

            sessionPrefs.saveSupabaseConfig(cleanUrl, cleanKey)
            if (!sessionPrefs.isRoleOnboardingCompleted()) {
                sessionPrefs.completeRoleOnboarding("OWNER")
            }
            sessionPrefs.saveDatabaseConnection(
                connectionLabel = "supabase@kasirku.app",
                supabaseUrl = cleanUrl,
                storageBucket = SupabaseSyncClient.STORAGE_BUCKET_IMAGES,
                databaseId = SupabaseSyncClient.buildDatabaseTag(cleanUrl),
                isDemoMode = false
            )
            KasirApplication.isActiveProcessDemoSession = false
            ensureLocalOwnerUserIfEmpty("supabase@kasirku.app")
            cleanUrl to cleanKey
        }
    }

    suspend fun connectSupabaseDatabase(
        rawUrl: String,
        rawAnonKey: String,
        onProgress: (String) -> Unit
    ): Result<SessionState> = withContext(Dispatchers.IO) {
        runCatching {
            var cleanUrl = rawUrl.trim().trimEnd('/').ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL }
            var cleanKey = SupabaseSyncClient.normalizeAnonKey(rawAnonKey)
                .ifBlank { SupabaseSyncClient.normalizeAnonKey(BuildConfig.SUPABASE_ANON_KEY) }
            if (cleanKey.isBlank()) {
                throw IllegalStateException("Token Akun Supabase (sbp_...) atau Anon Key belum diisi. Ambil token di Dashboard Supabase atau isi pada Pengaturan Manual.")
            }
            if (!networkMonitor.isCurrentlyOnline()) {
                throw IOException("Tidak ada koneksi internet untuk menghubungkan Supabase.")
            }

            if (SupabaseSyncClient.isManagementToken(cleanKey)) {
                onProgress("Mengambil Supabase URL & Anon Key otomatis dari akun Supabase...")
                val preferredRef = Regex("https://([a-zA-Z0-9-]+)\\.supabase\\.co")
                    .find(cleanUrl)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() }
                    ?: SupabaseSyncClient.PREFERRED_PROJECT_REF
                val (resolvedUrl, resolvedKey) = SupabaseSyncClient.fetchProjectCredentials(
                    managementToken = cleanKey,
                    preferredRef = preferredRef
                )
                cleanUrl = resolvedUrl
                cleanKey = resolvedKey
                // Save resolved URL & Key immediately even if schema tables aren't installed yet
                sessionPrefs.saveSupabaseConfig(cleanUrl, cleanKey)
            }

            onProgress("Menguji koneksi & verifikasi 9 tabel Supabase...")
            SupabaseSyncClient.testConnection(cleanUrl, cleanKey)

            sessionPrefs.saveSupabaseConfig(cleanUrl, cleanKey)
            if (!sessionPrefs.isRoleOnboardingCompleted()) {
                sessionPrefs.completeRoleOnboarding("OWNER")
            }
            sessionPrefs.saveDatabaseConnection(
                connectionLabel = "supabase@kasirku.app",
                supabaseUrl = cleanUrl,
                storageBucket = SupabaseSyncClient.STORAGE_BUCKET_IMAGES,
                databaseId = SupabaseSyncClient.buildDatabaseTag(cleanUrl),
                isDemoMode = false
            )
            KasirApplication.isActiveProcessDemoSession = false

            onProgress("Menyinkronkan data Supabase dengan database lokal...")
            syncMutex.withLock {
                SupabaseSyncBridge.syncAllTables(dao, sessionPrefs, cleanUrl, cleanKey)
            }
            sessionPrefs.sessionFlow.first()
        }
    }

    private suspend fun ensureLocalOwnerUserIfEmpty(emailLabel: String) {
        if (dao.getUsersOnce().isEmpty()) {
            dao.upsertUser(
                UserEntity(
                    id = "USR-OWNER",
                    nama = "Owner",
                    username = "owner",
                    password = "owner123",
                    role = "Owner",
                    email = emailLabel.ifBlank { "supabase@kasirku.app" },
                    fotoUrl = "",
                    pendingSync = true
                )
            )
        }
    }

    suspend fun syncAll(): Result<Unit> = withContext(Dispatchers.IO) {
        syncBidirectional().map { Unit }
    }

    suspend fun syncPendingOfflineData(): Result<Int> = withContext(Dispatchers.IO) {
        syncBidirectional()
    }

    suspend fun hasPendingLocalChanges(): Boolean = withContext(Dispatchers.IO) {
        val pendingCount = pendingSyncCountFlow.first()
        pendingCount > 0 ||
            sessionPrefs.getPendingDeletedProducts().isNotEmpty() ||
            sessionPrefs.getPendingDeletedUsers().isNotEmpty() ||
            sessionPrefs.getPendingDeletedTransactions().isNotEmpty() ||
            sessionPrefs.getPendingDeletedCustomers().isNotEmpty() ||
            sessionPrefs.getPendingDeletedCashFlows().isNotEmpty() ||
            sessionPrefs.getPendingDeletedSuppliers().isNotEmpty() ||
            sessionPrefs.isPendingResetSaldo()
    }

    /**
     * Bidirectional sync between local Room storage and Supabase PostgreSQL.
     * Local offline changes (pendingSync = true, pending deletions, pending reset) are merged
     * cleanly so neither local offline work nor remote updates are lost.
     */
    suspend fun syncBidirectional(): Result<Int> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                val session = sessionPrefs.sessionFlow.first()
                if (session.isDemoMode || session.databaseId == DEMO_DB_ID) {
                    return@runCatching 0
                }
                if (!session.isDatabaseConnected || session.databaseId.isBlank()) {
                    throw IllegalStateException("Database Supabase belum terhubung.")
                }
                if (!networkMonitor.isCurrentlyOnline()) {
                    throw IOException("Tidak ada koneksi internet.")
                }

                val url = sessionPrefs.getSupabaseUrl()
                    .ifBlank { session.supabaseUrl }
                    .ifBlank { session.databaseId.removePrefix("SUPABASE:") }
                    .ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL }
                val key = sessionPrefs.getSupabaseAnonKey()
                    .ifBlank { SupabaseSyncClient.normalizeAnonKey(BuildConfig.SUPABASE_ANON_KEY) }
                if (key.isBlank()) {
                    throw IllegalStateException("Supabase Anon Key belum dikonfigurasi.")
                }

                SupabaseSyncBridge.syncAllTables(dao, sessionPrefs, url, key)
            }
        }
    }

    // --- Image Upload to Supabase Storage ("kasir-images") with local offline fallback ---

    suspend fun uploadProductImage(uri: Uri, prefix: String = "img"): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = sessionPrefs.sessionFlow.first()
                if (!session.isDatabaseConnected || session.databaseId.isBlank()) {
                    throw IllegalStateException("Database belum terhubung.")
                }
                val bytes = compressUriToJpeg(uri)
                val fileName = "${prefix}_${System.currentTimeMillis()}.jpg"

                if (session.isDemoMode ||
                    session.databaseId == DEMO_DB_ID ||
                    !networkMonitor.isCurrentlyOnline()
                ) {
                    return@runCatching saveBytesLocally(fileName, bytes)
                }

                val url = sessionPrefs.getSupabaseUrl()
                    .ifBlank { session.supabaseUrl }
                    .ifBlank { session.databaseId.removePrefix("SUPABASE:") }
                    .ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL }
                val key = sessionPrefs.getSupabaseAnonKey()
                    .ifBlank { SupabaseSyncClient.normalizeAnonKey(BuildConfig.SUPABASE_ANON_KEY) }
                if (key.isBlank()) {
                    return@runCatching saveBytesLocally(fileName, bytes)
                }

                runCatching {
                    SupabaseSyncClient.uploadImage(url, key, fileName, bytes)
                }.getOrElse {
                    saveBytesLocally(fileName, bytes)
                }
            }
        }

    private fun saveBytesLocally(fileName: String, bytes: ByteArray): String {
        val dir = File(context.filesDir, "local_images").apply { mkdirs() }
        val dest = File(dir, fileName)
        dest.writeBytes(bytes)
        return Uri.fromFile(dest).toString()
    }

    private fun compressUriToJpeg(uri: Uri): ByteArray {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Gagal membaca gambar yang dipilih.")
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: return rawBytes
        val maxSide = 800
        val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else decoded
        val out = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return out.toByteArray()
    }

    // --- CRUD Sync Helpers (Offline-first Room + Background Supabase Sync) ---

    suspend fun upsertUser(user: UserAccount): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.upsertUser(UserEntity.fromDomain(user, pendingSync = isCloud))
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun deleteUser(userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.deleteUserById(userId)
            if (isCloudSyncEnabled()) {
                sessionPrefs.addPendingDeletedUser(userId)
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun upsertCustomer(customer: Customer): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.upsertCustomer(CustomerEntity.fromDomain(customer, pendingSync = isCloud))
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun deleteCustomer(customerId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.deleteCustomerById(customerId)
            if (isCloudSyncEnabled()) {
                sessionPrefs.addPendingDeletedCustomer(customerId)
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun deleteCustomersBatch(customerIds: Collection<String>): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (customerIds.isEmpty()) return@runCatching
            dao.deleteCustomersByIds(customerIds.toList())
            if (isCloudSyncEnabled()) {
                sessionPrefs.addPendingDeletedCustomers(customerIds)
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    private suspend fun resolveOrUpsertCustomerFromTransaction(
        existingCustomerId: String?,
        customerName: String,
        customerPhone: String,
        totalHarga: Long,
        status: String,
        pendingSync: Boolean,
        saveNewCustomer: Boolean
    ): CustomerEntity? {
        val cleanName = customerName.trim()
        val cleanPhone = customerPhone.trim()
        val existing = when {
            !existingCustomerId.isNullOrBlank() -> dao.getCustomerById(existingCustomerId)
            cleanPhone.isNotBlank() -> dao.getCustomerByPhone(cleanPhone)
            cleanName.isNotBlank() -> dao.getCustomerByName(cleanName)
            else -> null
        }

        if (existing == null && (!saveNewCustomer || (cleanName.isBlank() && cleanPhone.isBlank()))) {
            return null
        }

        val now = System.currentTimeMillis()
        val isHutang = status.equals("Hutang", ignoreCase = true)
        val updatedEntity = if (existing != null) {
            existing.copy(
                nama = cleanName.ifBlank { existing.nama },
                noTelepon = cleanPhone.ifBlank { existing.noTelepon },
                totalTransaksi = existing.totalTransaksi + 1,
                totalBelanja = existing.totalBelanja + totalHarga,
                totalHutang = if (isHutang) existing.totalHutang + totalHarga else existing.totalHutang,
                updatedAtMs = now,
                pendingSync = pendingSync
            )
        } else {
            CustomerEntity(
                id = Formatters.generateId("CST"),
                nama = cleanName.ifBlank { cleanPhone },
                noTelepon = cleanPhone,
                totalTransaksi = 1,
                totalBelanja = totalHarga,
                totalHutang = if (isHutang) totalHarga else 0L,
                updatedAtMs = now,
                pendingSync = pendingSync
            )
        }
        dao.upsertCustomer(updatedEntity)
        return updatedEntity
    }

    private suspend fun isCloudSyncEnabled(): Boolean {
        val session = sessionPrefs.sessionFlow.first()
        return session.isDatabaseConnected &&
            session.databaseId.isNotBlank() &&
            !session.isDemoMode &&
            session.databaseId != DEMO_DB_ID
    }

    private suspend fun triggerAutomaticSyncIfCloudEnabled() {
        if (isCloudSyncEnabled()) {
            SyncCoordinator.triggerBackgroundSync(context)
        }
    }

    suspend fun upsertProduct(product: Product): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.upsertProduct(ProductEntity.fromDomain(product, pendingSync = isCloud))
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun insertProductsBatch(products: List<Product>): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.insertProducts(products.map { ProductEntity.fromDomain(it, pendingSync = isCloud) })
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.deleteProductById(productId)
            if (isCloudSyncEnabled()) {
                sessionPrefs.addPendingDeletedProduct(productId)
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun deleteProductsBatch(productIds: Collection<String>): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (productIds.isEmpty()) return@runCatching
            dao.deleteProductsByIds(productIds.toList())
            if (isCloudSyncEnabled()) {
                sessionPrefs.addPendingDeletedProducts(productIds)
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun saveTransaction(
        transaction: TransactionRecord,
        deductStock: Boolean = true,
        saveNewCustomer: Boolean = true
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            val resolvedCustomer = resolveOrUpsertCustomerFromTransaction(
                existingCustomerId = transaction.customerId,
                customerName = transaction.parseCustomerName(),
                customerPhone = transaction.parseCustomerPhone(),
                totalHarga = transaction.totalHarga,
                status = transaction.status,
                pendingSync = isCloud,
                saveNewCustomer = saveNewCustomer
            )
            val txWithCustomer = transaction.copy(
                customerId = resolvedCustomer?.id ?: transaction.customerId
            )
            val txEntity = TransactionEntity.fromDomain(txWithCustomer, pendingSync = isCloud)
            val items = txWithCustomer.parseItems()
            val itemEntities = items.map { TransactionItemEntity.fromCartItem(txWithCustomer.idTransaksi, it) }

            dao.saveTransactionWithItems(txEntity, itemEntities)

            if (deductStock && items.isNotEmpty()) {
                val currentProducts = dao.getProductsOnce().associateBy { it.id }
                items.forEach { item ->
                    val existing = currentProducts[item.productId]
                    if (existing != null) {
                        val newStock = (existing.stok - item.qty).coerceAtLeast(0)
                        dao.updateProductStock(
                            productId = existing.id,
                            newStock = newStock,
                            pendingSync = isCloud
                        )
                        dao.upsertStockMovement(
                            StockMovementEntity(
                                id = Formatters.generateId("MOV"),
                                productId = existing.id,
                                namaProduk = existing.namaProduk,
                                jenis = "PENJUALAN",
                                qtyPerubahan = -item.qty,
                                stokSebelum = existing.stok,
                                stokSesudah = newStock,
                                hargaSatuan = item.hargaJual,
                                supplierId = "",
                                supplierNama = "",
                                noReferensi = txWithCustomer.idTransaksi,
                                catatan = "Penjualan POS (${txWithCustomer.metodePesanan})",
                                tanggal = txWithCustomer.tanggal,
                                waktu = txWithCustomer.waktu,
                                petugas = txWithCustomer.kasir,
                                pendingSync = isCloud
                            )
                        )
                    }
                }
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    // --- Warehouse (Gudang) CRUD & Stock Audit Operations ---

    suspend fun upsertSupplier(supplier: Supplier): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.upsertSupplier(SupplierEntity.fromDomain(supplier, pendingSync = isCloud))
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun deleteSupplier(supplierId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.deleteSupplierById(supplierId)
            if (isCloudSyncEnabled()) {
                sessionPrefs.addPendingDeletedSupplier(supplierId)
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun recordStockInbound(
        product: Product,
        qtyMasuk: Int,
        hargaBeliBaru: Long?,
        supplier: Supplier?,
        noReferensi: String,
        catatan: String,
        petugas: String,
        catatKasKeluar: Boolean,
        metodeKas: String = "Tunai"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (qtyMasuk <= 0) throw IllegalArgumentException("Jumlah barang masuk harus > 0.")
            val isCloud = isCloudSyncEnabled()
            val current = dao.getProductById(product.id) ?: ProductEntity.fromDomain(product, pendingSync = isCloud)
            val newStock = current.stok + qtyMasuk
            val effectiveBuyPrice = hargaBeliBaru?.takeIf { it > 0L } ?: current.hargaBeli
            val nowDate = Formatters.todayDate()
            val nowTime = Formatters.currentTime()

            dao.upsertProduct(
                current.copy(
                    stok = newStock,
                    hargaBeli = effectiveBuyPrice,
                    updatedAtMs = System.currentTimeMillis(),
                    pendingSync = isCloud
                )
            )
            dao.upsertStockMovement(
                StockMovementEntity(
                    id = Formatters.generateId("MOV"),
                    productId = current.id,
                    namaProduk = current.namaProduk,
                    jenis = "MASUK",
                    qtyPerubahan = qtyMasuk,
                    stokSebelum = current.stok,
                    stokSesudah = newStock,
                    hargaSatuan = effectiveBuyPrice,
                    supplierId = supplier?.id.orEmpty(),
                    supplierNama = supplier?.nama.orEmpty(),
                    noReferensi = noReferensi.trim(),
                    catatan = catatan.trim().ifBlank { "Barang masuk gudang" },
                    tanggal = nowDate,
                    waktu = nowTime,
                    petugas = petugas,
                    pendingSync = isCloud
                )
            )
            if (catatKasKeluar && effectiveBuyPrice > 0L) {
                val totalCost = effectiveBuyPrice * qtyMasuk
                dao.upsertCashFlow(
                    CashFlowEntity(
                        idKas = Formatters.generateId("KAS"),
                        tanggal = nowDate,
                        waktu = nowTime,
                        jenisTransaksi = "Keluar",
                        metode = metodeKas,
                        nominal = totalCost,
                        keterangan = "Pembelian Stok ${current.namaProduk} ($qtyMasuk ${current.satuan})${if (supplier != null) " - ${supplier.nama}" else ""}",
                        inputOleh = petugas,
                        pendingSync = isCloud
                    )
                )
            }
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun recordStockOutbound(
        product: Product,
        qtyKeluar: Int,
        alasan: String,
        catatan: String,
        petugas: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (qtyKeluar <= 0) throw IllegalArgumentException("Jumlah stok keluar harus > 0.")
            val isCloud = isCloudSyncEnabled()
            val current = dao.getProductById(product.id) ?: ProductEntity.fromDomain(product, pendingSync = isCloud)
            val newStock = (current.stok - qtyKeluar).coerceAtLeast(0)
            val actualDelta = newStock - current.stok
            val nowDate = Formatters.todayDate()
            val nowTime = Formatters.currentTime()

            dao.updateProductStock(
                productId = current.id,
                newStock = newStock,
                pendingSync = isCloud
            )
            dao.upsertStockMovement(
                StockMovementEntity(
                    id = Formatters.generateId("MOV"),
                    productId = current.id,
                    namaProduk = current.namaProduk,
                    jenis = "KELUAR",
                    qtyPerubahan = actualDelta,
                    stokSebelum = current.stok,
                    stokSesudah = newStock,
                    hargaSatuan = current.hargaBeli,
                    supplierId = "",
                    supplierNama = "",
                    noReferensi = alasan,
                    catatan = catatan.trim().ifBlank { alasan },
                    tanggal = nowDate,
                    waktu = nowTime,
                    petugas = petugas,
                    pendingSync = isCloud
                )
            )
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun applyStockOpname(
        entries: List<OpnameDraftEntry>,
        catatanUmum: String,
        petugas: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (entries.isEmpty()) return@runCatching 0
            val isCloud = isCloudSyncEnabled()
            val nowDate = Formatters.todayDate()
            val nowTime = Formatters.currentTime()
            var adjustedCount = 0

            entries.forEach { entry ->
                val current = dao.getProductById(entry.product.id) ?: return@forEach
                val sistem = current.stok
                val fisik = entry.stokFisik.coerceAtLeast(0)
                val selisih = fisik - sistem
                val nilaiSelisih = selisih.toLong() * current.hargaBeli
                val note = entry.catatan.ifBlank { catatanUmum }.ifBlank { "Stock Opname Gudang" }

                dao.upsertStockOpname(
                    StockOpnameEntity(
                        id = Formatters.generateId("OPN"),
                        tanggal = nowDate,
                        waktu = nowTime,
                        productId = current.id,
                        namaProduk = current.namaProduk,
                        stokSistem = sistem,
                        stokFisik = fisik,
                        selisih = selisih,
                        nilaiSelisih = nilaiSelisih,
                        catatan = note,
                        petugas = petugas,
                        pendingSync = isCloud
                    )
                )

                if (selisih != 0) {
                    dao.updateProductStock(
                        productId = current.id,
                        newStock = fisik,
                        pendingSync = isCloud
                    )
                    dao.upsertStockMovement(
                        StockMovementEntity(
                            id = Formatters.generateId("MOV"),
                            productId = current.id,
                            namaProduk = current.namaProduk,
                            jenis = "OPNAME",
                            qtyPerubahan = selisih,
                            stokSebelum = sistem,
                            stokSesudah = fisik,
                            hargaSatuan = current.hargaBeli,
                            supplierId = "",
                            supplierNama = "",
                            noReferensi = "OPN-$nowDate",
                            catatan = note,
                            tanggal = nowDate,
                            waktu = nowTime,
                            petugas = petugas,
                            pendingSync = isCloud
                        )
                    )
                    adjustedCount++
                }
            }
            triggerAutomaticSyncIfCloudEnabled()
            adjustedCount
        }
    }

    suspend fun deleteTransactionsBatch(transactionIds: Collection<String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (transactionIds.isEmpty()) return@runCatching
                dao.deleteTransactionsByIds(transactionIds.toList())
                if (isCloudSyncEnabled()) {
                    sessionPrefs.addPendingDeletedTransactions(transactionIds)
                }
                triggerAutomaticSyncIfCloudEnabled()
            }
        }

    suspend fun updateTransactionsBatch(updated: List<TransactionRecord>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val isCloud = isCloudSyncEnabled()
                updated.forEach { tx ->
                    val previous = dao.getTransactionById(tx.idTransaksi)
                    val customerId = tx.customerId ?: previous?.customerId
                    val wasDebt = previous?.status.equals("Hutang", ignoreCase = true)
                    val isNowPaid = tx.status.equals("Selesai", ignoreCase = true) ||
                        tx.status.equals("Lunas", ignoreCase = true)
                    if (wasDebt && isNowPaid && !customerId.isNullOrBlank()) {
                        dao.getCustomerById(customerId)?.let { customer ->
                            dao.upsertCustomer(
                                customer.copy(
                                    totalHutang = (customer.totalHutang - tx.totalHarga).coerceAtLeast(0L),
                                    updatedAtMs = System.currentTimeMillis(),
                                    pendingSync = isCloud
                                )
                            )
                        }
                    }
                    val resolvedTx = tx.copy(customerId = customerId)
                    val txEntity = TransactionEntity.fromDomain(resolvedTx, pendingSync = isCloud)
                    val items = resolvedTx.parseItems().map {
                        TransactionItemEntity.fromCartItem(resolvedTx.idTransaksi, it)
                    }
                    dao.saveTransactionWithItems(txEntity, items)
                }
                triggerAutomaticSyncIfCloudEnabled()
            }
        }

    suspend fun appendCashFlow(record: CashFlowRecord): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.upsertCashFlow(CashFlowEntity.fromDomain(record, pendingSync = isCloud))
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun updateCashFlow(record: CashFlowRecord): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.upsertCashFlow(CashFlowEntity.fromDomain(record, pendingSync = isCloud))
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun deleteCashFlowsBatch(cashFlowIds: Collection<String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (cashFlowIds.isEmpty()) return@runCatching
                dao.deleteCashFlowsByIds(cashFlowIds.toList())
                if (isCloudSyncEnabled()) {
                    sessionPrefs.addPendingDeletedCashFlows(cashFlowIds)
                }
                triggerAutomaticSyncIfCloudEnabled()
            }
        }

    suspend fun saveStoreSettings(settings: StoreSettings): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val isCloud = isCloudSyncEnabled()
            dao.upsertStoreSettings(StoreSettingsEntity.fromDomain(settings, pendingSync = isCloud))
            sessionPrefs.savePrinterDevice(settings.printerAddress, settings.printerName)
            sessionPrefs.saveShowLogo(settings.tampilLogo)
            sessionPrefs.saveWhatsAppConfig(settings.waStoreNumber, settings.waPreferBusiness)
            triggerAutomaticSyncIfCloudEnabled()
        }
    }

    suspend fun resetSaldo(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            dao.clearTransactions()
            dao.clearCashFlows()
            if (isCloudSyncEnabled()) {
                sessionPrefs.clearPendingDeletedTransactions()
                sessionPrefs.clearPendingDeletedCashFlows()
                sessionPrefs.setPendingResetSaldo(true)
                SyncCoordinator.triggerBackgroundSync(context)
            }
        }
    }

    suspend fun resolveStartupDestination(): StartupDestination = withContext(Dispatchers.IO) {
        val session = sessionPrefs.sessionFlow.first()
        if (!session.isDatabaseConnected || session.databaseId.isBlank()) {
            return@withContext resolveUnconnectedStartupDestination()
        }
        val isDemo = session.isDemoMode || session.databaseId == DEMO_DB_ID
        // Ephemeral Demo lifecycle: wipe local demo database automatically on fresh cold start after exit
        if (isDemo && !KasirApplication.isActiveProcessDemoSession) {
            clearAllLocalTables()
            clearAllPendingDeletionFlags()
            sessionPrefs.disconnectDatabase()
            return@withContext resolveUnconnectedStartupDestination()
        }

        val userId = session.loggedInUserId
        if (userId.isBlank()) {
            return@withContext StartupDestination.LOGIN
        }
        var users = dao.getUsersOnce()
        if (users.isEmpty() && isDemo) {
            seedDemoDataInternal()
            users = dao.getUsersOnce()
        }
        val matched = users.firstOrNull { it.id == userId }
        if (matched != null) {
            if (matched.role != session.loggedInUserRole) {
                sessionPrefs.setLoggedInUserId(matched.id, matched.role)
            }
            return@withContext if (matched.role.equals("Owner", ignoreCase = true)) {
                StartupDestination.OWNER_MAIN
            } else {
                StartupDestination.KASIR_MAIN
            }
        }
        if (users.isEmpty() && session.loggedInUserRole.isNotBlank()) {
            return@withContext if (session.loggedInUserRole.equals("Owner", ignoreCase = true)) {
                StartupDestination.OWNER_MAIN
            } else {
                StartupDestination.KASIR_MAIN
            }
        }
        sessionPrefs.clearUserSession()
        StartupDestination.LOGIN
    }

    private suspend fun resolveUnconnectedStartupDestination(): StartupDestination {
        if (!sessionPrefs.isRoleOnboardingCompleted()) {
            return StartupDestination.WELCOME_ROLE
        }
        return if (sessionPrefs.getOnboardedDeviceRole().equals("KASIR", ignoreCase = true)) {
            StartupDestination.KASIR_SETUP
        } else {
            StartupDestination.SETUP
        }
    }

    suspend fun startDemoDatabase(autoLoginRole: String? = null): Result<StartupDestination> =
        withContext(Dispatchers.IO) {
            runCatching {
                val currentSession = sessionPrefs.sessionFlow.first()
                val alreadyInDemo = currentSession.isDemoMode &&
                    currentSession.isDatabaseConnected &&
                    currentSession.databaseId == DEMO_DB_ID &&
                    KasirApplication.isActiveProcessDemoSession

                if (!alreadyInDemo) {
                    resetDemoInternal()
                    if (!sessionPrefs.isRoleOnboardingCompleted()) {
                        sessionPrefs.completeRoleOnboarding("OWNER")
                    }
                    sessionPrefs.saveDatabaseConnection(
                        connectionLabel = "demo@kasirku.local",
                        supabaseUrl = "DEMO_ROOT",
                        storageBucket = "",
                        databaseId = DEMO_DB_ID,
                        isDemoMode = true
                    )
                    KasirApplication.isActiveProcessDemoSession = true
                }

                when {
                    autoLoginRole.equals("Owner", ignoreCase = true) -> {
                        sessionPrefs.setLoggedInUserId(DEMO_OWNER_ID, "Owner")
                        StartupDestination.OWNER_MAIN
                    }
                    autoLoginRole.equals("Kasir", ignoreCase = true) -> {
                        sessionPrefs.setLoggedInUserId(DEMO_KASIR_ID, "Kasir")
                        StartupDestination.KASIR_MAIN
                    }
                    else -> {
                        sessionPrefs.clearUserSession()
                        StartupDestination.LOGIN
                    }
                }
            }
        }

    suspend fun resetDemoData(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val currentSession = sessionPrefs.sessionFlow.first()
            resetDemoInternal()
            sessionPrefs.saveDatabaseConnection(
                connectionLabel = "demo@kasirku.local",
                supabaseUrl = "DEMO_ROOT",
                storageBucket = "",
                databaseId = DEMO_DB_ID,
                isDemoMode = true
            )
            KasirApplication.isActiveProcessDemoSession = true
            if (currentSession.loggedInUserId.isNotBlank()) {
                val keepAsOwner = currentSession.loggedInUserRole.equals("Owner", ignoreCase = true) ||
                    currentSession.loggedInUserId == DEMO_OWNER_ID
                if (keepAsOwner) {
                    sessionPrefs.setLoggedInUserId(DEMO_OWNER_ID, "Owner")
                } else {
                    sessionPrefs.setLoggedInUserId(DEMO_KASIR_ID, "Kasir")
                }
            } else {
                sessionPrefs.clearUserSession()
            }
        }
    }

    suspend fun exitDemoMode(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            KasirApplication.isActiveProcessDemoSession = false
            clearAllLocalTables()
            clearAllPendingDeletionFlags()
            sessionPrefs.disconnectDatabase()
        }
    }

    suspend fun disconnectDatabase(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            KasirApplication.isActiveProcessDemoSession = false
            clearAllLocalTables()
            clearAllPendingDeletionFlags()
            sessionPrefs.disconnectDatabase()
        }
    }

    private suspend fun clearAllPendingDeletionFlags() {
        sessionPrefs.clearPendingDeletedProducts()
        sessionPrefs.clearPendingDeletedUsers()
        sessionPrefs.clearPendingDeletedTransactions()
        sessionPrefs.clearPendingDeletedCustomers()
        sessionPrefs.clearPendingDeletedCashFlows()
        sessionPrefs.clearPendingDeletedSuppliers()
        sessionPrefs.setPendingResetSaldo(false)
    }

    private suspend fun resetDemoInternal() {
        clearAllLocalTables()
        clearAllPendingDeletionFlags()
        seedDemoDataInternal()
    }

    private suspend fun clearAllLocalTables() {
        dao.clearTransactions()
        dao.clearCashFlows()
        dao.clearStockMovements()
        dao.clearStockOpnames()
        dao.clearSuppliers()
        dao.clearProducts()
        dao.clearCustomers()
        dao.clearUsers()
    }

    private suspend fun seedDemoDataInternal() {
        dao.insertUsers(
            listOf(
                UserEntity(
                    id = DEMO_OWNER_ID,
                    nama = "Owner Demo",
                    username = "owner",
                    password = "owner123",
                    role = "Owner",
                    email = "demo@kasirku.local",
                    fotoUrl = "",
                    pendingSync = false
                ),
                UserEntity(
                    id = DEMO_KASIR_ID,
                    nama = "Kasir Demo",
                    username = "kasir",
                    password = "kasir123",
                    role = "Kasir",
                    email = "demo@kasirku.local",
                    fotoUrl = "",
                    pendingSync = false
                )
            )
        )
        dao.upsertStoreSettings(
            StoreSettingsEntity(
                id = 1,
                namaWarung = "Toko Demo Kasir KU",
                alamat = "Jl. Contoh Demo No. 1",
                noTelepon = "081234567890",
                catatanStruk = "Struk Mode Demo - Terima kasih!",
                logoUrl = "",
                printerModul = "v1",
                printerTipe = "Bluetooth",
                kertasUkuran = "58mm",
                tampilAlamat = true,
                tampilTelp = true,
                pendingSync = false
            )
        )
    }
}
