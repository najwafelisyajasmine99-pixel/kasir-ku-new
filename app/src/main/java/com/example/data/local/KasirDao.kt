package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface KasirDao {

    // Users
    @Query("SELECT * FROM users ORDER BY role DESC, nama ASC")
    fun observeUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users")
    suspend fun getUsersOnce(): List<UserEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsers(users: List<UserEntity>)

    @Query("SELECT * FROM users WHERE pendingSync = 1")
    fun observePendingSyncUsers(): Flow<List<UserEntity>>

    @Query("UPDATE users SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun markAllUsersSynced()

    @Query("DELETE FROM users WHERE id = :id")
    suspend fun deleteUserById(id: String)

    @Query("DELETE FROM users")
    suspend fun clearUsers()

    // Customers (Offline-First Local Persistence)
    @Query("SELECT * FROM customers ORDER BY nama ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query(
        "SELECT * FROM customers WHERE nama LIKE '%' || :query || '%' OR noTelepon LIKE '%' || :query || '%' ORDER BY nama ASC"
    )
    fun searchCustomers(query: String): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE totalHutang > 0 ORDER BY totalHutang DESC, nama ASC")
    fun observeDebtCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE pendingSync = 1")
    fun observePendingSyncCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers ORDER BY nama ASC")
    suspend fun getCustomersOnce(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE noTelepon = :phone AND noTelepon != '' LIMIT 1")
    suspend fun getCustomerByPhone(phone: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE LOWER(nama) = LOWER(:name) LIMIT 1")
    suspend fun getCustomerByName(name: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomers(customers: List<CustomerEntity>)

    @Query("UPDATE customers SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun markAllCustomersSynced()

    @Query("DELETE FROM customers WHERE id = :id")
    suspend fun deleteCustomerById(id: String)

    @Query("DELETE FROM customers WHERE id IN (:ids)")
    suspend fun deleteCustomersByIds(ids: List<String>)

    @Query("DELETE FROM customers")
    suspend fun clearCustomers()

    // Products
    @Query("SELECT * FROM products ORDER BY namaProduk ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE kategori = :category ORDER BY namaProduk ASC")
    fun observeProductsByCategory(category: String): Flow<List<ProductEntity>>

    @Query(
        "SELECT * FROM products WHERE namaProduk LIKE '%' || :query || '%' OR kodeBarcode LIKE '%' || :query || '%' ORDER BY namaProduk ASC"
    )
    fun searchProducts(query: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE stok <= :threshold ORDER BY stok ASC, namaProduk ASC")
    fun observeLowStockProducts(threshold: Int = 5): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE pendingSync = 1")
    fun observePendingSyncProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products")
    suspend fun getProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE kodeBarcode = :barcode LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProducts(products: List<ProductEntity>)

    @Query(
        "UPDATE products SET stok = :newStock, updatedAtMs = :updatedAtMs, pendingSync = :pendingSync WHERE id = :productId"
    )
    suspend fun updateProductStock(
        productId: String,
        newStock: Int,
        updatedAtMs: Long = System.currentTimeMillis(),
        pendingSync: Boolean = true
    )

    @Query("UPDATE products SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun markAllProductsSynced()

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProductById(id: String)

    @Query("DELETE FROM products WHERE id IN (:ids)")
    suspend fun deleteProductsByIds(ids: List<String>)

    @Query("DELETE FROM products")
    suspend fun clearProducts()

    // Transactions & Line Items
    @Query("SELECT * FROM transactions ORDER BY tanggal DESC, waktu DESC, idTransaksi DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = :status ORDER BY tanggal DESC, waktu DESC, idTransaksi DESC")
    fun observeTransactionsByStatus(status: String): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE tanggal BETWEEN :startDate AND :endDate ORDER BY tanggal DESC, waktu DESC, idTransaksi DESC"
    )
    fun observeTransactionsByDateRange(startDate: String, endDate: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE customerId = :customerId ORDER BY tanggal DESC, waktu DESC")
    fun observeTransactionsByCustomer(customerId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE pendingSync = 1")
    fun observePendingSyncTransactions(): Flow<List<TransactionEntity>>

    @Transaction
    @Query("SELECT * FROM transactions ORDER BY tanggal DESC, waktu DESC, idTransaksi DESC")
    fun observeTransactionsWithItems(): Flow<List<TransactionWithItems>>

    @Transaction
    @Query("SELECT * FROM transactions WHERE idTransaksi = :id LIMIT 1")
    suspend fun getTransactionWithItems(id: String): TransactionWithItems?

    @Query("SELECT * FROM transactions ORDER BY tanggal DESC, waktu DESC")
    suspend fun getTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE idTransaksi = :id LIMIT 1")
    suspend fun getTransactionById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionItems(items: List<TransactionItemEntity>)

    @Query("DELETE FROM transaction_items WHERE transactionId = :transactionId")
    suspend fun deleteTransactionItems(transactionId: String)

    @Transaction
    suspend fun saveTransactionWithItems(
        transaction: TransactionEntity,
        items: List<TransactionItemEntity>
    ) {
        upsertTransaction(transaction)
        deleteTransactionItems(transaction.idTransaksi)
        if (items.isNotEmpty()) {
            insertTransactionItems(items)
        }
    }

    @Query("UPDATE transactions SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun markAllTransactionsSynced()

    @Query("DELETE FROM transactions WHERE idTransaksi = :id")
    suspend fun deleteTransactionById(id: String)

    @Query("DELETE FROM transactions WHERE idTransaksi IN (:ids)")
    suspend fun deleteTransactionsByIds(ids: List<String>)

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    // Cash Flows
    @Query("SELECT * FROM cash_flows ORDER BY tanggal DESC, waktu DESC, idKas DESC")
    fun observeCashFlows(): Flow<List<CashFlowEntity>>

    @Query("SELECT * FROM cash_flows WHERE pendingSync = 1")
    fun observePendingSyncCashFlows(): Flow<List<CashFlowEntity>>

    @Query("SELECT * FROM cash_flows ORDER BY tanggal DESC, waktu DESC")
    suspend fun getCashFlowsOnce(): List<CashFlowEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashFlow(cashFlow: CashFlowEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashFlows(cashFlows: List<CashFlowEntity>)

    @Query("UPDATE cash_flows SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun markAllCashFlowsSynced()

    @Query("DELETE FROM cash_flows WHERE idKas = :id")
    suspend fun deleteCashFlowById(id: String)

    @Query("DELETE FROM cash_flows WHERE idKas IN (:ids)")
    suspend fun deleteCashFlowsByIds(ids: List<String>)

    @Query("DELETE FROM cash_flows")
    suspend fun clearCashFlows()

    // Store Settings
    @Query("SELECT * FROM store_settings WHERE id = 1 LIMIT 1")
    fun observeStoreSettings(): Flow<StoreSettingsEntity?>

    @Query("SELECT * FROM store_settings WHERE id = 1 LIMIT 1")
    suspend fun getStoreSettingsOnce(): StoreSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStoreSettings(settings: StoreSettingsEntity)

    @Query("UPDATE store_settings SET pendingSync = 0 WHERE pendingSync = 1")
    suspend fun markStoreSettingsSynced()

    // Suppliers (Gudang)
    @Query("SELECT * FROM suppliers ORDER BY nama ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE pendingSync = 1")
    fun observePendingSyncSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers ORDER BY nama ASC")
    suspend fun getSuppliersOnce(): List<SupplierEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupplier(supplier: SupplierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSuppliers(suppliers: List<SupplierEntity>)

    @Query("DELETE FROM suppliers WHERE id = :id")
    suspend fun deleteSupplierById(id: String)

    @Query("DELETE FROM suppliers")
    suspend fun clearSuppliers()

    // Stock Movements (Kartu Stok Gudang)
    @Query("SELECT * FROM stock_movements ORDER BY tanggal DESC, waktu DESC, updatedAtMs DESC")
    fun observeStockMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE pendingSync = 1")
    fun observePendingSyncStockMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY tanggal DESC, waktu DESC, updatedAtMs DESC")
    suspend fun getStockMovementsOnce(): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovements(movements: List<StockMovementEntity>)

    @Query("DELETE FROM stock_movements")
    suspend fun clearStockMovements()

    // Stock Opname
    @Query("SELECT * FROM stock_opname ORDER BY tanggal DESC, waktu DESC")
    fun observeStockOpnames(): Flow<List<StockOpnameEntity>>

    @Query("SELECT * FROM stock_opname WHERE pendingSync = 1")
    fun observePendingSyncStockOpnames(): Flow<List<StockOpnameEntity>>

    @Query("SELECT * FROM stock_opname ORDER BY tanggal DESC, waktu DESC")
    suspend fun getStockOpnamesOnce(): List<StockOpnameEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockOpname(opname: StockOpnameEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockOpnames(opnames: List<StockOpnameEntity>)

    @Query("DELETE FROM stock_opname")
    suspend fun clearStockOpnames()
}
