package com.example.data.remote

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
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * Bidirectional Room <-> Supabase PostgREST synchronization helper for all 9 tables:
 * users, customers, products, transactions, cash_flows, store_settings,
 * suppliers, stock_movements, stock_opname.
 */
object SupabaseSyncBridge {

    suspend fun syncAllTables(
        dao: KasirDao,
        sessionPrefs: SessionPreferences,
        url: String,
        anonKey: String
    ): Int {
        var syncedChanges = 0
        val session = sessionPrefs.sessionFlow.first()
        val fallbackEmail = session.connectionLabel.ifBlank { "supabase@kasirku.app" }

        // 1. Users
        val deletedUsers = sessionPrefs.getPendingDeletedUsers()
        val localUsers = dao.getUsersOnce()
        val pendingUsers = localUsers.filter { it.pendingSync }
        val remoteUsers = parseUsers(SupabaseSyncClient.fetchTable(url, anonKey, "users"), fallbackEmail)
        val mergedUsersMap = linkedMapOf<String, UserEntity>()
        remoteUsers.filterNot { it.id in deletedUsers }.forEach { mergedUsersMap[it.id] = it }
        pendingUsers.forEach { mergedUsersMap[it.id] = it.copy(pendingSync = false) }
        if (mergedUsersMap.isEmpty()) {
            mergedUsersMap["USR-OWNER"] = UserEntity(
                "USR-OWNER", "Owner", "owner", "owner123", "Owner", fallbackEmail, "", false
            )
            SupabaseSyncClient.upsertRows(
                url, anonKey, "users",
                usersToJson(listOf(mergedUsersMap.getValue("USR-OWNER"))),
                "id"
            )
        } else {
            if (pendingUsers.isNotEmpty()) {
                SupabaseSyncClient.upsertRows(url, anonKey, "users", usersToJson(pendingUsers), "id")
                syncedChanges += pendingUsers.size
            }
            if (deletedUsers.isNotEmpty()) {
                SupabaseSyncClient.deleteByIds(url, anonKey, "users", "id", deletedUsers)
                sessionPrefs.clearPendingDeletedUsers()
                syncedChanges += deletedUsers.size
            }
        }
        val mergedUsers = mergedUsersMap.values.toList()
        dao.clearUsers()
        dao.insertUsers(mergedUsers)

        // 2. Customers
        val deletedCustomers = sessionPrefs.getPendingDeletedCustomers()
        val localCustomers = dao.getCustomersOnce()
        val pendingCustomers = localCustomers.filter { it.pendingSync }
        val remoteCustomers = parseCustomers(SupabaseSyncClient.fetchTable(url, anonKey, "customers"))
        val mergedCustomersMap = linkedMapOf<String, CustomerEntity>()
        remoteCustomers.filterNot { it.id in deletedCustomers }.forEach { mergedCustomersMap[it.id] = it }
        val toPushCustomers = mutableListOf<CustomerEntity>()
        pendingCustomers.forEach { local ->
            val remote = mergedCustomersMap[local.id]
            val winner = if (remote != null && remote.updatedAtMs > local.updatedAtMs) {
                remote.copy(pendingSync = false)
            } else {
                toPushCustomers.add(local.copy(pendingSync = false))
                local.copy(pendingSync = false)
            }
            mergedCustomersMap[local.id] = winner
        }
        if (toPushCustomers.isNotEmpty()) {
            SupabaseSyncClient.upsertRows(url, anonKey, "customers", customersToJson(toPushCustomers), "id")
            syncedChanges += toPushCustomers.size
        }
        if (deletedCustomers.isNotEmpty()) {
            SupabaseSyncClient.deleteByIds(url, anonKey, "customers", "id", deletedCustomers)
            sessionPrefs.clearPendingDeletedCustomers()
            syncedChanges += deletedCustomers.size
        }
        dao.clearCustomers()
        if (mergedCustomersMap.isNotEmpty()) dao.insertCustomers(mergedCustomersMap.values.toList())

        // 3. Products
        val deletedProducts = sessionPrefs.getPendingDeletedProducts()
        val localProducts = dao.getProductsOnce()
        val pendingProducts = localProducts.filter { it.pendingSync }
        val remoteProducts = parseProducts(SupabaseSyncClient.fetchTable(url, anonKey, "products"))
        val mergedProductsMap = linkedMapOf<String, ProductEntity>()
        remoteProducts.filterNot { it.id in deletedProducts }.forEach { mergedProductsMap[it.id] = it }
        pendingProducts.forEach { mergedProductsMap[it.id] = it.copy(pendingSync = false) }
        if (pendingProducts.isNotEmpty()) {
            SupabaseSyncClient.upsertRows(url, anonKey, "products", productsToJson(pendingProducts), "id")
            syncedChanges += pendingProducts.size
        }
        if (deletedProducts.isNotEmpty()) {
            SupabaseSyncClient.deleteByIds(url, anonKey, "products", "id", deletedProducts)
            sessionPrefs.clearPendingDeletedProducts()
            syncedChanges += deletedProducts.size
        }
        dao.clearProducts()
        if (mergedProductsMap.isNotEmpty()) dao.insertProducts(mergedProductsMap.values.toList())

        // 4. Offline Reset Saldo
        val pendingReset = sessionPrefs.isPendingResetSaldo()
        if (pendingReset) {
            SupabaseSyncClient.deleteAllRows(url, anonKey, "transactions", "id_transaksi")
            SupabaseSyncClient.deleteAllRows(url, anonKey, "cash_flows", "id_kas")
            sessionPrefs.setPendingResetSaldo(false)
            syncedChanges += 1
        }

        // 5. Transactions
        val deletedTransactions = sessionPrefs.getPendingDeletedTransactions()
        val localTransactions = dao.getTransactionsOnce()
        val pendingTransactions = localTransactions.filter { it.pendingSync }
        val remoteTransactions = if (pendingReset) {
            emptyList()
        } else {
            parseTransactions(SupabaseSyncClient.fetchTable(url, anonKey, "transactions"))
        }
        val mergedTrxMap = linkedMapOf<String, TransactionEntity>()
        remoteTransactions.filterNot { it.idTransaksi in deletedTransactions }.forEach {
            mergedTrxMap[it.idTransaksi] = it
        }
        pendingTransactions.forEach { mergedTrxMap[it.idTransaksi] = it.copy(pendingSync = false) }
        if (pendingTransactions.isNotEmpty()) {
            SupabaseSyncClient.upsertRows(
                url, anonKey, "transactions", transactionsToJson(pendingTransactions), "id_transaksi"
            )
            syncedChanges += pendingTransactions.size
        }
        if (deletedTransactions.isNotEmpty()) {
            SupabaseSyncClient.deleteByIds(url, anonKey, "transactions", "id_transaksi", deletedTransactions)
            sessionPrefs.clearPendingDeletedTransactions()
            syncedChanges += deletedTransactions.size
        }
        dao.clearTransactions()
        mergedTrxMap.values.forEach { entity ->
            val items = entity.toDomain().parseItems().map {
                TransactionItemEntity.fromCartItem(entity.idTransaksi, it)
            }
            dao.saveTransactionWithItems(entity, items)
        }

        // 6. Cash Flows
        val deletedCashFlows = sessionPrefs.getPendingDeletedCashFlows()
        val localCashFlows = dao.getCashFlowsOnce()
        val pendingCashFlows = localCashFlows.filter { it.pendingSync }
        val remoteCashFlows = if (pendingReset) {
            emptyList()
        } else {
            parseCashFlows(SupabaseSyncClient.fetchTable(url, anonKey, "cash_flows"))
        }
        val mergedKasMap = linkedMapOf<String, CashFlowEntity>()
        remoteCashFlows.filterNot { it.idKas in deletedCashFlows }.forEach { mergedKasMap[it.idKas] = it }
        pendingCashFlows.forEach { mergedKasMap[it.idKas] = it.copy(pendingSync = false) }
        if (pendingCashFlows.isNotEmpty()) {
            SupabaseSyncClient.upsertRows(
                url, anonKey, "cash_flows", cashFlowsToJson(pendingCashFlows), "id_kas"
            )
            syncedChanges += pendingCashFlows.size
        }
        if (deletedCashFlows.isNotEmpty()) {
            SupabaseSyncClient.deleteByIds(url, anonKey, "cash_flows", "id_kas", deletedCashFlows)
            sessionPrefs.clearPendingDeletedCashFlows()
            syncedChanges += deletedCashFlows.size
        }
        dao.clearCashFlows()
        if (mergedKasMap.isNotEmpty()) dao.insertCashFlows(mergedKasMap.values.toList())

        // 7. Store Settings
        val localSettings = dao.getStoreSettingsOnce()
        if (localSettings?.pendingSync == true) {
            SupabaseSyncClient.upsertRows(
                url, anonKey, "store_settings", storeSettingsToJson(localSettings), "id"
            )
            dao.markStoreSettingsSynced()
            syncedChanges += 1
        } else {
            parseStoreSettings(SupabaseSyncClient.fetchTable(url, anonKey, "store_settings"))?.let {
                dao.upsertStoreSettings(it)
            }
        }

        // 8. Suppliers (Gudang)
        val deletedSuppliers = sessionPrefs.getPendingDeletedSuppliers()
        val localSuppliers = dao.getSuppliersOnce()
        val pendingSuppliers = localSuppliers.filter { it.pendingSync }
        val remoteSuppliers = parseSuppliers(SupabaseSyncClient.fetchTable(url, anonKey, "suppliers"))
        val mergedSuppliersMap = linkedMapOf<String, SupplierEntity>()
        remoteSuppliers.filterNot { it.id in deletedSuppliers }.forEach { mergedSuppliersMap[it.id] = it }
        pendingSuppliers.forEach { mergedSuppliersMap[it.id] = it.copy(pendingSync = false) }
        if (pendingSuppliers.isNotEmpty()) {
            SupabaseSyncClient.upsertRows(
                url, anonKey, "suppliers", suppliersToJson(pendingSuppliers), "id"
            )
            syncedChanges += pendingSuppliers.size
        }
        if (deletedSuppliers.isNotEmpty()) {
            SupabaseSyncClient.deleteByIds(url, anonKey, "suppliers", "id", deletedSuppliers)
            sessionPrefs.clearPendingDeletedSuppliers()
            syncedChanges += deletedSuppliers.size
        }
        dao.clearSuppliers()
        if (mergedSuppliersMap.isNotEmpty()) dao.insertSuppliers(mergedSuppliersMap.values.toList())

        // 9. Stock Movements (Kartu Stok Gudang)
        val localMovements = dao.getStockMovementsOnce()
        val pendingMovements = localMovements.filter { it.pendingSync }
        val remoteMovements = parseStockMovements(SupabaseSyncClient.fetchTable(url, anonKey, "stock_movements"))
        val mergedMovementsMap = linkedMapOf<String, StockMovementEntity>()
        remoteMovements.forEach { mergedMovementsMap[it.id] = it }
        pendingMovements.forEach { mergedMovementsMap[it.id] = it.copy(pendingSync = false) }
        if (pendingMovements.isNotEmpty()) {
            SupabaseSyncClient.upsertRows(
                url, anonKey, "stock_movements", stockMovementsToJson(pendingMovements), "id"
            )
            syncedChanges += pendingMovements.size
        }
        dao.clearStockMovements()
        if (mergedMovementsMap.isNotEmpty()) dao.insertStockMovements(mergedMovementsMap.values.toList())

        // 10. Stock Opname
        val localOpnames = dao.getStockOpnamesOnce()
        val pendingOpnames = localOpnames.filter { it.pendingSync }
        val remoteOpnames = parseStockOpnames(SupabaseSyncClient.fetchTable(url, anonKey, "stock_opname"))
        val mergedOpnamesMap = linkedMapOf<String, StockOpnameEntity>()
        remoteOpnames.forEach { mergedOpnamesMap[it.id] = it }
        pendingOpnames.forEach { mergedOpnamesMap[it.id] = it.copy(pendingSync = false) }
        if (pendingOpnames.isNotEmpty()) {
            SupabaseSyncClient.upsertRows(
                url, anonKey, "stock_opname", stockOpnamesToJson(pendingOpnames), "id"
            )
            syncedChanges += pendingOpnames.size
        }
        dao.clearStockOpnames()
        if (mergedOpnamesMap.isNotEmpty()) dao.insertStockOpnames(mergedOpnamesMap.values.toList())

        return syncedChanges
    }

