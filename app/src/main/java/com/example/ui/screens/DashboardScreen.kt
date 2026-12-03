package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.CashFlowRecord
import com.example.domain.model.TransactionRecord
import com.example.domain.model.UserAccount
import com.example.ui.components.CashFlowBottomSheet
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedContainer
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PrimaryBlueDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class SaldoBreakdownType(val title: String) {
    TOTAL("Rekap Total Saldo per Role"),
    TUNAI("Rekap Uang Tunai (Cash) per Role"),
    NON_TUNAI("Rekap Non-Tunai (QRIS/TF) per Role")
}

private data class RoleBreakdownRow(
    val displayName: String,
    val roleLabel: String,
    val salesTunai: Long,
    val salesNonTunai: Long,
    val cashInTunai: Long,
    val cashInNonTunai: Long,
    val cashOutTunai: Long,
    val cashOutNonTunai: Long,
    val trxCount: Int
) {
    val netTunai: Long get() = salesTunai + cashInTunai - cashOutTunai
    val netNonTunai: Long get() = salesNonTunai + cashInNonTunai - cashOutNonTunai
    val netTotal: Long get() = netTunai + netNonTunai
}

private enum class ChartPeriodMode(val label: String) {
    DAILY_7("7 Hari"),
    MONTHLY_6("6 Bulan")
}

