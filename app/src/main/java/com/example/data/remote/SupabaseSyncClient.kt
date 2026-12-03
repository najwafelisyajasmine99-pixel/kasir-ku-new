package com.example.data.remote

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * REST client for Supabase PostgREST + Storage APIs using OkHttp.
 * Handles bidirectional table sync, connection verification, image upload,
 * 1-click clipboard/snippet credential parsing, and SQL schema generation.
 */
object SupabaseSyncClient {

    const val DEFAULT_SUPABASE_URL = "https://rbcpjgppwyohfnsawpxi.supabase.co"
    const val PREFERRED_PROJECT_REF = "rbcpjgppwyohfnsawpxi"
    const val SUPABASE_SQL_EDITOR_URL =
        "https://supabase.com/dashboard/project/rbcpjgppwyohfnsawpxi/sql/new"
    const val SUPABASE_API_SETTINGS_URL =
        "https://supabase.com/dashboard/project/rbcpjgppwyohfnsawpxi/settings/api"
    const val SUPABASE_TOKENS_URL =
        "https://supabase.com/dashboard/account/tokens"
    const val SQL_SCRIPT_TOKEN = "130592"
    const val STORAGE_BUCKET_IMAGES = "kasir-images"

    val ALL_REQUIRED_TABLES = listOf(
        "users",
        "customers",
        "products",
        "transactions",
        "cash_flows",
        "store_settings",
        "suppliers",
        "stock_movements",
        "stock_opname"
    )