    private fun parseUsers(arr: JSONArray, fallbackEmail: String): List<UserEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            UserEntity(
                id = id,
                nama = o.optString("nama", "Pengguna"),
                username = o.optString("username", ""),
                password = o.optString("password", ""),
                role = o.optString("role", "Kasir"),
                email = o.optString("email", fallbackEmail).ifBlank { fallbackEmail },
                fotoUrl = o.optString("foto_url", ""),
                pendingSync = false
            )
        }

    private fun usersToJson(list: List<UserEntity>): JSONArray = JSONArray().apply {
        list.forEach { u ->
            put(JSONObject().apply {
                put("id", u.id)
                put("nama", u.nama)
                put("username", u.username)
                put("password", u.password)
                put("role", u.role)
                put("email", u.email)
                put("foto_url", u.fotoUrl)
            })
        }
    }

    private fun parseCustomers(arr: JSONArray): List<CustomerEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            CustomerEntity(
                id = id,
                nama = o.optString("nama", "Pelanggan"),
                noTelepon = o.optString("no_telepon", ""),
                alamat = o.optString("alamat", ""),
                catatan = o.optString("catatan", ""),
                totalTransaksi = o.optInt("total_transaksi", 0),
                totalBelanja = o.optLong("total_belanja", 0L),
                totalHutang = o.optLong("total_hutang", 0L),
                updatedAtMs = o.optLong("updated_at_ms", System.currentTimeMillis()),
                pendingSync = false
            )
        }

    private fun customersToJson(list: List<CustomerEntity>): JSONArray = JSONArray().apply {
        list.forEach { c ->
            put(JSONObject().apply {
                put("id", c.id)
                put("nama", c.nama)
                put("no_telepon", c.noTelepon)
                put("alamat", c.alamat)
                put("catatan", c.catatan)
                put("total_transaksi", c.totalTransaksi)
                put("total_belanja", c.totalBelanja)
                put("total_hutang", c.totalHutang)
                put("updated_at_ms", c.updatedAtMs)
            })
        }
    }

    private fun parseProducts(arr: JSONArray): List<ProductEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            ProductEntity(
                id = id,
                kodeBarcode = o.optString("kode_barcode", ""),
                namaProduk = o.optString("nama_produk", ""),
                kategori = o.optString("kategori", "Umum").ifBlank { "Umum" },
                hargaBeli = o.optLong("harga_beli", 0L),
                hargaJual = o.optLong("harga_jual", 0L),
                stok = o.optInt("stok", 0),
                satuan = o.optString("satuan", "pcs").ifBlank { "pcs" },
                fotoUrl = o.optString("foto_url", ""),
                updatedAtMs = o.optLong("updated_at_ms", System.currentTimeMillis()),
                pendingSync = false
            )
        }

    private fun productsToJson(list: List<ProductEntity>): JSONArray = JSONArray().apply {
        list.forEach { p ->
            put(JSONObject().apply {
                put("id", p.id)
                put("kode_barcode", p.kodeBarcode)
                put("nama_produk", p.namaProduk)
                put("kategori", p.kategori)
                put("harga_beli", p.hargaBeli)
                put("harga_jual", p.hargaJual)
                put("stok", p.stok)
                put("satuan", p.satuan)
                put("foto_url", p.fotoUrl)
                put("updated_at_ms", p.updatedAtMs)
            })
        }
    }

    private fun parseTransactions(arr: JSONArray): List<TransactionEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id_transaksi", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            TransactionEntity(
                idTransaksi = id,
                tanggal = o.optString("tanggal", ""),
                waktu = o.optString("waktu", ""),
                kasir = o.optString("kasir", ""),
                metodePesanan = o.optString("metode_pesanan", ""),
                metodeBayar = o.optString("metode_bayar", "-"),
                totalHarga = o.optLong("total_harga", 0L),
                bayar = o.optLong("bayar", 0L),
                kembalian = o.optLong("kembalian", 0L),
                status = o.optString("status", "Selesai"),
                detailItemJson = o.optString("detail_item_json", "{}"),
                customerId = o.optString("customer_id", "").takeIf { it.isNotBlank() && it != "null" },
                updatedAtMs = o.optLong("updated_at_ms", System.currentTimeMillis()),
                pendingSync = false
            )
        }

    private fun transactionsToJson(list: List<TransactionEntity>): JSONArray = JSONArray().apply {
        list.forEach { t ->
            put(JSONObject().apply {
                put("id_transaksi", t.idTransaksi)
                put("tanggal", t.tanggal)
                put("waktu", t.waktu)
                put("kasir", t.kasir)
                put("metode_pesanan", t.metodePesanan)
                put("metode_bayar", t.metodeBayar)
                put("total_harga", t.totalHarga)
                put("bayar", t.bayar)
                put("kembalian", t.kembalian)
                put("status", t.status)
                put("detail_item_json", t.detailItemJson)
                put("customer_id", t.customerId ?: JSONObject.NULL)
                put("updated_at_ms", t.updatedAtMs)
            })
        }
    }

    private fun parseCashFlows(arr: JSONArray): List<CashFlowEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id_kas", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            CashFlowEntity(
                idKas = id,
                tanggal = o.optString("tanggal", ""),
                waktu = o.optString("waktu", ""),
                jenisTransaksi = o.optString("jenis_transaksi", "Masuk"),
                metode = o.optString("metode", "Tunai"),
                nominal = o.optLong("nominal", 0L),
                keterangan = o.optString("keterangan", ""),
                inputOleh = o.optString("input_oleh", ""),
                pendingSync = false
            )
        }

    private fun cashFlowsToJson(list: List<CashFlowEntity>): JSONArray = JSONArray().apply {
        list.forEach { c ->
            put(JSONObject().apply {
                put("id_kas", c.idKas)
                put("tanggal", c.tanggal)
                put("waktu", c.waktu)
                put("jenis_transaksi", c.jenisTransaksi)
                put("metode", c.metode)
                put("nominal", c.nominal)
                put("keterangan", c.keterangan)
                put("input_oleh", c.inputOleh)
            })
        }
    }

    private fun parseStoreSettings(arr: JSONArray): StoreSettingsEntity? {
        val o = arr.optJSONObject(0) ?: return null
        return StoreSettingsEntity(
            id = 1,
            namaWarung = o.optString("nama_warung", "Warung Kasir KU"),
            alamat = o.optString("alamat", ""),
            noTelepon = o.optString("no_telepon", ""),
            catatanStruk = o.optString("catatan_struk", "Terima kasih telah berbelanja!"),
            logoUrl = o.optString("logo_url", ""),
            printerModul = o.optString("printer_modul", "v1"),
            printerTipe = o.optString("printer_tipe", "Bluetooth"),
            kertasUkuran = o.optString("kertas_ukuran", "58mm"),
            tampilAlamat = o.optBoolean("tampil_alamat", true),
            tampilTelp = o.optBoolean("tampil_telp", true),
            pendingSync = false
        )
    }

    private fun storeSettingsToJson(s: StoreSettingsEntity): JSONArray = JSONArray().apply {
        put(JSONObject().apply {
            put("id", 1)
            put("nama_warung", s.namaWarung)
            put("alamat", s.alamat)
            put("no_telepon", s.noTelepon)
            put("catatan_struk", s.catatanStruk)
            put("logo_url", s.logoUrl)
            put("printer_modul", s.printerModul)
            put("printer_tipe", s.printerTipe)
            put("kertas_ukuran", s.kertasUkuran)
            put("tampil_alamat", s.tampilAlamat)
            put("tampil_telp", s.tampilTelp)
        })
    }

    private fun parseSuppliers(arr: JSONArray): List<SupplierEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            SupplierEntity(
                id = id,
                nama = o.optString("nama", ""),
                kontak = o.optString("kontak", ""),
                noTelepon = o.optString("no_telepon", ""),
                alamat = o.optString("alamat", ""),
                kategoriPasokan = o.optString("kategori_pasokan", ""),
                catatan = o.optString("catatan", ""),
                updatedAtMs = o.optLong("updated_at_ms", System.currentTimeMillis()),
                pendingSync = false
            )
        }

    private fun suppliersToJson(list: List<SupplierEntity>): JSONArray = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().apply {
                put("id", s.id)
                put("nama", s.nama)
                put("kontak", s.kontak)
                put("no_telepon", s.noTelepon)
                put("alamat", s.alamat)
                put("kategori_pasokan", s.kategoriPasokan)
                put("catatan", s.catatan)
                put("updated_at_ms", s.updatedAtMs)
            })
        }
    }

    private fun parseStockMovements(arr: JSONArray): List<StockMovementEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            StockMovementEntity(
                id = id,
                productId = o.optString("product_id", ""),
                namaProduk = o.optString("nama_produk", ""),
                jenis = o.optString("jenis", "MASUK"),
                qtyPerubahan = o.optInt("qty_perubahan", 0),
                stokSebelum = o.optInt("stok_sebelum", 0),
                stokSesudah = o.optInt("stok_sesudah", 0),
                hargaSatuan = o.optLong("harga_satuan", 0L),
                supplierId = o.optString("supplier_id", ""),
                supplierNama = o.optString("supplier_nama", ""),
                noReferensi = o.optString("no_referensi", ""),
                catatan = o.optString("catatan", ""),
                tanggal = o.optString("tanggal", ""),
                waktu = o.optString("waktu", ""),
                petugas = o.optString("petugas", ""),
                updatedAtMs = o.optLong("updated_at_ms", System.currentTimeMillis()),
                pendingSync = false
            )
        }

    private fun stockMovementsToJson(list: List<StockMovementEntity>): JSONArray = JSONArray().apply {
        list.forEach { m ->
            put(JSONObject().apply {
                put("id", m.id)
                put("product_id", m.productId)
                put("nama_produk", m.namaProduk)
                put("jenis", m.jenis)
                put("qty_perubahan", m.qtyPerubahan)
                put("stok_sebelum", m.stokSebelum)
                put("stok_sesudah", m.stokSesudah)
                put("harga_satuan", m.hargaSatuan)
                put("supplier_id", m.supplierId)
                put("supplier_nama", m.supplierNama)
                put("no_referensi", m.noReferensi)
                put("catatan", m.catatan)
                put("tanggal", m.tanggal)
                put("waktu", m.waktu)
                put("petugas", m.petugas)
                put("updated_at_ms", m.updatedAtMs)
            })
        }
    }

    private fun parseStockOpnames(arr: JSONArray): List<StockOpnameEntity> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").trim()
            if (id.isEmpty()) return@mapNotNull null
            StockOpnameEntity(
                id = id,
                tanggal = o.optString("tanggal", ""),
                waktu = o.optString("waktu", ""),
                productId = o.optString("product_id", ""),
                namaProduk = o.optString("nama_produk", ""),
                stokSistem = o.optInt("stok_sistem", 0),
                stokFisik = o.optInt("stok_fisik", 0),
                selisih = o.optInt("selisih", 0),
                nilaiSelisih = o.optLong("nilai_selisih", 0L),
                catatan = o.optString("catatan", ""),
                petugas = o.optString("petugas", ""),
                pendingSync = false
            )
        }

    private fun stockOpnamesToJson(list: List<StockOpnameEntity>): JSONArray = JSONArray().apply {
        list.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id)
                put("tanggal", r.tanggal)
                put("waktu", r.waktu)
                put("product_id", r.productId)
                put("nama_produk", r.namaProduk)
                put("stok_sistem", r.stokSistem)
                put("stok_fisik", r.stokFisik)
                put("selisih", r.selisih)
                put("nilai_selisih", r.nilaiSelisih)
                put("catatan", r.catatan)
                put("petugas", r.petugas)
            })
        }
    }
}