private data class TrendPoint(
    val key: String,
    val label: String,
    val salesAmount: Long,
    val expenseAmount: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: KasirViewModel,
    onOpenPos: () -> Unit,
    onOpenProducts: () -> Unit,
    onOpenPendingOrders: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAiProduct: () -> Unit = {},
    onOpenWarehouse: () -> Unit = {}
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val summary by viewModel.financialSummary.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val cashFlows by viewModel.cashFlows.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val warehouseSummary by viewModel.warehouseSummary.collectAsStateWithLifecycle()

    val pendingCount = remember(transactions) {
        transactions.count {
            it.status.equals("Pending", true) || it.status.equals("Hutang", true)
        }
    }

    var cashFlowInitialType by remember { mutableStateOf<String?>(null) }
    var showResetDemoDialog by remember { mutableStateOf(false) }
    var activeBreakdownType by remember { mutableStateOf<SaldoBreakdownType?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (session.isDemoMode) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = WarningAmberContainer),
                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Science, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Mode Demo Full Akses",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = WarningAmber
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Semua fitur terbuka tanpa batas • Data tersimpan lokal & terhapus otomatis saat keluar aplikasi",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextPrimary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { showResetDemoDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DangerRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("dashboard_reset_demo_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset Demo", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Kartu Ringkasan Saldo (Klik untuk Rekapitulasi per Role)
        Card(
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { activeBreakdownType = SaldoBreakdownType.TOTAL }
                .testTag("dashboard_total_saldo_card")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(PrimaryBlue, PrimaryBlueDark)
                        )
                    )
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = PureWhite.copy(alpha = 0.9f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Total Saldo Utama",
                                style = MaterialTheme.typography.titleMedium,
                                color = PureWhite.copy(alpha = 0.9f)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = PureWhite.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.TouchApp,
                                        contentDescription = null,
                                        tint = PureWhite,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Rincian Role",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PureWhite
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.syncDatabase() },
                                modifier = Modifier.testTag("dashboard_sync_button")
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Sinkronkan Database",
                                    tint = PureWhite
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = Formatters.rupiah(summary.totalSaldo),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        modifier = Modifier.testTag("dashboard_total_saldo")
                    )

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SaldoSubBox(
                            icon = Icons.Default.Payments,
                            label = "Uang Tunai (Cash)",
                            amount = Formatters.rupiah(summary.saldoTunai),
                            onClick = { activeBreakdownType = SaldoBreakdownType.TUNAI },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_tunai_card")
                        )
                        SaldoSubBox(
                            icon = Icons.Default.CreditCard,
                            label = "Non-Tunai (QRIS/TF)",
                            amount = Formatters.rupiah(summary.saldoNonTunai),
                            onClick = { activeBreakdownType = SaldoBreakdownType.NON_TUNAI },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_nontunai_card")
                        )
                    }
                }
            }
        }

        // Action Row: Pemasukan (Kas Masuk) & Pengeluaran (Kas Keluar) terpisah
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { cashFlowInitialType = "Masuk" },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("dashboard_cash_in_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kas Masuk", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }

            Button(
                onClick = { cashFlowInitialType = "Keluar" },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("dashboard_cash_out_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Kas Keluar", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }
        }

        // Quick Access Header
        Text(
            text = "Menu Akses Cepat",
            style = MaterialTheme.typography.titleLarge,
            color = SlateTextPrimary
        )

        // 2x2 Thumbnail Grid berlogo
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickAccessTile(
                    title = "Kasir (POS)",
                    subtitle = "Mulai transaksi penjualan",
                    icon = Icons.Default.PointOfSale,
                    iconBg = PrimaryBlueContainer,
                    iconTint = PrimaryBlue,
                    badgeText = null,
                    testTag = "tile_kasir_pos",
                    onClick = onOpenPos,
                    modifier = Modifier.weight(1f)
                )
                QuickAccessTile(
                    title = "Manajemen Produk",
                    subtitle = "${products.size} produk tersimpan",
                    icon = Icons.Default.Inventory2,
                    iconBg = SuccessGreenContainer,
                    iconTint = SuccessGreen,
                    badgeText = null,
                    testTag = "tile_manajemen_produk",
                    onClick = onOpenProducts,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickAccessTile(
                    title = "Daftar Pesanan",
                    subtitle = "Open bill & hutang",
                    icon = Icons.Default.ReceiptLong,
                    iconBg = WarningAmberContainer,
                    iconTint = WarningAmber,
                    badgeText = if (pendingCount > 0) "$pendingCount" else null,
                    testTag = "tile_daftar_pesanan",
                    onClick = onOpenPendingOrders,
                    modifier = Modifier.weight(1f)
                )
                QuickAccessTile(
                    title = "Riwayat Transaksi",
                    subtitle = "${summary.totalTransaksiSelesai} transaksi selesai",
                    icon = Icons.Default.History,
                    iconBg = Color(0xFFE0E7FF),
                    iconTint = Color(0xFF4338CA),
                    badgeText = null,
                    testTag = "tile_riwayat_transaksi",
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                QuickAccessTile(
                    title = "AI Produk",
                    subtitle = "Buat produk & foto AI",
                    icon = Icons.Default.AutoAwesome,
                    iconBg = Color(0xFFF3E8FF),
                    iconTint = Color(0xFF7E22CE),
                    badgeText = "AI",
                    testTag = "tile_ai_produk",
                    onClick = onOpenAiProduct,
                    modifier = Modifier.weight(1f)
                )
                val criticalCount = warehouseSummary.outOfStockCount + warehouseSummary.lowStockCount
                QuickAccessTile(
                    title = "Gudang",
                    subtitle = "${warehouseSummary.totalUnit} unit stok",
                    icon = Icons.Default.LocalShipping,
                    iconBg = Color(0xFFCCFBF1),
                    iconTint = Color(0xFF0F766E),
                    badgeText = if (criticalCount > 0) "$criticalCount" else null,
                    testTag = "tile_gudang",
                    onClick = onOpenWarehouse,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Aesthetic Responsive Sales & Expense Trend Chart at bottom of Dashboard
        SalesTrendChartCard(
            transactions = transactions,
            cashFlows = cashFlows
        )
    }

    if (activeBreakdownType != null) {
        val breakdownRows = remember(users, transactions, cashFlows) {
            computeRoleBreakdowns(users, transactions, cashFlows)
        }
        RoleBreakdownBottomSheet(
            type = activeBreakdownType!!,
            rows = breakdownRows,
            onDismiss = { activeBreakdownType = null }
        )
    }

    if (cashFlowInitialType != null) {
        CashFlowBottomSheet(
            initialType = cashFlowInitialType!!,
            onDismiss = { cashFlowInitialType = null },
            onSave = { metode, nominal, jenis, tanggal, waktu, keterangan ->
                viewModel.addCashFlow(metode, nominal, jenis, tanggal, waktu, keterangan) {
                    cashFlowInitialType = null
                }
            }
        )
    }

    if (showResetDemoDialog) {
        AlertDialog(
            onDismissRequest = { showResetDemoDialog = false },
            icon = { Icon(Icons.Default.Science, contentDescription = null, tint = WarningAmber) },
            title = { Text("Reset Mode Demo?") },
            text = {
                Text("Semua data produk, kategori, transaksi, pelanggan, dan arus kas demo akan dikembalikan ke 0.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDemoDialog = false
                        viewModel.resetDemo()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Reset Sekarang") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDemoDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun SaldoSubBox(
    icon: ImageVector,
    label: String,
    amount: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = PureWhite.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.9f))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = amount,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PureWhite
            )
        }
    }
}

