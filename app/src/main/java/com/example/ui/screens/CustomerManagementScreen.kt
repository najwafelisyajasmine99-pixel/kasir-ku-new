package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.domain.model.Customer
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
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters

@Composable
fun CustomerManagementScreen(viewModel: KasirViewModel) {
    val customers by viewModel.customers.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var deletingSingle by remember { mutableStateOf<Customer?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val filteredCustomers = remember(customers, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) customers
        else customers.filter {
            it.nama.contains(q, ignoreCase = true) ||
                it.noTelepon.contains(q, ignoreCase = true) ||
                it.alamat.contains(q, ignoreCase = true)
        }
    }

    val allFilteredIds = remember(filteredCustomers) { filteredCustomers.map { it.id }.toSet() }
    val isAllSelected = allFilteredIds.isNotEmpty() && allFilteredIds.all { it in selectedIds }

    Scaffold(
        containerColor = SlateBackground,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingCustomer = null
                    showFormDialog = true
                },
                containerColor = PrimaryBlue,
                contentColor = PureWhite,
                modifier = Modifier.testTag("customer_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Pelanggan")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Surface(color = PureWhite, shadowElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Cari nama, no. HP, atau alamat pelanggan...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customer_search_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(enabled = filteredCustomers.isNotEmpty()) {
                                    selectedIds = if (isAllSelected) {
                                        selectedIds - allFilteredIds
                                    } else {
                                        selectedIds + allFilteredIds
                                    }
                                }
                                .testTag("customer_select_all_row")
                        ) {
                            Checkbox(
                                checked = isAllSelected,
                                onCheckedChange = { checked ->
                                    selectedIds = if (checked) {
                                        selectedIds + allFilteredIds
                                    } else {
                                        selectedIds - allFilteredIds
                                    }
                                },
                                enabled = filteredCustomers.isNotEmpty(),
                                modifier = Modifier.testTag("customer_select_all_checkbox")
                            )
                            Text(
                                text = "Pilih Semua (${filteredCustomers.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = SlateTextPrimary
                            )
                        }

                        if (selectedIds.isNotEmpty()) {
                            Button(
                                onClick = { showBulkDeleteConfirm = true },
                                colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("customer_bulk_delete_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus (${selectedIds.size})")
                            }
                        } else {
                            Text(
                                text = "${customers.size} Pelanggan",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredCustomers.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Default.People,
                                    contentDescription = null,
                                    tint = SlateTextMuted,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (searchQuery.isBlank()) {
                                        "Belum ada pelanggan terdaftar. Tekan + untuk menambah atau simpan otomatis saat checkout."
                                    } else {
                                        "Tidak ada pelanggan yang cocok dengan '$searchQuery'."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateTextMuted
                                )
                            }
                        }
                    }
                } else {
                    items(filteredCustomers, key = { it.id }) { customer ->
                        val isSelected = customer.id in selectedIds
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) PrimaryBlue else SlateBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (isSelected) selectedIds - customer.id else selectedIds + customer.id
                                }
                                .testTag("customer_card_${customer.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + customer.id else selectedIds - customer.id
                                        },
                                        modifier = Modifier.testTag("customer_checkbox_${customer.id}")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = customer.nama,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = SlateTextPrimary
                                        )
                                        if (customer.noTelepon.isNotBlank()) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Default.Phone,
                                                    contentDescription = null,
                                                    tint = SlateTextSecondary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = customer.noTelepon,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SlateTextSecondary
                                                )
                                            }
                                        }
                                        if (customer.alamat.isNotBlank()) {
                                            Text(
                                                text = customer.alamat,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SlateTextMuted
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            editingCustomer = customer
                                            showFormDialog = true
                                        },
                                        modifier = Modifier.testTag("customer_edit_${customer.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Pelanggan", tint = PrimaryBlue)
                                    }
                                    IconButton(
                                        onClick = { deletingSingle = customer },
                                        modifier = Modifier.testTag("customer_delete_${customer.id}")
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Pelanggan", tint = DangerRed)
                                    }
                                }

                                HorizontalDivider(color = SlateBorder)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${customer.totalTransaksi} Transaksi • Belanja ${Formatters.rupiah(customer.totalBelanja)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SuccessGreen
                                    )
                                    if (customer.totalHutang > 0L) {
                                        Surface(
                                            color = DangerRedContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "Hutang ${Formatters.rupiah(customer.totalHutang)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = DangerRed,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (customer.catatan.isNotBlank()) {
                                    Text(
                                        text = "Catatan: ${customer.catatan}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        CustomerFormDialog(
            initial = editingCustomer,
            onDismiss = { showFormDialog = false },
            onSave = { nama, phone, alamat, catatan, hutang ->
                viewModel.saveCustomer(
                    existingId = editingCustomer?.id,
                    nama = nama,
                    noTelepon = phone,
                    alamat = alamat,
                    catatan = catatan,
                    totalHutang = hutang
                ) {
                    showFormDialog = false
                }
            }
        )
    }

    if (deletingSingle != null) {
        val target = deletingSingle!!
        AlertDialog(
            onDismissRequest = { deletingSingle = null },
            title = { Text("Hapus Pelanggan?") },
            text = { Text("Pelanggan '${target.nama}' akan dihapus dari perangkat dan Google Sheets.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomer(target)
                        selectedIds = selectedIds - target.id
                        deletingSingle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingSingle = null }) { Text("Batal") }
            }
        )
    }

    if (showBulkDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Hapus ${selectedIds.size} Pelanggan?") },
            text = { Text("Data ${selectedIds.size} pelanggan yang dipilih akan dihapus permanen dan disinkronkan ke Google Sheets.") },
            confirmButton = {
                Button(
                    onClick = {
                        val idsToDelete = selectedIds
                        showBulkDeleteConfirm = false
                        viewModel.deleteCustomersBatch(idsToDelete) {
                            selectedIds = emptySet()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("customer_confirm_bulk_delete")
                ) { Text("Hapus Semua Terpilih") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun CustomerFormDialog(
    initial: Customer?,
    onDismiss: () -> Unit,
    onSave: (nama: String, phone: String, alamat: String, catatan: String, hutang: Long) -> Unit
) {
    var nama by remember(initial) { mutableStateOf(initial?.nama ?: "") }
    var phone by remember(initial) { mutableStateOf(initial?.noTelepon ?: "") }
    var alamat by remember(initial) { mutableStateOf(initial?.alamat ?: "") }
    var catatan by remember(initial) { mutableStateOf(initial?.catatan ?: "") }
    var hutangText by remember(initial) { mutableStateOf((initial?.totalHutang ?: 0L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Pelanggan" else "Edit Pelanggan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nama,
                    onValueChange = { nama = it },
                    label = { Text("Nama Pelanggan *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_form_name"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' } },
                    label = { Text("No. HP / WhatsApp") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_form_phone"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = alamat,
                    onValueChange = { alamat = it },
                    label = { Text("Alamat") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("customer_form_address"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = hutangText,
                    onValueChange = { hutangText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Saldo Hutang (Rp)") },
                    prefix = { Text("Rp ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(nama, phone, alamat, catatan, hutangText.toLongOrNull() ?: 0L)
                },
                modifier = Modifier.testTag("customer_form_save")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
