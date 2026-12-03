package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.model.StoreSettings
import com.example.domain.model.TransactionRecord
import java.io.File
import java.io.FileOutputStream

data class WhatsAppInstallStatus(
    val hasRegular: Boolean,
    val hasBusiness: Boolean
) {
    val isConnected: Boolean get() = hasRegular || hasBusiness
    val summaryLabel: String
        get() = when {
            hasRegular && hasBusiness -> "WhatsApp & WA Business Terdeteksi"
            hasBusiness -> "WhatsApp Business Terdeteksi"
            hasRegular -> "WhatsApp Terdeteksi"
            else -> "WhatsApp Belum Terpasang (Mode Browser wa.me)"
        }
}

object WhatsAppManager {

    const val PKG_WHATSAPP = "com.whatsapp"
    const val PKG_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    fun detectInstalledWhatsApp(context: Context): WhatsAppInstallStatus {
        val pm = context.packageManager
        val regular = isPackageInstalled(pm, PKG_WHATSAPP)
        val business = isPackageInstalled(pm, PKG_WHATSAPP_BUSINESS)
        return WhatsAppInstallStatus(hasRegular = regular, hasBusiness = business)
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return try {
            pm.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resolvePreferredPackage(context: Context, preferBusiness: Boolean): String? {
        val status = detectInstalledWhatsApp(context)
        return if (preferBusiness) {
            when {
                status.hasBusiness -> PKG_WHATSAPP_BUSINESS
                status.hasRegular -> PKG_WHATSAPP
                else -> null
            }
        } else {
            when {
                status.hasRegular -> PKG_WHATSAPP
                status.hasBusiness -> PKG_WHATSAPP_BUSINESS
                else -> null
            }
        }
    }

    fun normalizePhoneNumber(rawPhone: String, defaultCountryCode: String = "62"): String {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when {
            digits.startsWith("0") -> defaultCountryCode + digits.drop(1)
            digits.startsWith(defaultCountryCode) -> digits
            else -> defaultCountryCode + digits
        }
    }

    fun buildReceiptText(transaction: TransactionRecord, settings: StoreSettings): String {
        val sb = StringBuilder()
        sb.appendLine("*${settings.namaWarung.ifBlank { "KASIR KU" }}*")
        if (settings.tampilAlamat && settings.alamat.isNotBlank()) {
            sb.appendLine(settings.alamat)
        }
        if (settings.tampilTelp && settings.noTelepon.isNotBlank()) {
            sb.appendLine("Telp: ${settings.noTelepon}")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("No. Trx : ${transaction.idTransaksi}")
        sb.appendLine("Tanggal : ${transaction.tanggal} ${transaction.waktu}")
        sb.appendLine("Kasir   : ${transaction.kasir}")
        val customer = transaction.parseCustomerName()
        if (customer.isNotBlank()) {
            sb.appendLine("Pelanggan: $customer")
        }
        sb.appendLine("Status  : ${transaction.status}")
        sb.appendLine("--------------------------------")
        transaction.parseItems().forEach { item ->
            sb.appendLine("• ${item.namaProduk}")
            sb.appendLine("  ${item.qty} ${item.satuan} x ${Formatters.rupiah(item.hargaJual)} = *${Formatters.rupiah(item.subtotal)}*")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("*TOTAL   : ${Formatters.rupiah(transaction.totalHarga)}*")
        sb.appendLine("Bayar (${transaction.metodeBayar}): ${Formatters.rupiah(transaction.bayar)}")
        sb.appendLine("Kembali : ${Formatters.rupiah(transaction.kembalian)}")
        sb.appendLine("--------------------------------")
        if (settings.catatanStruk.isNotBlank()) {
            sb.appendLine("_${settings.catatanStruk}_")
        }
        sb.append("Struk digital oleh Kasir KU")
        return sb.toString()
    }

    fun sendReceiptText(
        context: Context,
        transaction: TransactionRecord,
        settings: StoreSettings,
        customerPhone: String,
        preferBusiness: Boolean = settings.waPreferBusiness
    ): Result<String> = runCatching {
        val text = buildReceiptText(transaction, settings)
        val normalized = normalizePhoneNumber(customerPhone)
        val targetPkg = resolvePreferredPackage(context, preferBusiness)

        if (normalized.isNotBlank()) {
            val encoded = Uri.encode(text)
            val uri = Uri.parse("https://wa.me/$normalized?text=$encoded")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                if (targetPkg != null) setPackage(targetPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Membuka chat WhatsApp ke +$normalized..."
        } else {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                if (targetPkg != null) setPackage(targetPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val finalIntent = if (targetPkg != null) {
                intent
            } else {
                Intent.createChooser(intent, "Kirim Struk via WhatsApp").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(finalIntent)
            "Membuka WhatsApp untuk mengirim struk..."
        }
    }

    fun sendReceiptImage(
        context: Context,
        transaction: TransactionRecord,
        settings: StoreSettings,
        customerPhone: String,
        preferBusiness: Boolean = settings.waPreferBusiness
    ): Result<String> = runCatching {
        val file = renderReceiptPngFile(context, transaction, settings)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val normalized = normalizePhoneNumber(customerPhone)
        val targetPkg = resolvePreferredPackage(context, preferBusiness)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Struk Kasir KU", uri)
            if (normalized.isNotBlank()) {
                putExtra("jid", "$normalized@s.whatsapp.net")
            }
            if (targetPkg != null) setPackage(targetPkg)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val finalIntent = if (targetPkg != null) {
            intent
        } else {
            Intent.createChooser(intent, "Kirim Gambar Struk ke WhatsApp").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(finalIntent)
        "Mengirim gambar struk ke WhatsApp..."
    }

    fun openDirectWhatsAppChat(
        context: Context,
        phone: String,
        message: String,
        preferBusiness: Boolean
    ): Result<String> = runCatching {
        val normalized = normalizePhoneNumber(phone)
        if (normalized.isBlank()) {
            throw IllegalStateException("Masukkan nomor WhatsApp yang valid terlebih dahulu.")
        }
        val targetPkg = resolvePreferredPackage(context, preferBusiness)
        val uri = Uri.parse("https://wa.me/$normalized?text=${Uri.encode(message)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            if (targetPkg != null) setPackage(targetPkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "Terhubung ke WhatsApp (+$normalized)!"
    }

    private fun renderReceiptPngFile(
        context: Context,
        transaction: TransactionRecord,
        settings: StoreSettings
    ): File {
        val width = 540
        val items = transaction.parseItems()
        val estHeight = 460 + items.size * 60
        val bitmap = Bitmap.createBitmap(width, estHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { drawColor(Color.WHITE) }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 17f
            textAlign = Paint.Align.CENTER
        }
        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 18f
            textAlign = Paint.Align.LEFT
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 18f
            textAlign = Paint.Align.RIGHT
        }
        val boldLeft = Paint(leftPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldRight = Paint(rightPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.parseColor("#1D4ED8")
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 2f
        }

        val cx = width / 2f
        val pad = 28f
        var y = 44f

        canvas.drawText(settings.namaWarung.ifBlank { "KASIR KU" }, cx, y, titlePaint)
        y += 26f
        if (settings.tampilAlamat && settings.alamat.isNotBlank()) {
            canvas.drawText(settings.alamat.take(44), cx, y, centerPaint)
            y += 22f
        }
        if (settings.tampilTelp && settings.noTelepon.isNotBlank()) {
            canvas.drawText("Telp: ${settings.noTelepon}", cx, y, centerPaint)
            y += 22f
        }
        y += 8f
        canvas.drawLine(pad, y, width - pad, y, dividerPaint)
        y += 28f

        canvas.drawText("No: ${transaction.idTransaksi.takeLast(14)}", pad, y, leftPaint)
        canvas.drawText("${transaction.tanggal} ${transaction.waktu}", width - pad, y, rightPaint)
        y += 24f
        canvas.drawText("Kasir: ${transaction.kasir}", pad, y, leftPaint)
        canvas.drawText(transaction.status, width - pad, y, rightPaint)
        y += 24f
        val customer = transaction.parseCustomerName()
        if (customer.isNotBlank()) {
            canvas.drawText("Pelanggan: $customer", pad, y, leftPaint)
            y += 24f
        }
        canvas.drawLine(pad, y, width - pad, y, dividerPaint)
        y += 28f

        items.forEach { item ->
            canvas.drawText(item.namaProduk.take(36), pad, y, boldLeft)
            y += 24f
            canvas.drawText("  ${item.qty} ${item.satuan} x ${Formatters.rupiah(item.hargaJual)}", pad, y, leftPaint)
            canvas.drawText(Formatters.rupiah(item.subtotal), width - pad, y, rightPaint)
            y += 28f
        }

        canvas.drawLine(pad, y, width - pad, y, dividerPaint)
        y += 30f
        canvas.drawText("TOTAL", pad, y, boldLeft)
        canvas.drawText(Formatters.rupiah(transaction.totalHarga), width - pad, y, boldRight)
        y += 26f
        canvas.drawText("Bayar (${transaction.metodeBayar})", pad, y, leftPaint)
        canvas.drawText(Formatters.rupiah(transaction.bayar), width - pad, y, rightPaint)
        y += 24f
        canvas.drawText("Kembalian", pad, y, leftPaint)
        canvas.drawText(Formatters.rupiah(transaction.kembalian), width - pad, y, rightPaint)
        y += 24f
        canvas.drawLine(pad, y, width - pad, y, dividerPaint)
        y += 30f
        if (settings.catatanStruk.isNotBlank()) {
            canvas.drawText(settings.catatanStruk.take(44), cx, y, centerPaint)
            y += 24f
        }
        canvas.drawText("Struk Digital • Kasir KU", cx, y, centerPaint)
        y += 28f

        val finalBitmap = Bitmap.createBitmap(bitmap, 0, 0, width, y.toInt().coerceAtMost(bitmap.height))
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(dir, "Struk_${transaction.idTransaksi}_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { out ->
            finalBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return outFile
    }
}