@Composable
private fun QuickAccessTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    badgeText: String?,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SlateBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = iconBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(26.dp))
                    }
                }
                if (badgeText != null) {
                    Badge(containerColor = DangerRed, contentColor = PureWhite) {
                        Text(badgeText, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = SlateTextPrimary,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = SlateTextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SalesTrendChartCard(
    transactions: List<TransactionRecord>,
    cashFlows: List<CashFlowRecord>
) {
    var periodMode by remember { mutableStateOf(ChartPeriodMode.DAILY_7) }
    val points = remember(transactions, cashFlows, periodMode) {
        buildTrendPoints(transactions, cashFlows, periodMode)
    }
    var selectedIdx by remember(points) { mutableIntStateOf((points.size - 1).coerceAtLeast(0)) }

    val maxAmount = remember(points) {
        points.maxOfOrNull { maxOf(it.salesAmount, it.expenseAmount) }?.coerceAtLeast(1L) ?: 1L
    }
    val totalSalesPeriod = remember(points) { points.sumOf { it.salesAmount } }
    val totalExpensePeriod = remember(points) { points.sumOf { it.expenseAmount } }
    val selectedPoint = points.getOrNull(selectedIdx)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SlateBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_trend_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.BarChart, contentDescription = null, tint = PrimaryBlue)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Grafik Tren Penjualan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = if (periodMode == ChartPeriodMode.DAILY_7) "7 Hari Terakhir" else "6 Bulan Terakhir",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChartPeriodMode.entries.forEach { mode ->
                        FilterChip(
                            selected = periodMode == mode,
                            onClick = { periodMode = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlue,
                                selectedLabelColor = PureWhite
                            ),
                            modifier = Modifier.testTag("chart_period_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Highlight selected bar / point
            if (selectedPoint != null) {
                Surface(
                    color = SlateBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Periode ${selectedPoint.label}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Masuk: ${Formatters.rupiah(selectedPoint.salesAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            Text(
                                text = "Keluar: ${Formatters.rupiah(selectedPoint.expenseAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = DangerRed
                            )
                        }
                    }
                }
            }

            // Responsive Canvas Chart (Bars + Smooth Trend Line + Area Gradient)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                if (points.isNotEmpty() && size.width > 0) {
                                    val slotW = size.width.toFloat() / points.size
                                    val idx = (offset.x / slotW).toInt().coerceIn(0, points.lastIndex)
                                    selectedIdx = idx
                                }
                            }
                        }
                ) {
                    val leftPad = 8.dp.toPx()
                    val rightPad = 8.dp.toPx()
                    val topPad = 14.dp.toPx()
                    val bottomPad = 10.dp.toPx()
                    val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                    // Subtle horizontal dashed gridlines
                    val gridPaintColor = Color(0xFFE2E8F0)
                    for (g in 0..3) {
                        val gy = topPad + chartH * (g / 3f)
                        drawLine(
                            color = gridPaintColor,
                            start = Offset(leftPad, gy),
                            end = Offset(leftPad + chartW, gy),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                    }

                    if (points.isEmpty()) return@Canvas

                    val slotW = chartW / points.size
                    val barW = (slotW * 0.34f).coerceIn(10f, 34f)
                    val salesOffsets = mutableListOf<Offset>()

                    points.forEachIndexed { idx, pt ->
                        val cx = leftPad + slotW * idx + slotW / 2f
                        val salesRatio = (pt.salesAmount.toFloat() / maxAmount.toFloat()).coerceIn(0f, 1f)
                        val expenseRatio = (pt.expenseAmount.toFloat() / maxAmount.toFloat()).coerceIn(0f, 1f)

                        val salesH = (chartH * salesRatio).coerceAtLeast(if (pt.salesAmount > 0) 6f else 2f)
                        val expH = (chartH * expenseRatio).coerceAtLeast(if (pt.expenseAmount > 0) 6f else 0f)

                        val isSelected = idx == selectedIdx
                        if (isSelected) {
                            drawRoundRect(
                                color = PrimaryBlueContainer.copy(alpha = 0.45f),
                                topLeft = Offset(cx - slotW * 0.42f, topPad - 4f),
                                size = Size(slotW * 0.84f, chartH + 8f),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                        }

                        // Sales bar
                        val salesLeft = if (expH > 0f) cx - barW - 2f else cx - barW / 2f
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    PrimaryBlue,
                                    PrimaryBlue.copy(alpha = 0.72f)
                                )
                            ),
                            topLeft = Offset(salesLeft, topPad + chartH - salesH),
                            size = Size(barW, salesH),
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )

                        // Expense bar
                        if (expH > 0f) {
                            drawRoundRect(
                                color = DangerRed.copy(alpha = 0.82f),
                                topLeft = Offset(cx + 2f, topPad + chartH - expH),
                                size = Size(barW * 0.78f, expH),
                                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                            )
                        }

                        salesOffsets.add(Offset(cx, topPad + chartH - salesH))
                    }

                    // Trend line overlay across sales tops
                    if (salesOffsets.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(salesOffsets.first().x, salesOffsets.first().y)
                            for (i in 1 until salesOffsets.size) {
                                val prev = salesOffsets[i - 1]
                                val curr = salesOffsets[i]
                                val midX = (prev.x + curr.x) / 2f
                                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                            }
                        }
                        drawPath(
                            path = linePath,
                            color = SuccessGreen,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    salesOffsets.forEachIndexed { idx, pt ->
                        val active = idx == selectedIdx
                        drawCircle(
                            color = PureWhite,
                            radius = if (active) 5.5.dp.toPx() else 4.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = if (active) PrimaryBlueDark else SuccessGreen,
                            radius = if (active) 3.8.dp.toPx() else 2.6.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }

            // X-axis Labels row (tappable too)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                points.forEachIndexed { idx, pt ->
                    val isSelected = idx == selectedIdx
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) PrimaryBlue else SlateTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { selectedIdx = idx }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            HorizontalDivider(color = SlateBorder)

            // Legend + Period Totals
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartLegendItem(color = PrimaryBlue, label = "Penjualan (${Formatters.rupiah(totalSalesPeriod)})")
                    ChartLegendItem(color = DangerRed, label = "Keluar (${Formatters.rupiah(totalExpensePeriod)})")
                }
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateTextSecondary,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoleBreakdownBottomSheet(
    type: SaldoBreakdownType,
    rows: List<RoleBreakdownRow>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val grandTotal = remember(type, rows) {
        rows.sumOf { row ->
            when (type) {
                SaldoBreakdownType.TOTAL -> row.netTotal
                SaldoBreakdownType.TUNAI -> row.netTunai
                SaldoBreakdownType.NON_TUNAI -> row.netNonTunai
            }
        }
    }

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
                .navigationBarsPadding()
                .testTag("role_breakdown_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = type.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = SlateTextPrimary
            )
            Surface(
                color = PrimaryBlueContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Total Keseluruhan", style = MaterialTheme.typography.titleSmall, color = PrimaryBlue)
                    Text(
                        text = Formatters.rupiah(grandTotal),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue
                    )
                }
            }

            if (rows.isEmpty()) {
                Text(
                    text = "Belum ada transaksi atau catatan arus kas per role.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                rows.forEach { r ->
                    val nominal = when (type) {
                        SaldoBreakdownType.TOTAL -> r.netTotal
                        SaldoBreakdownType.TUNAI -> r.netTunai
                        SaldoBreakdownType.NON_TUNAI -> r.netNonTunai
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = SlateBackground),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Surface(
                                        color = PrimaryBlueContainer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(r.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "${r.roleLabel} • ${r.trxCount} transaksi selesai",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextSecondary
                                        )
                                    }
                                }
                                Text(
                                    text = Formatters.rupiah(nominal),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (nominal >= 0) PrimaryBlue else DangerRed
                                )
                            }

                            if (type == SaldoBreakdownType.TOTAL) {
                                HorizontalDivider(color = SlateBorder)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Tunai: ${Formatters.rupiah(r.netTunai)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SuccessGreen
                                    )
                                    Text(
                                        text = "Non-Tunai: ${Formatters.rupiah(r.netNonTunai)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Tutup")
            }
        }
    }
}