    val SUPABASE_SCHEMA_SQL: String = """
        -- =====================================================
        -- KASIR KU - SCRIPT SQL SETUP DATABASE SUPABASE
        -- Tempel di: Supabase -> SQL Editor -> Run
        -- =====================================================

        -- 1. Tabel Users (Owner & Kasir)
        CREATE TABLE IF NOT EXISTS public.users (
            id TEXT PRIMARY KEY,
            nama TEXT NOT NULL DEFAULT '',
            username TEXT NOT NULL DEFAULT '',
            password TEXT NOT NULL DEFAULT '',
            role TEXT NOT NULL DEFAULT 'Kasir',
            email TEXT NOT NULL DEFAULT '',
            foto_url TEXT NOT NULL DEFAULT ''
        );

        -- 2. Tabel Pelanggan
        CREATE TABLE IF NOT EXISTS public.customers (
            id TEXT PRIMARY KEY,
            nama TEXT NOT NULL DEFAULT '',
            no_telepon TEXT NOT NULL DEFAULT '',
            alamat TEXT NOT NULL DEFAULT '',
            catatan TEXT NOT NULL DEFAULT '',
            total_transaksi INTEGER NOT NULL DEFAULT 0,
            total_belanja BIGINT NOT NULL DEFAULT 0,
            total_hutang BIGINT NOT NULL DEFAULT 0,
            updated_at_ms BIGINT NOT NULL DEFAULT 0
        );

        -- 3. Tabel Produk
        CREATE TABLE IF NOT EXISTS public.products (
            id TEXT PRIMARY KEY,
            kode_barcode TEXT NOT NULL DEFAULT '',
            nama_produk TEXT NOT NULL DEFAULT '',
            kategori TEXT NOT NULL DEFAULT 'Umum',
            harga_beli BIGINT NOT NULL DEFAULT 0,
            harga_jual BIGINT NOT NULL DEFAULT 0,
            stok INTEGER NOT NULL DEFAULT 0,
            satuan TEXT NOT NULL DEFAULT 'pcs',
            foto_url TEXT NOT NULL DEFAULT '',
            updated_at_ms BIGINT NOT NULL DEFAULT 0
        );

        -- 4. Tabel Transaksi
        CREATE TABLE IF NOT EXISTS public.transactions (
            id_transaksi TEXT PRIMARY KEY,
            tanggal TEXT NOT NULL DEFAULT '',
            waktu TEXT NOT NULL DEFAULT '',
            kasir TEXT NOT NULL DEFAULT '',
            metode_pesanan TEXT NOT NULL DEFAULT '',
            metode_bayar TEXT NOT NULL DEFAULT '-',
            total_harga BIGINT NOT NULL DEFAULT 0,
            bayar BIGINT NOT NULL DEFAULT 0,
            kembalian BIGINT NOT NULL DEFAULT 0,
            status TEXT NOT NULL DEFAULT 'Selesai',
            detail_item_json TEXT NOT NULL DEFAULT '{}',
            customer_id TEXT,
            updated_at_ms BIGINT NOT NULL DEFAULT 0
        );

        -- 5. Tabel Arus Kas
        CREATE TABLE IF NOT EXISTS public.cash_flows (
            id_kas TEXT PRIMARY KEY,
            tanggal TEXT NOT NULL DEFAULT '',
            waktu TEXT NOT NULL DEFAULT '',
            jenis_transaksi TEXT NOT NULL DEFAULT 'Masuk',
            metode TEXT NOT NULL DEFAULT 'Tunai',
            nominal BIGINT NOT NULL DEFAULT 0,
            keterangan TEXT NOT NULL DEFAULT '',
            input_oleh TEXT NOT NULL DEFAULT ''
        );

        -- 6. Tabel Pengaturan Toko & Printer
        CREATE TABLE IF NOT EXISTS public.store_settings (
            id INTEGER PRIMARY KEY DEFAULT 1,
            nama_warung TEXT NOT NULL DEFAULT 'Warung Kasir KU',
            alamat TEXT NOT NULL DEFAULT '',
            no_telepon TEXT NOT NULL DEFAULT '',
            catatan_struk TEXT NOT NULL DEFAULT 'Terima kasih telah berbelanja!',
            logo_url TEXT NOT NULL DEFAULT '',
            printer_modul TEXT NOT NULL DEFAULT 'v1',
            printer_tipe TEXT NOT NULL DEFAULT 'Bluetooth',
            kertas_ukuran TEXT NOT NULL DEFAULT '58mm',
            tampil_alamat BOOLEAN NOT NULL DEFAULT TRUE,
            tampil_telp BOOLEAN NOT NULL DEFAULT TRUE
        );

        -- 7. Tabel Supplier (Gudang)
        CREATE TABLE IF NOT EXISTS public.suppliers (
            id TEXT PRIMARY KEY,
            nama TEXT NOT NULL DEFAULT '',
            kontak TEXT NOT NULL DEFAULT '',
            no_telepon TEXT NOT NULL DEFAULT '',
            alamat TEXT NOT NULL DEFAULT '',
            kategori_pasokan TEXT NOT NULL DEFAULT '',
            catatan TEXT NOT NULL DEFAULT '',
            updated_at_ms BIGINT NOT NULL DEFAULT 0
        );

        -- 8. Tabel Mutasi Stok / Kartu Stok Gudang
        CREATE TABLE IF NOT EXISTS public.stock_movements (
            id TEXT PRIMARY KEY,
            product_id TEXT NOT NULL DEFAULT '',
            nama_produk TEXT NOT NULL DEFAULT '',
            jenis TEXT NOT NULL DEFAULT 'MASUK',
            qty_perubahan INTEGER NOT NULL DEFAULT 0,
            stok_sebelum INTEGER NOT NULL DEFAULT 0,
            stok_sesudah INTEGER NOT NULL DEFAULT 0,
            harga_satuan BIGINT NOT NULL DEFAULT 0,
            supplier_id TEXT NOT NULL DEFAULT '',
            supplier_nama TEXT NOT NULL DEFAULT '',
            no_referensi TEXT NOT NULL DEFAULT '',
            catatan TEXT NOT NULL DEFAULT '',
            tanggal TEXT NOT NULL DEFAULT '',
            waktu TEXT NOT NULL DEFAULT '',
            petugas TEXT NOT NULL DEFAULT '',
            updated_at_ms BIGINT NOT NULL DEFAULT 0
        );

        -- 9. Tabel Riwayat Stock Opname Gudang
        CREATE TABLE IF NOT EXISTS public.stock_opname (
            id TEXT PRIMARY KEY,
            tanggal TEXT NOT NULL DEFAULT '',
            waktu TEXT NOT NULL DEFAULT '',
            product_id TEXT NOT NULL DEFAULT '',
            nama_produk TEXT NOT NULL DEFAULT '',
            stok_sistem INTEGER NOT NULL DEFAULT 0,
            stok_fisik INTEGER NOT NULL DEFAULT 0,
            selisih INTEGER NOT NULL DEFAULT 0,
            nilai_selisih BIGINT NOT NULL DEFAULT 0,
            catatan TEXT NOT NULL DEFAULT '',
            petugas TEXT NOT NULL DEFAULT ''
        );

        -- Aktifkan RLS & Buka Akses Anon Key Aplikasi POS
        ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.customers ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.transactions ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.cash_flows ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.store_settings ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.suppliers ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.stock_movements ENABLE ROW LEVEL SECURITY;
        ALTER TABLE public.stock_opname ENABLE ROW LEVEL SECURITY;

        DO $$
        DECLARE tbl TEXT;
        BEGIN
            FOREACH tbl IN ARRAY ARRAY[
                'users','customers','products','transactions','cash_flows',
                'store_settings','suppliers','stock_movements','stock_opname'
            ] LOOP
                EXECUTE format('DROP POLICY IF EXISTS "kasir_ku_allow_all" ON public.%I;', tbl);
                EXECUTE format('CREATE POLICY "kasir_ku_allow_all" ON public.%I FOR ALL USING (true) WITH CHECK (true);', tbl);
            END LOOP;
        END $$;

        -- Seed akun Owner default & Pengaturan Toko awal
        INSERT INTO public.users (id, nama, username, password, role, email, foto_url)
        VALUES ('USR-OWNER', 'Owner', 'owner', 'owner123', 'Owner', 'supabase@kasirku.app', '')
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO public.store_settings (id, nama_warung, catatan_struk)
        VALUES (1, 'Warung Kasir KU', 'Terima kasih telah berbelanja!')
        ON CONFLICT (id) DO NOTHING;

        -- Bucket Storage Publik untuk Foto Produk & Logo Toko
        INSERT INTO storage.buckets (id, name, public)
        VALUES ('kasir-images', 'kasir-images', true)
        ON CONFLICT (id) DO NOTHING;

        DROP POLICY IF EXISTS "kasir_images_public_read" ON storage.objects;
        CREATE POLICY "kasir_images_public_read" ON storage.objects
            FOR SELECT USING (bucket_id = 'kasir-images');

        DROP POLICY IF EXISTS "kasir_images_public_insert" ON storage.objects;
        CREATE POLICY "kasir_images_public_insert" ON storage.objects
            FOR INSERT WITH CHECK (bucket_id = 'kasir-images');

        DROP POLICY IF EXISTS "kasir_images_public_update" ON storage.objects;
        CREATE POLICY "kasir_images_public_update" ON storage.objects
            FOR UPDATE USING (bucket_id = 'kasir-images');
    """.trimIndent()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val URL_REGEX = Regex("https://[a-zA-Z0-9-]+\\.supabase\\.co")
    private val JWT_REGEX = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")
    private val PUBLISHABLE_REGEX = Regex("sb_publishable_[A-Za-z0-9_-]+")
    private val SBP_TOKEN_REGEX = Regex("sbp_[A-Za-z0-9_-]+")

