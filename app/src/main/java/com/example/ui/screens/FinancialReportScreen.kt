package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.DangerRed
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
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.ExcelManager
import com.example.util.Formatters
import com.example.util.PdfExporter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ReportFilterType { PER_BULAN, RENTANG_TANGGAL }

private data class SoldItemReportRow(
    val key: String,
    val tanggalWaktu: String,
    val namaBarang: String,
    val qty: Int,
    val satuan: String,
    val subtotal: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialReportScreen(viewModel: KasirViewModel) {
    val context = LocalContext.current
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val cashFlows by viewModel.cashFlows.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()

    var filterType by remember { mutableStateOf(ReportFilterType.PER_BULAN) }
    var selectedYearMonth by remember { mutableStateOf(Formatters.currentMonthYear()) } // yyyy-MM
    var startDate by remember { mutableStateOf(Formatters.todayDate()) }
    var endDate by remember { mutableStateOf(Formatters.todayDate()) }
    var dateTarget by remember { mutableStateOf<String?>(null) }

    val filteredTransactions = remember(transactions, filterType, selectedYearMonth, startDate, endDate) {
        transactions.filter {
            val done = it.status.equals("Selesai", true) || it.status.equals("Lunas", true)
            if (!done) return@filter false
            when (filterType) {
                ReportFilterType.PER_BULAN -> it.tanggal.startsWith(selectedYearMonth)
                ReportFilterType.RENTANG_TANGGAL -> it.tanggal in startDate..endDate
            }
        }
    }

    val filteredCashFlows = remember(cashFlows, filterType, selectedYearMonth, startDate, endDate) {
        cashFlows.filter {
            when (filterType) {
                ReportFilterType.PER_BULAN -> it.tanggal.startsWith(selectedYearMonth)
                ReportFilterType.RENTANG_TANGGAL -> it.tanggal in startDate..endDate
            }
        }
    }

    val summary = remember(filteredTransactions, filteredCashFlows) {
        KasirViewModel.computeSummary(filteredTransactions, filteredCashFlows)
    }

    val soldItemRows = remember(filteredTransactions) {
        buildList {
            filteredTransactions.forEach { t ->
                val items = t.parseItems()
                if (items.isEmpty()) {
                    add(
                        SoldItemReportRow(
                            key = "${t.idTransaksi}_empty",
                            tanggalWaktu = "${t.tanggal} ${t.waktu}",
                            namaBarang = t.metodePesanan.ifBlank { "Transaksi ${t.idTransaksi.takeLast(6)}" },
                            qty = 1,
                            satuan = "trx",
                            subtotal = t.totalHarga
                        )
                    )
                } else {
                    items.forEachIndexed { idx, item ->
                        add(
                            SoldItemReportRow(
                                key = "${t.idTransaksi}_${idx}_${item.productId}",
                                tanggalWaktu = "${t.tanggal} ${t.waktu}",
                                namaBarang = item.namaProduk,
                                qty = item.qty,
                                satuan = item.satuan,
                                subtotal = item.subtotal
                            )
                        )
                    }
                }
            }
        }
    }

    val totalQtySold = remember(soldItemRows) { soldItemRows.sumOf { it.qty } }
    val totalItemSales = remember(soldItemRows) { soldItemRows.sumOf { it.subtotal } }
    val totalRevenue = summary.pemasukanPenjualan + summary.kasMasukLain

    val periodLabel = if (filterType == ReportFilterType.PER_BULAN) {
        "Bulan $selectedYearMonth"
    } else {
        "$startDate s/d $endDate"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
    ) {
        // Filter Header
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterType == ReportFilterType.PER_BULAN,
                        onClick = { filterType = ReportFilterType.PER_BULAN },
                        label = { Text("Per Bulan") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = PureWhite
                        )
                    )
                    FilterChip(
                        selected = filterType == ReportFilterType.RENTANG_TANGGAL,
                        onClick = { filterType = ReportFilterType.RENTANG_TANGGAL },
                        label = { Text("Rentang Tanggal") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = PureWhite
                        )
                    )
                }

                if (filterType == ReportFilterType.PER_BULAN) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedYearMonth = shiftYearMonth(selectedYearMonth, -1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya")
                        }
                        Text(
                            text = formatMonthLabel(selectedYearMonth),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue
                        )
                        IconButton(onClick = { selectedYearMonth = shiftYearMonth(selectedYearMonth, 1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Bulan berikutnya")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { dateTarget = "start" },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Dari: $startDate") }
                        OutlinedButton(
                            onClick = { dateTarget = "end" },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) { Text("Sampai: $endDate") }
                    }
                }

                // Export Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val pdf = PdfExporter.exportFinancialReportPdf(
                                context = context,
                                storeName = storeSettings.namaWarung,
                                periodLabel = periodLabel,
                                summary = summary,
                                transactions = filteredTransactions,
                                cashFlows = filteredCashFlows
                            )
                            PdfExporter.shareOrOpenFile(
                                context,
                                pdf,
                                "application/pdf",
                                "Export Laporan Keuangan PDF"
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("report_export_pdf_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }
                    Button(
                        onClick = {
                            val xlsx = ExcelManager.exportFinancialReportXlsx(
                                context = context,
                                storeName = storeSettings.namaWarung,
                                periodLabel = periodLabel,
                                summary = summary,
                                transactions = filteredTransactions,
                                cashFlows = filteredCashFlows
                            )
                            PdfExporter.shareOrOpenFile(
                                context,
                                xlsx,
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "Export Laporan Keuangan Excel"
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("report_export_excel_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Excel")
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // I. Accounting Standard Financial Summary Table
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.2.dp, SlateTextPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth().testTag("report_accounting_summary_table")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PrimaryBlueContainer.copy(alpha = 0.35f))
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = storeSettings.namaWarung.uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                            Text(
                                text = "LAPORAN KEUANGAN • $periodLabel (Satuan: Rp)",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        HorizontalDivider(thickness = 1.5.dp, color = SlateTextPrimary)
                        AccountingTableHeaderRow(left = "Uraian Akun", right = "Nominal (Rp)")
                        HorizontalDivider(thickness = 1.5.dp, color = SlateTextPrimary)

                        AccountingGroupRow("A. PENDAPATAN")
                        AccountingLineRow(
                            label = "  Pendapatan Penjualan (${summary.totalTransaksiSelesai} trx)",
                            amount = summary.pemasukanPenjualan,
                            valueColor = SuccessGreen
                        )
                        AccountingLineRow(
                            label = "  Kas Masuk Lain-lain",
                            amount = summary.kasMasukLain,
                            valueColor = SuccessGreen,
                            zebra = true
                        )
                        AccountingTotalRow("  Total Pendapatan", totalRevenue, PrimaryBlue)

                        AccountingGroupRow("B. PENGELUARAN")
                        AccountingLineRow(
                            label = "  Pengeluaran / Kas Keluar",
                            amount = -summary.kasKeluar,
                            valueColor = DangerRed
                        )
                        AccountingTotalRow("  Total Pengeluaran", -summary.kasKeluar, DangerRed)

                        AccountingTotalRow(
                            label = "C. SALDO BERSIH / LABA BERSIH",
                            amount = summary.labaBersih,
                            accentColor = if (summary.labaBersih >= 0) PrimaryBlue else DangerRed,
                            prominent = true
                        )

                        AccountingGroupRow("D. POSISI KAS AKHIR")
                        AccountingLineRow(label = "  Saldo Tunai (Cash)", amount = summary.saldoTunai)
                        AccountingLineRow(label = "  Saldo Non-Tunai (QRIS/TF)", amount = summary.saldoNonTunai, zebra = true)
                        AccountingTotalRow(
                            label = "  TOTAL SALDO KAS",
                            amount = summary.totalSaldo,
                            accentColor = PrimaryBlue,
                            prominent = true
                        )
                    }
                }
            }

            // II. Sold Items Table (Nama Barang & Qty)
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.2.dp, SlateTextPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth().testTag("report_items_sold_table")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SlateSurfaceVariant)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "RINCIAN PENJUALAN & BARANG TERJUAL (${soldItemRows.size} baris)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                        }
                        HorizontalDivider(thickness = 1.5.dp, color = SlateTextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SlateBackground)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Nama Barang",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary,
                                modifier = Modifier.weight(0.50f)
                            )
                            Text(
                                text = "Qty",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.20f)
                            )
                            Text(
                                text = "Subtotal (Rp)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.30f)
                            )
                        }
                        HorizontalDivider(thickness = 1.5.dp, color = SlateTextPrimary)

                        if (soldItemRows.isEmpty()) {
                            Text(
                                text = "Belum ada barang terjual pada periode ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            soldItemRows.forEachIndexed { idx, row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 1) SlateBackground.copy(alpha = 0.65f) else PureWhite)
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(0.50f)) {
                                        Text(
                                            text = row.namaBarang,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = SlateTextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = row.tanggalWaktu,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextMuted
                                        )
                                    }
                                    Text(
                                        text = "${Formatters.number(row.qty.toLong())} ${row.satuan}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = SlateTextSecondary,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.20f)
                                    )
                                    Text(
                                        text = Formatters.number(row.subtotal),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SlateTextPrimary,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.30f)
                                    )
                                }
                                HorizontalDivider(thickness = 0.6.dp, color = SlateBorder)
                            }
                            HorizontalDivider(thickness = 1.5.dp, color = SlateTextPrimary)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PrimaryBlueContainer.copy(alpha = 0.55f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TOTAL TERJUAL",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    modifier = Modifier.weight(0.50f)
                                )
                                Text(
                                    text = Formatters.number(totalQtySold.toLong()),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.20f)
                                )
                                Text(
                                    text = Formatters.number(totalItemSales),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.30f)
                                )
                            }
                        }
                    }
                }
            }

            // III. Other Cash Flows Table
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.2.dp, SlateTextPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SlateSurfaceVariant)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "RINCIAN ARUS KAS LAIN (${filteredCashFlows.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SlateTextPrimary
                            )
                        }
                        HorizontalDivider(thickness = 1.5.dp, color = SlateTextPrimary)
                        AccountingTableHeaderRow(left = "Tanggal & Keterangan", right = "Nominal (Rp)")
                        HorizontalDivider(thickness = 1.5.dp, color = SlateTextPrimary)

                        if (filteredCashFlows.isEmpty()) {
                            Text(
                                "Tidak ada catatan arus kas lain pada periode ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextMuted,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            var netCash = 0L
                            filteredCashFlows.forEachIndexed { idx, kas ->
                                val isMasuk = kas.jenisTransaksi.equals("Masuk", true)
                                val signed = if (isMasuk) kas.nominal else -kas.nominal
                                netCash += signed
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 1) SlateBackground.copy(alpha = 0.65f) else PureWhite)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(0.65f)) {
                                        Text(kas.keterangan, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${kas.tanggal} ${kas.waktu} • ${kas.metode} • ${kas.inputOleh}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextMuted
                                        )
                                    }
                                    Text(
                                        text = Formatters.number(signed),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isMasuk) SuccessGreen else DangerRed,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.35f)
                                    )
                                }
                                HorizontalDivider(thickness = 0.6.dp, color = SlateBorder)
                            }
                            AccountingTotalRow(
                                label = "NETTO ARUS KAS LAIN",
                                amount = netCash,
                                accentColor = if (netCash >= 0) SuccessGreen else DangerRed,
                                prominent = true
                            )
                        }
                    }
                }
            }
        }
    }

    if (dateTarget != null) {
        val state = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                            if (dateTarget == "start") startDate = dateStr else endDate = dateStr
                        }
                        dateTarget = null
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { dateTarget = null }) { Text("Batal") }
            }
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun AccountingTableHeaderRow(left: String, right: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateBackground)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = left,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SlateTextPrimary,
            modifier = Modifier.weight(0.65f)
        )
        Text(
            text = right,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SlateTextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.35f)
        )
    }
}

