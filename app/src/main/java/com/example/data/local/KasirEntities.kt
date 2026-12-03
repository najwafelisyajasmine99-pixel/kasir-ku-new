package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.domain.model.CartItem
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.Customer
import com.example.domain.model.Product
import com.example.domain.model.StockMovement
import com.example.domain.model.StockOpnameRecord
import com.example.domain.model.StoreSettings
import com.example.domain.model.Supplier
import com.example.domain.model.TransactionRecord
import com.example.domain.model.UserAccount

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val username: String,
    val password: String,
    val role: String,
    val email: String,
    val fotoUrl: String,
    val pendingSync: Boolean = false
) {
    fun toDomain() = UserAccount(id, nama, username, password, role, email, fotoUrl)

    companion object {
        fun fromDomain(u: UserAccount, pendingSync: Boolean = false) = UserEntity(
            u.id, u.nama, u.username, u.password, u.role, u.email, u.fotoUrl, pendingSync
        )
    }
}

@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["nama"]),
        Index(value = ["noTelepon"])
    ]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val noTelepon: String = "",
    val alamat: String = "",
    val catatan: String = "",
    val totalTransaksi: Int = 0,
    val totalBelanja: Long = 0L,
    val totalHutang: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
) {
    fun toDomain() = Customer(
        id = id,
        nama = nama,
        noTelepon = noTelepon,
        alamat = alamat,
        catatan = catatan,
        totalTransaksi = totalTransaksi,
        totalBelanja = totalBelanja,
        totalHutang = totalHutang,
        updatedAtMs = updatedAtMs,
        pendingSync = pendingSync
    )

    companion object {
        fun fromDomain(c: Customer, pendingSync: Boolean = c.pendingSync) = CustomerEntity(
            id = c.id,
            nama = c.nama,
            noTelepon = c.noTelepon,
            alamat = c.alamat,
            catatan = c.catatan,
            totalTransaksi = c.totalTransaksi,
            totalBelanja = c.totalBelanja,
            totalHutang = c.totalHutang,
            updatedAtMs = System.currentTimeMillis(),
            pendingSync = pendingSync
        )
    }
}

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["kodeBarcode"]),
        Index(value = ["kategori"])
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val kodeBarcode: String,
    val namaProduk: String,
    val kategori: String,
    val hargaBeli: Long,
    val hargaJual: Long,
    val stok: Int,
    val satuan: String,
    val fotoUrl: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
) {
    fun toDomain() = Product(
        id, kodeBarcode, namaProduk, kategori, hargaBeli, hargaJual, stok, satuan, fotoUrl
    )

    companion object {
        fun fromDomain(p: Product, pendingSync: Boolean = false) = ProductEntity(
            id = p.id,
            kodeBarcode = p.kodeBarcode,
            namaProduk = p.namaProduk,
            kategori = p.kategori,
            hargaBeli = p.hargaBeli,
            hargaJual = p.hargaJual,
            stok = p.stok,
            satuan = p.satuan,
            fotoUrl = p.fotoUrl,
            updatedAtMs = System.currentTimeMillis(),
            pendingSync = pendingSync
        )
    }
}

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["tanggal"]),
        Index(value = ["status"]),
        Index(value = ["customerId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val idTransaksi: String,
    val tanggal: String,
    val waktu: String,
    val kasir: String,
    val metodePesanan: String,
    val metodeBayar: String,
    val totalHarga: Long,
    val bayar: Long,
    val kembalian: Long,
    val status: String,
    val detailItemJson: String,
    val customerId: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
) {
    fun toDomain() = TransactionRecord(
        idTransaksi = idTransaksi,
        tanggal = tanggal,
        waktu = waktu,
        kasir = kasir,
        metodePesanan = metodePesanan,
        metodeBayar = metodeBayar,
        totalHarga = totalHarga,
        bayar = bayar,
        kembalian = kembalian,
        status = status,
        detailItemJson = detailItemJson,
        customerId = customerId
    )

    companion object {
        fun fromDomain(t: TransactionRecord, pendingSync: Boolean = false) = TransactionEntity(
            idTransaksi = t.idTransaksi,
            tanggal = t.tanggal,
            waktu = t.waktu,
            kasir = t.kasir,
            metodePesanan = t.metodePesanan,
            metodeBayar = t.metodeBayar,
            totalHarga = t.totalHarga,
            bayar = t.bayar,
            kembalian = t.kembalian,
            status = t.status,
            detailItemJson = t.detailItemJson,
            customerId = t.customerId,
            updatedAtMs = System.currentTimeMillis(),
            pendingSync = pendingSync
        )
    }
}

@Entity(
    tableName = "transaction_items",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["idTransaksi"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["productId"])
    ]
)
data class TransactionItemEntity(
    @PrimaryKey(autoGenerate = true) val itemId: Long = 0L,
    val transactionId: String,
    val productId: String,
    val kodeBarcode: String,
    val namaProduk: String,
    val hargaJual: Long,
    val qty: Int,
    val satuan: String,
    val subtotal: Long
) {
    fun toDomain() = CartItem(
        productId = productId,
        kodeBarcode = kodeBarcode,
        namaProduk = namaProduk,
        hargaJual = hargaJual,
        qty = qty,
        satuan = satuan
    )

    companion object {
        fun fromCartItem(transactionId: String, item: CartItem) = TransactionItemEntity(
            transactionId = transactionId,
            productId = item.productId,
            kodeBarcode = item.kodeBarcode,
            namaProduk = item.namaProduk,
            hargaJual = item.hargaJual,
            qty = item.qty,
            satuan = item.satuan,
            subtotal = item.subtotal
        )
    }
}