    fun isManagementToken(value: String): Boolean =
        value.trim().startsWith("sbp_", ignoreCase = true)

    /**
     * Parses raw text/clipboard snippet or single key/token into (normalizedUrl, keyOrToken).
     * Supports:
     * - Supabase Personal Access Token (`sbp_...`) for automatic URL + Anon Key discovery
     * - Full snippet containing both URL + JWT/publishable key (or JSON / .env lines)
     * - Raw anon/publishable key alone (falls back to [fallbackUrl])
     */
    fun parseQuickConfigInput(
        rawInput: String,
        fallbackUrl: String = DEFAULT_SUPABASE_URL
    ): Pair<String, String> {
        val text = rawInput.trim()
        val cleanFallback = fallbackUrl.trim().trimEnd('/').ifBlank { DEFAULT_SUPABASE_URL }
        if (text.isBlank()) return cleanFallback to ""

        val detectedUrl = URL_REGEX.find(text)?.value?.trimEnd('/') ?: cleanFallback
        val detectedKey = SBP_TOKEN_REGEX.find(text)?.value
            ?: JWT_REGEX.find(text)?.value
            ?: PUBLISHABLE_REGEX.find(text)?.value
            ?: run {
                // Handle single line like SUPABASE_ANON_KEY=xxx or raw non-URL token
                val envLine = text.lines()
                    .firstOrNull {
                        (it.contains("ANON", ignoreCase = true) ||
                            it.contains("TOKEN", ignoreCase = true) ||
                            it.contains("KEY", ignoreCase = true)) && it.contains("=")
                    }
                    ?.substringAfter("=")
                    ?.trim()
                    ?.removeSurrounding("\"")
                    ?.removeSurrounding("'")
                when {
                    !envLine.isNullOrBlank() -> envLine
                    !text.contains(" ") && !text.startsWith("http", ignoreCase = true) -> text
                    else -> ""
                }
            }
        return detectedUrl to detectedKey.trim()
    }