@Composable
private fun AccountingGroupRow(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SlateSurfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SlateTextPrimary
        )
    }
    HorizontalDivider(thickness = 0.6.dp, color = SlateBorder)
}

@Composable
private fun AccountingLineRow(
    label: String,
    amount: Long,
    valueColor: Color = SlateTextPrimary,
    zebra: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (zebra) SlateBackground.copy(alpha = 0.65f) else PureWhite)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextSecondary,
            modifier = Modifier.weight(0.65f)
        )
        Text(
            text = Formatters.number(amount),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.35f)
        )
    }
    HorizontalDivider(thickness = 0.6.dp, color = SlateBorder)
}

@Composable
private fun AccountingTotalRow(
    label: String,
    amount: Long,
    accentColor: Color,
    prominent: Boolean = false
) {
    HorizontalDivider(thickness = if (prominent) 1.5.dp else 1.dp, color = SlateTextPrimary)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (prominent) PrimaryBlueContainer.copy(alpha = 0.55f) else SlateSurfaceVariant.copy(alpha = 0.85f))
            .padding(horizontal = 12.dp, vertical = if (prominent) 10.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (prominent) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = SlateTextPrimary,
            modifier = Modifier.weight(0.65f)
        )
        Text(
            text = Formatters.number(amount),
            style = if (prominent) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.35f)
        )
    }
    HorizontalDivider(thickness = if (prominent) 1.5.dp else 1.dp, color = SlateTextPrimary)
}

private fun shiftYearMonth(ym: String, deltaMonths: Int): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance().apply {
            time = sdf.parse(ym) ?: Date()
            add(Calendar.MONTH, deltaMonths)
        }
        sdf.format(cal.time)
    } catch (_: Exception) {
        ym
    }
}

private fun formatMonthLabel(ym: String): String {
    return try {
        val inFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val outFmt = SimpleDateFormat("MMMM yyyy", Locale.Builder().setLanguage("id").setRegion("ID").build())
        outFmt.format(inFmt.parse(ym) ?: Date())
    } catch (_: Exception) {
        ym
    }
}
