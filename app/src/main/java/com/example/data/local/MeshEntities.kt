package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "businesses")
data class BusinessEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String = "Comercio",
    val phone: String = "",
    val address: String = "",
    val currency: String = "PEN",
    val ownerUid: String,
    val memberUidsCsv: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
) {
    fun memberUidsList(): List<String> =
        memberUidsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}

@Entity(tableName = "business_members")
data class MemberEntity(
    @PrimaryKey val id: String, // "${businessId}__${userUid}"
    val businessId: String,
    val userUid: String,
    val email: String,
    val displayName: String,
    val role: String, // PROPIETARIO | ADMINISTRADOR | CAJERO
    val canViewReports: Boolean = true,
    val canManageProducts: Boolean = true,
    val canManageExpenses: Boolean = true,
    val canVoidSales: Boolean = false,
    val canCloseCash: Boolean = true,
    val active: Boolean = true,
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val salePrice: Double,
    val costPrice: Double,
    val active: Boolean = true,
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val phone: String = "",
    val notes: String = "",
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

data class SaleLineItem(
    val productId: String,
    val name: String,
    val qty: Double,
    val unitPrice: Double,
    val unitCost: Double,
) {
    val subtotal: Double get() = qty * unitPrice
    val costTotal: Double get() = qty * unitCost

    fun toJson(): JSONObject = JSONObject().apply {
        put("productId", productId)
        put("name", name)
        put("qty", qty)
        put("unitPrice", unitPrice)
        put("unitCost", unitCost)
    }

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "name" to name,
        "qty" to qty,
        "unitPrice" to unitPrice,
        "unitCost" to unitCost,
    )

    companion object {
        fun fromJson(obj: JSONObject): SaleLineItem = SaleLineItem(
            productId = obj.optString("productId", ""),
            name = obj.optString("name", "Producto"),
            qty = obj.optDouble("qty", 1.0),
            unitPrice = obj.optDouble("unitPrice", 0.0),
            unitCost = obj.optDouble("unitCost", 0.0),
        )
    }
}

fun encodeSaleItems(items: List<SaleLineItem>): String {
    val arr = JSONArray()
    items.forEach { arr.put(it.toJson()) }
    return arr.toString()
}

fun decodeSaleItems(json: String): List<SaleLineItem> = try {
    val arr = JSONArray(json)
    buildList {
        for (i in 0 until arr.length()) {
            add(SaleLineItem.fromJson(arr.getJSONObject(i)))
        }
    }
} catch (_: Exception) {
    emptyList()
}

@Entity(tableName = "sales")
data class SaleEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val itemsJson: String,
    val total: Double,
    val totalCost: Double,
    val paidAmount: Double,
    val saleType: String, // CONTADO | CREDITO
    val paymentMethod: String, // EFECTIVO | YAPE
    val status: String = "ACTIVA", // ACTIVA | ANULADA
    val voidReason: String = "",
    val voidedByUid: String = "",
    val voidedByName: String = "",
    val workerUid: String,
    val workerName: String,
    val occurredAtMillis: Long,
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
) {
    val items: List<SaleLineItem> get() = decodeSaleItems(itemsJson)
    val pendingDebt: Double
        get() = if (status == "ACTIVA") (total - paidAmount).coerceAtLeast(0.0) else 0.0
}

@Entity(tableName = "payments")
data class CustomerPaymentEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val saleId: String = "",
    val amount: Double,
    val paymentMethod: String, // EFECTIVO | YAPE
    val note: String = "",
    val workerUid: String,
    val workerName: String,
    val occurredAtMillis: Long,
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val concept: String,
    val amount: Double,
    val paymentMethod: String, // EFECTIVO | YAPE
    val productCost: Boolean = false,
    val productId: String = "",
    val productName: String = "",
    val workerUid: String,
    val workerName: String,
    val occurredAtMillis: Long,
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "cash_sessions")
data class CashSessionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val status: String, // ABIERTA | CERRADA
    val openingCash: Double,
    val openingYape: Double,
    val expectedCash: Double? = null,
    val expectedYape: Double? = null,
    val countedCash: Double? = null,
    val countedYape: Double? = null,
    val openedByUid: String,
    val openedByName: String,
    val closedByUid: String = "",
    val closedByName: String = "",
    val openedAtMillis: Long,
    val closedAtMillis: Long? = null,
    val closingNote: String = "",
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "cash_movements")
data class CashMovementEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val sessionId: String,
    val movementType: String, // INGRESO | EGRESO | RETIRO
    val paymentMethod: String, // EFECTIVO | YAPE
    val amount: Double,
    val concept: String,
    val workerUid: String,
    val workerName: String,
    val occurredAtMillis: Long,
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "notifications")
data class AppNotificationEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val notifType: String, // DEUDA | RECORDATORIO | CIERRE_CAJA | NEGOCIO
    val title: String,
    val body: String,
    val customerId: String = "",
    val readFlag: Boolean = false,
    val dueAtMillis: Long? = null,
    val ownerUid: String,
    val memberUidsCsv: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val actorUid: String,
    val actorName: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val summary: String,
    val occurredAtMillis: Long,
    val ownerUid: String,
    val memberUidsCsv: String,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "invitations")
data class InvitationEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val businessName: String,
    val email: String,
    val role: String,
    val status: String, // PENDIENTE | ACEPTADA | RECHAZADA
    val invitedByUid: String,
    val invitedByName: String,
    val acceptedByUid: String = "",
    val acceptedByName: String = "",
    val ownerUid: String,
    val memberUidsCsv: String,
    val updatedAtMillis: Long,
    val syncState: String = SYNC_PENDING,
)

@Entity(tableName = "pending_sync_ops")
data class PendingSyncOpEntity(
    @PrimaryKey val opId: String,
    val businessId: String,
    val entityType: String,
    val entityId: String,
    val operation: String, // CREATE | UPDATE | DELETE
    val payloadJson: String,
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

const val SYNC_PENDING = "PENDING"
const val SYNC_SYNCED = "SYNCED"
const val SYNC_ERROR = "ERROR"