    fun normalizeAnonKey(rawKey: String?): String {
        val trimmed = rawKey?.trim().orEmpty()
        return if (trimmed.equals("PASTE_SUPABASE_ANON_KEY_HERE", ignoreCase = true) ||
            trimmed.equals("null", ignoreCase = true)
        ) {
            ""
        } else {
            trimmed
        }
    }

    fun buildKasirShareSnippet(url: String, anonKey: String): String =
        "SUPABASE_URL=${url.trim().trimEnd('/')}\nSUPABASE_ANON_KEY=${anonKey.trim()}"

    fun extractSupabaseUrl(rawInput: String): String =
        URL_REGEX.find(rawInput.trim())?.value?.trimEnd('/').orEmpty()

    fun extractAnonKeyOnly(rawInput: String): String {
        val text = rawInput.trim()
        if (text.isBlank()) return ""
        return JWT_REGEX.find(text)?.value
            ?: PUBLISHABLE_REGEX.find(text)?.value
            ?: run {
                val envLine = text.lines()
                    .firstOrNull {
                        (it.contains("ANON", ignoreCase = true) ||
                            it.contains("KEY", ignoreCase = true)) && it.contains("=")
                    }
                    ?.substringAfter("=")
                    ?.trim()
                    ?.removeSurrounding("\"")
                    ?.removeSurrounding("'")
                when {
                    !envLine.isNullOrBlank() -> envLine
                    !text.contains(" ") && !text.startsWith("http", ignoreCase = true) -> text
                    else -> ""
                }
            }
    }

    fun parseProjectsAndApiKey(
        projectsJson: String,
        apiKeysJsonProvider: (projectRef: String) -> String,
        preferredRef: String = PREFERRED_PROJECT_REF
    ): Pair<String, String> {
        val projects = runCatching { JSONArray(projectsJson.trim()) }.getOrElse {
            throw IllegalStateException("Respons daftar project Supabase tidak valid.")
        }
        if (projects.length() == 0) {
            throw IllegalStateException("Akun Supabase Anda belum memiliki project. Buat project terlebih dahulu di dashboard Supabase.")
        }

        val candidates = (0 until projects.length()).mapNotNull { idx ->
            projects.optJSONObject(idx)
        }
        val selected = candidates.firstOrNull {
            it.optString("id").equals(preferredRef, ignoreCase = true)
        } ?: candidates.firstOrNull {
            it.optString("status").equals("ACTIVE_HEALTHY", ignoreCase = true)
        } ?: candidates.firstOrNull()
            ?: throw IllegalStateException("Project Supabase tidak ditemukan di akun ini.")

        val projectRef = selected.optString("id").trim()
        if (projectRef.isBlank()) {
            throw IllegalStateException("ID project Supabase kosong.")
        }

        val keysRaw = apiKeysJsonProvider(projectRef).trim()
        val apiKeys = runCatching { JSONArray(keysRaw) }.getOrElse {
            throw IllegalStateException("Respons API Key Supabase tidak valid.")
        }
        val keyObjects = (0 until apiKeys.length()).mapNotNull { idx ->
            apiKeys.optJSONObject(idx)
        }.filter { obj ->
            val key = obj.optString("api_key").trim()
            key.isNotBlank() &&
                !key.contains("••••") &&
                !key.contains("...") &&
                !key.contains("****")
        }
        val chosenKeyObj = keyObjects.firstOrNull {
            it.optString("name").equals("anon", ignoreCase = true)
        } ?: keyObjects.firstOrNull {
            it.optString("type").equals("publishable", ignoreCase = true)
        } ?: keyObjects.firstOrNull { obj ->
            val name = obj.optString("name").lowercase()
            name.contains("anon") || name.contains("publishable")
        } ?: throw IllegalStateException(
            "Anon / Publishable Key lengkap untuk project '$projectRef' tidak ditemukan. Pastikan token sbp_... memiliki izin baca API Key atau gunakan Pengaturan Manual."
        )

        val resolvedKey = chosenKeyObj.optString("api_key").trim()
        val resolvedUrl = "https://$projectRef.supabase.co"
        return resolvedUrl to resolvedKey
    }