private fun computeRoleBreakdowns(
    users: List<UserAccount>,
    transactions: List<TransactionRecord>,
    cashFlows: List<CashFlowRecord>
): List<RoleBreakdownRow> {
    data class Acc(
        val displayName: String,
        val roleLabel: String,
        var salesTunai: Long = 0L,
        var salesNonTunai: Long = 0L,
        var cashInTunai: Long = 0L,
        var cashInNonTunai: Long = 0L,
        var cashOutTunai: Long = 0L,
        var cashOutNonTunai: Long = 0L,
        var trxCount: Int = 0
    )

    val byKey = linkedMapOf<String, Acc>()
    val kasirNumberByName = mutableMapOf<String, String>()
    var kasirIdx = 1
    users.forEach { u ->
        val roleTag = if (u.isOwner) {
            "Owner"
        } else {
            val tag = "Kasir $kasirIdx"
            kasirIdx++
            tag
        }
        kasirNumberByName[u.nama.trim().lowercase()] = roleTag
        byKey[u.nama.trim().lowercase()] = Acc(
            displayName = u.nama,
            roleLabel = roleTag
        )
    }

    fun getOrCreate(actorName: String): Acc {
        val clean = actorName.trim().ifBlank { "Kasir" }
        val key = clean.lowercase()
        return byKey.getOrPut(key) {
            val guessedRole = when {
                key.contains("owner") -> "Owner"
                else -> kasirNumberByName[key] ?: "Kasir"
            }
            Acc(displayName = clean, roleLabel = guessedRole)
        }
    }

    transactions
        .filter { it.status.equals("Selesai", true) || it.status.equals("Lunas", true) }
        .forEach { trx ->
            val acc = getOrCreate(trx.kasir)
            acc.trxCount += 1
            if (trx.metodeBayar.equals("Tunai", true)) {
                acc.salesTunai += trx.totalHarga
            } else {
                acc.salesNonTunai += trx.totalHarga
            }
        }

    cashFlows.forEach { cf ->
        val acc = getOrCreate(cf.inputOleh)
        val isMasuk = cf.jenisTransaksi.equals("Masuk", true)
        val isTunai = cf.metode.equals("Tunai", true)
        when {
            isMasuk && isTunai -> acc.cashInTunai += cf.nominal
            isMasuk && !isTunai -> acc.cashInNonTunai += cf.nominal
            !isMasuk && isTunai -> acc.cashOutTunai += cf.nominal
            else -> acc.cashOutNonTunai += cf.nominal
        }
    }

    return byKey.values
        .map {
            RoleBreakdownRow(
                displayName = it.displayName,
                roleLabel = it.roleLabel,
                salesTunai = it.salesTunai,
                salesNonTunai = it.salesNonTunai,
                cashInTunai = it.cashInTunai,
                cashInNonTunai = it.cashInNonTunai,
                cashOutTunai = it.cashOutTunai,
                cashOutNonTunai = it.cashOutNonTunai,
                trxCount = it.trxCount
            )
        }
        .sortedWith(compareByDescending<RoleBreakdownRow> { it.roleLabel == "Owner" }.thenByDescending { it.netTotal })
}

