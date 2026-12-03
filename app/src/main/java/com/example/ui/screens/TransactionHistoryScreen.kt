package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.TransactionRecord
import com.example.ui.components.EditCashFlowDialog
import com.example.ui.components.EditTransactionDialog
import com.example.ui.components.ReceiptPreviewDialog
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class HistoryFilterMode { SEMUA, TANGGAL_SPESIFIK, RENTANG_TANGGAL }

enum class HistoryTypeFilter(val label: String) {
    SEMUA("Semua"),
    PENJUALAN("Penjualan"),
    KAS_MASUK("Kas Masuk"),
    KAS_KELUAR("Kas Keluar")
}

sealed interface HistoryEntry {
    val uniqueKey: String
    val rawId: String
    val tanggal: String
    val waktu: String

    data class Sale(val transaction: TransactionRecord) : HistoryEntry {
        override val uniqueKey: String = "TRX:${transaction.idTransaksi}"
        override val rawId: String = transaction.idTransaksi
        override val tanggal: String = transaction.tanggal
        override val waktu: String = transaction.waktu
    }

    data class CashFlow(val cashFlow: CashFlowRecord) : HistoryEntry {
        override val uniqueKey: String = "KAS:${cashFlow.idKas}"
        override val rawId: String = cashFlow.idKas
        override val tanggal: String = cashFlow.tanggal
        override val waktu: String = cashFlow.waktu
    }
}

