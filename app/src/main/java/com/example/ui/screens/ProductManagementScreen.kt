package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.KasirRepository
import com.example.domain.model.BusinessCategoryTemplate
import com.example.domain.model.BusinessTemplates
import com.example.domain.model.Product
import com.example.ui.components.ProductThumbnail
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
import com.example.util.ExcelManager
import com.example.util.Formatters
import com.example.util.PdfExporter

@Composable
fun ProductManagementScreen(
    viewModel: KasirViewModel,
    readOnly: Boolean = false
) {
    val context = LocalContext.current
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var deletingSingle by remember { mutableStateOf<Product?>(null) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var showManualForm by remember { mutableStateOf(false) }
    var showTemplatePicker by remember { mutableStateOf(false) }
    var selectedTemplate by remember { mutableStateOf<BusinessCategoryTemplate?>(null) }
    val categoryCount = remember(products) {
        KasirRepository.countDistinctCategories(products)
    }

    LaunchedEffect(products) {
        val existingIds = products.map { it.id }.toSet()
        if (selectedIds.any { it !in existingIds }) {
            selectedIds = selectedIds.intersect(existingIds)
        }
    }

    val importExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importProductsFromExcelUri(uri)
        }
    }

    val filteredProducts = remember(products, searchQuery) {
        if (searchQuery.isBlank()) products
        else products.filter {
            it.namaProduk.contains(searchQuery, true) ||
                it.kategori.contains(searchQuery, true) ||
                it.kodeBarcode.contains(searchQuery, true)
        }
    }

    val allFilteredIds = remember(filteredProducts) { filteredProducts.map { it.id }.toSet() }
    val isAllSelected = allFilteredIds.isNotEmpty() && allFilteredIds.all { it in selectedIds }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
    ) {
        // Freeze Header
        Surface(color = PureWhite, shadowElevation = 2.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (session.isDemoMode) {
                    Surface(
                        color = WarningAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    text = "Mode Demo Full Akses • Produk tanpa batas (terhapus saat keluar)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SlateTextPrimary
                                )
                            }
                            if (!readOnly) {
                                TextButton(
                                    onClick = { viewModel.resetDemo() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.testTag("product_reset_demo_button")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = DangerRed, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset Demo", color = DangerRed, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                if (!readOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                importExcelLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("product_import_excel_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Excel", maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                val file = ExcelManager.createProductImportTemplateXlsx(context)
                                PdfExporter.shareOrOpenFile(
                                    context,
                                    file,
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "Download Template Produk Excel"
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("product_download_template_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Template .xlsx", maxLines = 1)
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari produk, kategori, atau barcode...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_search_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                if (!readOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable(enabled = filteredProducts.isNotEmpty()) {
                                    selectedIds = if (isAllSelected) {
                                        selectedIds - allFilteredIds
                                    } else {
                                        selectedIds + allFilteredIds
                                    }
                                }
                                .testTag("product_select_all_row")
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
                                enabled = filteredProducts.isNotEmpty(),
                                modifier = Modifier.testTag("product_select_all_checkbox")
                            )
                            Text(
                                text = "Pilih Semua (${filteredProducts.size})",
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
                                modifier = Modifier.testTag("product_bulk_delete_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hapus (${selectedIds.size})")
                            }
                        } else {
                            Text(
                                text = "${products.size} Produk",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Body: List of Products
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredProducts.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SlateBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (readOnly) "Belum ada data produk di database."
                            else "Belum ada produk. Gunakan 'Template Produk' atau 'Tambah Produk Manual' di bawah.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateTextSecondary,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(filteredProducts, key = { it.id }) { product ->
                    val isSelected = !readOnly && product.id in selectedIds
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) PrimaryBlue else SlateBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!readOnly) {
                                    Modifier.clickable {
                                        selectedIds = if (isSelected) {
                                            selectedIds - product.id
                                        } else {
                                            selectedIds + product.id
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .testTag("product_card_${product.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!readOnly) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + product.id
                                        } else {
                                            selectedIds - product.id
                                        }
                                    },
                                    modifier = Modifier.testTag("product_checkbox_${product.id}")
                                )
                            }
                            ProductThumbnail(
                                fotoUrl = product.fotoUrl,
                                name = product.namaProduk,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = product.namaProduk,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SlateTextPrimary
                                )
                                Text(
                                    text = "${product.kategori} • Kode: ${product.kodeBarcode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextMuted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = Formatters.rupiah(product.hargaJual),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlue
                                    )
                                    Text(
                                        text = "Stok: ${product.stok} ${product.satuan}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (product.stok <= 0) DangerRed else SuccessGreen
                                    )
                                }
                            }
                            if (!readOnly) {
                                IconButton(
                                    onClick = {
                                        editingProduct = product
                                        showManualForm = true
                                    },
                                    modifier = Modifier.testTag("product_edit_${product.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Produk", tint = PrimaryBlue)
                                }
                                IconButton(
                                    onClick = { deletingSingle = product },
                                    modifier = Modifier.testTag("product_delete_${product.id}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus Produk", tint = DangerRed)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Freeze Footer (Owner only)
        if (!readOnly) {
            Surface(
                color = PureWhite,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showTemplatePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("product_template_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, PrimaryBlue)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Template Produk", color = PrimaryBlue, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            editingProduct = null
                            showManualForm = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("product_add_manual_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Manual", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showManualForm) {
        ManualProductDialog(
            initial = editingProduct,
            viewModel = viewModel,
            onDismiss = { showManualForm = false },
            onSave = { barcode, nama, kategori, beli, jual, stok, satuan, foto ->
                viewModel.saveProduct(
                    existingId = editingProduct?.id,
                    kodeBarcode = barcode,
                    namaProduk = nama,
                    kategori = kategori,
                    hargaBeli = beli,
                    hargaJual = jual,
                    stok = stok,
                    satuan = satuan,
                    fotoUrl = foto
                ) {
                    showManualForm = false
                }
            }
        )
    }

    if (deletingSingle != null) {
        val target = deletingSingle!!
        AlertDialog(
            onDismissRequest = { deletingSingle = null },
            title = { Text("Hapus Produk?") },
            text = { Text("Produk '${target.namaProduk}' akan dihapus dari perangkat dan Google Sheets.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteProduct(target)
                        selectedIds = selectedIds - target.id
                        deletingSingle = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("product_confirm_single_delete")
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
            title = { Text("Hapus ${selectedIds.size} Produk?") },
            text = { Text("Sebanyak ${selectedIds.size} produk terpilih akan dihapus permanen dari perangkat dan disinkronkan ke Google Sheets.") },
            confirmButton = {
                Button(
                    onClick = {
                        val idsToDelete = selectedIds
                        showBulkDeleteConfirm = false
                        viewModel.deleteProductsBatch(idsToDelete) {
                            selectedIds = emptySet()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("product_confirm_bulk_delete")
                ) { Text("Hapus Semua Terpilih") }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }

    if (showTemplatePicker) {
        AlertDialog(
            onDismissRequest = { showTemplatePicker = false },
            title = { Text("Pilih Kategori Usaha") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BusinessTemplates.all) { tpl ->
                        Surface(
                            color = SlateBackground,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showTemplatePicker = false
                                    selectedTemplate = tpl
                                }
                                .testTag("template_cat_${tpl.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(tpl.title, style = MaterialTheme.typography.titleMedium, color = PrimaryBlue)
                                Text(tpl.subtitle, style = MaterialTheme.typography.bodySmall, color = SlateTextSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplatePicker = false }) { Text("Tutup") }
            }
        )
    }

    if (selectedTemplate != null) {
        TemplateProductSelectionDialog(
            template = selectedTemplate!!,
            onDismiss = { selectedTemplate = null },
            onSaveSelected = { itemsToSave ->
                val newProducts = itemsToSave.map {
                    Product(
                        id = Formatters.generateId("PRD"),
                        kodeBarcode = it.kodeBarcode,
                        namaProduk = it.namaProduk,
                        kategori = it.kategori,
                        hargaBeli = it.hargaBeli,
                        hargaJual = it.hargaJual,
                        stok = it.stok,
                        satuan = it.satuan,
                        fotoUrl = ""
                    )
                }
                viewModel.saveProductsBatch(newProducts) {
                    selectedTemplate = null
                }
            }
        )
    }
}

@Composable
private fun TemplateProductSelectionDialog(
    template: BusinessCategoryTemplate,
    onDismiss: () -> Unit,
    onSaveSelected: (List<com.example.domain.model.TemplateProductItem>) -> Unit
) {
    var selectedCodes by remember(template) {
        mutableStateOf(template.items.map { it.kodeBarcode }.toSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Template ${template.title}") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${selectedCodes.size} / ${template.items.size} dipilih", style = MaterialTheme.typography.bodySmall)
                    TextButton(
                        onClick = {
                            selectedCodes = if (selectedCodes.size == template.items.size) emptySet()
                            else template.items.map { it.kodeBarcode }.toSet()
                        }
                    ) {
                        Text(if (selectedCodes.size == template.items.size) "Hapus Semua" else "Pilih Semua")
                    }
                }
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    items(template.items) { item ->
                        val checked = item.kodeBarcode in selectedCodes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCodes = if (checked) selectedCodes - item.kodeBarcode
                                    else selectedCodes + item.kodeBarcode
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedCodes = if (it) selectedCodes + item.kodeBarcode
                                    else selectedCodes - item.kodeBarcode
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.namaProduk, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${item.kategori} • Jual: ${Formatters.rupiah(item.hargaJual)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSelected(template.items.filter { it.kodeBarcode in selectedCodes })
                },
                modifier = Modifier.testTag("template_save_mass_button")
            ) {
                Text("Simpan ke Database")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun ManualProductDialog(
    initial: Product?,
    viewModel: KasirViewModel,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Long, Long, Int, String, String) -> Unit
) {
    var kodeBarcode by remember { mutableStateOf(initial?.kodeBarcode ?: Formatters.generateBarcodeNumber()) }
    var nama by remember { mutableStateOf(initial?.namaProduk ?: "") }
    var kategori by remember { mutableStateOf(initial?.kategori ?: "") }
    var hargaBeli by remember { mutableStateOf(initial?.hargaBeli?.toString() ?: "") }
    var hargaJual by remember { mutableStateOf(initial?.hargaJual?.toString() ?: "") }
    var stok by remember { mutableStateOf(initial?.stok?.toString() ?: "10") }
    var satuan by remember { mutableStateOf(initial?.satuan ?: "pcs") }
    var fotoUrl by remember { mutableStateOf(initial?.fotoUrl ?: "") }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadImage(uri, "produk") { uploadedUrl ->
                fotoUrl = uploadedUrl
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Produk Manual" else "Edit Produk") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProductThumbnail(fotoUrl = fotoUrl, name = nama, modifier = Modifier.size(64.dp))
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload Foto ke Drive")
                    }
                }

                OutlinedTextField(
                    value = nama,
                    onValueChange = { nama = it },
                    label = { Text("Nama Produk *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_product_name"),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = kategori,
                    onValueChange = { kategori = it },
                    label = { Text("Kategori") },
                    placeholder = { Text("Misal: Makanan, Minuman") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hargaBeli,
                        onValueChange = { hargaBeli = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Harga Beli") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = hargaJual,
                        onValueChange = { hargaJual = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Harga Jual *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("manual_product_price"),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stok,
                        onValueChange = { stok = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Stok") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = { satuan = it },
                        label = { Text("Satuan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                OutlinedTextField(
                    value = kodeBarcode,
                    onValueChange = { kodeBarcode = it },
                    label = { Text("Kode Barcode / QR") },
                    trailingIcon = {
                        IconButton(onClick = { kodeBarcode = Formatters.generateBarcodeNumber() }) {
                            Icon(Icons.Default.QrCode, contentDescription = "Generate Barcode", tint = PrimaryBlue)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        kodeBarcode,
                        nama,
                        kategori,
                        hargaBeli.toLongOrNull() ?: 0L,
                        hargaJual.toLongOrNull() ?: 0L,
                        stok.toIntOrNull() ?: 0,
                        satuan,
                        fotoUrl
                    )
                },
                modifier = Modifier.testTag("manual_product_save")
            ) {
                Text("Simpan Produk")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