data class TransactionWithItems(
    @Embedded val transaction: TransactionEntity,
    @Relation(
        parentColumn = "idTransaksi",
        entityColumn = "transactionId"
    )
    val items: List<TransactionItemEntity>
)

@Entity(tableName = "cash_flows")
data class CashFlowEntity(
    @PrimaryKey val idKas: String,
    val tanggal: String,
    val waktu: String,
    val jenisTransaksi: String,
    val metode: String,
    val nominal: Long,
    val keterangan: String,
    val inputOleh: String,
    val pendingSync: Boolean = false
) {
    fun toDomain() = CashFlowRecord(
        idKas, tanggal, waktu, jenisTransaksi, metode, nominal, keterangan, inputOleh
    )

    companion object {
        fun fromDomain(c: CashFlowRecord, pendingSync: Boolean = false) = CashFlowEntity(
            c.idKas, c.tanggal, c.waktu, c.jenisTransaksi, c.metode, c.nominal, c.keterangan, c.inputOleh, pendingSync
        )
    }
}

@Entity(tableName = "store_settings")
data class StoreSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val namaWarung: String,
    val alamat: String,
    val noTelepon: String,
    val catatanStruk: String,
    val logoUrl: String,
    val printerModul: String,
    val printerTipe: String,
    val kertasUkuran: String,
    val tampilAlamat: Boolean,
    val tampilTelp: Boolean,
    val pendingSync: Boolean = false
) {
    fun toDomain(tampilLogo: Boolean, printerAddress: String, printerName: String) = StoreSettings(
        namaWarung = namaWarung,
        alamat = alamat,
        noTelepon = noTelepon,
        catatanStruk = catatanStruk,
        logoUrl = logoUrl,
        printerModul = printerModul,
        printerTipe = printerTipe,
        kertasUkuran = kertasUkuran,
        tampilAlamat = tampilAlamat,
        tampilTelp = tampilTelp,
        tampilLogo = tampilLogo,
        printerAddress = printerAddress,
        printerName = printerName
    )

    companion object {
        fun fromDomain(s: StoreSettings, pendingSync: Boolean = false) = StoreSettingsEntity(
            id = 1,
            namaWarung = s.namaWarung,
            alamat = s.alamat,
            noTelepon = s.noTelepon,
            catatanStruk = s.catatanStruk,
            logoUrl = s.logoUrl,
            printerModul = s.printerModul,
            printerTipe = s.printerTipe,
            kertasUkuran = s.kertasUkuran,
            tampilAlamat = s.tampilAlamat,
            tampilTelp = s.tampilTelp,
            pendingSync = pendingSync
        )
    }
}

