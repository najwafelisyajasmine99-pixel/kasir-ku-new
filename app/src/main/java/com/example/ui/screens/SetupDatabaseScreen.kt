package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.remote.StartupDestination
import com.example.data.remote.SupabaseSyncClient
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.KasirViewModel

@Composable
fun SetupDatabaseScreen(
    viewModel: KasirViewModel,
    onNavigateToLogin: () -> Unit,
    onDemoDestination: (StartupDestination) -> Unit = { onNavigateToLogin() }
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val clipboardManager = LocalClipboardManager.current

    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val savedSupabaseUrl by viewModel.supabaseUrl.collectAsStateWithLifecycle()
    val savedSupabaseKey by viewModel.supabaseAnonKey.collectAsStateWithLifecycle()

    var supabaseUrlDraft by remember(savedSupabaseUrl) {
        mutableStateOf(savedSupabaseUrl.ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL })
    }
    var supabaseKeyDraft by remember(savedSupabaseKey) { mutableStateOf(savedSupabaseKey) }
    var quickTokenDraft by remember { mutableStateOf("") }
    var showManualFields by remember { mutableStateOf(false) }

    var showGuideDialog by remember { mutableStateOf(false) }
    var showSqlScriptDialog by remember { mutableStateOf(false) }
    var showDemoDialog by remember { mutableStateOf(false) }
    var showDisconnectDialog by remember { mutableStateOf(false) }
    var showConnectedCredentialsDialog by remember { mutableStateOf(false) }
    var showOneClickTokenDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = !session.isDatabaseConnected || session.databaseId.isBlank()) {
        activity?.finish()
    }

    fun openBrowserUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            viewModel.emitMessage("Tidak dapat membuka browser: ${it.message}")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 500.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(R.drawable.logo_kasir_ku),
                    contentDescription = "Logo Kasir KU",
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(22.dp))
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Setup Database Supabase",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Hubungkan Kasir KU ke PostgreSQL Supabase Anda dengan penyimpanan lokal offline-first dan sinkronisasi otomatis real-time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(20.dp))

                // Active / Saved Connection Banner + Informasi Kode untuk Kasir + Tombol Masuk Besar
                val hasSavedSupabaseCreds = !session.isDemoMode &&
                    ((session.isDatabaseConnected && session.databaseId.isNotBlank()) || savedSupabaseKey.isNotBlank())
                if (hasSavedSupabaseCreds) {
                    val activeSupabaseUrl = session.supabaseUrl
                        .ifBlank { savedSupabaseUrl }
                        .ifBlank { supabaseUrlDraft }
                        .ifBlank { SupabaseSyncClient.DEFAULT_SUPABASE_URL }
                    val activeAnonKey = savedSupabaseKey.ifBlank { supabaseKeyDraft }
                    val isSyncedActive = session.isDatabaseConnected && session.databaseId.isNotBlank()

                    Surface(
                        color = SuccessGreenContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, SuccessGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isSyncedActive) Icons.Default.CloudDone else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isSyncedActive) "Supabase Terhubung" else "Kode Supabase Tersimpan",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = SuccessGreen
                                    )
                                    Text(
                                        text = activeSupabaseUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateTextPrimary
                                    )
                                }
                            }

                            // Tombol Masuk Besar & Jelas Terlihat
                            Button(
                                onClick = onNavigateToLogin,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .testTag("setup_enter_login_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "MASUK KE KASIR KU",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (activeAnonKey.isNotBlank()) {
                                Surface(
                                    color = PrimaryBlueContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            Icons.Default.Info,
                                            contentDescription = null,
                                            tint = PrimaryBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Info Kode untuk Kasir: Salin URL Supabase & Anon Key di bawah ini, lalu tempelkan pada perangkat Kasir agar terhubung ke database toko yang sama.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SlateTextPrimary
                                        )
                                    }
                                }

                                SupabaseKasirShareBox(
                                    supabaseUrl = activeSupabaseUrl,
                                    anonKey = activeAnonKey,
                                    onCopyText = { label, value ->
                                        clipboardManager.setText(AnnotatedString(value))
                                        viewModel.emitMessage("$label berhasil disalin ke clipboard!")
                                    }
                                )
                            }

                            OutlinedButton(
                                onClick = { showDisconnectDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("disconnect_database_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, DangerRed),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = PureWhite,
                                    contentColor = DangerRed
                                )
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Putuskan Database", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                } else if (session.isDemoMode) {
                    Surface(
                        color = WarningAmberContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null, tint = WarningAmber)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mode Demo Full Akses Aktif", fontWeight = FontWeight.SemiBold, color = WarningAmber)
                                Text(
                                    "Semua fitur terbuka • Data lokal terhapus otomatis saat keluar aplikasi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextPrimary
                                )
                            }
                            TextButton(onClick = { viewModel.resetDemo() }) {
                                Text("Reset")
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }

                // Card 1: Install Database Supabase + Panduan + Code Script SQL
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = PrimaryBlueContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Storage, contentDescription = null, tint = PrimaryBlue)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("1. Instalasi Database Supabase", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Buka SQL Editor Supabase, jalankan script SQL bertoken, dan ikuti panduan bergambar",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }

                        // Install Database -> Browser to Supabase SQL New
                        Button(
                            onClick = { openBrowserUrl(SupabaseSyncClient.SUPABASE_SQL_EDITOR_URL) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("install_database_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Install Database", fontWeight = FontWeight.SemiBold)
                        }

                        // Panduan Step-by-Step + Gambar (Directly Below Install Database)
                        OutlinedButton(
                            onClick = { showGuideDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("supabase_guide_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue)
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Panduan Step-by-Step & Key (Bergambar)", color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
                        }

                        // Code Script SQL (Protected by Token 130592)
                        OutlinedButton(
                            onClick = { showSqlScriptDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("supabase_sql_script_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, SlateBorder)
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, tint = SlateTextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Code Script SQL (Butuh Token)", color = SlateTextPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Card 2: Konfigurasi Otomatis Supabase 1 Klik
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SlateBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = SuccessGreenContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = SuccessGreen)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("2. Konfigurasi Supabase 1 Klik", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Login akun Supabase via browser untuk membuat token sbp_..., lalu URL & Anon Key otomatis terkonfigurasi dalam 1 klik",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { openBrowserUrl(SupabaseSyncClient.SUPABASE_TOKENS_URL) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("supabase_open_tokens_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue)
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Login Supabase (Email / Google) & Buat Token", color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedTextField(
                            value = quickTokenDraft,
                            onValueChange = { quickTokenDraft = it },
                            label = { Text("Access Token Supabase (sbp_...) / Anon Key") },
                            placeholder = { Text("Tempel sbp_... atau biarkan kosong (baca clipboard)") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val pasted = clipboardManager.getText()?.text.orEmpty().trim()
                                        if (pasted.isNotBlank()) {
                                            quickTokenDraft = pasted
                                            viewModel.emitMessage("Teks dari clipboard ditempelkan.")
                                        } else {
                                            viewModel.emitMessage("Clipboard kosong.")
                                        }
                                    },
                                    modifier = Modifier.testTag("supabase_paste_token_button")
                                ) {
                                    Icon(Icons.Default.ContentPaste, contentDescription = "Tempel dari Clipboard", tint = PrimaryBlue)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("supabase_quick_token_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Button(
                            onClick = {
                                val clipText = clipboardManager.getText()?.text.orEmpty()
                                val tokenOrKeyInput = quickTokenDraft.trim().ifBlank { supabaseKeyDraft.trim() }
                                viewModel.connectSupabaseOneClick(
                                    rawUrl = supabaseUrlDraft,
                                    rawAnonKey = tokenOrKeyInput,
                                    clipboardSnippet = clipText,
                                    onFieldsResolved = { resolvedUrl, resolvedKey ->
                                        supabaseUrlDraft = resolvedUrl
                                        supabaseKeyDraft = resolvedKey
                                    },
                                    onNeedsCredentials = {
                                        showOneClickTokenDialog = true
                                    },
                                    onSuccess = {
                                        showConnectedCredentialsDialog = true
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("supabase_one_click_config_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Konfig & Hubungkan 1 Klik", fontWeight = FontWeight.Bold)
                        }

                        Surface(
                            color = PrimaryBlueContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Supabase tidak menyediakan API login email/password atau Google langsung dari aplikasi. Login lewat browser di atas (mendukung Email & Google), salin token sbp_..., lalu klik Konfig & Hubungkan 1 Klik agar URL & Anon Key terisi otomatis.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextPrimary
                                )
                            }
                        }

                        TextButton(
                            onClick = { showManualFields = !showManualFields },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("toggle_manual_supabase_button")
                        ) {
                            Text(
                                text = if (showManualFields) "Sembunyikan Pengaturan Manual" else "Pengaturan Manual URL & Anon Key",
                                color = SlateTextSecondary
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showManualFields) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = SlateTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = showManualFields) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = supabaseUrlDraft,
                                    onValueChange = { supabaseUrlDraft = it },
                                    label = { Text("Supabase Project URL") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("supabase_url_input"),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                OutlinedTextField(
                                    value = supabaseKeyDraft,
                                    onValueChange = { supabaseKeyDraft = it },
                                    label = { Text("Supabase Anon / Publishable Key") },
                                    placeholder = { Text("Tempel eyJ... / sb_publishable_...") },
                                    maxLines = 2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("supabase_key_input"),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                Button(
                                    onClick = {
                                        viewModel.saveSupabaseManualCredentials(
                                            rawUrl = supabaseUrlDraft,
                                            rawAnonKey = supabaseKeyDraft
                                        ) { savedUrl, savedKey, syncedOnline ->
                                            supabaseUrlDraft = savedUrl
                                            supabaseKeyDraft = savedKey
                                            if (syncedOnline) {
                                                showConnectedCredentialsDialog = true
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("supabase_manual_save_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Save Kode", fontWeight = FontWeight.Bold)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { openBrowserUrl(SupabaseSyncClient.SUPABASE_API_SETTINGS_URL) }) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Buka Project Settings -> API")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Card 3: Mode Demo Full Akses (Data Lokal Sementara)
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
                                color = WarningAmberContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Science, contentDescription = null, tint = WarningAmber)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Mode Demo (Full Akses)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Semua fitur terbuka penuh (POS, Gudang, AI Produk tanpa batas). Data tersimpan lokal dan terhapus otomatis saat keluar aplikasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateTextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showDemoDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("open_demo_mode_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, WarningAmber),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Buka Mode Demo", fontWeight = FontWeight.SemiBold)
                            }
                            if (session.isDemoMode) {
                                OutlinedButton(
                                    onClick = { viewModel.resetDemo() },
                                    modifier = Modifier
                                        .height(50.dp)
                                        .testTag("setup_reset_demo_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.5.dp, DangerRed),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Reset Demo", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Offline-First Active: Semua perubahan tersimpan cepat di database lokal Room dan otomatis disinkronkan ke Supabase secara berkesinambungan saat jaringan tersedia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateTextMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    // Illustrated Step-by-Step Supabase Guide Dialog
    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            icon = { Icon(Icons.Default.MenuBook, contentDescription = null, tint = PrimaryBlue) },
            title = { Text("Panduan Setup Supabase & Key") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    GuideStepItem(
                        stepNumber = "Langkah 1",
                        title = "Buka Code Script SQL & Salin",
                        description = "Tekan tombol \"Code Script SQL\", masukkan token akses (130592), lalu tekan \"Salin Script SQL\". Script ini otomatis membuat 9 tabel (users, products, transactions, cash_flows, customers, store_settings, suppliers, stock_movements, stock_opname) + bucket foto.",
                        imageRes = R.drawable.img_guide_supabase_sql
                    )
                    HorizontalDivider(color = SlateBorder)
                    GuideStepItem(
                        stepNumber = "Langkah 2",
                        title = "Tempel & Jalankan di Supabase SQL Editor",
                        description = "Klik tombol \"Install Database\" untuk membuka SQL Editor Supabase di browser. Tempel seluruh script SQL lalu klik tombol RUN (hijau) hingga muncul status Success.",
                        imageRes = null
                    )
                    HorizontalDivider(color = SlateBorder)
                    GuideStepItem(
                        stepNumber = "Langkah 3",
                        title = "Buat Access Token Supabase (Login Email / Google)",
                        description = "Tekan \"Login Supabase (Email / Google) & Buat Token\" untuk membuka halaman Access Tokens. Login menggunakan akun Email atau Google Anda di Supabase, klik Generate New Token, lalu salin token (sbp_...). Alternatifnya, Anda juga bisa menyalin Anon Key manual di Project Settings -> API.",
                        imageRes = R.drawable.img_guide_supabase_keys
                    )
                    HorizontalDivider(color = SlateBorder)
                    GuideStepItem(
                        stepNumber = "Langkah 4",
                        title = "Konfigurasi Otomatis 1 Klik",
                        description = "Kembali ke aplikasi Kasir KU, tempel token sbp_... (atau cukup simpan di clipboard) lalu tekan \"Konfig & Hubungkan 1 Klik\". Supabase URL dan Anon Key akan terisi & tersinkronisasi otomatis. Login Owner default: username 'owner', sandi 'owner123'.",
                        imageRes = R.drawable.img_guide_supabase_config
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showGuideDialog = false
                    openBrowserUrl(SupabaseSyncClient.SUPABASE_SQL_EDITOR_URL)
                }) {
                    Text("Buka SQL Editor")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGuideDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Token-Gated SQL Script Dialog (Token: 130592)
    if (showSqlScriptDialog) {
        var tokenInput by remember { mutableStateOf("") }
        var isUnlocked by remember { mutableStateOf(false) }
        var tokenError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showSqlScriptDialog = false },
            icon = { Icon(Icons.Default.Code, contentDescription = null, tint = PrimaryBlue) },
            title = {
                Text(if (isUnlocked) "Script SQL Database Supabase" else "Verifikasi Token Script SQL")
            },
            text = {
                if (!isUnlocked) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Masukkan token akses untuk melihat dan menyalin script SQL instalasi database Supabase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = {
                                tokenInput = it
                                tokenError = null
                            },
                            label = { Text("Token Script SQL") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = tokenError != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sql_token_input"),
                            shape = RoundedCornerShape(12.dp)
                        )
                        if (tokenError != null) {
                            Text(tokenError!!, color = DangerRed, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Salin script di bawah ini, lalu tekan \"Install Database\" dan tempel di Supabase SQL Editor -> Run.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextSecondary
                        )
                        Surface(
                            color = SlateBackground,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = SupabaseSyncClient.SUPABASE_SCHEMA_SQL,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateTextPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (!isUnlocked) {
                    Button(
                        onClick = {
                            if (tokenInput.trim() == SupabaseSyncClient.SQL_SCRIPT_TOKEN) {
                                isUnlocked = true
                                tokenError = null
                            } else {
                                tokenError = "Token salah! Masukkan token yang valid untuk membuka script SQL."
                            }
                        },
                        modifier = Modifier.testTag("sql_token_verify_button")
                    ) {
                        Text("Buka Script SQL")
                    }
                } else {
                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(SupabaseSyncClient.SUPABASE_SCHEMA_SQL))
                            viewModel.emitMessage("Script SQL Supabase berhasil disalin ke clipboard!")
                        },
                        modifier = Modifier.testTag("supabase_copy_sql_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Salin Script SQL")
                    }
                }
            },
            dismissButton = {
                Row {
                    if (isUnlocked) {
                        TextButton(onClick = {
                            showSqlScriptDialog = false
                            openBrowserUrl(SupabaseSyncClient.SUPABASE_SQL_EDITOR_URL)
                        }) {
                            Text("Buka Browser")
                        }
                    }
                    TextButton(onClick = { showSqlScriptDialog = false }) {
                        Text("Tutup")
                    }
                }
            }
        )
    }

    // Full-Access Ephemeral Demo Mode Dialog
    if (showDemoDialog) {
        AlertDialog(
            onDismissRequest = { showDemoDialog = false },
            icon = { Icon(Icons.Default.Science, contentDescription = null, tint = WarningAmber) },
            title = { Text("Mode Demo Full Akses") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = WarningAmberContainer, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "Keuntungan Mode Demo:\n• Akses penuh seluruh fitur (Kasir POS, Manajemen Produk, AI Produk Gemini, Gudang Lengkap, Laporan PDF/Excel)\n• Tanpa batas jumlah produk, kategori, atau transaksi\n• Semua data masuk ke database lokal dan terhapus otomatis saat Anda keluar dari aplikasi",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateTextPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Button(
                        onClick = {
                            showDemoDialog = false
                            viewModel.enterDemoMode("Owner", onDemoDestination)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("demo_enter_owner_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Text("Masuk sebagai Owner (Demo Full)", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            showDemoDialog = false
                            viewModel.enterDemoMode("Kasir", onDemoDestination)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("demo_enter_kasir_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Masuk sebagai Kasir (Demo Full)", fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(
                        onClick = {
                            showDemoDialog = false
                            viewModel.enterDemoMode(null, onDemoDestination)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("demo_enter_login_button")
                    ) {
                        Text("Login Manual Demo (owner / kasir)")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDemoDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Dialog input Access Token / Kode cepat saat tombol 1-Klik ditekan tanpa token
    if (showOneClickTokenDialog) {
        var modalTokenInput by remember(quickTokenDraft) { mutableStateOf(quickTokenDraft) }
        AlertDialog(
            onDismissRequest = { showOneClickTokenDialog = false },
            icon = { Icon(Icons.Default.Key, contentDescription = null, tint = PrimaryBlue) },
            title = { Text("Masukkan Token / Kode Supabase") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Tempel Access Token Supabase (sbp_...) untuk mengambil URL & Anon Key otomatis, atau tempel Anon Key langsung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    OutlinedTextField(
                        value = modalTokenInput,
                        onValueChange = { modalTokenInput = it },
                        label = { Text("Token sbp_... atau Anon Key") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                val pasted = clipboardManager.getText()?.text.orEmpty().trim()
                                if (pasted.isNotBlank()) modalTokenInput = pasted
                            }) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Tempel dari Clipboard", tint = PrimaryBlue)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("one_click_modal_token_input"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    TextButton(
                        onClick = { openBrowserUrl(SupabaseSyncClient.SUPABASE_TOKENS_URL) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Buka Halaman Access Token Supabase")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = modalTokenInput.trim()
                        if (trimmed.isBlank()) {
                            viewModel.emitMessage("Masukkan token sbp_... atau Anon Key terlebih dahulu.")
                        } else {
                            quickTokenDraft = trimmed
                            showOneClickTokenDialog = false
                            viewModel.connectSupabaseOneClick(
                                rawUrl = supabaseUrlDraft,
                                rawAnonKey = trimmed,
                                clipboardSnippet = clipboardManager.getText()?.text.orEmpty(),
                                onFieldsResolved = { resolvedUrl, resolvedKey ->
                                    supabaseUrlDraft = resolvedUrl
                                    supabaseKeyDraft = resolvedKey
                                },
                                onSuccess = {
                                    showConnectedCredentialsDialog = true
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    modifier = Modifier.testTag("one_click_modal_confirm_button")
                ) {
                    Text("Hubungkan Sekarang")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOneClickTokenDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    // Modal Kode Koneksi Kasir setelah Supabase Berhasil Terhubung
    if (showConnectedCredentialsDialog) {
        val activeUrl = session.supabaseUrl.ifBlank { savedSupabaseUrl }.ifBlank { supabaseUrlDraft }
        val activeKey = savedSupabaseKey.ifBlank { supabaseKeyDraft }
        AlertDialog(
            onDismissRequest = { showConnectedCredentialsDialog = false },
            icon = { Icon(Icons.Default.CloudDone, contentDescription = null, tint = SuccessGreen) },
            title = { Text("Supabase Berhasil Terhubung!") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Informasi Kode untuk Kasir: Salin Supabase URL dan Anon Key berikut agar bisa ditempel di perangkat akun Kasir:",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextSecondary
                    )
                    SupabaseKasirShareBox(
                        supabaseUrl = activeUrl,
                        anonKey = activeKey,
                        onCopyText = { label, value ->
                            clipboardManager.setText(AnnotatedString(value))
                            viewModel.emitMessage("$label berhasil disalin ke clipboard!")
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConnectedCredentialsDialog = false
                        onNavigateToLogin()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("connected_dialog_login_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Masuk Sekarang", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectedCredentialsDialog = false }) {
                    Text("Tetap di Setup")
                }
            }
        )
    }

    // Disconnect Database Dialog
    if (showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectDialog = false },
            icon = { Icon(Icons.Default.LinkOff, contentDescription = null, tint = DangerRed) },
            title = { Text("Putuskan Database?") },
            text = {
                Text(
                    "Koneksi dengan database Supabase (${session.supabaseUrl.ifBlank { savedSupabaseUrl }}) akan diputuskan dan cache lokal di perangkat ini akan dibersihkan. Data di cloud Supabase tetap aman."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectDialog = false
                        viewModel.disconnectDatabase()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    modifier = Modifier.testTag("confirm_disconnect_database_button")
                ) {
                    Text("Ya, Putuskan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
internal fun SupabaseKasirShareBox(
    supabaseUrl: String,
    anonKey: String,
    onCopyText: (label: String, value: String) -> Unit
) {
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
                text = "Kode Koneksi untuk Perangkat Kasir",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlue
            )

            // URL Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateBackground, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Supabase URL", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                    Text(
                        text = supabaseUrl,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextPrimary
                    )
                }
                IconButton(
                    onClick = { onCopyText("Supabase URL", supabaseUrl) },
                    modifier = Modifier.testTag("copy_supabase_url_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Salin URL Supabase", tint = PrimaryBlue)
                }
            }

            // Anon Key Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateBackground, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Supabase Anon Key", style = MaterialTheme.typography.labelSmall, color = SlateTextMuted)
                    Text(
                        text = anonKey,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateTextPrimary,
                        maxLines = 3
                    )
                }
                IconButton(
                    onClick = { onCopyText("Supabase Anon Key", anonKey) },
                    modifier = Modifier.testTag("copy_supabase_anon_key_button")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Salin Anon Key", tint = PrimaryBlue)
                }
            }

            // Combined 1-Click Copy for Kasir
            OutlinedButton(
                onClick = {
                    val snippet = SupabaseSyncClient.buildKasirShareSnippet(supabaseUrl, anonKey)
                    onCopyText("Kode URL & Anon Key untuk Kasir", snippet)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("copy_kasir_credentials_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.2.dp, PrimaryBlue)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy URL & Anon Key (Untuk Kasir)", color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun GuideStepItem(
    stepNumber: String,
    title: String,
    description: String,
    imageRes: Int?
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "$stepNumber: $title",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = PrimaryBlue
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = SlateTextPrimary
        )
        if (imageRes != null) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = "$stepNumber - $title",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
