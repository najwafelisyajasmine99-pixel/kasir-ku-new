package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.SupabaseSyncClient
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateTextPrimary
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.KasirViewModel

@Composable
fun KasirSetupScreen(
    viewModel: KasirViewModel,
    onNavigateToLogin: () -> Unit,
    onSwitchToOwnerSetup: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findKasirActivity() }
    val clipboardManager = LocalClipboardManager.current

    var supabaseUrlDraft by remember { mutableStateOf("") }
    var supabaseAnonKeyDraft by remember { mutableStateOf("") }

    BackHandler {
        activity?.finish()
    }

    fun applySmartPaste(rawText: String) {
        val extractedUrl = SupabaseSyncClient.extractSupabaseUrl(rawText)
        val extractedKey = SupabaseSyncClient.extractAnonKeyOnly(rawText)
        if (extractedUrl.isNotBlank()) {
            supabaseUrlDraft = extractedUrl
        }
        if (extractedKey.isNotBlank()) {
            supabaseAnonKeyDraft = extractedKey
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_kasir_ku),
                    contentDescription = "Logo Kasir KU",
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(22.dp))
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Hubungkan Perangkat Kasir",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = SlateTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tempel atau masukkan URL Supabase dan Kode Anon Key dari Owner, lalu klik Simpan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateTextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(22.dp))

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
                        OutlinedButton(
                            onClick = {
                                val clip = clipboardManager.getText()?.text.orEmpty().trim()
                                if (clip.isBlank()) {
                                    viewModel.emitMessage("Clipboard masih kosong.")
                                } else {
                                    val beforeUrl = supabaseUrlDraft
                                    val beforeKey = supabaseAnonKeyDraft
                                    applySmartPaste(clip)
                                    if (supabaseUrlDraft == beforeUrl && supabaseAnonKeyDraft == beforeKey && !clip.contains("\n")) {
                                        if (clip.startsWith("http", ignoreCase = true)) {
                                            supabaseUrlDraft = clip
                                        } else {
                                            supabaseAnonKeyDraft = clip
                                        }
                                    }
                                    viewModel.emitMessage("Kode dari clipboard ditempelkan.")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("kasir_setup_paste_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, PrimaryBlue)
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Tempel Kode dari Clipboard", color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedTextField(
                            value = supabaseUrlDraft,
                            onValueChange = { incoming ->
                                val parsedUrl = SupabaseSyncClient.extractSupabaseUrl(incoming)
                                val parsedKey = SupabaseSyncClient.extractAnonKeyOnly(incoming)
                                if (parsedUrl.isNotBlank() && parsedKey.isNotBlank()) {
                                    supabaseUrlDraft = parsedUrl
                                    supabaseAnonKeyDraft = parsedKey
                                } else {
                                    supabaseUrlDraft = incoming
                                }
                            },
                            label = { Text("URL Supabase") },
                            placeholder = { Text("https://xxxxx.supabase.co") },
                            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("kasir_setup_url_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(
                            value = supabaseAnonKeyDraft,
                            onValueChange = { incoming ->
                                val parsedUrl = SupabaseSyncClient.extractSupabaseUrl(incoming)
                                val parsedKey = SupabaseSyncClient.extractAnonKeyOnly(incoming)
                                if (parsedUrl.isNotBlank() && parsedKey.isNotBlank()) {
                                    supabaseUrlDraft = parsedUrl
                                    supabaseAnonKeyDraft = parsedKey
                                } else {
                                    supabaseAnonKeyDraft = incoming
                                }
                            },
                            label = { Text("Kode Anon Key Supabase") },
                            placeholder = { Text("Tempel eyJ... atau sb_publishable_...") },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("kasir_setup_key_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Button(
                            onClick = {
                                viewModel.connectSupabaseForKasir(
                                    rawUrl = supabaseUrlDraft,
                                    rawAnonKey = supabaseAnonKeyDraft,
                                    onSuccess = onNavigateToLogin
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("kasir_setup_save_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Simpan & Hubungkan", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                TextButton(
                    onClick = {
                        viewModel.completeRoleOnboarding("OWNER") {
                            onSwitchToOwnerSetup()
                        }
                    },
                    modifier = Modifier.testTag("kasir_setup_switch_owner_button")
                ) {
                    Text("Anda Owner? Buka Halaman Setup Lengkap", color = PrimaryBlue)
                }
            }
        }
    }
}

private tailrec fun Context.findKasirActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findKasirActivity()
    else -> null
}