    fun fetchProjectCredentials(
        managementToken: String,
        preferredRef: String = PREFERRED_PROJECT_REF
    ): Pair<String, String> {
        val cleanToken = managementToken.trim()
        if (!isManagementToken(cleanToken)) {
            throw IllegalArgumentException("Format Access Token harus diawali dengan 'sbp_'.")
        }

        val projectsReq = Request.Builder()
            .url("https://api.supabase.com/v1/projects")
            .addHeader("Authorization", "Bearer $cleanToken")
            .addHeader("Accept", "application/json")
            .get()
            .build()

        val projectsBody = client.newCall(projectsReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 401 || resp.code == 403) {
                throw IllegalStateException(
                    "Token Akun Supabase (sbp_...) tidak valid atau kedaluwarsa. Buat token baru di Supabase -> Account -> Access Tokens."
                )
            }
            if (!resp.isSuccessful) {
                throw IOException("Gagal membaca daftar project Supabase (HTTP ${resp.code}): ${body.take(180)}")
            }
            body
        }

        return parseProjectsAndApiKey(
            projectsJson = projectsBody,
            preferredRef = preferredRef,
            apiKeysJsonProvider = { ref ->
                val keysReq = Request.Builder()
                    .url("https://api.supabase.com/v1/projects/$ref/api-keys?reveal=true")
                    .addHeader("Authorization", "Bearer $cleanToken")
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()
                client.newCall(keysReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.code == 401 || resp.code == 403) {
                        throw IllegalStateException(
                            "Token Supabase tidak memiliki izin membaca API Key project '$ref'."
                        )
                    }
                    if (!resp.isSuccessful) {
                        throw IOException("Gagal mengambil Anon Key project '$ref' (HTTP ${resp.code}): ${body.take(180)}")
                    }
                    body
                }
            }
        )
    }

    fun buildDatabaseTag(supabaseUrl: String): String =
        "SUPABASE:${supabaseUrl.trim().trimEnd('/')}"

    fun extractReadableError(err: Throwable): String {
        val msg = err.message?.trim().orEmpty()
        return when {
            err is IOException || err.cause is IOException -> {
                msg.ifBlank { "Koneksi internet bermasalah. Periksa jaringan dan coba lagi." }
            }
            msg.isNotBlank() -> msg
            else -> "Terjadi kesalahan saat menghubungi server Supabase."
        }
    }

    fun testConnection(baseUrl: String, anonKey: String) {
        val url = baseUrl.trim().trimEnd('/')
        if (!url.startsWith("https://")) {
            throw IllegalStateException("URL Supabase harus diawali https:// (contoh: $DEFAULT_SUPABASE_URL)")
        }
        if (anonKey.isBlank()) {
            throw IllegalStateException("Supabase Anon / Publishable Key wajib diisi atau konfig terlebih dahulu.")
        }
        // Verify core tables exist & key works
        listOf("users", "products", "suppliers", "stock_movements").forEach { table ->
            val req = Request.Builder()
                .url("$url/rest/v1/$table?select=*&limit=1")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $anonKey")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    throw buildReadableSupabaseError(resp.code, table, body)
                }
            }
        }
    }

    fun fetchTable(baseUrl: String, anonKey: String, table: String): JSONArray {
        val url = baseUrl.trim().trimEnd('/')
        val req = Request.Builder()
            .url("$url/rest/v1/$table?select=*")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw buildReadableSupabaseError(resp.code, table, body)
            }
            val trimmed = body.trim()
            return if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray()
        }
    }

    fun upsertRows(
        baseUrl: String,
        anonKey: String,
        table: String,
        rows: JSONArray,
        onConflictColumn: String
    ) {
        if (rows.length() == 0) return
        val url = baseUrl.trim().trimEnd('/')
        val encodedConflict = URLEncoder.encode(onConflictColumn, "UTF-8")
        val req = Request.Builder()
            .url("$url/rest/v1/$table?on_conflict=$encodedConflict")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(rows.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                throw buildReadableSupabaseError(resp.code, table, body)
            }
        }
    }

    fun deleteByIds(
        baseUrl: String,
        anonKey: String,
        table: String,
        pkColumn: String,
        ids: Collection<String>
    ) {
        if (ids.isEmpty()) return
        val url = baseUrl.trim().trimEnd('/')
        val joined = ids.joinToString(",") { id ->
            val escaped = id.replace("\"", "\\\"")
            if (escaped.any { it == ',' || it == ' ' || it == '(' || it == ')' }) {
                "\"$escaped\""
            } else {
                escaped
            }
        }
        val encodedIn = URLEncoder.encode("($joined)", "UTF-8")
        val req = Request.Builder()
            .url("$url/rest/v1/$table?$pkColumn=in.$encodedIn")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("Prefer", "return=minimal")
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                throw buildReadableSupabaseError(resp.code, table, body)
            }
        }
    }

    fun deleteAllRows(
        baseUrl: String,
        anonKey: String,
        table: String,
        pkColumn: String
    ) {
        val url = baseUrl.trim().trimEnd('/')
        val req = Request.Builder()
            .url("$url/rest/v1/$table?$pkColumn=neq.___never_match___")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("Prefer", "return=minimal")
            .delete()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                throw buildReadableSupabaseError(resp.code, table, body)
            }
        }
    }

    fun uploadImage(
        baseUrl: String,
        anonKey: String,
        fileName: String,
        bytes: ByteArray
    ): String {
        val url = baseUrl.trim().trimEnd('/')
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val req = Request.Builder()
            .url("$url/storage/v1/object/$STORAGE_BUCKET_IMAGES/$safeName")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $anonKey")
            .addHeader("x-upsert", "true")
            .post(bytes.toRequestBody("image/jpeg".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                throw buildReadableSupabaseError(resp.code, STORAGE_BUCKET_IMAGES, body)
            }
        }
        return "$url/storage/v1/object/public/$STORAGE_BUCKET_IMAGES/$safeName"
    }

    private fun buildReadableSupabaseError(code: Int, resource: String, body: String): Exception {
        val lower = body.lowercase()
        val detail = runCatching { JSONObject(body).optString("message", body) }.getOrDefault(body)
        return when {
            code == 401 || lower.contains("invalid api key") || lower.contains("jwt") ->
                IllegalStateException("Supabase HTTP $code: Anon/Publishable Key tidak valid atau belum diisi.")
            code == 403 ->
                IllegalStateException("Supabase HTTP 403 pada '$resource': Akses ditolak oleh RLS Policy. Jalankan ulang Script SQL di Supabase SQL Editor.")
            code == 404 || lower.contains("pgrst205") || lower.contains("could not find the table") ->
                IllegalStateException("Tabel '$resource' belum dibuat di Supabase. Buka Install Database, salin Script SQL (token $SQL_SCRIPT_TOKEN), lalu jalankan di SQL Editor.")
            else ->
                IOException("Supabase HTTP $code ($resource): ${detail.take(220)}")
        }
    }
}
