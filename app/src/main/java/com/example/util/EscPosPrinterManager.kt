package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.domain.model.StoreSettings
import com.example.domain.model.TransactionRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class PrinterDeviceInfo(
    val name: String,
    val address: String,
    val type: String // "Bluetooth" or "Thermal USB"
)

object EscPosPrinterManager {

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val ACTION_USB_PERMISSION = "com.example.KASIR_KU_USB_PERMISSION"
    private const val RASTER_MAX_BAND_HEIGHT = 128

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasBluetoothScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun requiredBluetoothPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            emptyArray()
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedBluetoothPrinters(context: Context): List<PrinterDeviceInfo> {
        if (!hasBluetoothConnectPermission(context)) return emptyList()
        return try {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter? = manager?.adapter
            adapter?.bondedDevices?.map { device ->
                PrinterDeviceInfo(
                    name = device.name ?: "Perangkat Bluetooth",
                    address = device.address ?: "",
                    type = "Bluetooth"
                )
            }?.sortedBy { it.name } ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getConnectedUsbPrinters(context: Context): List<PrinterDeviceInfo> {
        return try {
            val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
            usbManager.deviceList.values.map { dev ->
                PrinterDeviceInfo(
                    name = dev.productName ?: "USB Thermal (${dev.vendorId}:${dev.productId})",
                    address = dev.deviceName,
                    type = "Thermal USB"
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun testPrint(context: Context, settings: StoreSettings): Result<String> =
        withContext(Dispatchers.IO) {
            val dummy = TransactionRecord(
                idTransaksi = "TEST-PRINT-001",
                tanggal = Formatters.todayDate(),
                waktu = Formatters.currentTime(),
                kasir = "Owner",
                metodePesanan = "Bayar Langsung",
                metodeBayar = "Tunai",
                totalHarga = 25000L,
                bayar = 50000L,
                kembalian = 25000L,
                status = "Selesai",
                detailItemJson = TransactionRecord.encodeDetailJson(
                    items = listOf(
                        com.example.domain.model.CartItem(
                            productId = "1",
                            kodeBarcode = "8991001",
                            namaProduk = "Contoh Produk Kasir KU",
                            hargaJual = 25000L,
                            qty = 1,
                            satuan = "pcs"
                        )
                    )
                )
            )
            printReceipt(context, dummy, settings)
        }

    suspend fun printReceipt(
        context: Context,
        transaction: TransactionRecord,
        settings: StoreSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = if (settings.printerModul.equals("v2", ignoreCase = true)) {
                buildRasterEscPosV2(transaction, settings)
            } else {
                buildTextEscPosV1(transaction, settings)
            }

            if (settings.printerTipe.equals("Thermal USB", ignoreCase = true)) {
                sendViaUsb(context, settings.printerAddress, payload)
                "Struk berhasil dikirim ke Printer USB (${settings.printerName.ifBlank { "USB Thermal" }})."
            } else {
                sendViaBluetooth(context, settings.printerAddress, payload)
                "Struk berhasil dicetak via Bluetooth (${settings.printerName.ifBlank { settings.printerAddress }})."
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendViaBluetooth(context: Context, address: String, data: ByteArray) {
        if (!hasBluetoothConnectPermission(context)) {
            throw IllegalStateException("Izin Bluetooth belum diberikan. Izinkan akses Bluetooth lalu tekan Cetak Struk kembali.")
        }
        if (address.isBlank()) {
            throw IllegalStateException("Printer Bluetooth belum dipilih. Silakan pilih perangkat di Pengaturan -> Pengaturan Struk & Printer.")
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
            ?: throw IllegalStateException("Perangkat tidak mendukung Bluetooth.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Bluetooth belum diaktifkan. Aktifkan Bluetooth terlebih dahulu.")
        }

        val device = adapter.getRemoteDevice(address)
        if (hasBluetoothScanPermission(context)) {
            runCatching { adapter.cancelDiscovery() }
        }

        val socket = connectBluetoothWithFallback(device)
        socket.use { sock ->
            sock.outputStream.use { out ->
                val chunkSize = 512
                var offset = 0
                while (offset < data.size) {
                    val len = minOf(chunkSize, data.size - offset)
                    out.write(data, offset, len)
                    out.flush()
                    offset += len
                    if (offset < data.size) {
                        Thread.sleep(15L)
                    }
                }
                // Beri jeda singkat agar buffer RFCOMM selesai dikirim sebelum socket ditutup
                Thread.sleep(300L)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectBluetoothWithFallback(device: BluetoothDevice): BluetoothSocket {
        val attempts: List<() -> BluetoothSocket> = listOf(
            { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            {
                val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                method.invoke(device, 1) as BluetoothSocket
            }
        )

        var lastError: Throwable? = null
        for (factory in attempts) {
            var sock: BluetoothSocket? = null
            try {
                sock = factory()
                sock.connect()
                return sock
            } catch (e: Throwable) {
                lastError = e
                runCatching { sock?.close() }
            }
        }
        throw IllegalStateException(
            "Gagal terhubung ke printer Bluetooth (${device.name ?: device.address}). Pastikan printer menyala & berada dalam jangkauan. Detail: ${lastError?.message ?: "Connection failed"}",
            lastError
        )
    }

    private fun sendViaUsb(context: Context, deviceName: String, data: ByteArray) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw IllegalStateException("USB Host tidak tersedia pada perangkat ini.")
        val device = usbManager.deviceList.values.firstOrNull { it.deviceName == deviceName }
            ?: usbManager.deviceList.values.firstOrNull()
            ?: throw IllegalStateException("Printer Thermal USB tidak terdeteksi. Pastikan kabel OTG & printer menyala.")

        if (!usbManager.hasPermission(device)) {
            requestUsbPermission(context, usbManager, device)
            throw IllegalStateException(
                "Meminta izin akses USB untuk printer ${device.productName ?: device.deviceName}. Ketuk Izinkan lalu tekan Cetak Struk kembali."
            )
        }

        if (device.interfaceCount == 0) {
            throw IllegalStateException("Interface USB pada printer tidak tersedia.")
        }
        val iface = (0 until device.interfaceCount).map { device.getInterface(it) }
            .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_PRINTER }
            ?: device.getInterface(0)
        val endpoint = (0 until iface.endpointCount).map { iface.getEndpoint(it) }
            .firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
            ?: throw IllegalStateException("Endpoint output printer USB tidak ditemukan.")

        val conn = usbManager.openDevice(device)
            ?: throw IllegalStateException("Gagal membuka koneksi ke printer USB.")
        try {
            if (!conn.claimInterface(iface, true)) {
                throw IllegalStateException("Gagal mengklaim interface printer USB.")
            }
            val chunkSize = 4096
            var offset = 0
            while (offset < data.size) {
                val len = minOf(chunkSize, data.size - offset)
                val slice = data.copyOfRange(offset, offset + len)
                val transferred = conn.bulkTransfer(endpoint, slice, len, 5000)
                if (transferred < 0) {
                    throw IllegalStateException("Gagal mengirim data cetak ke printer USB (bulkTransfer error).")
                }
                offset += len
            }
        } finally {
            runCatching { conn.releaseInterface(iface) }
            runCatching { conn.close() }
        }
    }

    private fun requestUsbPermission(context: Context, usbManager: UsbManager, device: UsbDevice) {
        val intent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(context.packageName)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ALLOW_UNSAFE_IMPLICIT_INTENT
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
        val permissionIntent = PendingIntent.getBroadcast(context, 0, intent, flags)
        runCatching { usbManager.requestPermission(device, permissionIntent) }
    }

    internal fun sanitizeEscPosText(input: String): String {
        val normalized = input
            .replace("\u2014", "-")
            .replace("\u2013", "-")
            .replace("\u2022", "*")
            .replace("\u2018", "'")
            .replace("\u2019", "'")
            .replace("\u201C", "\"")
            .replace("\u201D", "\"")
        return buildString(normalized.length) {
            for (ch in normalized) {
                append(if (ch.code in 32..126) ch else ' ')
            }
        }
    }

    private fun wrapText(text: String, maxCols: Int): List<String> {
        val clean = sanitizeEscPosText(text).trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxCols) return listOf(clean)
        val lines = mutableListOf<String>()
        var remaining = clean
        while (remaining.length > maxCols) {
            val splitAt = remaining.lastIndexOf(' ', maxCols).takeIf { it > 0 } ?: maxCols
            lines.add(remaining.substring(0, splitAt).trimEnd())
            remaining = remaining.substring(splitAt).trimStart()
        }
        if (remaining.isNotEmpty()) lines.add(remaining)
        return lines
    }

    internal fun buildTextEscPosV1(transaction: TransactionRecord, settings: StoreSettings): ByteArray {
        val cols = if (settings.kertasUkuran == "80mm") 48 else 32
        val sep = "-".repeat(cols)
        val out = ByteArrayOutputStream()

        fun cmd(vararg bytes: Int) {
            bytes.forEach { out.write(it) }
        }

        fun line(text: String = "") {
            val safe = sanitizeEscPosText(text)
            out.write((safe + "\n").toByteArray(Charsets.US_ASCII))
        }

        fun twoCol(left: String, right: String): String {
            val safeLeft = sanitizeEscPosText(left)
            val safeRight = sanitizeEscPosText(right)
            val maxLeft = (cols - safeRight.length - 1).coerceAtLeast(4)
            val l = safeLeft.take(maxLeft)
            val spaces = (cols - l.length - safeRight.length).coerceAtLeast(1)
            return l + " ".repeat(spaces) + safeRight
        }

        cmd(0x1B, 0x40) // ESC @ Initialize
        cmd(0x1B, 0x61, 0x01) // Center
        cmd(0x1B, 0x45, 0x01) // Bold on
        cmd(0x1D, 0x21, 0x01) // Double height
        wrapText(settings.namaWarung.ifBlank { "KASIR KU" }, cols).forEach { line(it) }
        cmd(0x1D, 0x21, 0x00)
        cmd(0x1B, 0x45, 0x00)

        if (settings.tampilAlamat && settings.alamat.isNotBlank()) {
            wrapText(settings.alamat, cols).forEach { line(it) }
        }
        if (settings.tampilTelp && settings.noTelepon.isNotBlank()) {
            line("Telp: ${settings.noTelepon}")
        }
        line(sep)

        cmd(0x1B, 0x61, 0x00) // Left align
        line(twoCol("No: ${transaction.idTransaksi.takeLast(12)}", transaction.waktu))
        line(twoCol("Tgl: ${transaction.tanggal}", transaction.status))
        line("Kasir: ${transaction.kasir}")
        val customer = transaction.parseCustomerName()
        if (customer.isNotBlank()) {
            wrapText("Pelanggan: $customer", cols).forEach { line(it) }
        }
        line(sep)

        transaction.parseItems().forEach { item ->
            wrapText(item.namaProduk, cols).forEach { line(it) }
            line(twoCol("  ${item.qty} ${item.satuan} x ${Formatters.rupiah(item.hargaJual)}", Formatters.rupiah(item.subtotal)))
        }
        line(sep)

        cmd(0x1B, 0x45, 0x01)
        line(twoCol("TOTAL", Formatters.rupiah(transaction.totalHarga)))
        cmd(0x1B, 0x45, 0x00)
        val payLabel = if (transaction.metodeBayar.isBlank() || transaction.metodeBayar == "-") {
            "Bayar"
        } else {
            "Bayar (${transaction.metodeBayar})"
        }
        line(twoCol(payLabel, Formatters.rupiah(transaction.bayar)))
        line(twoCol("Kembali", Formatters.rupiah(transaction.kembalian)))
        line(sep)

        cmd(0x1B, 0x61, 0x01)
        if (settings.catatanStruk.isNotBlank()) {
            wrapText(settings.catatanStruk, cols).forEach { line(it) }
        }
        line("Powered by Kasir KU")
        line("")
        line("")
        line("")
        line("")
        cmd(0x1D, 0x56, 0x42, 0x02) // GS V B 2 - feed & partial cut

        return out.toByteArray()
    }

    internal fun buildRasterEscPosV2(transaction: TransactionRecord, settings: StoreSettings): ByteArray {
        val widthPx = if (settings.kertasUkuran == "80mm") 576 else 384
        val items = transaction.parseItems()
        val customer = transaction.parseCustomerName()
        val hasAlamat = settings.tampilAlamat && settings.alamat.isNotBlank()
        val hasTelp = settings.tampilTelp && settings.noTelepon.isNotBlank()
        val hasCatatan = settings.catatanStruk.isNotBlank()

        // Hitung kebutuhan tinggi kanvas secara dinamis agar tidak pernah terpotong
        val maxHeightPx = (
            260 +
                (if (hasAlamat) 32 else 0) +
                (if (hasTelp) 30 else 0) +
                (if (customer.isNotBlank()) 30 else 0) +
                (items.size.coerceAtLeast(1) * 58) +
                (if (hasCatatan) 40 else 0) +
                160
            ).coerceAtLeast(480)

        val bmp = Bitmap.createBitmap(widthPx, maxHeightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp).apply { drawColor(Color.WHITE) }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (widthPx >= 576) 32f else 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (widthPx >= 576) 22f else 19f
            textAlign = Paint.Align.CENTER
        }
        val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (widthPx >= 576) 22f else 19f
            textAlign = Paint.Align.LEFT
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (widthPx >= 576) 22f else 19f
            textAlign = Paint.Align.RIGHT
        }
        val boldLeftPaint = Paint(leftPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldRightPaint = Paint(rightPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
        }

        val cx = widthPx / 2f
        val maxTextChars = if (widthPx >= 576) 44 else 30
        var y = 36f
        canvas.drawText(settings.namaWarung.ifBlank { "KASIR KU" }.take(maxTextChars), cx, y, titlePaint)
        y += 28f
        if (hasAlamat) {
            canvas.drawText(settings.alamat.take(maxTextChars), cx, y, centerPaint)
            y += 24f
        }
        if (hasTelp) {
            canvas.drawText("Telp: ${settings.noTelepon}", cx, y, centerPaint)
            y += 24f
        }
        canvas.drawLine(8f, y, widthPx - 8f, y, linePaint)
        y += 26f

        canvas.drawText("No: ${transaction.idTransaksi.takeLast(12)}", 8f, y, leftPaint)
        canvas.drawText("${transaction.tanggal} ${transaction.waktu}", widthPx - 8f, y, rightPaint)
        y += 24f
        canvas.drawText("Kasir: ${transaction.kasir}", 8f, y, leftPaint)
        canvas.drawText(transaction.status, widthPx - 8f, y, rightPaint)
        y += 24f
        if (customer.isNotBlank()) {
            canvas.drawText("Pelanggan: ${customer.take(maxTextChars - 10)}", 8f, y, leftPaint)
            y += 24f
        }
        canvas.drawLine(8f, y, widthPx - 8f, y, linePaint)
        y += 26f

        items.forEach { item ->
            canvas.drawText(item.namaProduk.take(maxTextChars), 8f, y, boldLeftPaint)
            y += 24f
            canvas.drawText("${item.qty} ${item.satuan} x ${Formatters.rupiah(item.hargaJual)}", 16f, y, leftPaint)
            canvas.drawText(Formatters.rupiah(item.subtotal), widthPx - 8f, y, rightPaint)
            y += 26f
        }

        canvas.drawLine(8f, y, widthPx - 8f, y, linePaint)
        y += 28f
        canvas.drawText("TOTAL", 8f, y, boldLeftPaint)
        canvas.drawText(Formatters.rupiah(transaction.totalHarga), widthPx - 8f, y, boldRightPaint)
        y += 24f
        canvas.drawText("Bayar (${transaction.metodeBayar})", 8f, y, leftPaint)
        canvas.drawText(Formatters.rupiah(transaction.bayar), widthPx - 8f, y, rightPaint)
        y += 24f
        canvas.drawText("Kembalian", 8f, y, leftPaint)
        canvas.drawText(Formatters.rupiah(transaction.kembalian), widthPx - 8f, y, rightPaint)
        y += 22f
        canvas.drawLine(8f, y, widthPx - 8f, y, linePaint)
        y += 28f
        if (hasCatatan) {
            canvas.drawText(settings.catatanStruk.take(maxTextChars), cx, y, centerPaint)
            y += 26f
        }

        val finalHeight = (y + 24f).toInt().coerceIn(1, bmp.height)
        val cropped = Bitmap.createBitmap(bmp, 0, 0, widthPx, finalHeight)
        bmp.recycle()
        return try {
            encodeRasterBitmapCommand(cropped)
        } finally {
            cropped.recycle()
        }
    }

    private fun encodeRasterBitmapCommand(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // ESC @
        val widthBytes = (bitmap.width + 7) / 8
        val totalHeight = bitmap.height

        // Cetak dalam pita horizontal (<= 128 baris) agar buffer printer 58mm/80mm tidak meluap
        var startY = 0
        while (startY < totalHeight) {
            val bandHeight = minOf(RASTER_MAX_BAND_HEIGHT, totalHeight - startY)
            // GS v 0 m xL xH yL yH
            out.write(
                byteArrayOf(
                    0x1D, 0x76, 0x30, 0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (bandHeight and 0xFF).toByte(),
                    ((bandHeight shr 8) and 0xFF).toByte()
                )
            )

            for (y in startY until (startY + bandHeight)) {
                for (byteIdx in 0 until widthBytes) {
                    var b = 0
                    for (bit in 0 until 8) {
                        val x = byteIdx * 8 + bit
                        if (x < bitmap.width) {
                            val pixel = bitmap.getPixel(x, y)
                            val lum = (Color.red(pixel) * 299 + Color.green(pixel) * 587 + Color.blue(pixel) * 114) / 1000
                            if (lum < 128) {
                                b = b or (1 shl (7 - bit))
                            }
                        }
                    }
                    out.write(b)
                }
            }
            startY += bandHeight
        }

        out.write(byteArrayOf(0x0A, 0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x02))
        return out.toByteArray()
    }
}