object TransactionHistoryHelper {
    fun buildCombinedHistory(
        transactions: List<TransactionRecord>,
        cashFlows: List<CashFlowRecord>,
        filterMode: HistoryFilterMode,
        typeFilter: HistoryTypeFilter,
        specificDate: String,
        startDate: String,
        endDate: String
    ): List<HistoryEntry> {
        fun matchesDate(tanggal: String): Boolean = when (filterMode) {
            HistoryFilterMode.SEMUA -> true
            HistoryFilterMode.TANGGAL_SPESIFIK -> tanggal == specificDate
            HistoryFilterMode.RENTANG_TANGGAL -> tanggal in startDate..endDate
        }

        val sales = if (typeFilter == HistoryTypeFilter.SEMUA || typeFilter == HistoryTypeFilter.PENJUALAN) {
            transactions.filter {
                val isCompleted = it.status.equals("Selesai", true) || it.status.equals("Lunas", true)
                isCompleted && matchesDate(it.tanggal)
            }.map { HistoryEntry.Sale(it) }
        } else {
            emptyList()
        }

        val flows = when (typeFilter) {
            HistoryTypeFilter.SEMUA -> cashFlows.filter { matchesDate(it.tanggal) }
            HistoryTypeFilter.KAS_MASUK -> cashFlows.filter {
                it.jenisTransaksi.equals("Masuk", true) && matchesDate(it.tanggal)
            }
            HistoryTypeFilter.KAS_KELUAR -> cashFlows.filter {
                it.jenisTransaksi.equals("Keluar", true) && matchesDate(it.tanggal)
            }
            HistoryTypeFilter.PENJUALAN -> emptyList()
        }.map { HistoryEntry.CashFlow(it) }

        return (sales + flows).sortedWith(
            compareByDescending<HistoryEntry> { it.tanggal }
                .thenByDescending { it.waktu }
                .thenByDescending { it.rawId }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionHistoryScreen(viewModel: KasirViewModel) {
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val cashFlows by viewModel.cashFlows.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val isOwner = currentUser?.isOwner == true

    var filterMode by remember { mutableStateOf(HistoryFilterMode.SEMUA) }
    var typeFilter by remember { mutableStateOf(HistoryTypeFilter.SEMUA) }
    var specificDate by remember { mutableStateOf(Formatters.todayDate()) }
    var startDate by remember { mutableStateOf(Formatters.todayDate()) }
    var endDate by remember { mutableStateOf(Formatters.todayDate()) }
    var activeDateTarget by remember { mutableStateOf<String?>(null) } // "specific", "start", "end"
    var selectedReceipt by remember { mutableStateOf<TransactionRecord?>(null) }

    // Owner-only selection & edit/delete state (keys prefixed with TRX: or KAS:)
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingTransaction by remember { mutableStateOf<TransactionRecord?>(null) }
    var editingCashFlow by remember { mutableStateOf<CashFlowRecord?>(null) }
    var deletingSingleEntry by remember { mutableStateOf<HistoryEntry?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    // Entries filtered by date (for summary totals) and by date+type (for list)
    val periodEntries = remember(transactions, cashFlows, filterMode, specificDate, startDate, endDate) {
        TransactionHistoryHelper.buildCombinedHistory(
            transactions = transactions,
            cashFlows = cashFlows,
            filterMode = filterMode,
            typeFilter = HistoryTypeFilter.SEMUA,
            specificDate = specificDate,
            startDate = startDate,
            endDate = endDate
        )
    }

    val filteredEntries = remember(transactions, cashFlows, filterMode, typeFilter, specificDate, startDate, endDate) {
        TransactionHistoryHelper.buildCombinedHistory(
            transactions = transactions,
            cashFlows = cashFlows,
            filterMode = filterMode,
            typeFilter = typeFilter,
            specificDate = specificDate,
            startDate = startDate,
            endDate = endDate
        )
    }

    val totalPenjualan = remember(periodEntries) {
        periodEntries.filterIsInstance<HistoryEntry.Sale>().sumOf { it.transaction.totalHarga }
    }
    val totalKasMasuk = remember(periodEntries) {
        periodEntries.filterIsInstance<HistoryEntry.CashFlow>()
            .filter { it.cashFlow.jenisTransaksi.equals("Masuk", true) }
            .sumOf { it.cashFlow.nominal }
    }
    val totalKasKeluar = remember(periodEntries) {
        periodEntries.filterIsInstance<HistoryEntry.CashFlow>()
            .filter { it.cashFlow.jenisTransaksi.equals("Keluar", true) }
            .sumOf { it.cashFlow.nominal }
    }

    val visibleKeys = remember(filteredEntries) { filteredEntries.map { it.uniqueKey }.toSet() }
    val selectedVisibleCount = remember(selectedKeys, visibleKeys) {
        selectedKeys.count { it in visibleKeys }
    }
    val isAllSelected = visibleKeys.isNotEmpty() && visibleKeys.all { it in selectedKeys }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
    ) {
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterMode == HistoryFilterMode.SEMUA,
                        onClick = { filterMode = HistoryFilterMode.SEMUA },
                        label = { Text("Semua") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = PureWhite
                        )
                    )
                    FilterChip(
                        selected = filterMode == HistoryFilterMode.TANGGAL_SPESIFIK,
                        onClick = { filterMode = HistoryFilterMode.TANGGAL_SPESIFIK },
                        label = { Text("Tanggal") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = PureWhite
                        )
                    )
                    FilterChip(
                        selected = filterMode == HistoryFilterMode.RENTANG_TANGGAL,
                        onClick = { filterMode = HistoryFilterMode.RENTANG_TANGGAL },
                        label = { Text("Rentang Tanggal") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = PureWhite
                        )
                    )
                }

                // Category filter: Penjualan + Kas Masuk + Kas Keluar
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryTypeFilter.entries.forEach { option ->
                        val chipColor = when (option) {
                            HistoryTypeFilter.KAS_MASUK -> SuccessGreen
                            HistoryTypeFilter.KAS_KELUAR -> DangerRed
                            else -> PrimaryBlue
                        }
                        FilterChip(
                            selected = typeFilter == option,
                            onClick = { typeFilter = option },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("history_type_${option.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipColor.copy(alpha = 0.14f),
                                selectedLabelColor = chipColor
                            )
                        )
                    }
                }

                when (filterMode) {
                    HistoryFilterMode.TANGGAL_SPESIFIK -> {
                        OutlinedButton(
                            onClick = { activeDateTarget = "specific" },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Tanggal: ${Formatters.formatDateDisplay(specificDate)}")
                        }
                    }
                    HistoryFilterMode.RENTANG_TANGGAL -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { activeDateTarget = "start" },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Dari: $startDate", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { activeDateTarget = "end" },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Sampai: $endDate", maxLines = 1)
                            }
                        }
                    }
                    HistoryFilterMode.SEMUA -> Unit
                }

                // Summary Card (Penjualan + Kas Masuk + Kas Keluar)
                Surface(
                    color = PrimaryBlueContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Total Penjualan Periode", style = MaterialTheme.typography.labelMedium, color = PrimaryBlue)
                                Text(
                                    text = Formatters.rupiah(totalPenjualan),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue,
                                    modifier = Modifier.testTag("history_total_omzet")
                                )
                            }
                            Surface(
                                color = PureWhite,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "${filteredEntries.size} Riwayat",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SlateTextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = PrimaryBlue.copy(alpha = 0.16f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Kas Masuk", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = "+ ${Formatters.rupiah(totalKasMasuk)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen,
                                    modifier = Modifier.testTag("history_total_kas_masuk")
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Kas Keluar", style = MaterialTheme.typography.labelSmall, color = SlateTextSecondary)
                                Text(
                                    text = "- ${Formatters.rupiah(totalKasKeluar)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = DangerRed,
                                    modifier = Modifier.testTag("history_total_kas_keluar")
                                )
                            }
                        }
                    }
                }

                // Owner-only Select All + Bulk Delete Bar
                if (isOwner && filteredEntries.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable {
                                    selectedKeys = if (isAllSelected) selectedKeys - visibleKeys else selectedKeys + visibleKeys
                                }
                                .testTag("history_select_all_row")
                        ) {
                            Checkbox(
                                checked = isAllSelected,
                                onCheckedChange = { checked ->
                                    selectedKeys = if (checked) selectedKeys + visibleKeys else selectedKeys - visibleKeys
                                },
                                modifier = Modifier.testTag("history_select_all_checkbox")
                            )
                            Text(
                                text = "Pilih Semua (${filteredEntries.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = SlateTextPrimary
                            )
                        }
                        if (selectedVisibleCount > 0) {
                            Button(
                                onClick = { showBulkDeleteConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("history_bulk_delete_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus ($selectedVisibleCount)")
                            }
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredEntries.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada riwayat transaksi atau arus kas pada periode ini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextMuted,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(filteredEntries, key = { it.uniqueKey }) { entry ->
                    val isSelected = entry.uniqueKey in selectedKeys
                    when (entry) {
                        is HistoryEntry.Sale -> {
                            val trx = entry.transaction
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = BorderStroke(
                                    width = if (isOwner && isSelected) 2.dp else 1.dp,
                                    color = if (isOwner && isSelected) PrimaryBlue else SlateBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedReceipt = trx }
                                    .testTag("history_item_${trx.idTransaksi}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isOwner) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                selectedKeys = if (checked) {
                                                    selectedKeys + entry.uniqueKey
                                                } else {
                                                    selectedKeys - entry.uniqueKey
                                                }
                                            },
                                            modifier = Modifier.testTag("history_checkbox_${trx.idTransaksi}")
                                        )
                                    } else {
                                        Surface(
                                            color = SuccessGreenContainer,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Receipt,
                                                contentDescription = "Penjualan",
                                                tint = SuccessGreen,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        val customerLabel = trx.parseCustomerName()
                                        Text(
                                            text = if (customerLabel.isNotBlank()) "$customerLabel • ${trx.idTransaksi.takeLast(8)}" else trx.idTransaksi,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = SlateTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${trx.tanggal} ${trx.waktu} • Kasir: ${trx.kasir}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextSecondary
                                        )
                                        Text(
                                            text = "Penjualan • ${trx.metodePesanan} • ${trx.metodeBayar}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SlateTextMuted
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = Formatters.rupiah(trx.totalHarga),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SuccessGreen
                                        )
                                        if (isOwner) {
                                            Row {
                                                IconButton(
                                                    onClick = { editingTransaction = trx },
                                                    modifier = Modifier.size(36.dp).testTag("history_edit_${trx.idTransaksi}")
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit Transaksi", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = { deletingSingleEntry = entry },
                                                    modifier = Modifier.size(36.dp).testTag("history_delete_${trx.idTransaksi}")
                                                ) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Transaksi", tint = DangerRed, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        is HistoryEntry.CashFlow -> {
                            val kas = entry.cashFlow
                            val isMasuk = kas.jenisTransaksi.equals("Masuk", ignoreCase = true)
                            val accentColor = if (isMasuk) SuccessGreen else DangerRed
                            val badgeBg = if (isMasuk) SuccessGreenContainer else DangerRedContainer
                            val amountPrefix = if (isMasuk) "+ " else "- "

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = BorderStroke(
                                    width = if (isOwner && isSelected) 2.dp else 1.dp,
                                    color = if (isOwner && isSelected) PrimaryBlue else SlateBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("history_item_${kas.idKas}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isOwner) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                selectedKeys = if (checked) {
                                                    selectedKeys + entry.uniqueKey
                                                } else {
                                                    selectedKeys - entry.uniqueKey
                                                }
                                            },
                                            modifier = Modifier.testTag("history_checkbox_${kas.idKas}")
                                        )
                                    }
                                    Surface(
                                        color = badgeBg,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isMasuk) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                            contentDescription = if (isMasuk) "Kas Masuk" else "Kas Keluar",
                                            tint = accentColor,
                                            modifier = Modifier.padding(9.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                color = badgeBg,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = if (isMasuk) "Kas Masuk" else "Kas Keluar",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accentColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = kas.metode,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SlateTextMuted
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = kas.keterangan.ifBlank { "Arus Kas (${kas.jenisTransaksi})" },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = SlateTextPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${kas.tanggal} ${kas.waktu} • Oleh: ${kas.inputOleh}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextSecondary
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "$amountPrefix${Formatters.rupiah(kas.nominal)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor
                                        )
                                        if (isOwner) {
                                            Row {
                                                IconButton(
                                                    onClick = { editingCashFlow = kas },
                                                    modifier = Modifier.size(36.dp).testTag("history_edit_${kas.idKas}")
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit Catatan Kas", tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = { deletingSingleEntry = entry },
                                                    modifier = Modifier.size(36.dp).testTag("history_delete_${kas.idKas}")
                                                ) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Catatan Kas", tint = DangerRed, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeDateTarget != null) {
        val state = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { activeDateTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val formatted = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                            when (activeDateTarget) {
                                "specific" -> specificDate = formatted
                                "start" -> startDate = formatted
                                "end" -> endDate = formatted
                            }
                        }
                        activeDateTarget = null
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { activeDateTarget = null }) { Text("Batal") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (editingTransaction != null && isOwner) {
        EditTransactionDialog(
            transaction = editingTransaction!!,
            onDismiss = { editingTransaction = null },
            onSave = { updated ->
                viewModel.updateTransactionOwnerOnly(updated) {
                    editingTransaction = null
                }
            }
        )
    }

    if (editingCashFlow != null && isOwner) {
        EditCashFlowDialog(
            cashFlow = editingCashFlow!!,
            onDismiss = { editingCashFlow = null },
            onSave = { updated ->
                viewModel.updateCashFlowOwnerOnly(updated) {
                    editingCashFlow = null
                }
            }
        )
    }

    if (deletingSingleEntry != null && isOwner) {
        val target = deletingSingleEntry!!
        val (titleText, bodyText) = when (target) {
            is HistoryEntry.Sale -> "Hapus Transaksi?" to
                "Transaksi '${target.transaction.idTransaksi}' sebesar ${Formatters.rupiah(target.transaction.totalHarga)} akan dihapus permanen."
            is HistoryEntry.CashFlow -> "Hapus Catatan Kas?" to
                "Catatan Kas ${target.cashFlow.jenisTransaksi} '${target.cashFlow.keterangan}' sebesar ${Formatters.rupiah(target.cashFlow.nominal)} akan dihapus permanen."
        }
        AlertDialog(
            onDismissRequest = { deletingSingleEntry = null },
            title = { Text(titleText) },
            text = { Text(bodyText) },
            confirmButton = {
                Button(
                    onClick = {
                        val trxIds = if (target is HistoryEntry.Sale) setOf(target.rawId) else emptySet()
                        val kasIds = if (target is HistoryEntry.CashFlow) setOf(target.rawId) else emptySet()
                        viewModel.deleteHistoryEntriesOwnerOnly(trxIds, kasIds) {
                            selectedKeys = selectedKeys - target.uniqueKey
                            deletingSingleEntry = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingSingleEntry = null }) { Text("Batal") }
            }
        )
    }

    if (showBulkDeleteConfirm && isOwner) {
        val visibleSelected = selectedKeys.filter { it in visibleKeys }
        val trxIds = visibleSelected.filter { it.startsWith("TRX:") }.map { it.removePrefix("TRX:") }.toSet()
        val kasIds = visibleSelected.filter { it.startsWith("KAS:") }.map { it.removePrefix("KAS:") }.toSet()
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Hapus ${visibleSelected.size} Riwayat?") },
            text = { Text("${visibleSelected.size} item riwayat (transaksi/arus kas) yang dipilih akan dihapus permanen secara lokal dan otomatis disinkronkan ke Google Sheets.") },
            confirmButton = {
                Button(
                    onClick = {
                        showBulkDeleteConfirm = false
                        viewModel.deleteHistoryEntriesOwnerOnly(trxIds, kasIds) {
                            selectedKeys = selectedKeys - visibleSelected.toSet()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("history_confirm_bulk_delete")
                ) { Text("Hapus Semua Terpilih") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }

    if (selectedReceipt != null) {
        ReceiptPreviewDialog(
            transaction = selectedReceipt!!,
            settings = storeSettings,
            onDismiss = { selectedReceipt = null },
            onPrintClick = { viewModel.printTransactionReceipt(selectedReceipt!!) }
        )
    }
}