@Entity(
    tableName = "suppliers",
    indices = [Index(value = ["nama"])]
)
data class SupplierEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val kontak: String = "",
    val noTelepon: String = "",
    val alamat: String = "",
    val kategoriPasokan: String = "",
    val catatan: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
) {
    fun toDomain() = Supplier(
        id = id,
        nama = nama,
        kontak = kontak,
        noTelepon = noTelepon,
        alamat = alamat,
        kategoriPasokan = kategoriPasokan,
        catatan = catatan,
        updatedAtMs = updatedAtMs
    )

    companion object {
        fun fromDomain(s: Supplier, pendingSync: Boolean = false) = SupplierEntity(
            id = s.id,
            nama = s.nama,
            kontak = s.kontak,
            noTelepon = s.noTelepon,
            alamat = s.alamat,
            kategoriPasokan = s.kategoriPasokan,
            catatan = s.catatan,
            updatedAtMs = s.updatedAtMs,
            pendingSync = pendingSync
        )
    }
}

@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["productId"]),
        Index(value = ["tanggal"]),
        Index(value = ["jenis"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val namaProduk: String,
    val jenis: String,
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
    val updatedAtMs: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false
) {
    fun toDomain() = StockMovement(
        id = id,
        productId = productId,
        namaProduk = namaProduk,
        jenis = jenis,
        qtyPerubahan = qtyPerubahan,
        stokSebelum = stokSebelum,
        stokSesudah = stokSesudah,
        hargaSatuan = hargaSatuan,
        supplierId = supplierId,
        supplierNama = supplierNama,
        noReferensi = noReferensi,
        catatan = catatan,
        tanggal = tanggal,
        waktu = waktu,
        petugas = petugas,
        updatedAtMs = updatedAtMs
    )

    companion object {
        fun fromDomain(m: StockMovement, pendingSync: Boolean = false) = StockMovementEntity(
            id = m.id,
            productId = m.productId,
            namaProduk = m.namaProduk,
            jenis = m.jenis,
            qtyPerubahan = m.qtyPerubahan,
            stokSebelum = m.stokSebelum,
            stokSesudah = m.stokSesudah,
            hargaSatuan = m.hargaSatuan,
            supplierId = m.supplierId,
            supplierNama = m.supplierNama,
            noReferensi = m.noReferensi,
            catatan = m.catatan,
            tanggal = m.tanggal,
            waktu = m.waktu,
            petugas = m.petugas,
            updatedAtMs = m.updatedAtMs,
            pendingSync = pendingSync
        )
    }
}

@Entity(
    tableName = "stock_opname",
    indices = [
        Index(value = ["productId"]),
        Index(value = ["tanggal"])
    ]
)
data class StockOpnameEntity(
    @PrimaryKey val id: String,
    val tanggal: String,
    val waktu: String,
    val productId: String,
    val namaProduk: String,
    val stokSistem: Int,
    val stokFisik: Int,
    val selisih: Int,
    val nilaiSelisih: Long,
    val catatan: String = "",
    val petugas: String = "",
    val pendingSync: Boolean = false
) {
    fun toDomain() = StockOpnameRecord(
        id = id,
        tanggal = tanggal,
        waktu = waktu,
        productId = productId,
        namaProduk = namaProduk,
        stokSistem = stokSistem,
        stokFisik = stokFisik,
        selisih = selisih,
        nilaiSelisih = nilaiSelisih,
        catatan = catatan,
        petugas = petugas
    )

    companion object {
        fun fromDomain(r: StockOpnameRecord, pendingSync: Boolean = false) = StockOpnameEntity(
            id = r.id,
            tanggal = r.tanggal,
            waktu = r.waktu,
            productId = r.productId,
            namaProduk = r.namaProduk,
            stokSistem = r.stokSistem,
            stokFisik = r.stokFisik,
            selisih = r.selisih,
            nilaiSelisih = r.nilaiSelisih,
            catatan = r.catatan,
            petugas = r.petugas,
            pendingSync = pendingSync
        )
    }
}

