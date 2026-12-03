package com.example

import com.example.data.local.CustomerEntity
import com.example.data.local.ProductEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionItemEntity
import com.example.data.remote.KasirRepository
import com.example.data.remote.SupabaseSyncClient
import com.example.domain.model.BusinessTemplates
import com.example.domain.model.CartItem
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.Customer
import com.example.domain.model.Product
import com.example.domain.model.TransactionRecord
import com.example.ui.viewmodel.KasirViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun financialSummaryCalculatesCashAndNonCashCorrectly() {
        val transactions = listOf(
            TransactionRecord("T1", "2026-11-30", "09:00", "Owner", "Bayar Langsung", "Tunai", 50000L, 50000L, 0L, "Selesai", "[]"),
            TransactionRecord("T2", "2026-11-30", "10:00", "Kasir 1", "Bayar Langsung", "Non-Tunai", 75000L, 75000L, 0L, "Selesai", "[]"),
            TransactionRecord("T3", "2026-11-30", "11:00", "Kasir 1", "Hutang", "-", 30000L, 0L, 0L, "Hutang", "[]")
        )
        val cashFlows = listOf(
            CashFlowRecord("K1", "2026-11-30", "08:00", "Masuk", "Tunai", 100000L, "Modal awal", "Owner"),
            CashFlowRecord("K2", "2026-11-30", "12:00", "Keluar", "Tunai", 20000L, "Beli es batu", "Kasir 1")
        )

        val summary = KasirViewModel.computeSummary(transactions, cashFlows)

        assertEquals(125000L, summary.pemasukanPenjualan)
        assertEquals(100000L, summary.kasMasukLain)
        assertEquals(20000L, summary.kasKeluar)
        assertEquals(130000L, summary.saldoTunai)
        assertEquals(75000L, summary.saldoNonTunai)
        assertEquals(205000L, summary.totalSaldo)
        assertEquals(205000L, summary.labaBersih)
        assertEquals(2, summary.totalTransaksiSelesai)
    }

    @Test
    fun businessTemplatesCoverAll8Categories() {
        assertEquals(8, BusinessTemplates.all.size)
    }

    @Test
    fun whatsAppPhoneNormalizationConvertsIndonesianNumbers() {
        assertEquals("6281234567890", com.example.util.WhatsAppManager.normalizePhoneNumber("0812-3456-7890"))
        assertEquals("6281234567890", com.example.util.WhatsAppManager.normalizePhoneNumber("+62 812 3456 7890"))
        assertEquals("6281234567890", com.example.util.WhatsAppManager.normalizePhoneNumber("81234567890"))
    }

    @Test
    fun customerEntityRoundTripPreservesFieldsAndPendingFlag() {
        val customer = Customer(
            id = "CST-001",
            nama = "Budi Santoso",
            noTelepon = "08123456789",
            alamat = "Jl. Merdeka No. 10",
            catatan = "Pelanggan tetap",
            totalTransaksi = 4,
            totalBelanja = 240000L,
            totalHutang = 25000L,
            pendingSync = true
        )
        val entity = CustomerEntity.fromDomain(customer)
        val mappedBack = entity.toDomain()

        assertEquals(customer.id, mappedBack.id)
        assertEquals(customer.nama, mappedBack.nama)
        assertEquals(customer.noTelepon, mappedBack.noTelepon)
        assertEquals(customer.alamat, mappedBack.alamat)
        assertEquals(customer.catatan, mappedBack.catatan)
        assertEquals(customer.totalTransaksi, mappedBack.totalTransaksi)
        assertEquals(customer.totalBelanja, mappedBack.totalBelanja)
        assertEquals(customer.totalHutang, mappedBack.totalHutang)
        assertTrue(mappedBack.pendingSync)
    }

    @Test
    fun productAndTransactionEntitiesMapCorrectly() {
        val product = Product(
            id = "PRD-001",
            kodeBarcode = "8991234567890",
            namaProduk = "Kopi Susu Gula Aren",
            kategori = "Minuman",
            hargaBeli = 9000L,
            hargaJual = 18000L,
            stok = 40,
            satuan = "cup",
            fotoUrl = ""
        )
        val productEntity = ProductEntity.fromDomain(product, pendingSync = true)
        assertTrue(productEntity.pendingSync)
        assertEquals(product, productEntity.toDomain())

        val cartItem = CartItem(
            productId = product.id,
            kodeBarcode = product.kodeBarcode,
            namaProduk = product.namaProduk,
            hargaJual = product.hargaJual,
            qty = 3,
            satuan = product.satuan
        )
        val itemEntity = TransactionItemEntity.fromCartItem("TRX-100", cartItem)
        assertEquals("TRX-100", itemEntity.transactionId)
        assertEquals(54000L, itemEntity.subtotal)
        assertEquals(cartItem, itemEntity.toDomain())

        val trx = TransactionRecord(
            idTransaksi = "TRX-100",
            tanggal = "2026-11-30",
            waktu = "14:20",
            kasir = "Owner",
            metodePesanan = "Bayar Langsung",
            metodeBayar = "Tunai",
            totalHarga = 54000L,
            bayar = 60000L,
            kembalian = 6000L,
            status = "Selesai",
            detailItemJson = "[]",
            customerId = "CST-001"
        )
        val trxEntity = TransactionEntity.fromDomain(trx, pendingSync = true)
        assertTrue(trxEntity.pendingSync)
        assertEquals(trx, trxEntity.toDomain())
    }

    @Test
    fun demoModeProvidesFullUnrestrictedAccess() {
        val products = (1..10).map { idx ->
            Product("PRD-$idx", "10$idx", "Produk $idx", "Kategori $idx", 5000L, 10000L, 10, "pcs")
        }

        assertNull(KasirRepository.validateDemoProductSave(products, null, "Kategori Baru"))
        assertNull(KasirRepository.validateDemoBatchProducts(products, products))
        assertNull(KasirRepository.validateDemoNewTransaction(100))
    }

    @Test
    fun supabaseQuickHelpersValidateTokensAndUrls() {
        assertTrue(SupabaseSyncClient.isManagementToken("sbp_1234567890abcdef"))
        assertEquals(
            "https://rbcpjgppwyohfnsawpxi.supabase.co",
            SupabaseSyncClient.extractSupabaseUrl("https://rbcpjgppwyohfnsawpxi.supabase.co/rest/v1")
        )
        assertEquals("", SupabaseSyncClient.normalizeAnonKey("sb_publishable_••••••"))
        val errMsg = SupabaseSyncClient.extractReadableError(
            IllegalStateException("""{"message":"relation \"public.products\" does not exist"}""")
        )
        assertTrue(errMsg.contains("does not exist"))
    }
}
