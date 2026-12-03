package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.SessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.kasirDataStore: DataStore<Preferences> by preferencesDataStore(name = "kasir_ku_prefs")

class SessionPreferences(private val context: Context) {

    private object Keys {
        val IS_CONNECTED = booleanPreferencesKey("is_database_connected")
        val CONNECTION_LABEL = stringPreferencesKey("connection_label")
        val ACTIVE_SUPABASE_URL = stringPreferencesKey("active_supabase_url")
        val STORAGE_BUCKET = stringPreferencesKey("storage_bucket")
        val DATABASE_ID = stringPreferencesKey("database_id")
        val LOGGED_IN_USER_ID = stringPreferencesKey("logged_in_user_id")
        val LOGGED_IN_USER_ROLE = stringPreferencesKey("logged_in_user_role")
        val IS_DEMO_MODE = booleanPreferencesKey("is_demo_mode")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val TAMPIL_LOGO = booleanPreferencesKey("tampil_logo")
        val WA_STORE_NUMBER = stringPreferencesKey("wa_store_number")
        val WA_PREFER_BUSINESS = booleanPreferencesKey("wa_prefer_business")
        val PENDING_DELETED_PRODUCTS = stringSetPreferencesKey("pending_deleted_products")
        val PENDING_DELETED_USERS = stringSetPreferencesKey("pending_deleted_users")
        val PENDING_DELETED_TRANSACTIONS = stringSetPreferencesKey("pending_deleted_transactions")
        val PENDING_DELETED_CUSTOMERS = stringSetPreferencesKey("pending_deleted_customers")
        val PENDING_DELETED_CASH_FLOWS = stringSetPreferencesKey("pending_deleted_cash_flows")
        val PENDING_RESET_SALDO = booleanPreferencesKey("pending_reset_saldo")
        val CONSECUTIVE_SYNC_FAILURES = intPreferencesKey("consecutive_sync_failures")
        val SUPABASE_URL = stringPreferencesKey("supabase_url")
        val SUPABASE_ANON_KEY = stringPreferencesKey("supabase_anon_key")
        val PENDING_DELETED_SUPPLIERS = stringSetPreferencesKey("pending_deleted_suppliers")
        val HAS_COMPLETED_ROLE_ONBOARDING = booleanPreferencesKey("has_completed_role_onboarding")
        val ONBOARDED_DEVICE_ROLE = stringPreferencesKey("onboarded_device_role")
    }

    val sessionFlow: Flow<SessionState> = context.kasirDataStore.data.map { prefs ->
        val rawDbId = prefs[Keys.DATABASE_ID] ?: ""
        val validDb = rawDbId.isNotBlank() && rawDbId != "LOCAL_OFFLINE_DB"
        val isDemo = validDb && ((prefs[Keys.IS_DEMO_MODE] ?: false) || rawDbId == "DEMO_MODE_DB")
        SessionState(
            isDatabaseConnected = (prefs[Keys.IS_CONNECTED] ?: false) && validDb,
            connectionLabel = if (validDb) (prefs[Keys.CONNECTION_LABEL] ?: "") else "",
            supabaseUrl = if (validDb) (prefs[Keys.ACTIVE_SUPABASE_URL] ?: "") else "",
            storageBucket = if (validDb) (prefs[Keys.STORAGE_BUCKET] ?: "") else "",
            databaseId = if (validDb) rawDbId else "",
            loggedInUserId = if (validDb) (prefs[Keys.LOGGED_IN_USER_ID] ?: "") else "",
            loggedInUserRole = if (validDb) (prefs[Keys.LOGGED_IN_USER_ROLE] ?: "") else "",
            isDemoMode = isDemo
        )
    }

    val printerConfigFlow: Flow<Triple<String, String, Boolean>> = context.kasirDataStore.data.map { prefs ->
        Triple(
            prefs[Keys.PRINTER_ADDRESS] ?: "",
            prefs[Keys.PRINTER_NAME] ?: "",
            prefs[Keys.TAMPIL_LOGO] ?: true
        )
    }

    val waConfigFlow: Flow<Pair<String, Boolean>> = context.kasirDataStore.data.map { prefs ->
        Pair(
            prefs[Keys.WA_STORE_NUMBER] ?: "",
            prefs[Keys.WA_PREFER_BUSINESS] ?: false
        )
    }

    val supabaseUrlFlow: Flow<String> = context.kasirDataStore.data.map { prefs ->
        prefs[Keys.SUPABASE_URL] ?: ""
    }

    val supabaseAnonKeyFlow: Flow<String> = context.kasirDataStore.data.map { prefs ->
        prefs[Keys.SUPABASE_ANON_KEY] ?: ""
    }

    val consecutiveSyncFailuresFlow: Flow<Int> = context.kasirDataStore.data.map { prefs ->
        prefs[Keys.CONSECUTIVE_SYNC_FAILURES] ?: 0
    }

