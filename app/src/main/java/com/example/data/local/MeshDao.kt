package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MeshDao {
    // Businesses
    @Query("SELECT * FROM businesses ORDER BY name ASC")
    fun observeBusinesses(): Flow<List<BusinessEntity>>

    @Query("SELECT * FROM businesses WHERE id = :id LIMIT 1")
    suspend fun getBusiness(id: String): BusinessEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusiness(entity: BusinessEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusinesses(entities: List<BusinessEntity>)

    // Members
    @Query("SELECT * FROM business_members WHERE businessId = :businessId ORDER BY role ASC, displayName ASC")
    fun observeMembers(businessId: String): Flow<List<MemberEntity>>

    @Query("SELECT * FROM business_members WHERE businessId = :businessId AND userUid = :userUid LIMIT 1")
    suspend fun getMember(businessId: String, userUid: String): MemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(entity: MemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(entities: List<MemberEntity>)

    @Query("DELETE FROM business_members WHERE id = :id")
    suspend fun deleteMemberById(id: String)

    // Products
    @Query("SELECT * FROM products WHERE businessId = :businessId AND active = 1 ORDER BY name ASC")
    fun observeProducts(businessId: String): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProduct(id: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(entity: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(entities: List<ProductEntity>)

    // Customers
    @Query("SELECT * FROM customers WHERE businessId = :businessId ORDER BY name ASC")
    fun observeCustomers(businessId: String): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomer(id: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(entity: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(entities: List<CustomerEntity>)

    // Sales
    @Query("SELECT * FROM sales WHERE businessId = :businessId ORDER BY occurredAtMillis DESC")
    fun observeSales(businessId: String): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE id = :id LIMIT 1")
    suspend fun getSale(id: String): SaleEntity?

    @Query("SELECT * FROM sales WHERE businessId = :businessId AND customerId = :customerId AND status = 'ACTIVA' ORDER BY occurredAtMillis ASC")
    suspend fun getActiveSalesForCustomer(businessId: String, customerId: String): List<SaleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSale(entity: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSales(entities: List<SaleEntity>)

    // Customer Payments
    @Query("SELECT * FROM payments WHERE businessId = :businessId ORDER BY occurredAtMillis DESC")
    fun observePayments(businessId: String): Flow<List<CustomerPaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(entity: CustomerPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayments(entities: List<CustomerPaymentEntity>)

    // Expenses
    @Query("SELECT * FROM expenses WHERE businessId = :businessId ORDER BY occurredAtMillis DESC")
    fun observeExpenses(businessId: String): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(entity: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenses(entities: List<ExpenseEntity>)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: String)

    // Cash Sessions
    @Query("SELECT * FROM cash_sessions WHERE businessId = :businessId ORDER BY openedAtMillis DESC")
    fun observeCashSessions(businessId: String): Flow<List<CashSessionEntity>>

    @Query("SELECT * FROM cash_sessions WHERE id = :id LIMIT 1")
    suspend fun getCashSession(id: String): CashSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashSession(entity: CashSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashSessions(entities: List<CashSessionEntity>)

    // Cash Movements
    @Query("SELECT * FROM cash_movements WHERE businessId = :businessId ORDER BY occurredAtMillis DESC")
    fun observeCashMovements(businessId: String): Flow<List<CashMovementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashMovement(entity: CashMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashMovements(entities: List<CashMovementEntity>)

    // Notifications
    @Query("SELECT * FROM notifications WHERE businessId = :businessId ORDER BY createdAtMillis DESC")
    fun observeNotifications(businessId: String): Flow<List<AppNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotification(entity: AppNotificationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotifications(entities: List<AppNotificationEntity>)

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteNotificationById(id: String)

    // Audit Logs
    @Query("SELECT * FROM audit_logs WHERE businessId = :businessId ORDER BY occurredAtMillis DESC LIMIT 200")
    fun observeAuditLogs(businessId: String): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLog(entity: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLogs(entities: List<AuditLogEntity>)

    // Invitations
    @Query("SELECT * FROM invitations ORDER BY updatedAtMillis DESC")
    fun observeInvitations(): Flow<List<InvitationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvitation(entity: InvitationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvitations(entities: List<InvitationEntity>)

    // Offline Pending Sync Queue
    @Query("SELECT * FROM pending_sync_ops ORDER BY createdAtMillis ASC")
    fun observePendingOps(): Flow<List<PendingSyncOpEntity>>

    @Query("SELECT * FROM pending_sync_ops ORDER BY createdAtMillis ASC")
    suspend fun getPendingOpsSnapshot(): List<PendingSyncOpEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOp(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops WHERE opId = :opId")
    suspend fun deletePendingOp(opId: String)

    @Query("UPDATE pending_sync_ops SET retryCount = retryCount + 1, lastError = :error WHERE opId = :opId")
    suspend fun markOpFailed(opId: String, error: String)

    @Query("DELETE FROM pending_sync_ops")
    suspend fun clearAllPendingOps()

    // Clear all local tables on account switch / sign out
    @Query("DELETE FROM businesses")
    suspend fun clearBusinesses()
    @Query("DELETE FROM business_members")
    suspend fun clearMembers()
    @Query("DELETE FROM products")
    suspend fun clearProducts()
    @Query("DELETE FROM customers")
    suspend fun clearCustomers()
    @Query("DELETE FROM sales")
    suspend fun clearSales()
    @Query("DELETE FROM payments")
    suspend fun clearPayments()
    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()
    @Query("DELETE FROM cash_sessions")
    suspend fun clearCashSessions()
    @Query("DELETE FROM cash_movements")
    suspend fun clearCashMovements()
    @Query("DELETE FROM notifications")
    suspend fun clearNotifications()
    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()
    @Query("DELETE FROM invitations")
    suspend fun clearInvitations()
}
