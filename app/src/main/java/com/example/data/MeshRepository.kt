package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.newEntityId
import com.example.core.round2
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.BusinessEntity
import com.example.data.local.CashMovementEntity
import com.example.data.local.CashSessionEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.CustomerPaymentEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvitationEntity
import com.example.data.local.MemberEntity
import com.example.data.local.MeshDao
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SYNC_PENDING
import com.example.data.local.SYNC_SYNCED
import com.example.data.local.SaleEntity
import com.example.data.local.SaleLineItem
import com.example.data.local.encodeSaleItems
import com.example.data.remote.MeshSyncEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MeshRepository(
    val dao: MeshDao,
    private val db: FirebaseFirestore,
    val syncEngine: MeshSyncEngine,
) {
    private val auth = Firebase.auth
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var businessListener: ListenerRegistration? = null
    private var receivedInvitesListener: ListenerRegistration? = null
    private var sentInvitesListener: ListenerRegistration? = null
    private val subListeners = mutableListOf<ListenerRegistration>()
    private var listeningBusinessId: String? = null

    fun observeBusinesses(): Flow<List<BusinessEntity>> = dao.observeBusinesses()
    fun observeMembers(businessId: String): Flow<List<MemberEntity>> = dao.observeMembers(businessId)
    fun observeProducts(businessId: String): Flow<List<ProductEntity>> = dao.observeProducts(businessId)
    fun observeCustomers(businessId: String): Flow<List<CustomerEntity>> = dao.observeCustomers(businessId)
    fun observeSales(businessId: String): Flow<List<SaleEntity>> = dao.observeSales(businessId)
    fun observePayments(businessId: String): Flow<List<CustomerPaymentEntity>> = dao.observePayments(businessId)
    fun observeExpenses(businessId: String): Flow<List<ExpenseEntity>> = dao.observeExpenses(businessId)
    fun observeCashSessions(businessId: String): Flow<List<CashSessionEntity>> = dao.observeCashSessions(businessId)
    fun observeCashMovements(businessId: String): Flow<List<CashMovementEntity>> = dao.observeCashMovements(businessId)
    fun observeNotifications(businessId: String): Flow<List<AppNotificationEntity>> = dao.observeNotifications(businessId)
    fun observeAuditLogs(businessId: String): Flow<List<AuditLogEntity>> = dao.observeAuditLogs(businessId)
    fun observeInvitations(): Flow<List<InvitationEntity>> = dao.observeInvitations()
    fun observePendingOps(): Flow<List<PendingSyncOpEntity>> = dao.observePendingOps()

    private fun currentUserUid(): String =
        auth.currentUser?.uid ?: error("Debes iniciar sesión con Google para continuar.")

    private fun currentUserName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "Usuario"

    private fun currentUserEmail(): String =
        auth.currentUser?.email?.lowercase() ?: ""

    fun startCoreListeners(uid: String, verifiedEmail: String?) {
        stopCoreListeners()
        if (uid.isBlank()) return

        businessListener = db.collection("businesses")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(err, OperationType.LIST, "businesses")
                    }
                    return@addSnapshotListener
                }
                val docs = snap?.documents ?: return@addSnapshotListener
                ioScope.launch {
                    val entities = docs.mapNotNull { it.toBusinessEntity() }
                    if (entities.isNotEmpty()) dao.upsertBusinesses(entities)
                }
            }

        sentInvitesListener = db.collection("invitations")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(err, OperationType.LIST, "invitations")
                    }
                    return@addSnapshotListener
                }
                val docs = snap?.documents ?: return@addSnapshotListener
                ioScope.launch {
                    dao.upsertInvitations(docs.mapNotNull { it.toInvitationEntity() })
                }
            }

        if (!verifiedEmail.isNullOrBlank()) {
            receivedInvitesListener = db.collection("invitations")
                .whereEqualTo("email", verifiedEmail.lowercase())
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        if (auth.currentUser?.uid == uid) {
                            handleFirestoreError(err, OperationType.LIST, "invitations")
                        }
                        return@addSnapshotListener
                    }
                    val docs = snap?.documents ?: return@addSnapshotListener
                    ioScope.launch {
                        dao.upsertInvitations(docs.mapNotNull { it.toInvitationEntity() })
                    }
                }
        }
    }

    fun startBusinessListeners(uid: String, businessId: String) {
        if (uid.isBlank() || businessId.isBlank()) return
        if (listeningBusinessId == businessId && subListeners.isNotEmpty()) return
        stopBusinessListeners()
        listeningBusinessId = businessId

        val base = db.collection("businesses").document(businessId)

        fun <T> listen(subName: String, mapper: (DocumentSnapshot) -> T?, save: suspend (List<T>) -> Unit) {
            val reg = base.collection(subName)
                .whereArrayContains("memberUids", uid)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        if (auth.currentUser?.uid == uid) {
                            handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/$subName")
                        }
                        return@addSnapshotListener
                    }
                    val docs = snap?.documents ?: return@addSnapshotListener
                    ioScope.launch {
                        val items = docs.mapNotNull(mapper)
                        if (items.isNotEmpty()) save(items)
                    }
                }
            subListeners.add(reg)
        }

        listen("members", { it.toMemberEntity(businessId) }, { dao.upsertMembers(it) })
        listen("products", { it.toProductEntity(businessId) }, { dao.upsertProducts(it) })
        listen("customers", { it.toCustomerEntity(businessId) }, { dao.upsertCustomers(it) })
        listen("sales", { it.toSaleEntity(businessId) }, { dao.upsertSales(it) })
        listen("payments", { it.toPaymentEntity(businessId) }, { dao.upsertPayments(it) })
        listen("expenses", { it.toExpenseEntity(businessId) }, { dao.upsertExpenses(it) })
        listen("cash_sessions", { it.toCashSessionEntity(businessId) }, { dao.upsertCashSessions(it) })
        listen("cash_movements", { it.toCashMovementEntity(businessId) }, { dao.upsertCashMovements(it) })
        listen("notifications", { it.toNotificationEntity(businessId) }, { dao.upsertNotifications(it) })
        listen("audit_logs", { it.toAuditLogEntity(businessId) }, { dao.upsertAuditLogs(it) })
    }

    fun stopBusinessListeners() {
        subListeners.forEach { it.remove() }
        subListeners.clear()
        listeningBusinessId = null
    }

    fun stopCoreListeners() {
        stopBusinessListeners()
        businessListener?.remove()
        businessListener = null
        sentInvitesListener?.remove()
        sentInvitesListener = null
        receivedInvitesListener?.remove()
        receivedInvitesListener = null
    }

    suspend fun clearLocalCache() {
        dao.clearAllPendingOps()
        dao.clearBusinesses()
        dao.clearMembers()
        dao.clearProducts()
        dao.clearCustomers()
        dao.clearSales()
        dao.clearPayments()
        dao.clearExpenses()
        dao.clearCashSessions()
        dao.clearCashMovements()
        dao.clearNotifications()
        dao.clearAuditLogs()
        dao.clearInvitations()
    }

    fun triggerSyncAsync() {
        ioScope.launch {
            syncEngine.flushPendingOps()
        }
    }

    suspend fun syncNow(): Result<Int> = syncEngine.flushPendingOps()

    private suspend fun enqueue(
        businessId: String,
        entityType: String,
        entityId: String,
        operation: String,
        payload: JSONObject,
    ) {
        dao.enqueueOp(
            PendingSyncOpEntity(
                opId = newEntityId("op"),
                businessId = businessId,
                entityType = entityType,
                entityId = entityId,
                operation = operation,
                payloadJson = payload.toString(),
                createdAtMillis = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun recordAudit(
        business: BusinessEntity,
        action: String,
        entityType: String,
        entityId: String,
        summary: String,
    ) {
        val now = System.currentTimeMillis()
        val logId = newEntityId("aud")
        val uid = currentUserUid()
        val name = currentUserName()
        val log = AuditLogEntity(
            id = logId,
            businessId = business.id,
            actorUid = uid,
            actorName = name,
            action = action.take(60),
            entityType = entityType.take(60),
            entityId = entityId,
            summary = summary.take(300),
            occurredAtMillis = now,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            syncState = SYNC_PENDING,
        )
        dao.upsertAuditLog(log)
        enqueue(
            businessId = business.id,
            entityType = "audit_logs",
            entityId = logId,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("actorUid", uid)
                put("actorName", name)
                put("action", log.action)
                put("entityType", log.entityType)
                put("entityId", entityId)
                put("summary", log.summary)
                put("occurredAtMillis", now)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(business.memberUidsList()))
            }
        )
    }

    // ---- Businesses ----
    suspend fun createBusiness(
        name: String,
        category: String,
        phone: String,
        address: String,
    ): Result<BusinessEntity> = runSafe {
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "Ingresa el nombre del negocio." }
        val uid = currentUserUid()
        val now = System.currentTimeMillis()
        val bizId = newEntityId("biz")
        val biz = BusinessEntity(
            id = bizId,
            name = cleanName,
            category = category.trim().ifEmpty { "Comercio" }.take(60),
            phone = phone.trim().take(30),
            address = address.trim().take(160),
            currency = "PEN",
            ownerUid = uid,
            memberUidsCsv = uid,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertBusiness(biz)
        enqueue(
            businessId = bizId,
            entityType = "business",
            entityId = bizId,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("name", biz.name)
                put("category", biz.category)
                put("phone", biz.phone)
                put("address", biz.address)
                put("currency", "PEN")
                put("ownerUid", uid)
                put("memberUids", JSONArray(listOf(uid)))
            }
        )

        val ownerMember = MemberEntity(
            id = "${bizId}__$uid",
            businessId = bizId,
            userUid = uid,
            email = currentUserEmail().ifEmpty { "propietario@mesh.pe" },
            displayName = currentUserName(),
            role = "PROPIETARIO",
            canViewReports = true,
            canManageProducts = true,
            canManageExpenses = true,
            canVoidSales = true,
            canCloseCash = true,
            active = true,
            ownerUid = uid,
            memberUidsCsv = uid,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertMember(ownerMember)
        enqueue(
            businessId = bizId,
            entityType = "members",
            entityId = uid,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", bizId)
                put("userUid", uid)
                put("email", ownerMember.email)
                put("displayName", ownerMember.displayName)
                put("role", "PROPIETARIO")
                put("canViewReports", true)
                put("canManageProducts", true)
                put("canManageExpenses", true)
                put("canVoidSales", true)
                put("canCloseCash", true)
                put("active", true)
                put("ownerUid", uid)
                put("memberUids", JSONArray(listOf(uid)))
            }
        )

        recordAudit(biz, "CREAR_NEGOCIO", "business", bizId, "Se creó el negocio ${biz.name}")
        triggerSyncAsync()
        biz
    }

    suspend fun updateBusiness(
        business: BusinessEntity,
        name: String,
        category: String,
        phone: String,
        address: String,
    ): Result<Unit> = runSafe {
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "El nombre del negocio es obligatorio." }
        val updated = business.copy(
            name = cleanName,
            category = category.trim().ifEmpty { "Comercio" }.take(60),
            phone = phone.trim().take(30),
            address = address.trim().take(160),
            updatedAtMillis = System.currentTimeMillis(),
            syncState = SYNC_PENDING,
        )
        dao.upsertBusiness(updated)
        enqueue(
            businessId = business.id,
            entityType = "business",
            entityId = business.id,
            operation = "UPDATE",
            payload = JSONObject().apply {
                put("name", updated.name)
                put("category", updated.category)
                put("phone", updated.phone)
                put("address", updated.address)
            }
        )
        recordAudit(updated, "EDITAR_NEGOCIO", "business", business.id, "Actualizó datos de ${updated.name}")
        triggerSyncAsync()
    }

    // ---- Products ----
    suspend fun saveProduct(
        business: BusinessEntity,
        existingId: String?,
        name: String,
        salePrice: Double,
        costPrice: Double,
    ): Result<ProductEntity> = runSafe {
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "Ingresa el nombre del producto." }
        require(salePrice >= 0.0 && costPrice >= 0.0) { "Los precios no pueden ser negativos." }
        val now = System.currentTimeMillis()
        val id = existingId ?: newEntityId("prd")
        val product = ProductEntity(
            id = id,
            businessId = business.id,
            name = cleanName,
            salePrice = salePrice.round2(),
            costPrice = costPrice.round2(),
            active = true,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertProduct(product)
        val payload = JSONObject().apply {
            if (existingId == null) {
                put("businessId", business.id)
                put("ownerUid", business.ownerUid)
            }
            put("name", product.name)
            put("salePrice", product.salePrice)
            put("costPrice", product.costPrice)
            put("active", true)
            put("memberUids", JSONArray(business.memberUidsList()))
        }
        enqueue(
            businessId = business.id,
            entityType = "products",
            entityId = id,
            operation = if (existingId == null) "CREATE" else "UPDATE",
            payload = payload,
        )
        recordAudit(
            business,
            if (existingId == null) "CREAR_PRODUCTO" else "EDITAR_PRODUCTO",
            "products",
            id,
            "${product.name} · S/ %.2f".format(product.salePrice)
        )
        triggerSyncAsync()
        product
    }

    suspend fun deleteProduct(business: BusinessEntity, product: ProductEntity): Result<Unit> = runSafe {
        val archived = product.copy(active = false, updatedAtMillis = System.currentTimeMillis(), syncState = SYNC_PENDING)
        dao.upsertProduct(archived)
        enqueue(
            businessId = business.id,
            entityType = "products",
            entityId = product.id,
            operation = "UPDATE",
            payload = JSONObject().apply {
                put("active", false)
            }
        )
        recordAudit(business, "ELIMINAR_PRODUCTO", "products", product.id, "Eliminó producto ${product.name}")
        triggerSyncAsync()
    }

    // ---- Customers ----
    suspend fun saveCustomer(
        business: BusinessEntity,
        existingId: String?,
        name: String,
        phone: String,
        notes: String,
    ): Result<CustomerEntity> = runSafe {
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "Ingresa el nombre del cliente." }
        val now = System.currentTimeMillis()
        val id = existingId ?: newEntityId("cus")
        val customer = CustomerEntity(
            id = id,
            businessId = business.id,
            name = cleanName,
            phone = phone.trim().take(30),
            notes = notes.trim().take(300),
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertCustomer(customer)
        val payload = JSONObject().apply {
            if (existingId == null) {
                put("businessId", business.id)
                put("ownerUid", business.ownerUid)
            }
            put("name", customer.name)
            put("phone", customer.phone)
            put("notes", customer.notes)
            put("memberUids", JSONArray(business.memberUidsList()))
        }
        enqueue(
            businessId = business.id,
            entityType = "customers",
            entityId = id,
            operation = if (existingId == null) "CREATE" else "UPDATE",
            payload = payload,
        )
        recordAudit(
            business,
            if (existingId == null) "CREAR_CLIENTE" else "EDITAR_CLIENTE",
            "customers",
            id,
            "Cliente ${customer.name}"
        )
        triggerSyncAsync()
        customer
    }

    // ---- Sales ----
    suspend fun registerSale(
        business: BusinessEntity,
        customer: CustomerEntity,
        items: List<SaleLineItem>,
        saleType: String, // CONTADO | CREDITO
        paymentMethod: String, // EFECTIVO | YAPE
        initialPaidAmount: Double,
    ): Result<SaleEntity> = runSafe {
        require(items.isNotEmpty()) { "Agrega al menos un producto." }
        val total = items.sumOf { it.subtotal }.round2()
        val totalCost = items.sumOf { it.costTotal }.round2()
        require(total > 0.0) { "El total debe ser mayor a S/ 0.00." }
        val paid = if (saleType == "CONTADO") total else initialPaidAmount.coerceIn(0.0, total).round2()
        val now = System.currentTimeMillis()
        val saleId = newEntityId("sal")
        val uid = currentUserUid()
        val workerName = currentUserName()

        val sale = SaleEntity(
            id = saleId,
            businessId = business.id,
            customerId = customer.id,
            customerName = customer.name,
            itemsJson = encodeSaleItems(items),
            total = total,
            totalCost = totalCost,
            paidAmount = paid,
            saleType = saleType,
            paymentMethod = paymentMethod,
            status = "ACTIVA",
            workerUid = uid,
            workerName = workerName,
            occurredAtMillis = now,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertSale(sale)

        val itemsArray = JSONArray()
        items.forEach { itemsArray.put(it.toJson()) }
        enqueue(
            businessId = business.id,
            entityType = "sales",
            entityId = saleId,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("customerId", customer.id)
                put("customerName", customer.name)
                put("items", itemsArray)
                put("total", total)
                put("totalCost", totalCost)
                put("paidAmount", paid)
                put("saleType", saleType)
                put("paymentMethod", paymentMethod)
                put("status", "ACTIVA")
                put("workerUid", uid)
                put("workerName", workerName)
                put("occurredAtMillis", now)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(business.memberUidsList()))
            }
        )

        if (sale.pendingDebt > 0.005) {
            createNotificationInternal(
                business = business,
                notifType = "DEUDA",
                title = "Nueva deuda: ${customer.name}",
                body = "Saldo pendiente de S/ %.2f por venta al crédito.".format(sale.pendingDebt),
                customerId = customer.id,
                dueAtMillis = now + 86_400_000L * 3,
            )
        }

        recordAudit(
            business,
            "REGISTRAR_VENTA",
            "sales",
            saleId,
            "Venta ${saleType.lowercase()} a ${customer.name} · S/ %.2f ($paymentMethod)".format(total)
        )
        triggerSyncAsync()
        sale
    }

    suspend fun voidSale(
        business: BusinessEntity,
        sale: SaleEntity,
        reason: String,
    ): Result<Unit> = runSafe {
        val cleanReason = reason.trim().take(300)
        require(cleanReason.isNotEmpty()) { "Indica el motivo de la anulación." }
        require(sale.status == "ACTIVA") { "Esta venta ya fue anulada." }
        val uid = currentUserUid()
        val workerName = currentUserName()
        val updated = sale.copy(
            status = "ANULADA",
            voidReason = cleanReason,
            voidedByUid = uid,
            voidedByName = workerName,
            updatedAtMillis = System.currentTimeMillis(),
            syncState = SYNC_PENDING,
        )
        dao.upsertSale(updated)
        enqueue(
            businessId = business.id,
            entityType = "sales",
            entityId = sale.id,
            operation = "UPDATE",
            payload = JSONObject().apply {
                put("status", "ANULADA")
                put("voidReason", cleanReason)
                put("voidedByUid", uid)
                put("voidedByName", workerName)
            }
        )
        recordAudit(
            business,
            "ANULAR_VENTA",
            "sales",
            sale.id,
            "Anuló venta de ${sale.customerName} (S/ %.2f): $cleanReason".format(sale.total)
        )
        triggerSyncAsync()
    }

    // ---- Debt Payments (does NOT create a new sale!) ----
    suspend fun registerDebtPayment(
        business: BusinessEntity,
        customer: CustomerEntity,
        amount: Double,
        paymentMethod: String,
        note: String,
    ): Result<Unit> = runSafe {
        require(amount > 0.0) { "Ingresa un importe mayor a S/ 0.00." }
        val openSales = dao.getActiveSalesForCustomer(business.id, customer.id)
            .filter { it.pendingDebt > 0.005 }
        val totalDebt = openSales.sumOf { it.pendingDebt }.round2()
        require(totalDebt > 0.0) { "Este cliente no tiene deuda pendiente." }

        val appliedTotal = amount.coerceAtMost(totalDebt).round2()
        var remaining = appliedTotal
        val uid = currentUserUid()
        val workerName = currentUserName()
        val now = System.currentTimeMillis()

        for (sale in openSales) {
            if (remaining <= 0.005) break
            val payForSale = remaining.coerceAtMost(sale.pendingDebt).round2()
            val newPaid = (sale.paidAmount + payForSale).coerceAtMost(sale.total).round2()
            val updatedSale = sale.copy(
                paidAmount = newPaid,
                updatedAtMillis = now,
                syncState = SYNC_PENDING,
            )
            dao.upsertSale(updatedSale)
            enqueue(
                businessId = business.id,
                entityType = "sales",
                entityId = sale.id,
                operation = "UPDATE",
                payload = JSONObject().apply {
                    put("paidAmount", newPaid)
                }
            )

            val payId = newEntityId("pay")
            val payment = CustomerPaymentEntity(
                id = payId,
                businessId = business.id,
                customerId = customer.id,
                customerName = customer.name,
                saleId = sale.id,
                amount = payForSale,
                paymentMethod = paymentMethod,
                note = note.trim().take(240),
                workerUid = uid,
                workerName = workerName,
                occurredAtMillis = now,
                ownerUid = business.ownerUid,
                memberUidsCsv = business.memberUidsCsv,
                updatedAtMillis = now,
                syncState = SYNC_PENDING,
            )
            dao.upsertPayment(payment)
            enqueue(
                businessId = business.id,
                entityType = "payments",
                entityId = payId,
                operation = "CREATE",
                payload = JSONObject().apply {
                    put("businessId", business.id)
                    put("customerId", customer.id)
                    put("customerName", customer.name)
                    put("saleId", sale.id)
                    put("amount", payForSale)
                    put("paymentMethod", paymentMethod)
                    if (payment.note.isNotEmpty()) put("note", payment.note)
                    put("workerUid", uid)
                    put("workerName", workerName)
                    put("occurredAtMillis", now)
                    put("ownerUid", business.ownerUid)
                    put("memberUids", JSONArray(business.memberUidsList()))
                }
            )
            remaining = (remaining - payForSale).round2()
        }

        recordAudit(
            business,
            "REGISTRAR_COBRO",
            "payments",
            customer.id,
            "Cobro deuda de ${customer.name} · S/ %.2f ($paymentMethod)".format(appliedTotal)
        )
        triggerSyncAsync()
    }

    // ---- Expenses ----
    suspend fun registerExpense(
        business: BusinessEntity,
        concept: String,
        amount: Double,
        paymentMethod: String,
        productCost: Boolean,
        productId: String = "",
        productName: String = "",
    ): Result<ExpenseEntity> = runSafe {
        val cleanConcept = concept.trim().take(160)
        require(cleanConcept.isNotEmpty()) { "Ingresa el concepto del gasto." }
        require(amount > 0.0) { "Ingresa un importe mayor a S/ 0.00." }
        val now = System.currentTimeMillis()
        val id = newEntityId("exp")
        val uid = currentUserUid()
        val workerName = currentUserName()

        val expense = ExpenseEntity(
            id = id,
            businessId = business.id,
            concept = cleanConcept,
            amount = amount.round2(),
            paymentMethod = paymentMethod,
            productCost = productCost,
            productId = productId.take(128),
            productName = productName.take(100),
            workerUid = uid,
            workerName = workerName,
            occurredAtMillis = now,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertExpense(expense)
        enqueue(
            businessId = business.id,
            entityType = "expenses",
            entityId = id,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("concept", expense.concept)
                put("amount", expense.amount)
                put("paymentMethod", paymentMethod)
                put("productCost", productCost)
                if (expense.productId.isNotEmpty()) put("productId", expense.productId)
                if (expense.productName.isNotEmpty()) put("productName", expense.productName)
                put("workerUid", uid)
                put("workerName", workerName)
                put("occurredAtMillis", now)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(business.memberUidsList()))
            }
        )
        recordAudit(
            business,
            "REGISTRAR_GASTO",
            "expenses",
            id,
            "${expense.concept} · S/ %.2f ($paymentMethod)".format(expense.amount)
        )
        triggerSyncAsync()
        expense
    }

    suspend fun deleteExpense(business: BusinessEntity, expense: ExpenseEntity): Result<Unit> = runSafe {
        dao.deleteExpenseById(expense.id)
        enqueue(
            businessId = business.id,
            entityType = "expenses",
            entityId = expense.id,
            operation = "DELETE",
            payload = JSONObject(),
        )
        recordAudit(business, "ELIMINAR_GASTO", "expenses", expense.id, "Eliminó gasto ${expense.concept}")
        triggerSyncAsync()
    }

    // ---- Shared Cash Register ----
    suspend fun openCashSession(
        business: BusinessEntity,
        openingCash: Double,
        openingYape: Double,
    ): Result<CashSessionEntity> = runSafe {
        require(openingCash >= 0.0 && openingYape >= 0.0) { "Los saldos iniciales no pueden ser negativos." }
        val now = System.currentTimeMillis()
        val id = newEntityId("csh")
        val uid = currentUserUid()
        val workerName = currentUserName()

        val session = CashSessionEntity(
            id = id,
            businessId = business.id,
            status = "ABIERTA",
            openingCash = openingCash.round2(),
            openingYape = openingYape.round2(),
            openedByUid = uid,
            openedByName = workerName,
            openedAtMillis = now,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertCashSession(session)
        enqueue(
            businessId = business.id,
            entityType = "cash_sessions",
            entityId = id,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("status", "ABIERTA")
                put("openingCash", session.openingCash)
                put("openingYape", session.openingYape)
                put("openedByUid", uid)
                put("openedByName", workerName)
                put("openedAtMillis", now)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(business.memberUidsList()))
            }
        )
        recordAudit(
            business,
            "ABRIR_CAJA",
            "cash_sessions",
            id,
            "Apertura caja · Efectivo S/ %.2f · Yape S/ %.2f".format(session.openingCash, session.openingYape)
        )
        triggerSyncAsync()
        session
    }

    suspend fun addCashMovement(
        business: BusinessEntity,
        session: CashSessionEntity,
        movementType: String, // INGRESO | EGRESO | RETIRO
        paymentMethod: String, // EFECTIVO | YAPE
        amount: Double,
        concept: String,
    ): Result<Unit> = runSafe {
        require(session.status == "ABIERTA") { "La caja está cerrada." }
        require(amount > 0.0) { "Ingresa un importe mayor a S/ 0.00." }
        val cleanConcept = concept.trim().take(160)
        require(cleanConcept.isNotEmpty()) { "Indica el motivo del movimiento." }
        val now = System.currentTimeMillis()
        val id = newEntityId("cmv")
        val uid = currentUserUid()
        val workerName = currentUserName()

        val movement = CashMovementEntity(
            id = id,
            businessId = business.id,
            sessionId = session.id,
            movementType = movementType,
            paymentMethod = paymentMethod,
            amount = amount.round2(),
            concept = cleanConcept,
            workerUid = uid,
            workerName = workerName,
            occurredAtMillis = now,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertCashMovement(movement)
        enqueue(
            businessId = business.id,
            entityType = "cash_movements",
            entityId = id,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("sessionId", session.id)
                put("movementType", movementType)
                put("paymentMethod", paymentMethod)
                put("amount", movement.amount)
                put("concept", cleanConcept)
                put("workerUid", uid)
                put("workerName", workerName)
                put("occurredAtMillis", now)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(business.memberUidsList()))
            }
        )
        recordAudit(
            business,
            "MOVIMIENTO_CAJA",
            "cash_movements",
            id,
            "$movementType $paymentMethod · S/ %.2f · $cleanConcept".format(movement.amount)
        )
        triggerSyncAsync()
    }

    suspend fun closeCashSession(
        business: BusinessEntity,
        session: CashSessionEntity,
        expectedCash: Double,
        expectedYape: Double,
        countedCash: Double,
        countedYape: Double,
        closingNote: String,
    ): Result<Unit> = runSafe {
        require(session.status == "ABIERTA") { "La caja ya está cerrada." }
        val now = System.currentTimeMillis()
        val uid = currentUserUid()
        val workerName = currentUserName()
        val cleanNote = closingNote.trim().take(300)

        val closed = session.copy(
            status = "CERRADA",
            expectedCash = expectedCash.round2(),
            expectedYape = expectedYape.round2(),
            countedCash = countedCash.round2(),
            countedYape = countedYape.round2(),
            closedByUid = uid,
            closedByName = workerName,
            closedAtMillis = now,
            closingNote = cleanNote,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertCashSession(closed)
        enqueue(
            businessId = business.id,
            entityType = "cash_sessions",
            entityId = session.id,
            operation = "UPDATE",
            payload = JSONObject().apply {
                put("status", "CERRADA")
                put("expectedCash", closed.expectedCash)
                put("expectedYape", closed.expectedYape)
                put("countedCash", closed.countedCash)
                put("countedYape", closed.countedYape)
                put("closedByUid", uid)
                put("closedByName", workerName)
                put("closedAtMillis", now)
                if (cleanNote.isNotEmpty()) put("closingNote", cleanNote)
            }
        )

        val diffCash = (countedCash - expectedCash).round2()
        val diffYape = (countedYape - expectedYape).round2()
        createNotificationInternal(
            business = business,
            notifType = "CIERRE_CAJA",
            title = "Cierre de caja completado",
            body = "Efectivo contado: S/ %.2f (dif. S/ %.2f) · Yape: S/ %.2f (dif. S/ %.2f)"
                .format(countedCash, diffCash, countedYape, diffYape),
        )
        recordAudit(
            business,
            "CERRAR_CAJA",
            "cash_sessions",
            session.id,
            "Cerró caja · Dif. Efectivo S/ %.2f · Dif. Yape S/ %.2f".format(diffCash, diffYape)
        )
        triggerSyncAsync()
    }

    // ---- Notifications & Reminders ----
    suspend fun createReminder(
        business: BusinessEntity,
        title: String,
        body: String,
        customerId: String = "",
        notifType: String = "RECORDATORIO",
        dueAtMillis: Long? = null,
    ): Result<Unit> = runSafe {
        require(title.trim().isNotEmpty()) { "Ingresa el título del recordatorio." }
        createNotificationInternal(business, notifType, title.trim(), body.trim().ifEmpty { title.trim() }, customerId, dueAtMillis)
        triggerSyncAsync()
    }

    private suspend fun createNotificationInternal(
        business: BusinessEntity,
        notifType: String,
        title: String,
        body: String,
        customerId: String = "",
        dueAtMillis: Long? = null,
    ) {
        val now = System.currentTimeMillis()
        val id = newEntityId("ntf")
        val notif = AppNotificationEntity(
            id = id,
            businessId = business.id,
            notifType = notifType,
            title = title.take(120),
            body = body.take(400),
            customerId = customerId.take(128),
            readFlag = false,
            dueAtMillis = dueAtMillis,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertNotification(notif)
        enqueue(
            businessId = business.id,
            entityType = "notifications",
            entityId = id,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("notifType", notifType)
                put("title", notif.title)
                put("body", notif.body)
                if (customerId.isNotEmpty()) put("customerId", notif.customerId)
                put("readFlag", false)
                if (dueAtMillis != null) put("dueAtMillis", dueAtMillis)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(business.memberUidsList()))
            }
        )
    }

    suspend fun markNotificationRead(business: BusinessEntity, notif: AppNotificationEntity): Result<Unit> = runSafe {
        val updated = notif.copy(readFlag = true, updatedAtMillis = System.currentTimeMillis(), syncState = SYNC_PENDING)
        dao.upsertNotification(updated)
        enqueue(
            businessId = business.id,
            entityType = "notifications",
            entityId = notif.id,
            operation = "UPDATE",
            payload = JSONObject().apply { put("readFlag", true) }
        )
        triggerSyncAsync()
    }

    // ---- Team, Invitations & Permissions ----
    suspend fun inviteWorkerByEmail(
        business: BusinessEntity,
        email: String,
        role: String,
    ): Result<Unit> = runSafe {
        val cleanEmail = email.trim().lowercase()
        require(cleanEmail.contains("@") && cleanEmail.length >= 5) { "Ingresa un correo válido." }
        val invRole = if (role == "ADMINISTRADOR") "ADMINISTRADOR" else "CAJERO"
        val now = System.currentTimeMillis()
        val id = newEntityId("inv")
        val uid = currentUserUid()
        val inviterName = currentUserName()

        val inv = InvitationEntity(
            id = id,
            businessId = business.id,
            businessName = business.name,
            email = cleanEmail,
            role = invRole,
            status = "PENDIENTE",
            invitedByUid = uid,
            invitedByName = inviterName,
            ownerUid = business.ownerUid,
            memberUidsCsv = business.memberUidsCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertInvitation(inv)
        enqueue(
            businessId = business.id,
            entityType = "invitation",
            entityId = id,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("businessName", business.name)
                put("email", cleanEmail)
                put("role", invRole)
                put("status", "PENDIENTE")
                put("invitedByUid", uid)
                put("invitedByName", inviterName)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(business.memberUidsList()))
            }
        )
        recordAudit(business, "INVITAR_TRABAJADOR", "invitations", id, "Invitó a $cleanEmail como $invRole")
        triggerSyncAsync()
    }

    suspend fun respondInvitation(invite: InvitationEntity, accept: Boolean): Result<Unit> = runSafe {
        val uid = currentUserUid()
        val name = currentUserName()
        val newStatus = if (accept) "ACEPTADA" else "RECHAZADA"
        val updated = invite.copy(
            status = newStatus,
            acceptedByUid = uid,
            acceptedByName = name,
            updatedAtMillis = System.currentTimeMillis(),
            syncState = SYNC_PENDING,
        )
        dao.upsertInvitation(updated)
        enqueue(
            businessId = invite.businessId,
            entityType = "invitation",
            entityId = invite.id,
            operation = "UPDATE",
            payload = JSONObject().apply {
                put("status", newStatus)
                put("acceptedByUid", uid)
                put("acceptedByName", name)
            }
        )
        triggerSyncAsync()
    }

    suspend fun activateAcceptedWorker(business: BusinessEntity, invite: InvitationEntity): Result<Unit> = runSafe {
        require(business.ownerUid == currentUserUid()) { "Solo el propietario puede activar trabajadores." }
        require(invite.acceptedByUid.isNotBlank()) { "El trabajador aún no aceptó la invitación." }
        val newUid = invite.acceptedByUid
        val members = (business.memberUidsList() + newUid).distinct().take(50)
        val newCsv = members.joinToString(",")
        val now = System.currentTimeMillis()

        val updatedBiz = business.copy(memberUidsCsv = newCsv, updatedAtMillis = now, syncState = SYNC_PENDING)
        dao.upsertBusiness(updatedBiz)
        enqueue(
            businessId = business.id,
            entityType = "business",
            entityId = business.id,
            operation = "UPDATE",
            payload = JSONObject().apply { put("memberUids", JSONArray(members)) }
        )

        val isAdminRole = invite.role == "ADMINISTRADOR"
        val member = MemberEntity(
            id = "${business.id}__$newUid",
            businessId = business.id,
            userUid = newUid,
            email = invite.email,
            displayName = invite.acceptedByName.ifBlank { invite.email.substringBefore("@") },
            role = invite.role,
            canViewReports = isAdminRole,
            canManageProducts = isAdminRole,
            canManageExpenses = isAdminRole,
            canVoidSales = isAdminRole,
            canCloseCash = true,
            active = true,
            ownerUid = business.ownerUid,
            memberUidsCsv = newCsv,
            updatedAtMillis = now,
            syncState = SYNC_PENDING,
        )
        dao.upsertMember(member)
        enqueue(
            businessId = business.id,
            entityType = "members",
            entityId = newUid,
            operation = "CREATE",
            payload = JSONObject().apply {
                put("businessId", business.id)
                put("userUid", newUid)
                put("email", member.email)
                put("displayName", member.displayName)
                put("role", member.role)
                put("canViewReports", member.canViewReports)
                put("canManageProducts", member.canManageProducts)
                put("canManageExpenses", member.canManageExpenses)
                put("canVoidSales", member.canVoidSales)
                put("canCloseCash", member.canCloseCash)
                put("active", true)
                put("ownerUid", business.ownerUid)
                put("memberUids", JSONArray(members))
            }
        )
        recordAudit(updatedBiz, "ACTIVAR_TRABAJADOR", "members", newUid, "Activó a ${member.displayName} (${member.role})")
        triggerSyncAsync()
    }

    suspend fun updateMemberPermissions(
        business: BusinessEntity,
        member: MemberEntity,
        role: String,
        canViewReports: Boolean,
        canManageProducts: Boolean,
        canManageExpenses: Boolean,
        canVoidSales: Boolean,
        canCloseCash: Boolean,
    ): Result<Unit> = runSafe {
        val updated = member.copy(
            role = role,
            canViewReports = canViewReports,
            canManageProducts = canManageProducts,
            canManageExpenses = canManageExpenses,
            canVoidSales = canVoidSales,
            canCloseCash = canCloseCash,
            updatedAtMillis = System.currentTimeMillis(),
            syncState = SYNC_PENDING,
        )
        dao.upsertMember(updated)
        enqueue(
            businessId = business.id,
            entityType = "members",
            entityId = member.userUid,
            operation = "UPDATE",
            payload = JSONObject().apply {
                put("role", role)
                put("canViewReports", canViewReports)
                put("canManageProducts", canManageProducts)
                put("canManageExpenses", canManageExpenses)
                put("canVoidSales", canVoidSales)
                put("canCloseCash", canCloseCash)
            }
        )
        recordAudit(business, "EDITAR_PERMISOS", "members", member.userUid, "Actualizó permisos de ${member.displayName} ($role)")
        triggerSyncAsync()
    }

    private suspend fun <T> runSafe(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // ---- Firestore Snapshot Mappers (ESTIMATE timestamps + safe number coercion) ----
    private fun DocumentSnapshot.stringList(field: String): List<String> =
        (get(field) as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

    private fun DocumentSnapshot.toBusinessEntity(): BusinessEntity? {
        val data = data ?: return null
        val members = stringList("memberUids")
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        val created = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: ts
        return BusinessEntity(
            id = id,
            name = data["name"] as? String ?: return null,
            category = data["category"] as? String ?: "Comercio",
            phone = data["phone"] as? String ?: "",
            address = data["address"] as? String ?: "",
            currency = data["currency"] as? String ?: "PEN",
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = members.joinToString(","),
            createdAtMillis = created,
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toMemberEntity(businessId: String): MemberEntity? {
        val data = data ?: return null
        val uid = data["userUid"] as? String ?: id
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return MemberEntity(
            id = "${businessId}__$uid",
            businessId = businessId,
            userUid = uid,
            email = data["email"] as? String ?: "",
            displayName = data["displayName"] as? String ?: "Usuario",
            role = data["role"] as? String ?: "CAJERO",
            canViewReports = data["canViewReports"] as? Boolean ?: false,
            canManageProducts = data["canManageProducts"] as? Boolean ?: false,
            canManageExpenses = data["canManageExpenses"] as? Boolean ?: false,
            canVoidSales = data["canVoidSales"] as? Boolean ?: false,
            canCloseCash = data["canCloseCash"] as? Boolean ?: true,
            active = data["active"] as? Boolean ?: true,
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toProductEntity(businessId: String): ProductEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return ProductEntity(
            id = id,
            businessId = businessId,
            name = data["name"] as? String ?: return null,
            salePrice = (data["salePrice"] as? Number)?.toDouble() ?: 0.0,
            costPrice = (data["costPrice"] as? Number)?.toDouble() ?: 0.0,
            active = data["active"] as? Boolean ?: true,
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toCustomerEntity(businessId: String): CustomerEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return CustomerEntity(
            id = id,
            businessId = businessId,
            name = data["name"] as? String ?: return null,
            phone = data["phone"] as? String ?: "",
            notes = data["notes"] as? String ?: "",
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toSaleEntity(businessId: String): SaleEntity? {
        val data = data ?: return null
        val rawItems = (data["items"] as? List<*>) ?: emptyList<Any>()
        val items = rawItems.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            SaleLineItem(
                productId = m["productId"] as? String ?: "",
                name = m["name"] as? String ?: "Producto",
                qty = (m["qty"] as? Number)?.toDouble() ?: 1.0,
                unitPrice = (m["unitPrice"] as? Number)?.toDouble() ?: 0.0,
                unitCost = (m["unitCost"] as? Number)?.toDouble() ?: 0.0,
            )
        }
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return SaleEntity(
            id = id,
            businessId = businessId,
            customerId = data["customerId"] as? String ?: return null,
            customerName = data["customerName"] as? String ?: "Cliente",
            itemsJson = encodeSaleItems(items),
            total = (data["total"] as? Number)?.toDouble() ?: 0.0,
            totalCost = (data["totalCost"] as? Number)?.toDouble() ?: 0.0,
            paidAmount = (data["paidAmount"] as? Number)?.toDouble() ?: 0.0,
            saleType = data["saleType"] as? String ?: "CONTADO",
            paymentMethod = data["paymentMethod"] as? String ?: "EFECTIVO",
            status = data["status"] as? String ?: "ACTIVA",
            voidReason = data["voidReason"] as? String ?: "",
            voidedByUid = data["voidedByUid"] as? String ?: "",
            voidedByName = data["voidedByName"] as? String ?: "",
            workerUid = data["workerUid"] as? String ?: "",
            workerName = data["workerName"] as? String ?: "Usuario",
            occurredAtMillis = (data["occurredAtMillis"] as? Number)?.toLong() ?: ts,
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toPaymentEntity(businessId: String): CustomerPaymentEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return CustomerPaymentEntity(
            id = id,
            businessId = businessId,
            customerId = data["customerId"] as? String ?: return null,
            customerName = data["customerName"] as? String ?: "Cliente",
            saleId = data["saleId"] as? String ?: "",
            amount = (data["amount"] as? Number)?.toDouble() ?: 0.0,
            paymentMethod = data["paymentMethod"] as? String ?: "EFECTIVO",
            note = data["note"] as? String ?: "",
            workerUid = data["workerUid"] as? String ?: "",
            workerName = data["workerName"] as? String ?: "Usuario",
            occurredAtMillis = (data["occurredAtMillis"] as? Number)?.toLong() ?: ts,
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toExpenseEntity(businessId: String): ExpenseEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return ExpenseEntity(
            id = id,
            businessId = businessId,
            concept = data["concept"] as? String ?: return null,
            amount = (data["amount"] as? Number)?.toDouble() ?: 0.0,
            paymentMethod = data["paymentMethod"] as? String ?: "EFECTIVO",
            productCost = data["productCost"] as? Boolean ?: false,
            productId = data["productId"] as? String ?: "",
            productName = data["productName"] as? String ?: "",
            workerUid = data["workerUid"] as? String ?: "",
            workerName = data["workerName"] as? String ?: "Usuario",
            occurredAtMillis = (data["occurredAtMillis"] as? Number)?.toLong() ?: ts,
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toCashSessionEntity(businessId: String): CashSessionEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return CashSessionEntity(
            id = id,
            businessId = businessId,
            status = data["status"] as? String ?: "ABIERTA",
            openingCash = (data["openingCash"] as? Number)?.toDouble() ?: 0.0,
            openingYape = (data["openingYape"] as? Number)?.toDouble() ?: 0.0,
            expectedCash = (data["expectedCash"] as? Number)?.toDouble(),
            expectedYape = (data["expectedYape"] as? Number)?.toDouble(),
            countedCash = (data["countedCash"] as? Number)?.toDouble(),
            countedYape = (data["countedYape"] as? Number)?.toDouble(),
            openedByUid = data["openedByUid"] as? String ?: "",
            openedByName = data["openedByName"] as? String ?: "Usuario",
            closedByUid = data["closedByUid"] as? String ?: "",
            closedByName = data["closedByName"] as? String ?: "",
            openedAtMillis = (data["openedAtMillis"] as? Number)?.toLong() ?: ts,
            closedAtMillis = (data["closedAtMillis"] as? Number)?.toLong(),
            closingNote = data["closingNote"] as? String ?: "",
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toCashMovementEntity(businessId: String): CashMovementEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return CashMovementEntity(
            id = id,
            businessId = businessId,
            sessionId = data["sessionId"] as? String ?: return null,
            movementType = data["movementType"] as? String ?: "INGRESO",
            paymentMethod = data["paymentMethod"] as? String ?: "EFECTIVO",
            amount = (data["amount"] as? Number)?.toDouble() ?: 0.0,
            concept = data["concept"] as? String ?: "",
            workerUid = data["workerUid"] as? String ?: "",
            workerName = data["workerName"] as? String ?: "Usuario",
            occurredAtMillis = (data["occurredAtMillis"] as? Number)?.toLong() ?: ts,
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toNotificationEntity(businessId: String): AppNotificationEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        val created = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: ts
        return AppNotificationEntity(
            id = id,
            businessId = businessId,
            notifType = data["notifType"] as? String ?: "NEGOCIO",
            title = data["title"] as? String ?: "",
            body = data["body"] as? String ?: "",
            customerId = data["customerId"] as? String ?: "",
            readFlag = data["readFlag"] as? Boolean ?: false,
            dueAtMillis = (data["dueAtMillis"] as? Number)?.toLong(),
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            createdAtMillis = created,
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toAuditLogEntity(businessId: String): AuditLogEntity? {
        val data = data ?: return null
        val ts = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return AuditLogEntity(
            id = id,
            businessId = businessId,
            actorUid = data["actorUid"] as? String ?: "",
            actorName = data["actorName"] as? String ?: "Usuario",
            action = data["action"] as? String ?: "",
            entityType = data["entityType"] as? String ?: "",
            entityId = data["entityId"] as? String ?: "",
            summary = data["summary"] as? String ?: "",
            occurredAtMillis = (data["occurredAtMillis"] as? Number)?.toLong() ?: ts,
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            syncState = SYNC_SYNCED,
        )
    }

    private fun DocumentSnapshot.toInvitationEntity(): InvitationEntity? {
        val data = data ?: return null
        val ts = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: System.currentTimeMillis()
        return InvitationEntity(
            id = id,
            businessId = data["businessId"] as? String ?: return null,
            businessName = data["businessName"] as? String ?: "Negocio",
            email = data["email"] as? String ?: return null,
            role = data["role"] as? String ?: "CAJERO",
            status = data["status"] as? String ?: "PENDIENTE",
            invitedByUid = data["invitedByUid"] as? String ?: "",
            invitedByName = data["invitedByName"] as? String ?: "",
            acceptedByUid = data["acceptedByUid"] as? String ?: "",
            acceptedByName = data["acceptedByName"] as? String ?: "",
            ownerUid = data["ownerUid"] as? String ?: return null,
            memberUidsCsv = stringList("memberUids").joinToString(","),
            updatedAtMillis = ts,
            syncState = SYNC_SYNCED,
        )
    }
}
