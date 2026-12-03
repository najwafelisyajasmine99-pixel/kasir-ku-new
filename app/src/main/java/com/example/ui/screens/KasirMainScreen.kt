package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.CashFlowBottomSheet
import com.example.ui.components.SyncStatusPill
import com.example.ui.components.UserAvatar
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextMuted
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters
import kotlinx.coroutines.launch

private enum class KasirPage(val label: String) {
    POS("Kasir"),
    PRODUK("Produk"),
    RIWAYAT("Riwayat"),
    KAS("Arus Kas"),
    GUDANG("Gudang"),
    PELANGGAN("Pelanggan"),
    GENERATE_BARCODE("Generate Barcode / QR")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KasirMainScreen(
    viewModel: KasirViewModel,
    onLogout: () -> Unit,
    onExitDemoToSetup: () -> Unit = {}
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var selectedPage by remember { mutableStateOf(KasirPage.POS) }
    var isCheckoutOpen by remember { mutableStateOf(false) }
    var showResetDemoDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = drawerState.isOpen || isCheckoutOpen || selectedPage != KasirPage.POS) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            isCheckoutOpen -> isCheckoutOpen = false
            selectedPage != KasirPage.POS -> selectedPage = KasirPage.POS
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isCheckoutOpen,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = PureWhite,
                modifier = Modifier.width(290.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PrimaryBlueContainer.copy(alpha = 0.45f))
                        .statusBarsPadding()
                        .padding(20.dp)
                ) {
                    UserAvatar(
                        fotoUrl = currentUser?.fotoUrl.orEmpty(),
                        name = currentUser?.nama ?: "Kasir",
                        sizeDp = 56
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = currentUser?.nama ?: "Kasir",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = SlateTextPrimary
                    )
                    Text(
                        text = storeSettings.namaWarung,
                        style = MaterialTheme.typography.labelMedium,
                        color = PrimaryBlue
                    )
                }

                HorizontalDivider(color = SlateBorder)
                Spacer(Modifier.height(8.dp))

                val drawerItems = listOf(
                    Triple(KasirPage.POS, Icons.Default.PointOfSale, "kasir_drawer_pos"),
                    Triple(KasirPage.PRODUK, Icons.Default.Inventory2, "kasir_drawer_produk"),
                    Triple(KasirPage.RIWAYAT, Icons.Default.History, "kasir_drawer_riwayat"),
                    Triple(KasirPage.KAS, Icons.Default.AccountBalanceWallet, "kasir_drawer_kas"),
                    Triple(KasirPage.GUDANG, Icons.Default.LocalShipping, "kasir_drawer_gudang"),
                    Triple(KasirPage.PELANGGAN, Icons.Default.People, "kasir_drawer_pelanggan"),
                    Triple(KasirPage.GENERATE_BARCODE, Icons.Default.QrCode2, "kasir_drawer_generate_barcode")
                )

                drawerItems.forEach { (page, icon, tag) ->
                    NavigationDrawerItem(
                        label = { Text(page.label) },
                        selected = !isCheckoutOpen && selectedPage == page,
                        onClick = {
                            isCheckoutOpen = false
                            selectedPage = page
                            scope.launch { drawerState.close() }
                        },
                        icon = { Icon(icon, contentDescription = null) },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = PrimaryBlueContainer,
                            selectedIconColor = PrimaryBlue,
                            selectedTextColor = PrimaryBlue
                        ),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag(tag)
                    )
                }

                Spacer(Modifier.weight(1f))
                if (session.isDemoMode) {
                    HorizontalDivider(color = SlateBorder)
                    NavigationDrawerItem(
                        label = { Text("Reset Demo", color = WarningAmber, fontWeight = FontWeight.SemiBold) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            showResetDemoDialog = true
                        },
                        icon = { Icon(Icons.Default.Refresh, contentDescription = null, tint = WarningAmber) },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Keluar Demo (Setup)", color = SlateTextSecondary) },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            viewModel.exitDemoToSetup(onExitDemoToSetup)
                        },
                        icon = { Icon(Icons.Default.ExitToApp, contentDescription = null, tint = SlateTextSecondary) },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
                HorizontalDivider(color = SlateBorder)
                NavigationDrawerItem(
                    label = { Text("Logout", color = DangerRed) },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        viewModel.logout(onLogout)
                    },
                    icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = DangerRed) },
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    ) {
        Scaffold(
            containerColor = SlateBackground,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = PureWhite,
                        titleContentColor = SlateTextPrimary
                    ),
                    navigationIcon = {
                        if (isCheckoutOpen) {
                            IconButton(onClick = { isCheckoutOpen = false }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke Kasir")
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        if (drawerState.isOpen) drawerState.close() else drawerState.open()
                                    }
                                },
                                modifier = Modifier.testTag("kasir_hamburger_button")
                            ) {
                                Icon(Icons.Default.Menu, contentDescription = "Menu Kasir")
                            }
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = if (isCheckoutOpen) "Pembayaran" else selectedPage.label,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Kasir: ${currentUser?.nama ?: "Kasir"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextSecondary
                            )
                        }
                    },
                    actions = {
                        if (!session.isDemoMode) {
                            SyncStatusPill(
                                syncStatus = syncStatus,
                                pendingCount = pendingSyncCount,
                                onClick = { viewModel.syncDatabase() }
                            )
                        }
                        if (session.isDemoMode) {
                            IconButton(
                                onClick = { showResetDemoDialog = true },
                                modifier = Modifier.testTag("kasir_reset_demo_button")
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Reset Demo",
                                    tint = WarningAmber
                                )
                            }
                            IconButton(
                                onClick = { viewModel.exitDemoToSetup(onExitDemoToSetup) },
                                modifier = Modifier.testTag("kasir_exit_demo_button")
                            ) {
                                Icon(
                                    Icons.Default.ExitToApp,
                                    contentDescription = "Keluar Mode Demo",
                                    tint = SlateTextSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.logout(onLogout) },
                            modifier = Modifier.testTag("kasir_logout_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Logout",
                                tint = DangerRed
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!isCheckoutOpen) {
                    NavigationBar(containerColor = PureWhite) {
                        val items = listOf(
                            Triple(KasirPage.POS, Icons.Default.PointOfSale, "kasir_tab_pos"),
                            Triple(KasirPage.PRODUK, Icons.Default.Inventory2, "kasir_tab_produk"),
                            Triple(KasirPage.RIWAYAT, Icons.Default.History, "kasir_tab_riwayat"),
                            Triple(KasirPage.KAS, Icons.Default.AccountBalanceWallet, "kasir_tab_kas")
                        )
                        items.forEach { (tab, icon, tag) ->
                            NavigationBarItem(
                                selected = selectedPage == tab,
                                onClick = { selectedPage = tab },
                                icon = { Icon(icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PrimaryBlue,
                                    selectedTextColor = PrimaryBlue,
                                    indicatorColor = PrimaryBlueContainer
                                ),
                                modifier = Modifier.testTag(tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (session.isDemoMode) {
                    Surface(
                        color = WarningAmberContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Science, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Mode Demo Full Akses • Data terhapus saat keluar aplikasi",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SlateTextPrimary
                                )
                            }
                            TextButton(
                                onClick = { showResetDemoDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Reset Demo", color = DangerRed, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (isCheckoutOpen) {
                        CheckoutScreen(
                            viewModel = viewModel,
                            onBack = { isCheckoutOpen = false },
                            onOrderCompleted = { isCheckoutOpen = false }
                        )
                    } else {
                        when (selectedPage) {
                            KasirPage.POS -> PosScreen(
                                viewModel = viewModel,
                                onNavigateToCheckout = { isCheckoutOpen = true }
                            )
                            KasirPage.PRODUK -> ProductManagementScreen(
                                viewModel = viewModel,
                                readOnly = true
                            )
                            KasirPage.RIWAYAT -> TransactionHistoryScreen(viewModel = viewModel)
                            KasirPage.KAS -> KasirCashFlowScreen(viewModel = viewModel)
                            KasirPage.GUDANG -> WarehouseScreen(viewModel = viewModel)
                            KasirPage.PELANGGAN -> CustomerManagementScreen(viewModel = viewModel)
                            KasirPage.GENERATE_BARCODE -> BarcodeGeneratorScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    if (showResetDemoDialog) {
        AlertDialog(
            onDismissRequest = { showResetDemoDialog = false },
            icon = { Icon(Icons.Default.Science, contentDescription = null, tint = WarningAmber) },
            title = { Text("Reset Mode Demo?") },
            text = { Text("Semua produk, stok gudang, supplier, transaksi, dan kas lokal di Mode Demo akan dikembalikan ke 0.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDemoDialog = false
                        isCheckoutOpen = false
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
private fun KasirCashFlowScreen(viewModel: KasirViewModel) {
    val cashFlows by viewModel.cashFlows.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
    ) {
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Kas Masuk & Keluar", style = MaterialTheme.typography.titleMedium)
                    Text("Operasional harian kasir", style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                }
                Button(
                    onClick = { showSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    modifier = Modifier.height(48.dp).testTag("kasir_add_cashflow_button")
                ) {
                    Icon(Icons.Default.AddCard, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Catat Kas")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (cashFlows.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada riwayat kas masuk atau kas keluar.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextMuted,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(cashFlows, key = { it.idKas }) { kas ->
                    val isMasuk = kas.jenisTransaksi.equals("Masuk", true)
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(kas.keterangan, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${kas.tanggal} ${kas.waktu} • ${kas.metode} • ${kas.inputOleh}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                            Text(
                                text = "${if (isMasuk) "+" else "-"}${Formatters.rupiah(kas.nominal)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isMasuk) SuccessGreen else DangerRed
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSheet) {
        CashFlowBottomSheet(
            onDismiss = { showSheet = false },
            onSave = { metode, nominal, jenis, tanggal, waktu, keterangan ->
                viewModel.addCashFlow(metode, nominal, jenis, tanggal, waktu, keterangan) {
                    showSheet = false
                }
            }
        )
    }
}
