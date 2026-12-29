package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.endOfDayMillis
import com.example.core.startOfDayMillis
import com.example.data.MeshRepository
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
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleLineItem
import com.example.data.prefs.MeshPreferences
import com.example.data.remote.NetworkMonitor
import com.example.domain.CashLiveStatus
import com.example.domain.CustomerSummary
import com.example.domain.DaySalesPoint
import com.example.domain.FinancialCalculator
import com.example.domain.FinancialSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MemberPermissions(
    val role: String = "PROPIETARIO",
    val canViewReports: Boolean = true,
    val canManageProducts: Boolean = true,
    val canManageExpenses: Boolean = true,
    val canVoidSales: Boolean = true,
    val canCloseCash: Boolean = true,
) {
    val isOwner: Boolean get() = role == "PROPIETARIO"
    val isAdminOrOwner: Boolean get() = role == "PROPIETARIO" || role == "ADMINISTRADOR"
}

data class MeshUiState(
    val currentUserId: String = "",
    val currentUserEmail: String = "",
    val currentUserName: String = "",
    val businesses: List<BusinessEntity> = emptyList(),
    val activeBusiness: BusinessEntity? = null,
    val members: List<MemberEntity> = emptyList(),
    val permissions: MemberPermissions = MemberPermissions(),
    val products: List<ProductEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val customerSummaries: List<CustomerSummary> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val payments: List<CustomerPaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val cashSessions: List<CashSessionEntity> = emptyList(),
    val activeCashSession: CashSessionEntity? = null,
    val activeCashStatus: CashLiveStatus? = null,
    val cashMovements: List<CashMovementEntity> = emptyList(),
    val notifications: List<AppNotificationEntity> = emptyList(),
    val unreadNotificationsCount: Int = 0,
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val sentInvitations: List<InvitationEntity> = emptyList(),
    val receivedInvitations: List<InvitationEntity> = emptyList(),
    val todaySummary: FinancialSummary = FinancialSummary(),
    val weekSummary: FinancialSummary = FinancialSummary(),
    val monthSummary: FinancialSummary = FinancialSummary(),
    val last7Days: List<DaySalesPoint> = emptyList(),
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val pendingSyncCount: Int = 0,
    val lastSyncMillis: Long? = null,
    val lastSyncError: String? = null,
)

private data class BizSnapshot(
    val members: List<MemberEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val payments: List<CustomerPaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val cashSessions: List<CashSessionEntity> = emptyList(),
    val cashMovements: List<CashMovementEntity> = emptyList(),
    val notifications: List<AppNotificationEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
)

