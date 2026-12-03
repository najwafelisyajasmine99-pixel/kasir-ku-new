package com.example.domain.model

import org.json.JSONArray
import org.json.JSONObject

data class UserAccount(
    val id: String,
    val nama: String,
    val username: String,
    val password: String,
    val role: String, // "Owner" or "Kasir"
    val email: String = "",
    val fotoUrl: String = ""
) {
    val isOwner: Boolean get() = role.equals("Owner", ignoreCase = true)
}

data class Product(
    val id: String,
    val kodeBarcode: String,
    val namaProduk: String,
    val kategori: String,
    val hargaBeli: Long,
    val hargaJual: Long,
    val stok: Int,
    val satuan: String = "pcs",
    val fotoUrl: String = ""
)

data class CartItem(
    val productId: String,
    val kodeBarcode: String,
    val namaProduk: String,
    val hargaJual: Long,
    val qty: Int,
    val satuan: String = "pcs",
    val fotoUrl: String = ""
) {
    val subtotal: Long get() = hargaJual * qty
}

data class Customer(
    val id: String,
    val nama: String,
    val noTelepon: String = "",
    val alamat: String = "",
    val catatan: String = "",
    val totalTransaksi: Int = 0,
    val totalBelanja: Long = 0L,
    val totalHutang: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
)

enum class PaymentOrderMode(val label: String) {
    BAYAR_LANGSUNG("Bayar Langsung"),
    HUTANG("Hutang"),
    BUAT_PESANAN("Buat Pesanan"),
    GABUNGKAN_PESANAN("Gabungkan Pesanan")
}

data class TransactionRecord(
    val idTransaksi: String,
    val tanggal: String,       // yyyy-MM-dd
    val waktu: String,         // HH:mm
    val kasir: String,
    val metodePesanan: String, // "Bayar Langsung", "Hutang", "Buat Pesanan", "Gabungkan Pesanan"
    val metodeBayar: String,   // "Tunai", "Non-Tunai", or "-"
    val totalHarga: Long,
    val bayar: Long,
    val kembalian: Long,
    val status: String,        // "Selesai", "Pending", "Hutang", "Digabung"
    val detailItemJson: String, // JSON object/array holding items and optional customerName
    val customerId: String? = null
) {
    fun parseCustomerName(): String {
        return try {
            val trimmed = detailItemJson.trim()
            if (trimmed.startsWith("{")) {
                JSONObject(trimmed).optString("customer", "")
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun parseCustomerPhone(): String {
        return try {
            val trimmed = detailItemJson.trim()
            if (trimmed.startsWith("{")) {
                JSONObject(trimmed).optString("customerPhone", "")
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun parseItems(): List<CartItem> {
        return try {
            val trimmed = detailItemJson.trim()
            val array = when {
                trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("items") ?: JSONArray()
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> JSONArray()
            }
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        CartItem(
                            productId = obj.optString("productId", ""),
                            kodeBarcode = obj.optString("kodeBarcode", ""),
                            namaProduk = obj.optString("namaProduk", ""),
                            hargaJual = obj.optLong("hargaJual", 0L),
                            qty = obj.optInt("qty", 1),
                            satuan = obj.optString("satuan", "pcs"),
                            fotoUrl = obj.optString("fotoUrl", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        fun encodeDetailJson(
            items: List<CartItem>,
            customerName: String = "",
            customerPhone: String = ""
        ): String {
            val itemsArray = JSONArray()
            items.forEach { item ->
                itemsArray.put(
                    JSONObject().apply {
                        put("productId", item.productId)
                        put("kodeBarcode", item.kodeBarcode)
                        put("namaProduk", item.namaProduk)
                        put("hargaJual", item.hargaJual)
                        put("qty", item.qty)
                        put("satuan", item.satuan)
                        put("fotoUrl", item.fotoUrl)
                    }
                )
            }
            return JSONObject().apply {
                if (customerName.isNotBlank()) put("customer", customerName.trim())
                if (customerPhone.isNotBlank()) put("customerPhone", customerPhone.trim())
                put("items", itemsArray)
            }.toString()
        }
    }
}

data class CashFlowRecord(
    val idKas: String,
    val tanggal: String,         // yyyy-MM-dd
    val waktu: String,           // HH:mm
    val jenisTransaksi: String,  // "Masuk" or "Keluar"
    val metode: String,          // "Tunai" or "Non-Tunai"
    val nominal: Long,
    val keterangan: String,
    val inputOleh: String
)

data class StoreSettings(
    val namaWarung: String = "Warung Kasir KU",
    val alamat: String = "",
    val noTelepon: String = "",
    val catatanStruk: String = "Terima kasih telah berbelanja!",
    val logoUrl: String = "",
    val printerModul: String = "v1",         // "v1" or "v2"
    val printerTipe: String = "Bluetooth",   // "Bluetooth" or "Thermal USB"
    val kertasUkuran: String = "58mm",       // "58mm" or "80mm"
    val tampilAlamat: Boolean = true,
    val tampilTelp: Boolean = true,
    val tampilLogo: Boolean = true,
    val printerAddress: String = "",
    val printerName: String = "",
    val waStoreNumber: String = "",
    val waPreferBusiness: Boolean = false
)

data class FinancialSummary(
    val totalSaldo: Long = 0L,
    val saldoTunai: Long = 0L,
    val saldoNonTunai: Long = 0L,
    val pemasukanPenjualan: Long = 0L,
    val kasMasukLain: Long = 0L,
    val kasKeluar: Long = 0L,
    val labaBersih: Long = 0L,
    val totalTransaksiSelesai: Int = 0
)

data class SessionState(
    val isDatabaseConnected: Boolean = false,
    val connectionLabel: String = "",
    val supabaseUrl: String = "",
    val storageBucket: String = "",
    val databaseId: String = "",
    val loggedInUserId: String = "",
    val loggedInUserRole: String = "",
    val isDemoMode: Boolean = false
)

data class Supplier(
    val id: String,
    val nama: String,
    val kontak: String = "",
    val noTelepon: String = "",
    val alamat: String = "",
    val kategoriPasokan: String = "",
    val catatan: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class StockMovement(
    val id: String,
    val productId: String,
    val namaProduk: String,
    val jenis: String, // "MASUK", "KELUAR", "OPNAME", "PENYESUAIAN", "PENJUALAN"
    val qtyPerubahan: Int,
    val stokSebelum: Int,
    val stokSesudah: Int,
    val hargaSatuan: Long = 0L,
    val supplierId: String = "",
    val supplierNama: String = "",
    val noReferensi: String = "",
    val catatan: String = "",
    val tanggal: String,
    val waktu: String,
    val petugas: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class StockOpnameRecord(
    val id: String,
    val tanggal: String,
    val waktu: String,
    val productId: String,
    val namaProduk: String,
    val stokSistem: Int,
    val stokFisik: Int,
    val selisih: Int,
    val nilaiSelisih: Long,
    val catatan: String = "",
    val petugas: String = ""
)

data class WarehouseSummary(
    val totalSku: Int = 0,
    val totalUnit: Int = 0,
    val totalAssetModal: Long = 0L,
    val totalAssetJual: Long = 0L,
    val outOfStockCount: Int = 0,
    val lowStockCount: Int = 0
) {
    val potentialProfit: Long get() = (totalAssetJual - totalAssetModal).coerceAtLeast(0L)
}

