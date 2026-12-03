package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

data class AiGeneratedProductDraft(
    val namaProduk: String,
    val kategori: String,
    val hargaBeli: Long,
    val hargaJual: Long,
    val stok: Int,
    val satuan: String,
    val kodeBarcode: String,
    val deskripsiSingkat: String,
    val imagePrompt: String
)

/**
 * Generates structured product metadata (via gemini-4-hydrogen + gemini-3.5-flash-lite failover)
 * and commercial product photography (via gemini-nano-banana-2.1 + gemini-3.1-flash-lite-image failover)
 * through Firebase AI Logic.
 */
class AiProductGenerator(private val context: Context) {

    companion object {
        private const val TAG = "AiProductGenerator"
        private const val PRIMARY_TIMEOUT_MS = 35_000L
        private const val FALLBACK_TIMEOUT_MS = 45_000L
        private const val PRIMARY_IMAGE_TIMEOUT_MS = 45_000L
        private const val FALLBACK_IMAGE_TIMEOUT_MS = 45_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val productSchema = Schema.obj(
        properties = mapOf(
            "nama_produk" to Schema.string(description = "Nama produk komersial singkat dan jelas dalam Bahasa Indonesia"),
            "kategori" to Schema.string(description = "Kategori produk seperti Makanan, Minuman, Snack, Sembako, Elektronik, Pakaian, Alat Tulis, Lainnya"),
            "harga_beli" to Schema.integer(description = "Estimasi harga modal/HPP dalam Rupiah (angka bulat tanpa titik/Rp)"),
            "harga_jual" to Schema.integer(description = "Estimasi harga jual retail yang wajar dalam Rupiah, lebih tinggi dari harga_beli"),
            "stok_awal" to Schema.integer(description = "Saran jumlah stok awal minimal 10"),
            "satuan" to Schema.string(description = "Satuan pendek seperti pcs, cup, btl, box, kg, pack"),
            "kode_barcode" to Schema.string(description = "Kode barcode numerik 13 digit dimulai dengan 899"),
            "deskripsi_singkat" to Schema.string(description = "Deskripsi singkat 1 kalimat mengenai produk"),
            "image_prompt" to Schema.string(description = "Detailed studio product photography prompt in English describing the product cleanly on a soft neutral backdrop")
        ),
        optionalProperties = listOf("deskripsi_singkat")
    )

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = productSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryImageModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val fallbackImageModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-lite-image",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        val message = e.message.orEmpty().lowercase()
        if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
            return false
        }
        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
            TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long,
        fallbackTimeoutMs: Long,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Primary model hit non-transient failure", e)
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    fun formatAiError(err: Throwable, isImageStep: Boolean = false): String {
        Log.e(TAG, "AI product error (isImageStep=$isImageStep)", err)
        val raw = err.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            err is TimeoutCancellationException || err is RequestTimeoutException || "timeout" in lower || "deadline exceeded" in lower -> {
                if (isImageStep) {
                    "Waktu pembuatan foto AI habis. Periksa koneksi internet Anda lalu tekan Buat Ulang Foto."
                } else {
                    "Waktu pembuatan detail produk AI habis. Periksa koneksi internet Anda lalu coba lagi."
                }
            }
            "app check" in lower || "403" in lower || "attestation" in lower || "forbidden" in lower -> {
                "Verifikasi keamanan Firebase App Check / izin AI ditolak (403). Pastikan layanan Firebase AI Logic aktif & perangkat terhubung."
            }
            err is QuotaExceededException || "quota" in lower || "billing" in lower || "blaze" in lower || "resource_exhausted" in lower || "429" in lower -> {
                if (isImageStep) {
                    "Kuota / akses model foto AI sedang terbatas (memerlukan paket Firebase Blaze atau kuota harian habis)."
                } else {
                    "Kuota AI sementara penuh (429/Quota). Coba beberapa saat lagi."
                }
            }
            "unable to resolve host" in lower || "failed to connect" in lower || "network" in lower || err is java.io.IOException -> {
                "Koneksi internet tidak stabil atau terputus saat menghubungi layanan AI."
            }
            raw.isNotBlank() -> raw
            else -> if (isImageStep) "Gagal membuat foto produk AI." else "Gagal membuat detail produk AI."
        }
    }

    suspend fun generateProductMetadata(
        userPrompt: String,
        referenceUri: Uri? = null
    ): AiGeneratedProductDraft = withContext(Dispatchers.IO) {
        val refBitmap = referenceUri?.let { decodeScaledBitmap(it, 1024) }
        val instruction = buildString {
            appendLine("Kamu adalah asisten katalog POS UMKM Indonesia.")
            appendLine("Buatkan detail produk lengkap berdasarkan deskripsi pengguna: \"$userPrompt\".")
            if (refBitmap != null) {
                appendLine("Perhatikan juga gambar referensi yang dilampirkan untuk menentukan nama, kategori, dan prompt foto produk yang akurat.")
            }
            appendLine("Pastikan harga_beli dan harga_jual realistis untuk pasar Indonesia dan harga_jual > harga_beli.")
        }

        val rawText = runWithFallback(
            primary = primaryTextModel,
            fallback = fallbackTextModel,
            primaryTimeoutMs = PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_TIMEOUT_MS
        ) { model ->
            val sb = StringBuilder()
            val flow = if (refBitmap != null) {
                model.generateContentStream(
                    content {
                        image(refBitmap)
                        text(instruction)
                    }
                )
            } else {
                model.generateContentStream(instruction)
            }
            flow.collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val jsonText = extractJsonObject(rawText)
        if (jsonText.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }

        val obj = JSONObject(jsonText)
        val rawBarcode = obj.optString("kode_barcode", "").filter { it.isDigit() }
        val barcode = if (rawBarcode.length >= 8) rawBarcode.take(13) else "899${System.currentTimeMillis().toString().takeLast(10)}"
        val hargaBeli = obj.optLong("harga_beli", 10_000L).coerceAtLeast(500L)
        val hargaJual = obj.optLong("harga_jual", hargaBeli + 5_000L).coerceAtLeast(hargaBeli)

        AiGeneratedProductDraft(
            namaProduk = obj.optString("nama_produk", userPrompt.take(40)).ifBlank { userPrompt.take(40) },
            kategori = obj.optString("kategori", "Umum").ifBlank { "Umum" },
            hargaBeli = hargaBeli,
            hargaJual = hargaJual,
            stok = obj.optInt("stok_awal", 20).coerceAtLeast(1),
            satuan = obj.optString("satuan", "pcs").ifBlank { "pcs" },
            kodeBarcode = barcode,
            deskripsiSingkat = obj.optString("deskripsi_singkat", ""),
            imagePrompt = obj.optString(
                "image_prompt",
                "Professional studio product photograph of $userPrompt, centered, soft clean commercial lighting, neutral light gray studio background, sharp focus, no text overlay"
            )
        )
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) {
            trimmed.substring(start, end + 1)
        } else {
            trimmed
        }
    }

    suspend fun generateProductImage(
        imagePrompt: String,
        referenceUri: Uri? = null
    ): Pair<Bitmap, File> = withContext(Dispatchers.IO) {
        val refBitmap = referenceUri?.let { decodeScaledBitmap(it, 1024) }
        val promptToUse = "Commercial e-commerce studio product photo: $imagePrompt. Clean neutral background, soft natural shadows, crisp product framing, no text watermark."

        val bitmap = runWithFallback(
            primary = primaryImageModel,
            fallback = fallbackImageModel,
            primaryTimeoutMs = PRIMARY_IMAGE_TIMEOUT_MS,
            fallbackTimeoutMs = FALLBACK_IMAGE_TIMEOUT_MS
        ) { model ->
            val response = if (refBitmap != null) {
                model.generateContent(
                    content {
                        image(refBitmap)
                        text(promptToUse)
                    }
                )
            } else {
                model.generateContent(promptToUse)
            }
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
                ?: throw IllegalStateException("Model gambar AI tidak menghasilkan foto produk.")
        }

        val savedFile = saveBitmapToLocalImages(bitmap, "ai_prd")
        bitmap to savedFile
    }

    fun saveBitmapToLocalImages(bitmap: Bitmap, prefix: String = "ai_prd"): File {
        val dir = File(context.filesDir, "local_images").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        val maxSide = 800
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else bitmap
        val baos = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, 86, baos)
        file.writeBytes(baos.toByteArray())
        return file
    }

    private fun decodeScaledBitmap(uri: Uri, maxSide: Int): Bitmap? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
            if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else decoded
        }.getOrNull()
    }
}