private data class CoreMeta(
    val businesses: List<BusinessEntity>,
    val activeBusinessId: String?,
    val invitations: List<InvitationEntity>,
    val pendingOpsCount: Int,
    val isOnline: Boolean,
    val isSyncing: Boolean,
    val lastSyncMillis: Long?,
    val lastSyncError: String?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MeshViewModel(
    private val repository: MeshRepository,
    private val preferences: MeshPreferences,
    private val networkMonitor: NetworkMonitor,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserName: String,
    private val emailVerified: Boolean,
) : ViewModel() {

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _activeBusinessOverride = MutableStateFlow<String?>(null)
    val activeBusinessOverride: StateFlow<String?> = _activeBusinessOverride.asStateFlow()

    private val activeBusinessIdFlow: StateFlow<String?> = combine(
        repository.observeBusinesses(),
        preferences.activeBusinessId,
        _activeBusinessOverride,
    ) { businesses, prefId, overrideId ->
        val candidate = overrideId ?: prefId
        when {
            candidate != null && businesses.any { it.id == candidate } -> candidate
            else -> businesses.firstOrNull()?.id
        }
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val bizSnapshotFlow: StateFlow<BizSnapshot> = activeBusinessIdFlow
        .flatMapLatest { bizId ->
            if (bizId.isNullOrBlank()) {
                flowOf(BizSnapshot())
            } else {
                val part1 = combine(
                    repository.observeMembers(bizId),
                    repository.observeProducts(bizId),
                    repository.observeCustomers(bizId),
                    repository.observeSales(bizId),
                    repository.observePayments(bizId),
                ) { members, products, customers, sales, payments ->
                    Tuple5(members, products, customers, sales, payments)
                }
                val part2 = combine(
                    repository.observeExpenses(bizId),
                    repository.observeCashSessions(bizId),
                    repository.observeCashMovements(bizId),
                    repository.observeNotifications(bizId),
                    repository.observeAuditLogs(bizId),
                ) { expenses, sessions, moves, notifs, logs ->
                    Tuple5(expenses, sessions, moves, notifs, logs)
                }
                combine(part1, part2) { p1, p2 ->
                    BizSnapshot(
                        members = p1.a,
                        products = p1.b,
                        customers = p1.c,
                        sales = p1.d,
                        payments = p1.e,
                        expenses = p2.a,
                        cashSessions = p2.b,
                        cashMovements = p2.c,
                        notifications = p2.d,
                        auditLogs = p2.e,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), BizSnapshot())

    private val coreMetaFlow = combine(
        combine(
            repository.observeBusinesses(),
            activeBusinessIdFlow,
            repository.observeInvitations(),
            repository.observePendingOps().map { it.size },
        ) { bizs, activeId, invs, pendingCount ->
            Tuple4(bizs, activeId, invs, pendingCount)
        },
        combine(
            networkMonitor.isOnline,
            repository.syncEngine.isSyncing,
            repository.syncEngine.lastSyncMillis,
            repository.syncEngine.lastSyncError,
        ) { online, syncing, lastMillis, lastErr ->
            Tuple4(online, syncing, lastMillis, lastErr)
        },
    ) { a, b ->
        CoreMeta(
            businesses = a.a,
            activeBusinessId = a.b,
            invitations = a.c,
            pendingOpsCount = a.d,
            isOnline = b.a,
            isSyncing = b.b,
            lastSyncMillis = b.c,
            lastSyncError = b.d,
        )
    }

    val uiState: StateFlow<MeshUiState> = combine(coreMetaFlow, bizSnapshotFlow) { meta, snap ->
        val activeBiz = meta.businesses.firstOrNull { it.id == meta.activeBusinessId }
        val now = System.currentTimeMillis()
        val todayStart = startOfDayMillis(now)
        val todayEnd = endOfDayMillis(now)
        val weekStart = todayStart - 6 * 86_400_000L
        val monthStart = todayStart - 29 * 86_400_000L

        val todaySummary = FinancialCalculator.calculateSummary(snap.sales, snap.payments, snap.expenses, todayStart, todayEnd)
        val weekSummary = FinancialCalculator.calculateSummary(snap.sales, snap.payments, snap.expenses, weekStart, todayEnd)
        val monthSummary = FinancialCalculator.calculateSummary(snap.sales, snap.payments, snap.expenses, monthStart, todayEnd)
        val last7Days = FinancialCalculator.calculateLastDays(snap.sales, snap.payments, snap.expenses, days = 7, nowMillis = now)
        val customerSummaries = FinancialCalculator.calculateCustomerSummaries(snap.customers, snap.sales, snap.payments)

        val openSession = snap.cashSessions.firstOrNull { it.status == "ABIERTA" }
        val liveCash = openSession?.let {
            FinancialCalculator.calculateCashLiveStatus(it, snap.sales, snap.payments, snap.expenses, snap.cashMovements)
        }

        val myMember = snap.members.firstOrNull { it.userUid == currentUserId }
        val perms = when {
            activeBiz?.ownerUid == currentUserId -> MemberPermissions(role = "PROPIETARIO")
            myMember != null -> MemberPermissions(
                role = myMember.role,
                canViewReports = myMember.canViewReports,
                canManageProducts = myMember.canManageProducts,
                canManageExpenses = myMember.canManageExpenses,
                canVoidSales = myMember.canVoidSales,
                canCloseCash = myMember.canCloseCash,
            )
            else -> MemberPermissions(role = "PROPIETARIO")
        }

        val myEmailLower = currentUserEmail.lowercase()
        val received = meta.invitations.filter {
            myEmailLower.isNotBlank() && it.email.lowercase() == myEmailLower && it.status == "PENDIENTE"
        }
        val sent = meta.invitations.filter {
            activeBiz != null && it.businessId == activeBiz.id
        }

        MeshUiState(
            currentUserId = currentUserId,
            currentUserEmail = currentUserEmail,
            currentUserName = currentUserName,
            businesses = meta.businesses,
            activeBusiness = activeBiz,
            members = snap.members,
            permissions = perms,
            products = snap.products,
            customers = snap.customers,
            customerSummaries = customerSummaries,
            sales = snap.sales,
            payments = snap.payments,
            expenses = snap.expenses,
            cashSessions = snap.cashSessions,
            activeCashSession = openSession,
            activeCashStatus = liveCash,
            cashMovements = snap.cashMovements,
            notifications = snap.notifications,
            unreadNotificationsCount = snap.notifications.count { !it.readFlag },
            auditLogs = snap.auditLogs,
            sentInvitations = sent,
            receivedInvitations = received,
            todaySummary = todaySummary,
            weekSummary = weekSummary,
            monthSummary = monthSummary,
            last7Days = last7Days,
            isOnline = meta.isOnline,
            isSyncing = meta.isSyncing,
            pendingSyncCount = meta.pendingOpsCount,
            lastSyncMillis = meta.lastSyncMillis,
            lastSyncError = meta.lastSyncError,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), MeshUiState(
        currentUserId = currentUserId,
        currentUserEmail = currentUserEmail,
        currentUserName = currentUserName,
    ))

    init {
        networkMonitor.start()
        repository.startCoreListeners(currentUserId, if (emailVerified) currentUserEmail else null)

        viewModelScope.launch {
            activeBusinessIdFlow.collect { bizId ->
                if (!bizId.isNullOrBlank()) {
                    repository.startBusinessListeners(currentUserId, bizId)
                } else {
                    repository.stopBusinessListeners()
                }
            }
        }

        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                if (online) {
                    repository.syncNow()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.stopCoreListeners()
        networkMonitor.stop()
    }

    private fun toast(msg: String) {
        _messages.tryEmit(msg)
    }

    fun selectBusiness(businessId: String) {
        _activeBusinessOverride.value = businessId
        viewModelScope.launch { preferences.setActiveBusinessId(businessId) }
    }

    fun syncNow() {
        viewModelScope.launch {
            val res = repository.syncNow()
            res.onSuccess { count ->
                toast(if (count > 0) "Sincronizado: $count cambios enviados" else "Todo está al día")
            }.onFailure {
                toast(it.localizedMessage ?: "No se pudo sincronizar")
            }
        }
    }

    fun createBusiness(name: String, category: String, phone: String, address: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.createBusiness(name, category, phone, address)
                .onSuccess { biz ->
                    selectBusiness(biz.id)
                    toast("Negocio \"${biz.name}\" creado")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al crear negocio") }
        }
    }

    fun updateBusiness(name: String, category: String, phone: String, address: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.updateBusiness(biz, name, category, phone, address)
                .onSuccess {
                    toast("Información actualizada")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al actualizar") }
        }
    }

    fun saveProduct(existingId: String?, name: String, salePrice: Double, costPrice: Double, onDone: (ProductEntity) -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.saveProduct(biz, existingId, name, salePrice, costPrice)
                .onSuccess {
                    toast(if (existingId == null) "Producto agregado" else "Producto actualizado")
                    onDone(it)
                }
                .onFailure { toast(it.localizedMessage ?: "Error al guardar producto") }
        }
    }

    fun deleteProduct(product: ProductEntity) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.deleteProduct(biz, product)
                .onSuccess { toast("Producto eliminado") }
                .onFailure { toast(it.localizedMessage ?: "Error al eliminar") }
        }
    }

    fun saveCustomer(existingId: String?, name: String, phone: String, notes: String, onDone: (CustomerEntity) -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.saveCustomer(biz, existingId, name, phone, notes)
                .onSuccess {
                    toast(if (existingId == null) "Cliente agregado" else "Cliente actualizado")
                    onDone(it)
                }
                .onFailure { toast(it.localizedMessage ?: "Error al guardar cliente") }
        }
    }

    fun registerSale(
        customer: CustomerEntity,
        items: List<SaleLineItem>,
        saleType: String,
        paymentMethod: String,
        initialPaidAmount: Double,
        onDone: () -> Unit = {},
    ) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.registerSale(biz, customer, items, saleType, paymentMethod, initialPaidAmount)
                .onSuccess {
                    toast("Venta registrada correctamente")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al registrar venta") }
        }
    }

    fun voidSale(sale: SaleEntity, reason: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.voidSale(biz, sale, reason)
                .onSuccess {
                    toast("Venta anulada")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al anular venta") }
        }
    }

    fun registerDebtPayment(customer: CustomerEntity, amount: Double, paymentMethod: String, note: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.registerDebtPayment(biz, customer, amount, paymentMethod, note)
                .onSuccess {
                    toast("Pago registrado")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al registrar pago") }
        }
    }

    fun registerExpense(
        concept: String,
        amount: Double,
        paymentMethod: String,
        productCost: Boolean,
        productId: String = "",
        productName: String = "",
        onDone: () -> Unit = {},
    ) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.registerExpense(biz, concept, amount, paymentMethod, productCost, productId, productName)
                .onSuccess {
                    toast("Gasto registrado")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al registrar gasto") }
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.deleteExpense(biz, expense)
                .onSuccess { toast("Gasto eliminado") }
                .onFailure { toast(it.localizedMessage ?: "Error al eliminar gasto") }
        }
    }

    fun openCashSession(openingCash: Double, openingYape: Double, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.openCashSession(biz, openingCash, openingYape)
                .onSuccess {
                    toast("Caja abierta")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al abrir caja") }
        }
    }

    fun addCashMovement(movementType: String, paymentMethod: String, amount: Double, concept: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        val session = uiState.value.activeCashSession ?: return
        viewModelScope.launch {
            repository.addCashMovement(biz, session, movementType, paymentMethod, amount, concept)
                .onSuccess {
                    toast("Movimiento registrado en caja")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al registrar movimiento") }
        }
    }

    fun closeCashSession(countedCash: Double, countedYape: Double, closingNote: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        val status = uiState.value.activeCashStatus ?: return
        viewModelScope.launch {
            repository.closeCashSession(
                biz,
                status.session,
                status.expectedCash,
                status.expectedYape,
                countedCash,
                countedYape,
                closingNote,
            ).onSuccess {
                toast("Caja cerrada correctamente")
                onDone()
            }.onFailure { toast(it.localizedMessage ?: "Error al cerrar caja") }
        }
    }

    fun createReminder(title: String, body: String, customerId: String = "", onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.createReminder(biz, title, body, customerId, "RECORDATORIO")
                .onSuccess {
                    toast("Recordatorio creado")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al crear recordatorio") }
        }
    }

    fun markNotificationRead(notif: AppNotificationEntity) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.markNotificationRead(biz, notif)
        }
    }

    fun inviteWorker(email: String, role: String, onDone: () -> Unit = {}) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.inviteWorkerByEmail(biz, email, role)
                .onSuccess {
                    toast("Invitación enviada a $email")
                    onDone()
                }
                .onFailure { toast(it.localizedMessage ?: "Error al invitar") }
        }
    }

    fun respondInvitation(invite: InvitationEntity, accept: Boolean) {
        viewModelScope.launch {
            repository.respondInvitation(invite, accept)
                .onSuccess {
                    toast(if (accept) "Invitación aceptada. El propietario activará tu acceso." else "Invitación rechazada")
                }
                .onFailure { toast(it.localizedMessage ?: "Error al responder") }
        }
    }

    fun activateWorker(invite: InvitationEntity) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.activateAcceptedWorker(biz, invite)
                .onSuccess { toast("Trabajador activado") }
                .onFailure { toast(it.localizedMessage ?: "Error al activar trabajador") }
        }
    }

    fun updatePermissions(
        member: MemberEntity,
        role: String,
        canViewReports: Boolean,
        canManageProducts: Boolean,
        canManageExpenses: Boolean,
        canVoidSales: Boolean,
        canCloseCash: Boolean,
        onDone: () -> Unit = {},
    ) {
        val biz = uiState.value.activeBusiness ?: return
        viewModelScope.launch {
            repository.updateMemberPermissions(
                biz, member, role, canViewReports, canManageProducts, canManageExpenses, canVoidSales, canCloseCash
            ).onSuccess {
                toast("Permisos actualizados")
                onDone()
            }.onFailure { toast(it.localizedMessage ?: "Error al actualizar permisos") }
        }
    }

    suspend fun clearOnSignOut() {
        repository.stopCoreListeners()
        repository.clearLocalCache()
        preferences.setActiveBusinessId(null)
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
}
