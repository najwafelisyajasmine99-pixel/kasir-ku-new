package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.StoreSettings
import com.example.domain.model.TransactionRecord
import com.example.sync.SyncStatus
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceVariant
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.util.EscPosPrinterManager
import com.example.util.Formatters
import com.example.util.WhatsAppManager
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun BusyOverlayDialog(isBusy: Boolean, message: String) {
    if (!isBusy) return
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = PureWhite,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = PrimaryBlue)
                Spacer(Modifier.height(16.dp))
                Text(
                    text = message.ifBlank { "Memproses..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun UserAvatar(
    fotoUrl: String,
    name: String,
    sizeDp: Int = 44
) {
    if (fotoUrl.isNotBlank()) {
        AsyncImage(
            model = fotoUrl,
            contentDescription = "Foto profil $name",
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(1.5.dp, SlateBorder, CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        val initials = name.trim().split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .take(2)
            .joinToString("")
            .ifEmpty { "K" }
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(PrimaryBlueContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = PrimaryBlue,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp * 0.36).sp
            )
        }
    }
}

@Composable
fun ProductThumbnail(
    fotoUrl: String,
    name: String,
    modifier: Modifier = Modifier
) {
    if (fotoUrl.isNotBlank()) {
        AsyncImage(
            model = fotoUrl,
            contentDescription = "Foto produk $name",
            modifier = modifier.clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(10.dp))
                .background(SlateSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Store,
                contentDescription = name,
                tint = SlateTextMuted,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * BottomSheet Pemasukan / Pengeluaran Kas dengan urutan input persis sesuai spesifikasi:
 * 1. Tunai / Non-Tunai
 * 2. Input Nominal (Rp)
 * 3. Pilih Kas Masuk / Kas Keluar
 * 4. DatePicker Tanggal
 * 5. TimePicker Waktu
 * 6. Keterangan
 * 7. Tombol Simpan
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashFlowBottomSheet(
    initialType: String = "Masuk",
    onDismiss: () -> Unit,
    onSave: (metode: String, nominal: Long, jenis: String, tanggal: String, waktu: String, keterangan: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var metode by remember { mutableStateOf("Tunai") }
    var nominalText by remember { mutableStateOf("") }
    var jenis by remember(initialType) {
        mutableStateOf(if (initialType.equals("Keluar", ignoreCase = true)) "Keluar" else "Masuk")
    }
    var tanggal by remember { mutableStateOf(Formatters.todayDate()) }
    var waktu by remember { mutableStateOf(Formatters.currentTime()) }
    var keterangan by remember { mutableStateOf("") }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Catat Pemasukan / Pengeluaran",
                style = MaterialTheme.typography.headlineSmall,
                color = SlateTextPrimary
            )

            // 1. Pilih Tunai / Non-Tunai
            Text("1. Metode Pembayaran", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Tunai", "Non-Tunai").forEach { option ->
                    FilterChip(
                        selected = metode == option,
                        onClick = { metode = option },
                        label = { Text(option) },
                        modifier = Modifier.testTag("cashflow_method_${option.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlueContainer,
                            selectedLabelColor = PrimaryBlue
                        )
                    )
                }
            }

            // 2. Input Nominal (Rp)
            Text("2. Nominal (Rp)", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            OutlinedTextField(
                value = nominalText,
                onValueChange = { nominalText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Nominal Rp") },
                prefix = { Text("Rp ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashflow_nominal_input"),
                shape = RoundedCornerShape(12.dp)
            )

            // 3. Pilih Kas Masuk / Kas Keluar
            Text("3. Jenis Transaksi Kas", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = jenis == "Masuk",
                    onClick = { jenis = "Masuk" },
                    label = { Text("Kas Masuk") },
                    modifier = Modifier.testTag("cashflow_type_in"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SuccessGreenContainer,
                        selectedLabelColor = SuccessGreen
                    )
                )
                FilterChip(
                    selected = jenis == "Keluar",
                    onClick = { jenis = "Keluar" },
                    label = { Text("Kas Keluar") },
                    modifier = Modifier.testTag("cashflow_type_out"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DangerRedContainer,
                        selectedLabelColor = DangerRed
                    )
                )
            }

            // 4 & 5. DatePicker & TimePicker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("4. Tanggal", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cashflow_date_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = "Pilih tanggal", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tanggal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("5. Waktu", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cashflow_time_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AccessTime, contentDescription = "Pilih waktu", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(waktu)
                    }
                }
            }

            // 6. Keterangan
            Text("6. Keterangan", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
            OutlinedTextField(
                value = keterangan,
                onValueChange = { keterangan = it },
                label = { Text("Keterangan transaksi") },
                placeholder = { Text("Misal: Tambah modal laci / Beli plastik") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cashflow_note_input"),
                shape = RoundedCornerShape(12.dp),
                maxLines = 2
            )

            // 7. Tombol Simpan
            Button(
                onClick = {
                    val amount = nominalText.toLongOrNull() ?: 0L
                    onSave(metode, amount, jenis, tanggal, waktu, keterangan)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("cashflow_save_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (jenis == "Masuk") SuccessGreen else PrimaryBlue
                )
            ) {
                Text("Simpan Catatan Kas", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            tanggal = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val parts = waktu.split(":")
        val timeState = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 9,
            initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pilih Waktu") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        waktu = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                        showTimePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Batal") }
            }
        )
    }
}

/**
 * Luxury Thermal Receipt Preview Dialog (58mm / 80mm simulation + Print action)
 */
@Composable
fun ReceiptPreviewDialog(
    transaction: TransactionRecord,
    settings: StoreSettings,
    onDismiss: () -> Unit,
    onPrintClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val is80mm = settings.kertasUkuran == "80mm"
    var waPhone by remember(transaction.idTransaksi) {
        mutableStateOf(transaction.parseCustomerPhone())
    }
    var waStatusMsg by remember { mutableStateOf<String?>(null) }

    val printBtPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.all { it }) {
            onPrintClick?.invoke()
        } else {
            waStatusMsg = "Izin Bluetooth diperlukan untuk mencetak struk."
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SlateBackground),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pratinjau Struk (${settings.kertasUkuran})", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Paper card
                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(if (is80mm) 1f else 0.88f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (settings.tampilLogo) {
                            if (settings.logoUrl.isNotBlank()) {
                                AsyncImage(
                                    model = settings.logoUrl,
                                    contentDescription = "Logo Toko",
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Image(
                                    painter = painterResource(R.drawable.logo_kasir_ku),
                                    contentDescription = "Logo Kasir KU",
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                        }

                        Text(
                            text = settings.namaWarung.ifBlank { "KASIR KU" },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = SlateTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        if (settings.tampilAlamat && settings.alamat.isNotBlank()) {
                            Text(
                                text = settings.alamat,
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (settings.tampilTelp && settings.noTelepon.isNotBlank()) {
                            Text(
                                text = "Telp: ${settings.noTelepon}",
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        DashedDivider()
                        Spacer(Modifier.height(8.dp))

                        ReceiptLine("No. Trx", transaction.idTransaksi.takeLast(14))
                        ReceiptLine("Tanggal", "${transaction.tanggal} ${transaction.waktu}")
                        ReceiptLine("Kasir", transaction.kasir)
                        val customer = transaction.parseCustomerName()
                        if (customer.isNotBlank()) {
                            ReceiptLine("Pelanggan", customer)
                        }
                        ReceiptLine("Status", transaction.status)

                        Spacer(Modifier.height(8.dp))
                        DashedDivider()
                        Spacer(Modifier.height(8.dp))

                        transaction.parseItems().forEach { item ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = item.namaProduk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = FontFamily.Monospace,
                                    color = SlateTextPrimary
                                )
                                ReceiptLine(
                                    "  ${item.qty} ${item.satuan} x ${Formatters.rupiah(item.hargaJual)}",
                                    Formatters.rupiah(item.subtotal)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                        }

                        Spacer(Modifier.height(4.dp))
                        DashedDivider()
                        Spacer(Modifier.height(8.dp))

                        ReceiptLine("TOTAL", Formatters.rupiah(transaction.totalHarga), bold = true)
                        ReceiptLine("Bayar (${transaction.metodeBayar})", Formatters.rupiah(transaction.bayar))
                        ReceiptLine("Kembalian", Formatters.rupiah(transaction.kembalian))

                        Spacer(Modifier.height(10.dp))
                        DashedDivider()
                        Spacer(Modifier.height(10.dp))

                        if (settings.catatanStruk.isNotBlank()) {
                            Text(
                                text = settings.catatanStruk,
                                fontSize = 11.sp,
                                color = SlateTextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            text = "Modul ${settings.printerModul.uppercase()} • ${settings.kertasUkuran}",
                            fontSize = 10.sp,
                            color = SlateTextMuted
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Direct WhatsApp Receipt Section
                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Kirim Struk via WhatsApp",
                            style = MaterialTheme.typography.titleSmall,
                            color = SuccessGreen
                        )
                        OutlinedTextField(
                            value = waPhone,
                            onValueChange = { waPhone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                            label = { Text("Nomor WA Pelanggan (Opsional)") },
                            placeholder = { Text("081234567890") },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("receipt_wa_phone_input"),
                            shape = RoundedCornerShape(10.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    WhatsAppManager.sendReceiptText(
                                        context = context,
                                        transaction = transaction,
                                        settings = settings,
                                        customerPhone = waPhone
                                    ).onSuccess { waStatusMsg = it }
                                        .onFailure { waStatusMsg = "Gagal: ${it.message}" }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("receipt_send_wa_text_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WA Teks", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    WhatsAppManager.sendReceiptImage(
                                        context = context,
                                        transaction = transaction,
                                        settings = settings,
                                        customerPhone = waPhone
                                    ).onSuccess { waStatusMsg = it }
                                        .onFailure { waStatusMsg = "Gagal: ${it.message}" }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("receipt_send_wa_image_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, SuccessGreen)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WA Gambar", color = SuccessGreen, maxLines = 1)
                            }
                        }
                        if (waStatusMsg != null) {
                            Text(
                                text = waStatusMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Tutup") }
                    if (onPrintClick != null) {
                        Button(
                            onClick = {
                                val requiredPerms = EscPosPrinterManager.requiredBluetoothPermissions()
                                if (settings.printerTipe.equals("Bluetooth", ignoreCase = true) &&
                                    requiredPerms.isNotEmpty() &&
                                    !EscPosPrinterManager.hasBluetoothConnectPermission(context)
                                ) {
                                    printBtPermissionLauncher.launch(requiredPerms)
                                } else {
                                    onPrintClick()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("print_receipt_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Cetak Struk", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cetak Struk")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashedDivider() {
    HorizontalDivider(color = SlateBorder, thickness = 1.dp)
}

@Composable
private fun ReceiptLine(left: String, right: String, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = left,
            fontSize = if (bold) 13.sp else 11.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
            color = SlateTextPrimary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = right,
            fontSize = if (bold) 13.sp else 11.5.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
            color = SlateTextPrimary
        )
    }
}

/**
 * Real CameraX + ML Kit Barcode/QR Scanner Dialog with Runtime Permission Flow
 */
@Composable
fun CameraBarcodeScannerDialog(
    onDismiss: () -> Unit,
    onCodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var manualCode by remember { mutableStateOf("") }
    var alreadyScanned by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = PrimaryBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("Scan QR / Barcode", style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup scanner")
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (hasPermission) {
                    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
                    val scanner = remember { BarcodeScanning.getClient() }
                    DisposableEffect(Unit) {
                        onDispose {
                            cameraExecutor.shutdown()
                            scanner.close()
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener({
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()

                                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                        @Suppress("UnsafeOptInUsageError")
                                        val mediaImage = imageProxy.image
                                        if (mediaImage != null && !alreadyScanned) {
                                            val inputImage = InputImage.fromMediaImage(
                                                mediaImage,
                                                imageProxy.imageInfo.rotationDegrees
                                            )
                                            scanner.process(inputImage)
                                                .addOnSuccessListener { barcodes ->
                                                    val code = barcodes.firstOrNull()?.rawValue
                                                    if (!code.isNullOrBlank() && !alreadyScanned) {
                                                        alreadyScanned = true
                                                        onCodeDetected(code)
                                                    }
                                                }
                                                .addOnCompleteListener { imageProxy.close() }
                                        } else {
                                            imageProxy.close()
                                        }
                                    }

                                    runCatching {
                                        cameraProvider.unbindAll()
                                        cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(170.dp)
                                .border(2.dp, PrimaryBlue, RoundedCornerShape(12.dp))
                        )
                    }
                } else {
                    Surface(
                        color = SlateSurfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "Izin kamera diperlukan untuk memindai barcode/QR secara langsung.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                                Text("Izinkan Kamera")
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = manualCode,
                    onValueChange = { manualCode = it },
                    label = { Text("Atau ketik kode barcode manual") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { if (manualCode.isNotBlank()) onCodeDetected(manualCode.trim()) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cari Kode Produk")
                }
            }
        }
    }
}

@Composable
fun SyncStatusPill(
    syncStatus: SyncStatus,
    pendingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (bgColor, fgColor, icon, label) = when {
        syncStatus is SyncStatus.Syncing -> QuadPill(
            PrimaryBlueContainer, PrimaryBlue, Icons.Default.CloudSync, "Sinkron..."
        )
        pendingCount > 0 -> QuadPill(
            WarningAmberContainer, WarningAmber, Icons.Default.CloudOff, "$pendingCount Antrean"
        )
        syncStatus is SyncStatus.OfflinePending -> QuadPill(
            WarningAmberContainer,
            WarningAmber,
            Icons.Default.CloudOff,
            if (syncStatus.failureCount > 0) "${syncStatus.pendingCount} Antrean (${syncStatus.failureCount}x)"
            else "${syncStatus.pendingCount} Antrean"
        )
        syncStatus is SyncStatus.Error -> QuadPill(
            DangerRedContainer,
            DangerRed,
            Icons.Default.CloudOff,
            if (syncStatus.failureCount > 0) "Coba lagi (${syncStatus.failureCount}x)" else "Tertunda"
        )
        syncStatus is SyncStatus.Synced -> QuadPill(
            SuccessGreenContainer, SuccessGreen, Icons.Default.CloudDone, syncStatus.timestampLabel
        )
        else -> QuadPill(
            SlateSurfaceVariant, SlateTextSecondary, Icons.Default.CloudDone, "Siap"
        )
    }

    Surface(
        onClick = onClick,
        color = bgColor,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .padding(end = 6.dp)
            .testTag("sync_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (syncStatus is SyncStatus.Syncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = fgColor
                )
            } else {
                Icon(icon, contentDescription = "Status Sinkronisasi", tint = fgColor, modifier = Modifier.size(15.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

private data class QuadPill(
    val bg: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String
)

@Composable
fun EditTransactionDialog(
    transaction: TransactionRecord,
    onDismiss: () -> Unit,
    onSave: (TransactionRecord) -> Unit
) {
    var customerName by remember(transaction) { mutableStateOf(transaction.parseCustomerName()) }
    var customerPhone by remember(transaction) { mutableStateOf(transaction.parseCustomerPhone()) }
    var paymentMethod by remember(transaction) {
        mutableStateOf(transaction.metodeBayar.ifBlank { "Tunai" })
    }
    var status by remember(transaction) { mutableStateOf(transaction.status) }
    var totalText by remember(transaction) { mutableStateOf(transaction.totalHarga.toString()) }
    var paidText by remember(transaction) { mutableStateOf(transaction.bayar.toString()) }

    val total = totalText.toLongOrNull() ?: transaction.totalHarga
    val paid = paidText.toLongOrNull() ?: 0L
    val change = if (status.equals("Selesai", true) || status.equals("Lunas", true)) {
        (paid - total).coerceAtLeast(0L)
    } else 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Transaksi (Owner)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${transaction.idTransaksi} • ${transaction.tanggal} ${transaction.waktu}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("Nama Pelanggan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_trx_customer_name"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                    label = { Text("No. WhatsApp Pelanggan") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Text("Metode Bayar", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tunai", "Non-Tunai", "-").forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            )
                        )
                    }
                }
                Text("Status", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Selesai", "Pending", "Hutang").forEach { s ->
                        FilterChip(
                            selected = status.equals(s, ignoreCase = true),
                            onClick = { status = s },
                            label = { Text(s) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Total Harga (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_trx_total"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = paidText,
                    onValueChange = { paidText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal Dibayar (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_trx_paid"),
                    shape = RoundedCornerShape(12.dp)
                )
                Text(
                    text = "Kembalian: ${Formatters.rupiah(change)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = SuccessGreen
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val items = transaction.parseItems()
                    val updatedJson = TransactionRecord.encodeDetailJson(items, customerName, customerPhone)
                    onSave(
                        transaction.copy(
                            metodeBayar = paymentMethod,
                            status = status,
                            totalHarga = total,
                            bayar = paid,
                            kembalian = change,
                            detailItemJson = updatedJson
                        )
                    )
                },
                modifier = Modifier.testTag("edit_trx_save_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun ResetSaldoDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = DangerRed) },
        title = { Text("Peringatan Reset Saldo", color = DangerRed) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(color = DangerRedContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = "Tindakan ini akan MENGHAPUS SELURUH data Transaksi & Arus Kas di database lokal dan Supabase sehingga saldo kembali menjadi Rp 0 dan tidak dapat dibatalkan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DangerRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username Owner") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reset_username_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Kata Sandi Owner") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("reset_password_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(username, password) },
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                modifier = Modifier.testTag("reset_confirm_button")
            ) {
                Text("Reset Sekarang")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
@Composable
fun EditCashFlowDialog(
    cashFlow: CashFlowRecord,
    onDismiss: () -> Unit,
    onSave: (CashFlowRecord) -> Unit
) {
    var jenis by remember(cashFlow) {
        mutableStateOf(if (cashFlow.jenisTransaksi.equals("Keluar", true)) "Keluar" else "Masuk")
    }
    var metode by remember(cashFlow) {
        mutableStateOf(if (cashFlow.metode.equals("Non-Tunai", true)) "Non-Tunai" else "Tunai")
    }
    var nominalText by remember(cashFlow) { mutableStateOf(cashFlow.nominal.toString()) }
    var keterangan by remember(cashFlow) { mutableStateOf(cashFlow.keterangan) }
    val nominal = nominalText.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Arus Kas (Owner)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${cashFlow.idKas} • ${cashFlow.tanggal} ${cashFlow.waktu}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateTextMuted
                )
                Text("Jenis Arus Kas", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = jenis == "Masuk",
                        onClick = { jenis = "Masuk" },
                        label = { Text("Kas Masuk") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SuccessGreenContainer,
                            selectedLabelColor = SuccessGreen
                        )
                    )
                    FilterChip(
                        selected = jenis == "Keluar",
                        onClick = { jenis = "Keluar" },
                        label = { Text("Kas Keluar") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DangerRedContainer,
                            selectedLabelColor = DangerRed
                        )
                    )
                }
                Text("Metode", style = MaterialTheme.typography.labelMedium, color = SlateTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Tunai", "Non-Tunai").forEach { m ->
                        FilterChip(
                            selected = metode == m,
                            onClick = { metode = m },
                            label = { Text(m) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlueContainer,
                                selectedLabelColor = PrimaryBlue
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = nominalText,
                    onValueChange = { nominalText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Nominal (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_kas_nominal"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = keterangan,
                    onValueChange = { keterangan = it },
                    label = { Text("Keterangan") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("edit_kas_note"),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nominal > 0L) {
                        onSave(
                            cashFlow.copy(
                                jenisTransaksi = jenis,
                                metode = metode,
                                nominal = nominal,
                                keterangan = keterangan.trim().ifBlank { "Kas $jenis ($metode)" }
                            )
                        )
                    }
                },
                enabled = nominal > 0L,
                modifier = Modifier.testTag("edit_kas_save_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

