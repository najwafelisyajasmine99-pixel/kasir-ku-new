package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.AiProductUiState
import com.example.ui.viewmodel.KasirViewModel
import com.example.util.Formatters

private val QUICK_PROMPT_IDEAS = listOf(
    "Es Kopi Susu Gula Aren Cup 250ml",
    "Nasi Goreng Spesial Telur & Sate",
    "Keripik Singkong Pedas Manis 200gr",
    "Teh Tarik Dingin Botol 350ml",
    "Sabun Cuci Piring Jeruk Nipis 800ml"
)

@Composable
fun AiProductScreen(
    viewModel: KasirViewModel,
    onProductAdded: () -> Unit = {}
) {
    val aiState by viewModel.aiProductState.collectAsStateWithLifecycle()

    var promptText by remember { mutableStateOf("") }
    var referenceUri by remember { mutableStateOf<Uri?>(null) }

    val refImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            referenceUri = uri
        }
    }

    val isGenerating = aiState is AiProductUiState.GeneratingMetadata ||
        aiState is AiProductUiState.GeneratingImage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header & Prompt Builder Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SlateBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = PrimaryBlueContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "AI Produk", tint = PrimaryBlue)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Generator Produk AI",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Buat nama, kategori, harga modal/jual, barcode & foto produk studio otomatis lalu masukkan ke daftar produk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                }

                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    label = { Text("Deskripsikan Produk yang Ingin Dibuat") },
                    placeholder = { Text("Contoh: Es Matcha Latte kemasan cup bening dengan cream cheese") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isGenerating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_product_prompt_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                Text(
                    text = "Ide Cepat:",
                    style = MaterialTheme.typography.labelMedium,
                    color = SlateTextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QUICK_PROMPT_IDEAS.forEach { idea ->
                        SuggestionChip(
                            onClick = { if (!isGenerating) promptText = idea },
                            label = { Text(idea, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Optional Reference Photo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            refImagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isGenerating,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ai_pick_reference_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (referenceUri == null) "Foto Referensi (Opsional)" else "Ganti Referensi",
                            maxLines = 1
                        )
                    }

                    if (referenceUri != null) {
                        Box {
                            AsyncImage(
                                model = referenceUri,
                                contentDescription = "Foto Referensi Produk",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            IconButton(
                                onClick = { referenceUri = null },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(20.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Hapus foto referensi",
                                    tint = PureWhite,
                                    modifier = Modifier
                                        .background(DangerRed, RoundedCornerShape(10.dp))
                                        .size(16.dp)
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { viewModel.generateAiProduct(promptText, referenceUri) },
                    enabled = !isGenerating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("ai_generate_product_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            color = PureWhite,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("AI Sedang Memproses...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buat Produk & Foto AI", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // State Rendering
        when (val state = aiState) {
            is AiProductUiState.Idle -> {
                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SlateBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Image,
                            contentDescription = null,
                            tint = SlateTextMuted,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "Siap Membuat Produk Otomatis",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )
                        Text(
                            text = "Ketik deskripsi produk di atas (atau unggah foto produk mentah), lalu tekan \"Buat Produk & Foto AI\". Hasil detail & gambar dapat Anda edit sebelum disimpan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                    }
                }
            }

            is AiProductUiState.GeneratingMetadata -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_loading_metadata")
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = PrimaryBlue)
                        Text(
                            text = "Menyusun Detail Produk & Harga...",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlue
                        )
                        Text(
                            text = "AI sedang menganalisis deskripsi untuk menentukan nama komersial, kategori, HPP, harga jual, dan kode barcode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            is AiProductUiState.GeneratingImage -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_loading_image")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                color = PrimaryBlue,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Membuat Foto Produk Studio AI (±30-60 detik)...",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlue
                                )
                                Text(
                                    text = "Detail produk '${state.draft.namaProduk}' sudah siap. Mohon tunggu gambar selesai dirender.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SlateSurfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Merender Foto Produk Komersial...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SlateTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            is AiProductUiState.Error -> {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = DangerRedContainer),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_error_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = DangerRed)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Gagal Membuat Produk AI",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = DangerRed
                            )
                        }
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.generateAiProduct(promptText, referenceUri) },
                                border = BorderStroke(1.dp, DangerRed),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                                modifier = Modifier.testTag("ai_retry_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Coba Lagi")
                            }
                            TextButton(onClick = { viewModel.resetAiProductState() }) {
                                Text("Reset", color = SlateTextSecondary)
                            }
                        }
                    }
                }
            }

            is AiProductUiState.Ready -> {
                var namaProduk by remember(state.draft) { mutableStateOf(state.draft.namaProduk) }
                var kategori by remember(state.draft) { mutableStateOf(state.draft.kategori) }
                var hargaBeliText by remember(state.draft) { mutableStateOf(state.draft.hargaBeli.toString()) }
                var hargaJualText by remember(state.draft) { mutableStateOf(state.draft.hargaJual.toString()) }
                var stokText by remember(state.draft) { mutableStateOf(state.draft.stok.toString()) }
                var satuan by remember(state.draft) { mutableStateOf(state.draft.satuan) }
                var kodeBarcode by remember(state.draft) { mutableStateOf(state.draft.kodeBarcode) }
                var imagePromptText by remember(state.draft) { mutableStateOf(state.draft.imagePrompt) }

                LaunchedEffect(state.draft) {
                    namaProduk = state.draft.namaProduk
                    kategori = state.draft.kategori
                    hargaBeliText = state.draft.hargaBeli.toString()
                    hargaJualText = state.draft.hargaJual.toString()
                    stokText = state.draft.stok.toString()
                    satuan = state.draft.satuan
                    kodeBarcode = state.draft.kodeBarcode
                    imagePromptText = state.draft.imagePrompt
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_ready_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Hasil Produk AI (Dapat Diedit)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SlateTextPrimary
                        )

                        if (state.draft.deskripsiSingkat.isNotBlank()) {
                            Surface(
                                color = PrimaryBlueContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.draft.deskripsiSingkat,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Real Generated Image Preview or Real Error Surface (Never Fake Canvas)
                        if (state.bitmap != null) {
                            Image(
                                bitmap = state.bitmap.asImageBitmap(),
                                contentDescription = "Foto produk hasil AI: $namaProduk",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.25f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .testTag("ai_generated_image_preview")
                            )
                        } else if (state.imageError != null) {
                            Surface(
                                color = WarningAmberContainer,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_image_error_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = WarningAmber)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = state.imageError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextPrimary
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = imagePromptText,
                            onValueChange = { imagePromptText = it },
                            label = { Text("Prompt Foto Produk AI") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedButton(
                            onClick = {
                                viewModel.regenerateAiProductImage(
                                    currentDraft = state.draft,
                                    customImagePrompt = imagePromptText,
                                    referenceUri = referenceUri
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ai_regenerate_image_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Buat Ulang Foto AI")
                        }

                        HorizontalDivider(color = SlateBorder)

                        OutlinedTextField(
                            value = namaProduk,
                            onValueChange = { namaProduk = it },
                            label = { Text("Nama Produk *") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_field_nama"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = kategori,
                                onValueChange = { kategori = it },
                                label = { Text("Kategori") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = satuan,
                                onValueChange = { satuan = it },
                                label = { Text("Satuan") },
                                singleLine = true,
                                modifier = Modifier.weight(0.7f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = hargaBeliText,
                                onValueChange = { hargaBeliText = it.filter { c -> c.isDigit() } },
                                label = { Text("Harga Modal (Rp)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = hargaJualText,
                                onValueChange = { hargaJualText = it.filter { c -> c.isDigit() } },
                                label = { Text("Harga Jual (Rp)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = stokText,
                                onValueChange = { stokText = it.filter { c -> c.isDigit() } },
                                label = { Text("Stok Awal") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = kodeBarcode,
                                onValueChange = { kodeBarcode = it },
                                label = { Text("Kode Barcode") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        val hpp = hargaBeliText.toLongOrNull() ?: 0L
                        val jual = hargaJualText.toLongOrNull() ?: 0L
                        val margin = jual - hpp
                        Text(
                            text = "Estimasi Margin per ${satuan.ifBlank { "pcs" }}: ${Formatters.rupiah(margin)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (margin >= 0) SuccessGreen else DangerRed
                        )

                        Button(
                            onClick = {
                                viewModel.addAiProductToCatalog(
                                    namaProduk = namaProduk,
                                    kategori = kategori,
                                    hargaBeli = hargaBeliText.toLongOrNull() ?: 0L,
                                    hargaJual = hargaJualText.toLongOrNull() ?: 0L,
                                    stok = stokText.toIntOrNull() ?: 0,
                                    satuan = satuan,
                                    kodeBarcode = kodeBarcode,
                                    localImageUri = state.localImageUri,
                                    onDone = {
                                        viewModel.resetAiProductState()
                                        onProductAdded()
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("ai_add_to_catalog_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            Icon(Icons.Default.AddBusiness, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Tambahkan ke Daftar Produk", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
