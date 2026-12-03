package com.example

import android.content.Context
import android.content.Intent
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.AiProductGenerator
import com.example.data.remote.KasirRepository
import com.example.data.remote.SupabaseSyncClient
import com.example.domain.model.CartItem
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.Product
import com.example.domain.model.StoreSettings
import com.example.domain.model.TransactionRecord
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.BarcodeGenerator
import com.example.util.ExcelManager
import com.example.util.Formatters
import com.example.util.PdfExporter
import com.example.util.WhatsAppManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Kasir KU`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Kasir KU", appName)
    }

    @Test
    fun `transaction detail json roundtrip works`() {
        val items = listOf(
            CartItem("PRD-1", "899001", "Kopi Susu", 18000L, 2, "cup"),
            CartItem("PRD-2", "899002", "Roti Bakar", 12000L, 1, "pcs")
        )
        val json = TransactionRecord.encodeDetailJson(items, "Meja 4", "081234567890")
        val trx = TransactionRecord(
            idTransaksi = "TRX-1",
            tanggal = "2026-11-30",
            waktu = "10:00",
            kasir = "Owner",
            metodePesanan = "Bayar Langsung",
            metodeBayar = "Tunai",
            totalHarga = 48000L,
            bayar = 50000L,
            kembalian = 2000L,
            status = "Selesai",
            detailItemJson = json
        )
        assertEquals("Meja 4", trx.parseCustomerName())
        assertEquals("081234567890", trx.parseCustomerPhone())
        assertEquals(2, trx.parseItems().size)
        assertEquals(36000L, trx.parseItems()[0].subtotal)
    }

    @Test
    fun `barcode and qr bitmap generation succeeds`() {
        val qr = BarcodeGenerator.generateQrBitmap("8991001001", 200)
        val code128 = BarcodeGenerator.generateCode128Bitmap("8991001001", 300, 100)
        assertNotNull(qr)
        assertNotNull(code128)
    }

    @Test
    fun `sendReceiptImage attaches only image stream without EXTRA_TEXT`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val items = listOf(CartItem("PRD-1", "899001", "Kopi Tubruk", 10000L, 2, "cup"))
        val trx = TransactionRecord(
            idTransaksi = "TRX-IMG-1",
            tanggal = "2026-11-30",
            waktu = "11:00",
            kasir = "Kasir 1",
            metodePesanan = "Bayar Langsung",
            metodeBayar = "Tunai",
            totalHarga = 20000L,
            bayar = 20000L,
            kembalian = 0L,
            status = "Selesai",
            detailItemJson = TransactionRecord.encodeDetailJson(items, "Budi", "08123456789")
        )

        val result = WhatsAppManager.sendReceiptImage(app, trx, StoreSettings(), "08123456789")
        assertTrue(result.isSuccess)

        val startedIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(startedIntent)
        val targetIntent = if (startedIntent.action == Intent.ACTION_CHOOSER) {
            @Suppress("DEPRECATION")
            startedIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        } else {
            startedIntent
        }
        assertTrue(targetIntent.hasExtra(Intent.EXTRA_STREAM))
        assertFalse(targetIntent.hasExtra(Intent.EXTRA_TEXT))
        assertEquals("image/png", targetIntent.type)
    }

    @Test
    fun `label isi 10 layout calculates exact 2x5 slots across multiple pages`() {
        val slots = PdfExporter.computeLabelIsi10Slots(11)
        assertEquals(11, slots.size)
        assertEquals(10, slots.count { it.pageIndex == 0 })
        assertEquals(1, slots.count { it.pageIndex == 1 })

        val first = slots[0]
        val second = slots[1]
        val third = slots[2]
        assertEquals(0, first.row)
        assertEquals(0, first.col)
        assertEquals(0, second.row)
        assertEquals(1, second.col)
        assertEquals(1, third.row)
        assertEquals(0, third.col)
        assertTrue(first.width > 200f)
        assertTrue(first.height > 120f)
        assertTrue(second.left > first.right)
        assertTrue(third.top > first.bottom)
        assertTrue(first.centerX > first.left && first.centerX < first.right)
    }

    @Test
    fun `financial report accounting rows and excel include summary and sold item details`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val items = listOf(
            CartItem("PRD-1", "899001", "Es Kopi Susu Gula Aren", 18000L, 3, "cup"),
            CartItem("PRD-2", "899002", "Croissant Mentega", 22000L, 2, "pcs")
        )
        val trx = TransactionRecord(
            idTransaksi = "TRX-ACC-01",
            tanggal = "2026-11-30",
            waktu = "14:20",
            kasir = "Kasir 1",
            metodePesanan = "Bayar Langsung",
            metodeBayar = "Non-Tunai",
            totalHarga = 98000L,
            bayar = 98000L,
            kembalian = 0L,
            status = "Selesai",
            detailItemJson = TransactionRecord.encodeDetailJson(items, "Siti")
        )
        val kas = listOf(
            CashFlowRecord("KAS-1", "2026-11-30", "08:00", "Masuk", "Tunai", 100000L, "Modal awal", "Owner"),
            CashFlowRecord("KAS-2", "2026-11-30", "12:00", "Keluar", "Tunai", 25000L, "Beli es batu", "Kasir 1")
        )
        val summary = KasirViewModel.computeSummary(listOf(trx), kas)
        assertEquals(98000L, summary.pemasukanPenjualan)
        assertEquals(173000L, summary.labaBersih)
        assertEquals(75000L, summary.saldoTunai)
        assertEquals(98000L, summary.saldoNonTunai)
        assertEquals("173.000", Formatters.number(summary.labaBersih))

        val accRows = PdfExporter.buildAccountingRows(summary)
        assertTrue(accRows.any { it.label.contains("PENDAPATAN") && it.isGroupHeader })
        assertTrue(accRows.any { it.label.contains("PENGELUARAN") && it.isGroupHeader })
        assertTrue(accRows.any { it.label.contains("LABA BERSIH") && it.amount == 173000L && it.isTotal })
        assertTrue(accRows.any { it.label.contains("TOTAL SALDO KAS") && it.amount == 173000L && it.isTotal })

        val soldRows = PdfExporter.buildSoldItemRows(listOf(trx))
        assertEquals(2, soldRows.size)
        assertEquals("Es Kopi Susu Gula Aren", soldRows[0].itemName)
        assertEquals(3, soldRows[0].qty)
        assertEquals("Croissant Mentega", soldRows[1].itemName)
        assertEquals(2, soldRows[1].qty)

        val xlsxFile = ExcelManager.exportFinancialReportXlsx(
            context = context,
            storeName = "Warung Maju",
            periodLabel = "Bulan 2026-11",
            summary = summary,
            transactions = listOf(trx),
            cashFlows = kas
        )
        assertTrue(xlsxFile.exists())
        val sheetXml = ZipFile(xlsxFile).use { zip ->
            val entry = zip.getEntry("xl/worksheets/sheet1.xml")
            zip.getInputStream(entry).bufferedReader().readText()
        }
        assertTrue(sheetXml.contains("Es Kopi Susu Gula Aren"))
        assertTrue(sheetXml.contains("Croissant Mentega"))
        assertTrue(sheetXml.contains("TOTAL PENJUALAN BARANG"))
    }

    @Test
    fun `main activity sets keep screen on and ai error formatter produces clear indonesian messages`() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val flags = activity.window.attributes.flags
        assertTrue((flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)

        val generator = AiProductGenerator(activity)
        val appCheckMsg = generator.formatAiError(
            IllegalStateException("403 App Check attestation failed"),
            isImageStep = false
        )
        assertTrue(appCheckMsg.contains("403"))
        assertTrue(appCheckMsg.contains("App Check"))

        val quotaMsg = generator.formatAiError(
            IllegalStateException("429 Quota exceeded billing required"),
            isImageStep = true
        )
        assertTrue(quotaMsg.contains("Blaze") || quotaMsg.contains("Kuota"))

        val networkMsg = generator.formatAiError(
            java.io.IOException("Unable to resolve host"),
            isImageStep = false
        )
        assertTrue(networkMsg.contains("internet"))
    }

    @Test
    fun `manual supabase credentials validate input and persist local connection immediately`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.KasirDatabase::class.java
        ).allowMainThreadQueries().build()
        val prefs = com.example.data.local.SessionPreferences(context)
        try {
            val repo = KasirRepository(
                context = context,
                dao = db.kasirDao(),
                sessionPrefs = prefs
            )
            // Management token sbp_ should be rejected for manual anon key save
            val sbpFail = repo.saveSupabaseManualCredentials(
                rawUrl = "https://rbcpjgppwyohfnsawpxi.supabase.co",
                rawAnonKey = "sbp_abc123token"
            )
            assertTrue(sbpFail.isFailure)

            val validKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.manualpayload.sig789"
            val saveRes = repo.saveSupabaseManualCredentials(
                rawUrl = "https://rbcpjgppwyohfnsawpxi.supabase.co/",
                rawAnonKey = validKey
            )
            assertTrue(saveRes.isSuccess)
            val (savedUrl, savedKey) = saveRes.getOrThrow()
            assertEquals("https://rbcpjgppwyohfnsawpxi.supabase.co", savedUrl)
            assertEquals(validKey, savedKey)
            assertEquals(savedUrl, prefs.getSupabaseUrl())
            assertEquals(validKey, prefs.getSupabaseAnonKey())
        } finally {
            prefs.disconnectDatabase()
            db.close()
        }
    }

    @Test
    fun `batch product deletion removes products from Room and tracks pending deletions`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.KasirDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val dao = db.kasirDao()
            dao.insertProducts(
                listOf(
                    com.example.data.local.ProductEntity("PRD-1", "001", "Kopi", "Minuman", 5000, 10000, 10, "cup", "", pendingSync = true),
                    com.example.data.local.ProductEntity("PRD-2", "002", "Teh", "Minuman", 3000, 6000, 15, "cup", "", pendingSync = true),
                    com.example.data.local.ProductEntity("PRD-3", "003", "Roti", "Makanan", 4000, 8000, 5, "pcs", "", pendingSync = true)
                )
            )
            dao.deleteProductsByIds(listOf("PRD-1", "PRD-3"))
            val remaining = dao.getProductsOnce()
            assertEquals(1, remaining.size)
            assertEquals("PRD-2", remaining[0].id)
        } finally {
            db.close()
        }
    }

    @Test
    fun `transaction history combines sales and cash flows sorted chronologically with type filter`() {
        val trxCompleted = TransactionRecord(
            idTransaksi = "TRX-100",
            tanggal = "2026-11-30",
            waktu = "10:15",
            kasir = "Kasir 1",
            metodePesanan = "Bayar Langsung",
            metodeBayar = "Tunai",
            totalHarga = 45000L,
            bayar = 50000L,
            kembalian = 5000L,
            status = "Selesai",
            detailItemJson = "{}"
        )
        val trxPending = trxCompleted.copy(idTransaksi = "TRX-PENDING", status = "Pending")
        val kasMasuk = CashFlowRecord("KAS-1", "2026-11-30", "12:00", "Masuk", "Tunai", 100000L, "Tambah modal laci", "Owner")
        val kasKeluar = CashFlowRecord("KAS-2", "2026-11-29", "18:30", "Keluar", "Non-Tunai", 25000L, "Beli listrik", "Owner")

        val all = com.example.ui.screens.TransactionHistoryHelper.buildCombinedHistory(
            transactions = listOf(trxCompleted, trxPending),
            cashFlows = listOf(kasMasuk, kasKeluar),
            filterMode = com.example.ui.screens.HistoryFilterMode.SEMUA,
            typeFilter = com.example.ui.screens.HistoryTypeFilter.SEMUA,
            specificDate = "2026-11-30",
            startDate = "2026-11-29",
            endDate = "2026-11-30"
        )
        assertEquals(3, all.size)
        assertEquals("KAS:KAS-1", all[0].uniqueKey)
        assertEquals("TRX:TRX-100", all[1].uniqueKey)
        assertEquals("KAS:KAS-2", all[2].uniqueKey)

        val kasMasukOnly = com.example.ui.screens.TransactionHistoryHelper.buildCombinedHistory(
            transactions = listOf(trxCompleted),
            cashFlows = listOf(kasMasuk, kasKeluar),
            filterMode = com.example.ui.screens.HistoryFilterMode.TANGGAL_SPESIFIK,
            typeFilter = com.example.ui.screens.HistoryTypeFilter.KAS_MASUK,
            specificDate = "2026-11-30",
            startDate = "2026-11-29",
            endDate = "2026-11-30"
        )
        assertEquals(1, kasMasukOnly.size)
        assertEquals("KAS:KAS-1", kasMasukOnly[0].uniqueKey)
    }

    @Test
    fun `local-first save writes to Room immediately and queues sync without blocking`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.KasirDatabase::class.java
        ).allowMainThreadQueries().build()
        val prefs = com.example.data.local.SessionPreferences(context)
        try {
            prefs.saveDatabaseConnection(
                connectionLabel = "supabase@kasirku.app",
                supabaseUrl = "https://rbcpjgppwyohfnsawpxi.supabase.co",
                storageBucket = "kasir-images",
                databaseId = "SUPABASE:rbcpjgppwyohfnsawpxi",
                isDemoMode = false
            )
            // Configure WorkManager in Robolectric so SyncCoordinator.triggerBackgroundSync can enqueue safely
            val wmConfig = androidx.work.Configuration.Builder().build()
            runCatching { androidx.work.WorkManager.initialize(context, wmConfig) }

            val repo = KasirRepository(
                context = context,
                dao = db.kasirDao(),
                sessionPrefs = prefs
            )
            val kas = CashFlowRecord("KAS-LOCAL-1", "2026-11-30", "14:00", "Masuk", "Tunai", 75000L, "Modal cepat", "Owner")
            val saveRes = repo.appendCashFlow(kas)
            assertTrue(saveRes.isSuccess)

            val savedKas = db.kasirDao().getCashFlowsOnce()
            assertEquals(1, savedKas.size)
            assertTrue(savedKas[0].pendingSync)
            assertTrue(repo.hasPendingLocalChanges())

            val delRes = repo.deleteCashFlowsBatch(listOf("KAS-LOCAL-1"))
            assertTrue(delRes.isSuccess)
            assertTrue(db.kasirDao().getCashFlowsOnce().isEmpty())
            assertTrue(prefs.getPendingDeletedCashFlows().contains("KAS-LOCAL-1"))
        } finally {
            prefs.disconnectDatabase()
            db.close()
        }
    }

    @Test
    fun `consecutive sync failure triggers warning every 5 failures and resets on success`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.example.data.local.SessionPreferences(context)
        try {
            prefs.resetConsecutiveSyncFailures()
            val warnedAt = mutableListOf<Int>()
            for (attempt in 1..10) {
                val count = com.example.sync.SyncCoordinator.recordSyncFailure(
                    appContext = context,
                    sessionPrefs = prefs,
                    pendingCount = 2,
                    err = java.io.IOException("No network")
                )
                assertEquals(attempt, count)
                if (com.example.sync.SyncCoordinator.shouldShowNetworkWarning(count)) {
                    warnedAt.add(count)
                }
            }
            assertEquals(listOf(5, 10), warnedAt)
            assertEquals(10, prefs.getConsecutiveSyncFailures())

            com.example.sync.SyncCoordinator.recordSyncSuccess(context, prefs, 2)
            assertEquals(0, prefs.getConsecutiveSyncFailures())
        } finally {
            prefs.disconnectDatabase()
        }
    }

    @Test
    fun `esc pos printer module v1 and v2 produce valid non-truncated receipt payloads for 58mm and 80mm`() {
        val items = listOf(
            CartItem("PRD-1", "899001", "Es Kopi Susu Gula Aren Spesial — Gelas Besar", 22000L, 2, "cup"),
            CartItem("PRD-2", "899002", "Roti Bakar Keju", 15000L, 1, "pcs")
        )
        val trx = TransactionRecord(
            idTransaksi = "TRX-PRINT-999123",
            tanggal = "2026-11-30",
            waktu = "23:15",
            kasir = "Kasir Demo",
            metodePesanan = "Bayar Langsung",
            metodeBayar = "Tunai",
            totalHarga = 59000L,
            bayar = 100000L,
            kembalian = 41000L,
            status = "Selesai",
            detailItemJson = TransactionRecord.encodeDetailJson(items, "Pak Budi")
        )

        val settings58V1 = StoreSettings(
            namaWarung = "Warung Kasir KU",
            alamat = "Jl. Merdeka No. 10, Jakarta",
            noTelepon = "08123456789",
            printerModul = "v1",
            kertasUkuran = "58mm"
        )
        val v1Bytes = com.example.util.EscPosPrinterManager.buildTextEscPosV1(trx, settings58V1)
        assertEquals(0x1B.toByte(), v1Bytes[0])
        assertEquals(0x40.toByte(), v1Bytes[1])
        val v1Text = String(v1Bytes, Charsets.US_ASCII)
        assertTrue(v1Text.contains("2026-11-30"))
        assertTrue(v1Text.contains("Kasir: Kasir Demo"))
        assertTrue(v1Text.contains("Pelanggan: Pak Budi"))
        assertTrue(v1Text.contains("TOTAL"))
        assertTrue(v1Text.contains("59.000"))
        assertTrue(v1Text.contains("Kembali"))

        // V2 Raster 58mm (384 px -> 48 bytes/row)
        val settings58V2 = settings58V1.copy(printerModul = "v2", kertasUkuran = "58mm")
        val v2Bytes58 = com.example.util.EscPosPrinterManager.buildRasterEscPosV2(trx, settings58V2)
        assertTrue(v2Bytes58.size > 1000)
        // Contains GS v 0 0 48 0
        val has58RasterHeader = (0 until v2Bytes58.size - 5).any { i ->
            v2Bytes58[i] == 0x1D.toByte() &&
                v2Bytes58[i + 1] == 0x76.toByte() &&
                v2Bytes58[i + 2] == 0x30.toByte() &&
                v2Bytes58[i + 3] == 0x00.toByte() &&
                v2Bytes58[i + 4] == 48.toByte()
        }
        assertTrue(has58RasterHeader)

        // V2 Raster 80mm (576 px -> 72 bytes/row)
        val settings80V2 = settings58V1.copy(printerModul = "v2", kertasUkuran = "80mm")
        val v2Bytes80 = com.example.util.EscPosPrinterManager.buildRasterEscPosV2(trx, settings80V2)
        val has80RasterHeader = (0 until v2Bytes80.size - 5).any { i ->
            v2Bytes80[i] == 0x1D.toByte() &&
                v2Bytes80[i + 1] == 0x76.toByte() &&
                v2Bytes80[i + 2] == 0x30.toByte() &&
                v2Bytes80[i + 3] == 0x00.toByte() &&
                v2Bytes80[i + 4] == 72.toByte()
        }
        assertTrue(has80RasterHeader)
    }

    @Test
    fun `supabase quick config parser, sql token 130592, and schema cover all 9 tables`() {
        assertEquals(
            "https://supabase.com/dashboard/project/rbcpjgppwyohfnsawpxi/sql/new",
            com.example.data.remote.SupabaseSyncClient.SUPABASE_SQL_EDITOR_URL
        )
        assertEquals("130592", com.example.data.remote.SupabaseSyncClient.SQL_SCRIPT_TOKEN)
        assertEquals(9, com.example.data.remote.SupabaseSyncClient.ALL_REQUIRED_TABLES.size)
        com.example.data.remote.SupabaseSyncClient.ALL_REQUIRED_TABLES.forEach { table ->
            assertTrue(
                "Missing table $table in SQL DDL",
                com.example.data.remote.SupabaseSyncClient.SUPABASE_SCHEMA_SQL.contains("public.$table")
            )
        }

        val snippet = """
            SUPABASE_URL=https://custom.supabase.co
            eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJyb2xlIjoiYW5vbiJ9.signaturepart123456
        """.trimIndent()
        val (url1, key1) = com.example.data.remote.SupabaseSyncClient.parseQuickConfigInput(snippet)
        assertEquals("https://custom.supabase.co", url1)
        assertTrue(key1.startsWith("eyJ"))

        val (url2, key2) = com.example.data.remote.SupabaseSyncClient.parseQuickConfigInput("sb_publishable_demo_key_123456")
        assertEquals(com.example.data.remote.SupabaseSyncClient.DEFAULT_SUPABASE_URL, url2)
        assertEquals("sb_publishable_demo_key_123456", key2)

        val (url3, key3) = com.example.data.remote.SupabaseSyncClient.parseQuickConfigInput("  sbp_abc123tokenXYZ  ")
        assertEquals(com.example.data.remote.SupabaseSyncClient.DEFAULT_SUPABASE_URL, url3)
        assertEquals("sbp_abc123tokenXYZ", key3)
        assertTrue(com.example.data.remote.SupabaseSyncClient.isManagementToken(key3))
        assertFalse(com.example.data.remote.SupabaseSyncClient.isManagementToken(key1))
    }

    @Test
    fun `supabase management api parser auto-resolves url and anon key`() {
        val projectsJson = """
            [
              {"id":"otherproj123","name":"Other","status":"INACTIVE"},
              {"id":"rbcpjgppwyohfnsawpxi","name":"Kasir KU","status":"ACTIVE_HEALTHY"}
            ]
        """.trimIndent()
        val apiKeysJson = """
            [
              {"name":"service_role","api_key":"secret_role_key"},
              {"name":"anon","api_key":"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.anonpayload.sig123"}
            ]
        """.trimIndent()

        var requestedRef = ""
        val (resolvedUrl, resolvedKey) = com.example.data.remote.SupabaseSyncClient.parseProjectsAndApiKey(
            projectsJson = projectsJson,
            apiKeysJsonProvider = { ref ->
                requestedRef = ref
                apiKeysJson
            }
        )
        assertEquals("rbcpjgppwyohfnsawpxi", requestedRef)
        assertEquals("https://rbcpjgppwyohfnsawpxi.supabase.co", resolvedUrl)
        assertEquals("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.anonpayload.sig123", resolvedKey)

        // Fallback to first ACTIVE_HEALTHY project + publishable key type when preferred ref differs
        val otherProjects = """[{"id":"myshop999","name":"Toko","status":"ACTIVE_HEALTHY"}]"""
        val publishableKeys = """[{"name":"default","type":"publishable","api_key":"sb_publishable_auto_999"}]"""
        val (fallbackUrl, fallbackKey) = com.example.data.remote.SupabaseSyncClient.parseProjectsAndApiKey(
            projectsJson = otherProjects,
            apiKeysJsonProvider = { publishableKeys }
        )
        assertEquals("https://myshop999.supabase.co", fallbackUrl)
        assertEquals("sb_publishable_auto_999", fallbackKey)

        // Ensure masked keys returned when ?reveal=true is absent are ignored in favor of real unmasked key
        val maskedFirstKeys = """
            [
              {"name":"anon","api_key":"sb_publishable_••••••"},
              {"name":"anon","api_key":"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.realunmasked.sig456"}
            ]
        """.trimIndent()
        val (_, unmaskedKey) = com.example.data.remote.SupabaseSyncClient.parseProjectsAndApiKey(
            projectsJson = projectsJson,
            apiKeysJsonProvider = { maskedFirstKeys }
        )
        assertEquals("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.realunmasked.sig456", unmaskedKey)
    }

    @Test
    fun `full-access ephemeral demo removes quotas and wipes room tables on cold restart`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = com.example.data.local.KasirDatabase.getInstance(context)
        val dao = db.kasirDao()
        val prefs = com.example.data.local.SessionPreferences(context)
        val repo = KasirRepository(
            context = context,
            dao = dao,
            sessionPrefs = prefs
        )

        // Ensure old quotas are removed (null validation)
        val sampleProducts = (1..10).map {
            Product("PRD-$it", "899$it", "Produk $it", "Kategori $it", 1000L, 2000L, 10, "pcs")
        }
        assertEquals(null, KasirRepository.validateDemoProductSave(sampleProducts, null, "Kategori Baru"))
        assertEquals(null, KasirRepository.validateDemoBatchProducts(sampleProducts, sampleProducts))
        assertEquals(null, KasirRepository.validateDemoNewTransaction(50))

        try {
            repo.startDemoDatabase("Owner")
            assertTrue(KasirApplication.isActiveProcessDemoSession)
            repo.upsertProduct(Product("PRD-DEMO-1", "8991", "Kopi Demo", "Minuman", 5000L, 12000L, 25, "cup"))
            assertTrue(dao.getProductsOnce().any { it.id == "PRD-DEMO-1" })

            // Simulate process restart after swipe-kill
            KasirApplication.isActiveProcessDemoSession = false
            val dest = repo.resolveStartupDestination()
            assertEquals(com.example.data.remote.StartupDestination.SETUP, dest)
            assertTrue(dao.getProductsOnce().isEmpty())
        } finally {
            KasirApplication.isActiveProcessDemoSession = false
            repo.disconnectDatabase()
        }
    }

    @Test
    fun `warehouse inbound outbound opname and pdf excel exports work offline`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = com.example.data.local.KasirDatabase.getInstance(context)
        val dao = db.kasirDao()
        val prefs = com.example.data.local.SessionPreferences(context)
        val repo = KasirRepository(
            context = context,
            dao = dao,
            sessionPrefs = prefs
        )

        try {
            repo.startDemoDatabase("Owner")
            val supplier = com.example.domain.model.Supplier(
                id = "SUP-1",
                nama = "PT Sumber Makmur",
                kontak = "Budi",
                noTelepon = "0812345",
                kategoriPasokan = "Minuman"
            )
            assertTrue(repo.upsertSupplier(supplier).isSuccess)

            val product = Product("PRD-WH-1", "899555", "Teh Botol", "Minuman", 3000L, 5000L, 10, "btl")
            assertTrue(repo.upsertProduct(product).isSuccess)

            // Inbound +20 at updated HPP 3200 with Kas Keluar
            assertTrue(
                repo.recordStockInbound(
                    product = product,
                    qtyMasuk = 20,
                    hargaBeliBaru = 3200L,
                    supplier = supplier,
                    noReferensi = "PO-001",
                    catatan = "Restok pagi",
                    petugas = "Owner",
                    catatKasKeluar = true,
                    metodeKas = "Tunai"
                ).isSuccess
            )
            var updatedProd = dao.getProductsOnce().first { it.id == "PRD-WH-1" }
            assertEquals(30, updatedProd.stok)
            assertEquals(3200L, updatedProd.hargaBeli)
            assertTrue(dao.getCashFlowsOnce().any { it.jenisTransaksi == "Keluar" && it.nominal == 64000L })

            // Outbound -5 damaged
            assertTrue(
                repo.recordStockOutbound(
                    product = updatedProd.toDomain(),
                    qtyKeluar = 5,
                    alasan = "Rusak / Cacat",
                    catatan = "Botol pecah",
                    petugas = "Owner"
                ).isSuccess
            )
            updatedProd = dao.getProductsOnce().first { it.id == "PRD-WH-1" }
            assertEquals(25, updatedProd.stok)

            // Opname physical count = 22 (-3 variance)
            assertTrue(
                repo.applyStockOpname(
                    entries = listOf(com.example.data.remote.OpnameDraftEntry(updatedProd.toDomain(), 22)),
                    catatanUmum = "Opname harian",
                    petugas = "Owner"
                ).isSuccess
            )
            updatedProd = dao.getProductsOnce().first { it.id == "PRD-WH-1" }
            assertEquals(22, updatedProd.stok)
            assertEquals(1, dao.getStockOpnamesOnce().size)
            assertEquals(3, dao.getStockMovementsOnce().size)

            val allProds = dao.getProductsOnce().map { it.toDomain() }
            val whSummary = KasirRepository.computeWarehouseSummary(allProds)
            assertEquals(1, whSummary.totalSku)
            assertEquals(22, whSummary.totalUnit)
            assertEquals(22 * 3200L, whSummary.totalAssetModal)

            val movements = dao.getStockMovementsOnce().map { it.toDomain() }
            val xlsxFile = ExcelManager.exportWarehouseReportXlsx(context, "Warung Maju", whSummary, allProds, movements)
            assertTrue(xlsxFile.exists() && xlsxFile.length() > 500)
            val sheetXml = ZipFile(xlsxFile).use { zip ->
                val entry = zip.getEntry("xl/worksheets/sheet1.xml")
                zip.getInputStream(entry).bufferedReader().readText()
            }
            assertTrue(sheetXml.contains("Teh Botol"))
            assertTrue(sheetXml.contains("Restok pagi"))
        } finally {
            KasirApplication.isActiveProcessDemoSession = false
            repo.disconnectDatabase()
        }
    }

    @Test
    fun `one-time welcome onboarding routes new user once then remembers owner or kasir choice`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = com.example.data.local.KasirDatabase.getInstance(context)
        val prefs = com.example.data.local.SessionPreferences(context)
        val repo = KasirRepository(
            context = context,
            dao = db.kasirDao(),
            sessionPrefs = prefs
        )
        try {
            prefs.disconnectDatabase()
            prefs.resetOnboardingForTest()

            // Fresh install: welcome screen appears once
            assertFalse(prefs.isRoleOnboardingCompleted())
            assertEquals(com.example.data.remote.StartupDestination.WELCOME_ROLE, repo.resolveStartupDestination())

            // Selecting Kasir persists onboarding & routes directly to KASIR_SETUP on future launches
            prefs.completeRoleOnboarding("KASIR")
            assertTrue(prefs.isRoleOnboardingCompleted())
            assertEquals(com.example.data.remote.StartupDestination.KASIR_SETUP, repo.resolveStartupDestination())

            // Switching to Owner routes to SETUP; disconnecting DB never re-triggers WELCOME_ROLE
            prefs.completeRoleOnboarding("OWNER")
            assertEquals(com.example.data.remote.StartupDestination.SETUP, repo.resolveStartupDestination())
            repo.disconnectDatabase()
            assertTrue(prefs.isRoleOnboardingCompleted())
            assertEquals(com.example.data.remote.StartupDestination.SETUP, repo.resolveStartupDestination())
        } finally {
            prefs.resetOnboardingForTest()
            repo.disconnectDatabase()
        }
    }

    @Test
    fun `kasir share snippet builds and parses url and anon key cleanly`() {
        val url = "https://rbcpjgppwyohfnsawpxi.supabase.co"
        val anonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.kasirpayload.sigXYZ"
        val snippet = com.example.data.remote.SupabaseSyncClient.buildKasirShareSnippet(url, anonKey)

        assertTrue(snippet.contains(url))
        assertTrue(snippet.contains(anonKey))
        assertEquals(url, com.example.data.remote.SupabaseSyncClient.extractSupabaseUrl(snippet))
        assertEquals(anonKey, com.example.data.remote.SupabaseSyncClient.extractAnonKeyOnly(snippet))
    }
}