private fun buildTrendPoints(
    transactions: List<TransactionRecord>,
    cashFlows: List<CashFlowRecord>,
    mode: ChartPeriodMode
): List<TrendPoint> {
    val idLocale = Locale.Builder().setLanguage("id").setRegion("ID").build()
    val completed = transactions.filter {
        it.status.equals("Selesai", true) || it.status.equals("Lunas", true)
    }
    val expenses = cashFlows.filter { it.jenisTransaksi.equals("Keluar", true) }

    return if (mode == ChartPeriodMode.DAILY_7) {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val lblFmt = SimpleDateFormat("dd/MM", idLocale)
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        (0 until 7).map { offset ->
            val date = cal.time
            val key = keyFmt.format(date)
            val label = lblFmt.format(date)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val sales = completed.filter { it.tanggal == key }.sumOf { it.totalHarga }
            val exp = expenses.filter { it.tanggal == key }.sumOf { it.nominal }
            TrendPoint(key = key, label = label, salesAmount = sales, expenseAmount = exp)
        }
    } else {
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val lblFmt = SimpleDateFormat("MMM", idLocale)
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, -5)
        (0 until 6).map {
            val date = cal.time
            val key = keyFmt.format(date)
            val label = lblFmt.format(date)
            cal.add(Calendar.MONTH, 1)
            val sales = completed.filter { it.tanggal.startsWith(key) }.sumOf { it.totalHarga }
            val exp = expenses.filter { it.tanggal.startsWith(key) }.sumOf { it.nominal }
            TrendPoint(key = key, label = label, salesAmount = sales, expenseAmount = exp)
        }
    }
}