    suspend fun saveDatabaseConnection(
        connectionLabel: String,
        supabaseUrl: String,
        storageBucket: String,
        databaseId: String,
        isDemoMode: Boolean = false
    ) {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.IS_CONNECTED] = databaseId.isNotBlank()
            prefs[Keys.CONNECTION_LABEL] = connectionLabel
            prefs[Keys.ACTIVE_SUPABASE_URL] = supabaseUrl
            prefs[Keys.STORAGE_BUCKET] = storageBucket
            prefs[Keys.DATABASE_ID] = databaseId
            prefs[Keys.IS_DEMO_MODE] = isDemoMode
        }
    }

    suspend fun setLoggedInUserId(userId: String, userRole: String = "") {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.LOGGED_IN_USER_ID] = userId
            prefs[Keys.LOGGED_IN_USER_ROLE] = userRole
        }
    }

    suspend fun clearUserSession() {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.LOGGED_IN_USER_ID] = ""
            prefs[Keys.LOGGED_IN_USER_ROLE] = ""
        }
    }

    suspend fun disconnectDatabase() {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.IS_CONNECTED] = false
            prefs[Keys.CONNECTION_LABEL] = ""
            prefs[Keys.ACTIVE_SUPABASE_URL] = ""
            prefs[Keys.STORAGE_BUCKET] = ""
            prefs[Keys.DATABASE_ID] = ""
            prefs[Keys.LOGGED_IN_USER_ID] = ""
            prefs[Keys.LOGGED_IN_USER_ROLE] = ""
            prefs[Keys.IS_DEMO_MODE] = false
            prefs.remove(Keys.PENDING_DELETED_PRODUCTS)
            prefs.remove(Keys.PENDING_DELETED_USERS)
            prefs.remove(Keys.PENDING_DELETED_TRANSACTIONS)
            prefs.remove(Keys.PENDING_DELETED_CUSTOMERS)
            prefs.remove(Keys.PENDING_DELETED_CASH_FLOWS)
            prefs.remove(Keys.PENDING_DELETED_SUPPLIERS)
            prefs.remove(Keys.PENDING_RESET_SALDO)
            prefs.remove(Keys.CONSECUTIVE_SYNC_FAILURES)
        }
    }

    suspend fun savePrinterDevice(address: String, name: String) {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.PRINTER_ADDRESS] = address
            prefs[Keys.PRINTER_NAME] = name
        }
    }

    suspend fun saveShowLogo(showLogo: Boolean) {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.TAMPIL_LOGO] = showLogo
        }
    }

    suspend fun saveWhatsAppConfig(storeNumber: String, preferBusiness: Boolean) {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.WA_STORE_NUMBER] = storeNumber.trim()
            prefs[Keys.WA_PREFER_BUSINESS] = preferBusiness
        }
    }

    suspend fun addPendingDeletedProduct(productId: String) {
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_PRODUCTS].orEmpty().toMutableSet()
            current.add(productId)
            prefs[Keys.PENDING_DELETED_PRODUCTS] = current
        }
    }

    suspend fun addPendingDeletedProducts(productIds: Collection<String>) {
        if (productIds.isEmpty()) return
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_PRODUCTS].orEmpty().toMutableSet()
            current.addAll(productIds)
            prefs[Keys.PENDING_DELETED_PRODUCTS] = current
        }
    }

    suspend fun getPendingDeletedProducts(): Set<String> =
        context.kasirDataStore.data.first()[Keys.PENDING_DELETED_PRODUCTS].orEmpty()

    suspend fun clearPendingDeletedProducts() {
        context.kasirDataStore.edit { prefs -> prefs.remove(Keys.PENDING_DELETED_PRODUCTS) }
    }

    suspend fun addPendingDeletedUser(userId: String) {
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_USERS].orEmpty().toMutableSet()
            current.add(userId)
            prefs[Keys.PENDING_DELETED_USERS] = current
        }
    }

    suspend fun getPendingDeletedUsers(): Set<String> =
        context.kasirDataStore.data.first()[Keys.PENDING_DELETED_USERS].orEmpty()

    suspend fun clearPendingDeletedUsers() {
        context.kasirDataStore.edit { prefs -> prefs.remove(Keys.PENDING_DELETED_USERS) }
    }

    suspend fun setPendingResetSaldo(pending: Boolean) {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.PENDING_RESET_SALDO] = pending
        }
    }

    suspend fun isPendingResetSaldo(): Boolean =
        context.kasirDataStore.data.first()[Keys.PENDING_RESET_SALDO] ?: false

    suspend fun addPendingDeletedTransaction(transactionId: String) {
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_TRANSACTIONS].orEmpty().toMutableSet()
            current.add(transactionId)
            prefs[Keys.PENDING_DELETED_TRANSACTIONS] = current
        }
    }

    suspend fun addPendingDeletedTransactions(transactionIds: Collection<String>) {
        if (transactionIds.isEmpty()) return
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_TRANSACTIONS].orEmpty().toMutableSet()
            current.addAll(transactionIds)
            prefs[Keys.PENDING_DELETED_TRANSACTIONS] = current
        }
    }

    suspend fun getPendingDeletedTransactions(): Set<String> =
        context.kasirDataStore.data.first()[Keys.PENDING_DELETED_TRANSACTIONS].orEmpty()

    suspend fun clearPendingDeletedTransactions() {
        context.kasirDataStore.edit { prefs -> prefs.remove(Keys.PENDING_DELETED_TRANSACTIONS) }
    }

    suspend fun addPendingDeletedCustomer(customerId: String) {
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_CUSTOMERS].orEmpty().toMutableSet()
            current.add(customerId)
            prefs[Keys.PENDING_DELETED_CUSTOMERS] = current
        }
    }

    suspend fun addPendingDeletedCustomers(customerIds: Collection<String>) {
        if (customerIds.isEmpty()) return
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_CUSTOMERS].orEmpty().toMutableSet()
            current.addAll(customerIds)
            prefs[Keys.PENDING_DELETED_CUSTOMERS] = current
        }
    }

    suspend fun getPendingDeletedCustomers(): Set<String> =
        context.kasirDataStore.data.first()[Keys.PENDING_DELETED_CUSTOMERS].orEmpty()

    suspend fun clearPendingDeletedCustomers() {
        context.kasirDataStore.edit { prefs -> prefs.remove(Keys.PENDING_DELETED_CUSTOMERS) }
    }

    suspend fun addPendingDeletedCashFlow(cashFlowId: String) {
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_CASH_FLOWS].orEmpty().toMutableSet()
            current.add(cashFlowId)
            prefs[Keys.PENDING_DELETED_CASH_FLOWS] = current
        }
    }

    suspend fun addPendingDeletedCashFlows(cashFlowIds: Collection<String>) {
        if (cashFlowIds.isEmpty()) return
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_CASH_FLOWS].orEmpty().toMutableSet()
            current.addAll(cashFlowIds)
            prefs[Keys.PENDING_DELETED_CASH_FLOWS] = current
        }
    }

    suspend fun getPendingDeletedCashFlows(): Set<String> =
        context.kasirDataStore.data.first()[Keys.PENDING_DELETED_CASH_FLOWS].orEmpty()

    suspend fun clearPendingDeletedCashFlows() {
        context.kasirDataStore.edit { prefs -> prefs.remove(Keys.PENDING_DELETED_CASH_FLOWS) }
    }


    suspend fun getConsecutiveSyncFailures(): Int =
        context.kasirDataStore.data.first()[Keys.CONSECUTIVE_SYNC_FAILURES] ?: 0

    suspend fun incrementConsecutiveSyncFailures(): Int {
        var newValue = 0
        context.kasirDataStore.edit { prefs ->
            newValue = (prefs[Keys.CONSECUTIVE_SYNC_FAILURES] ?: 0) + 1
            prefs[Keys.CONSECUTIVE_SYNC_FAILURES] = newValue
        }
        return newValue
    }

    suspend fun resetConsecutiveSyncFailures() {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.CONSECUTIVE_SYNC_FAILURES] = 0
        }
    }

    suspend fun saveSupabaseConfig(url: String, anonKey: String) {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.SUPABASE_URL] = url.trim().trimEnd('/')
            prefs[Keys.SUPABASE_ANON_KEY] = anonKey.trim()
        }
    }

    suspend fun getSupabaseUrl(): String =
        context.kasirDataStore.data.first()[Keys.SUPABASE_URL] ?: ""

    suspend fun getSupabaseAnonKey(): String =
        context.kasirDataStore.data.first()[Keys.SUPABASE_ANON_KEY] ?: ""

    suspend fun addPendingDeletedSupplier(supplierId: String) {
        context.kasirDataStore.edit { prefs ->
            val current = prefs[Keys.PENDING_DELETED_SUPPLIERS].orEmpty().toMutableSet()
            current.add(supplierId)
            prefs[Keys.PENDING_DELETED_SUPPLIERS] = current
        }
    }

    suspend fun getPendingDeletedSuppliers(): Set<String> =
        context.kasirDataStore.data.first()[Keys.PENDING_DELETED_SUPPLIERS].orEmpty()

    suspend fun clearPendingDeletedSuppliers() {
        context.kasirDataStore.edit { prefs -> prefs.remove(Keys.PENDING_DELETED_SUPPLIERS) }
    }

    suspend fun isRoleOnboardingCompleted(): Boolean =
        context.kasirDataStore.data.first()[Keys.HAS_COMPLETED_ROLE_ONBOARDING] ?: false

    suspend fun getOnboardedDeviceRole(): String =
        context.kasirDataStore.data.first()[Keys.ONBOARDED_DEVICE_ROLE] ?: ""

    suspend fun completeRoleOnboarding(role: String) {
        context.kasirDataStore.edit { prefs ->
            prefs[Keys.HAS_COMPLETED_ROLE_ONBOARDING] = true
            prefs[Keys.ONBOARDED_DEVICE_ROLE] = role.trim().uppercase()
        }
    }

    @androidx.annotation.VisibleForTesting
    internal suspend fun resetOnboardingForTest() {
        context.kasirDataStore.edit { prefs ->
            prefs.remove(Keys.HAS_COMPLETED_ROLE_ONBOARDING)
            prefs.remove(Keys.ONBOARDED_DEVICE_ROLE)
        }
    }
}
