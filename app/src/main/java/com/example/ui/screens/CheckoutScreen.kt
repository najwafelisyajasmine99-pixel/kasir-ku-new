package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.PaymentOrderMode
import com.example.domain.model.TransactionRecord
import com.example.ui.components.ReceiptPreviewDialog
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
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CheckoutScreen(
    viewModel: KasirViewModel,
    onBack: () -> Unit,
    onOrderCompleted: () -> Unit
) {
    BackHandler(onBack = onBack)

    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val storeSettings by viewModel.storeSettings.collectAsStateWithLifecycle()

    var selectedMode by remember { mutableStateOf(PaymentOrderMode.BAYAR_LANGSUNG) }
    var paymentMethod by remember { mutableStateOf("Tunai") }
    var paidAmountText by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var saveNewCustomer by remember { mutableStateOf(true) }
    var customerDropdownExpanded by remember { mutableStateOf(false) }
    var autoPrintReceipt by remember { mutableStateOf(false) }
    var selectedMergeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var completedReceipt by remember { mutableStateOf<TransactionRecord?>(null) }

    val matchingCustomers = remember(customers, customerName) {
        val q = customerName.trim()
        if (q.isEmpty()) customers.take(8)
        else customers.filter {
            it.nama.contains(q, ignoreCase = true) || it.noTelepon.contains(q, ignoreCase = true)
        }.take(8)
    }

    val existingMatchedCustomer = remember(customers, customerName, customerPhone) {
        val cleanName = customerName.trim()
        val cleanPhone = customerPhone.trim()
        customers.firstOrNull { c ->
            (cleanName.isNotEmpty() && c.nama.equals(cleanName, ignoreCase = true)) ||
                (cleanPhone.isNotEmpty() && c.noTelepon.equals(cleanPhone, ignoreCase = true))
        }
    }

    val mergeableOrders = remember(transactions) {
        transactions.filter {
            it.status.equals("Pending", true) || it.status.equals("Hutang", true)
        }
    }

    val cartTotal = remember(cart) { cart.sumOf { it.subtotal } }
    val mergeTotal = remember(mergeableOrders, selectedMergeIds, cartTotal) {
        cartTotal + mergeableOrders.filter { it.idTransaksi in selectedMergeIds }.sumOf { it.totalHarga }
    }
    val effectiveTotal = if (selectedMode == PaymentOrderMode.GABUNGKAN_PESANAN) mergeTotal else cartTotal
    val paidAmount = paidAmountText.toLongOrNull() ?: 0L
    val changeAmount = if (paymentMethod == "Non-Tunai") 0L else (paidAmount - effectiveTotal).coerceAtLeast(0L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
    ) {
        // Top Order Mode Selector
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                Text("Metode Pemesanan", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PaymentOrderMode.entries) { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("checkout_mode_${mode.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlue,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Rincian Item Pesanan", style = MaterialTheme.typography.titleMedium)
            }

            if (cart.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Keranjang kosong. Tambahkan item atau pilih pesanan untuk digabungkan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(cart, key = { it.productId }) { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.namaProduk, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${Formatters.rupiah(item.hargaJual)} / ${item.satuan}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                                Text(
                                    text = Formatters.rupiah(item.subtotal),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.decrementCartItem(item.productId) }) {
                                    Icon(Icons.Default.Remove, contentDescription = "Kurangi")
                                }
                                Text("${item.qty}", fontWeight = FontWeight.Bold)
                                IconButton(onClick = { viewModel.incrementCartItem(item.productId) }) {
                                    Icon(Icons.Default.Add, contentDescription = "Tambah", tint = PrimaryBlue)
                                }
                                IconButton(onClick = { viewModel.removeCartItem(item.productId) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = DangerRed)
                                }
                            }
                        }
                    }
                }
            }

            // Customer AutoComplete Section (Always available for every payment mode)
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Data Pelanggan", style = MaterialTheme.typography.titleSmall, color = SlateTextPrimary)
                            }
                            if (existingMatchedCustomer != null) {
                                Surface(
                                    color = SuccessGreenContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Pelanggan Terdaftar",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SuccessGreen
                                        )
                                    }
                                }
                            }
                        }

                        ExposedDropdownMenuBox(
                            expanded = customerDropdownExpanded && matchingCustomers.isNotEmpty(),
                            onExpandedChange = { customerDropdownExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = customerName,
                                onValueChange = {
                                    customerName = it
                                    customerDropdownExpanded = true
                                },
                                label = {
                                    Text(
                                        when (selectedMode) {
                                            PaymentOrderMode.HUTANG -> "Nama Pelanggan (Penghutang)"
                                            PaymentOrderMode.BUAT_PESANAN -> "Nama Pelanggan / Nomor Meja"
                                            PaymentOrderMode.GABUNGKAN_PESANAN -> "Nama Pelanggan / Pesanan Gabungan"
                                            PaymentOrderMode.BAYAR_LANGSUNG -> "Nama Pelanggan (Opsional / Ketik untuk cari)"
                                        }
                                    )
                                },
                                trailingIcon = {
                                    if (customers.isNotEmpty()) {
                                        ExposedDropdownMenuDefaults.TrailingIcon(
                                            expanded = customerDropdownExpanded && matchingCustomers.isNotEmpty()
                                        )
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = true)
                                    .testTag("checkout_customer_input"),
                                shape = RoundedCornerShape(12.dp)
                            )

                            ExposedDropdownMenu(
                                expanded = customerDropdownExpanded && matchingCustomers.isNotEmpty(),
                                onDismissRequest = { customerDropdownExpanded = false }
                            ) {
                                matchingCustomers.forEach { cust ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(cust.nama, fontWeight = FontWeight.SemiBold)
                                                val sub = buildString {
                                                    if (cust.noTelepon.isNotBlank()) append(cust.noTelepon)
                                                    if (cust.totalTransaksi > 0) {
                                                        if (isNotEmpty()) append(" • ")
                                                        append("${cust.totalTransaksi} trx")
                                                    }
                                                }
                                                if (sub.isNotBlank()) {
                                                    Text(sub, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                                                }
                                            }
                                        },
                                        onClick = {
                                            customerName = cust.nama
                                            if (cust.noTelepon.isNotBlank()) {
                                                customerPhone = cust.noTelepon
                                            }
                                            customerDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = customerPhone,
                            onValueChange = { customerPhone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                            label = { Text("No. WhatsApp Pelanggan (Opsional untuk kirim struk)") },
                            placeholder = { Text("081234567890") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("checkout_wa_phone_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        if (existingMatchedCustomer == null && (customerName.isNotBlank() || customerPhone.isNotBlank())) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Simpan Pelanggan Baru?",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = SlateTextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = saveNewCustomer,
                                        onClick = { saveNewCustomer = true },
                                        label = { Text("Ya") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = SuccessGreenContainer,
                                            selectedLabelColor = SuccessGreen
                                        ),
                                        modifier = Modifier.testTag("checkout_save_customer_yes")
                                    )
                                    FilterChip(
                                        selected = !saveNewCustomer,
                                        onClick = { saveNewCustomer = false },
                                        label = { Text("Tidak") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = PrimaryBlueContainer,
                                            selectedLabelColor = PrimaryBlue
                                        ),
                                        modifier = Modifier.testTag("checkout_save_customer_no")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dynamic section based on selected PaymentOrderMode
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Harga Pesanan", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = Formatters.rupiah(effectiveTotal),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                        HorizontalDivider(color = SlateBorder)

                        when (selectedMode) {
                            PaymentOrderMode.BAYAR_LANGSUNG -> {
                                Text("Pilih Metode Bayar", style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    listOf("Tunai", "Non-Tunai").forEach { method ->
                                        FilterChip(
                                            selected = paymentMethod == method,
                                            onClick = {
                                                paymentMethod = method
                                                if (method == "Non-Tunai") {
                                                    paidAmountText = effectiveTotal.toString()
                                                }
                                            },
                                            label = { Text(method) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = PrimaryBlueContainer,
                                                selectedLabelColor = PrimaryBlue
                                            )
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = paidAmountText,
                                    onValueChange = { paidAmountText = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Uang Diterima (Rp)") },
                                    prefix = { Text("Rp ") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("checkout_paid_input"),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(onClick = { paidAmountText = effectiveTotal.toString() }) {
                                        Text("Uang Pas")
                                    }
                                    listOf(10000L, 20000L, 50000L, 100000L).forEach { nominal ->
                                        OutlinedButton(onClick = { paidAmountText = nominal.toString() }) {
                                            Text(Formatters.rupiah(nominal))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Kembalian", style = MaterialTheme.typography.titleSmall, color = SlateTextSecondary)
                                    Text(
                                        text = Formatters.rupiah(changeAmount),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SuccessGreen
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Cetak Struk Otomatis", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = autoPrintReceipt, onCheckedChange = { autoPrintReceipt = it })
                                }
                            }

                            PaymentOrderMode.HUTANG -> {
                                Text(
                                    text = "Transaksi akan dicatat dengan status Hutang dan terhubung ke saldo pelanggan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }

                            PaymentOrderMode.BUAT_PESANAN -> {
                                Text(
                                    text = "Pesanan akan disimpan ke Daftar Pesanan (Open Bill) hingga dilunasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }

                            PaymentOrderMode.GABUNGKAN_PESANAN -> {
                                Text(
                                    "Pilih pesanan Pending/Hutang untuk digabung:",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                if (mergeableOrders.isEmpty()) {
                                    Text(
                                        "Belum ada pesanan Pending atau Hutang yang tersedia.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextMuted
                                    )
                                } else {
                                    mergeableOrders.forEach { order ->
                                        val checked = order.idTransaksi in selectedMergeIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedMergeIds = if (checked) {
                                                        selectedMergeIds - order.idTransaksi
                                                    } else {
                                                        selectedMergeIds + order.idTransaksi
                                                    }
                                                }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = {
                                                    selectedMergeIds = if (it) {
                                                        selectedMergeIds + order.idTransaksi
                                                    } else {
                                                        selectedMergeIds - order.idTransaksi
                                                    }
                                                }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = order.parseCustomerName().ifBlank { order.idTransaksi },
                                                    style = MaterialTheme.typography.titleSmall
                                                )
                                                Text(
                                                    text = "${order.status} • ${order.waktu} • ${Formatters.rupiah(order.totalHarga)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SlateTextSecondary
                                                )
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

        // Bottom Lanjutkan Button
        Surface(
            color = PureWhite,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, SlateBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.weight(0.4f).height(52.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Kembali")
                }
                Button(
                    onClick = {
                        viewModel.checkoutOrder(
                            mode = selectedMode,
                            paymentMethod = paymentMethod,
                            paidAmount = if (paymentMethod == "Non-Tunai" && paidAmount == 0L) effectiveTotal else paidAmount,
                            customerName = customerName,
                            customerPhone = customerPhone,
                            saveNewCustomer = saveNewCustomer,
                            mergeOrderIds = selectedMergeIds
                        ) { savedTrx ->
                            if (autoPrintReceipt && selectedMode == PaymentOrderMode.BAYAR_LANGSUNG) {
                                viewModel.printTransactionReceipt(savedTrx)
                            }
                            completedReceipt = savedTrx
                        }
                    },
                    modifier = Modifier
                        .weight(0.6f)
                        .height(52.dp)
                        .testTag("checkout_continue_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Lanjutkan", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (completedReceipt != null) {
        ReceiptPreviewDialog(
            transaction = completedReceipt!!,
            settings = storeSettings,
            onDismiss = {
                completedReceipt = null
                onOrderCompleted()
            },
            onPrintClick = {
                viewModel.printTransactionReceipt(completedReceipt!!)
            }
        )
    }
}
