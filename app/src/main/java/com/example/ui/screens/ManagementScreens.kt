package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.formatDateTime
import com.example.data.local.AppNotificationEntity
import com.example.data.local.BusinessEntity
import com.example.data.local.InvitationEntity
import com.example.data.local.MemberEntity
import com.example.ui.MeshUiState
import com.example.ui.components.DividerLine
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshSegmentedToggle
import com.example.ui.components.MeshStatusPill
import com.example.ui.components.MeshTextField
import com.example.ui.components.SectionHeader
import com.example.update.UpdateSettingsCard
import com.example.update.UpdateStatus
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSuccessContainer
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshSurfaceElevated
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshWarning
import com.example.ui.theme.MeshWarningContainer

@Composable
fun BusinessesScreen(
    state: MeshUiState,
    onBack: () -> Unit,
    onSelectBusiness: (String) -> Unit,
    onCreateBusiness: (name: String, category: String, phone: String, address: String) -> Unit,
    onUpdateBusiness: (name: String, category: String, phone: String, address: String) -> Unit,
    onRespondInvitation: (InvitationEntity, Boolean) -> Unit,
) {
    BackHandler(onBack = onBack)
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingBiz by remember { mutableStateOf<BusinessEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver", tint = MeshTextPrimary)
                }
                Text("Mis negocios", style = MaterialTheme.typography.headlineSmall, color = MeshTextPrimary)
            }
            MeshPrimaryButton(
                text = "Crear",
                icon = Icons.Outlined.Add,
                onClick = { showCreateDialog = true },
                modifier = Modifier.padding(end = 8.dp),
                testTag = "businesses_create_button",
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.receivedInvitations.isNotEmpty()) {
                item { SectionHeader(title = "Invitaciones recibidas") }
                items(state.receivedInvitations, key = { it.id }) { inv ->
                    MeshCard(containerColor = MeshPrimaryContainer, borderColor = MeshHighlight.copy(alpha = 0.45f), padding = 14.dp) {
                        Text(inv.businessName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                        Text("Invitado por ${inv.invitedByName} · Rol: ${inv.role}", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeshPrimaryButton("Aceptar", onClick = { onRespondInvitation(inv, true) }, modifier = Modifier.weight(1f))
                            MeshSecondaryButton("Rechazar", onClick = { onRespondInvitation(inv, false) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (state.businesses.isEmpty()) {
                item {
                    MeshEmptyState(
                        icon = Icons.Outlined.Business,
                        title = "Aún no tienes negocios",
                        hint = "Crea un negocio para registrar ventas, clientes, gastos y caja.",
                        actionLabel = "Crear negocio",
                        onAction = { showCreateDialog = true },
                    )
                }
            } else {
                items(state.businesses, key = { it.id }) { biz ->
                    val isActive = state.activeBusiness?.id == biz.id
                    val isOwner = biz.ownerUid == state.currentUserId
                    MeshCard(
                        padding = 14.dp,
                        borderColor = if (isActive) MeshHighlight else com.example.ui.theme.MeshBorder,
                        onClick = { onSelectBusiness(biz.id); onBack() },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(biz.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                                Text(
                                    "${biz.category} · ${biz.currency}${if (biz.address.isNotBlank()) " · ${biz.address}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MeshTextSecondary,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MeshStatusPill(
                                        if (isOwner) "Propietario" else "Trabajador",
                                        if (isOwner) MeshHighlight else MeshSuccess,
                                        if (isOwner) MeshPrimaryContainer else MeshSuccessContainer,
                                    )
                                    if (isActive) {
                                        MeshStatusPill("Activo", MeshSuccess, MeshSuccessContainer, icon = Icons.Outlined.Check)
                                    }
                                }
                            }
                            if (isOwner) {
                                IconButton(onClick = { editingBiz = biz }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Editar", tint = MeshHighlight)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        BusinessFormDialog(
            title = "Crear negocio",
            initial = null,
            onDismiss = { showCreateDialog = false },
            onSave = { n, c, p, a -> onCreateBusiness(n, c, p, a); showCreateDialog = false },
        )
    }
    editingBiz?.let { biz ->
        BusinessFormDialog(
            title = "Editar negocio",
            initial = biz,
            onDismiss = { editingBiz = null },
            onSave = { n, c, p, a -> onUpdateBusiness(n, c, p, a); editingBiz = null },
        )
    }
}

@Composable
private fun BusinessFormDialog(
    title: String,
    initial: BusinessEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "Restaurante") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MeshSurface,
        title = { Text(title, color = MeshTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MeshTextField(value = name, onValueChange = { name = it }, label = "Nombre del negocio", placeholder = "Ej: Sanguchería Central")
                MeshTextField(value = category, onValueChange = { category = it }, label = "Rubro", placeholder = "Restaurante, Bodega, Puesto...")
                MeshTextField(value = phone, onValueChange = { phone = it }, label = "Teléfono / WhatsApp", keyboardType = KeyboardType.Phone)
                MeshTextField(value = address, onValueChange = { address = it }, label = "Dirección (opcional)")
            }
        },
        confirmButton = {
            TextButton(enabled = name.trim().isNotEmpty(), onClick = { onSave(name.trim(), category.trim(), phone.trim(), address.trim()) }) {
                Text("Guardar", color = MeshHighlight)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = MeshTextSecondary) } },
    )
}

@Composable
fun TeamScreen(
    state: MeshUiState,
    onBack: () -> Unit,
    onInviteWorker: (email: String, role: String) -> Unit,
    onActivateWorker: (InvitationEntity) -> Unit,
    onUpdatePermissions: (MemberEntity, String, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
) {
    BackHandler(onBack = onBack)
    var showInviteDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<MemberEntity?>(null) }
    var tabIndex by remember { mutableIntStateOf(0) } // 0=Equipo, 1=Auditoría

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver", tint = MeshTextPrimary)
                }
                Text("Equipo y roles", style = MaterialTheme.typography.headlineSmall, color = MeshTextPrimary)
            }
            if (state.permissions.isAdminOrOwner) {
                MeshPrimaryButton(
                    text = "Invitar",
                    icon = Icons.Outlined.PersonAdd,
                    onClick = { showInviteDialog = true },
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            MeshSegmentedToggle(
                options = listOf("Equipo", "Auditoría"),
                selectedIndex = tabIndex,
                onSelect = { tabIndex = it },
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tabIndex == 0) {
                items(state.members, key = { it.id }) { m ->
                    MeshCard(padding = 14.dp, onClick = if (state.permissions.isOwner && m.role != "PROPIETARIO") ({ editingMember = m }) else null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.displayName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                                Text(m.email, style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                            }
                            MeshStatusPill(
                                m.role.lowercase().replaceFirstChar { it.uppercase() },
                                if (m.role == "PROPIETARIO") MeshHighlight else MeshSuccess,
                                if (m.role == "PROPIETARIO") MeshPrimaryContainer else MeshSuccessContainer,
                            )
                        }
                    }
                }

                if (state.sentInvitations.isNotEmpty()) {
                    item { Spacer(modifier = Modifier.height(6.dp)); SectionHeader(title = "Invitaciones enviadas") }
                    items(state.sentInvitations, key = { it.id }) { inv ->
                        MeshCard(padding = 14.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(inv.email, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = MeshTextPrimary)
                                    Text("Rol: ${inv.role} · Estado: ${inv.status}", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                                }
                                if (inv.status == "ACEPTADA" && state.permissions.isOwner && state.members.none { it.userUid == inv.acceptedByUid }) {
                                    MeshPrimaryButton("Activar", onClick = { onActivateWorker(inv) })
                                }
                            }
                        }
                    }
                }
            } else {
                if (state.auditLogs.isEmpty()) {
                    item { Text("Sin registros de auditoría aún.", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary) }
                } else {
                    items(state.auditLogs, key = { it.id }) { log ->
                        MeshCard(padding = 12.dp) {
                            Text(log.summary, style = MaterialTheme.typography.bodyMedium, color = MeshTextPrimary)
                            Text(
                                "${formatDateTime(log.occurredAtMillis)} · ${log.actorName} · ${log.action}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MeshTextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showInviteDialog) {
        var email by remember { mutableStateOf("") }
        var roleIndex by remember { mutableIntStateOf(1) } // 0=ADMIN, 1=CAJERO
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            containerColor = MeshSurface,
            title = { Text("Invitar trabajador", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshTextField(value = email, onValueChange = { email = it }, label = "Correo Google", keyboardType = KeyboardType.Email)
                    MeshSegmentedToggle(
                        options = listOf("Administrador", "Cajero"),
                        selectedIndex = roleIndex,
                        onSelect = { roleIndex = it },
                    )
                    Text(
                        "El trabajador recibirá la invitación al iniciar sesión con ese correo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = email.contains("@"),
                    onClick = {
                        onInviteWorker(email.trim().lowercase(), if (roleIndex == 0) "ADMINISTRADOR" else "CAJERO")
                        showInviteDialog = false
                    },
                ) { Text("Enviar", color = MeshHighlight) }
            },
            dismissButton = { TextButton(onClick = { showInviteDialog = false }) { Text("Cancelar", color = MeshTextSecondary) } },
        )
    }

    editingMember?.let { m ->
        var roleIndex by remember { mutableIntStateOf(if (m.role == "ADMINISTRADOR") 0 else 1) }
        var canReports by remember { mutableStateOf(m.canViewReports) }
        var canProducts by remember { mutableStateOf(m.canManageProducts) }
        var canExpenses by remember { mutableStateOf(m.canManageExpenses) }
        var canVoid by remember { mutableStateOf(m.canVoidSales) }
        var canClose by remember { mutableStateOf(m.canCloseCash) }

        AlertDialog(
            onDismissRequest = { editingMember = null },
            containerColor = MeshSurface,
            title = { Text("Permisos: ${m.displayName}", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeshSegmentedToggle(listOf("Administrador", "Cajero"), roleIndex, { roleIndex = it })
                    PermRow("Ver reportes financieros", canReports) { canReports = it }
                    PermRow("Gestionar productos", canProducts) { canProducts = it }
                    PermRow("Registrar gastos", canExpenses) { canExpenses = it }
                    PermRow("Anular ventas", canVoid) { canVoid = it }
                    PermRow("Cerrar caja", canClose) { canClose = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdatePermissions(
                        m,
                        if (roleIndex == 0) "ADMINISTRADOR" else "CAJERO",
                        canReports, canProducts, canExpenses, canVoid, canClose,
                    )
                    editingMember = null
                }) { Text("Guardar", color = MeshHighlight) }
            },
            dismissButton = { TextButton(onClick = { editingMember = null }) { Text("Cancelar", color = MeshTextSecondary) } },
        )
    }
}

@Composable
private fun PermRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MeshTextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = MeshHighlight, checkedTrackColor = MeshPrimaryContainer),
        )
    }
}

@Composable
fun NotificationsScreen(
    state: MeshUiState,
    onBack: () -> Unit,
    onMarkRead: (AppNotificationEntity) -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver", tint = MeshTextPrimary)
            }
            Text("Notificaciones", style = MaterialTheme.typography.headlineSmall, color = MeshTextPrimary)
        }

        if (state.notifications.isEmpty()) {
            MeshEmptyState(
                icon = Icons.Outlined.Notifications,
                title = "Sin avisos pendientes",
                hint = "Aquí verás deudas nuevas, recordatorios de pago y cierres de caja.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.notifications, key = { it.id }) { n ->
                    MeshCard(
                        padding = 14.dp,
                        borderColor = if (!n.readFlag) MeshHighlight.copy(alpha = 0.5f) else com.example.ui.theme.MeshBorder,
                        onClick = { if (!n.readFlag) onMarkRead(n) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(n.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary, modifier = Modifier.weight(1f))
                            if (!n.readFlag) MeshStatusPill("Nuevo", MeshHighlight, MeshPrimaryContainer)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(n.body, style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(formatDateTime(n.createdAtMillis), style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    state: MeshUiState,
    updateStatus: UpdateStatus,
    onCheckUpdates: () -> Unit,
    onOpenUpdateModal: () -> Unit,
    onBack: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenBusinesses: () -> Unit,
    onOpenTeam: () -> Unit,
    onSignOut: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver", tint = MeshTextPrimary)
            }
            Text("Configuración", style = MaterialTheme.typography.headlineSmall, color = MeshTextPrimary)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MeshCard(padding = 16.dp) {
                Text("Cuenta", style = MaterialTheme.typography.labelMedium, color = MeshTextSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(state.currentUserName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                Text(state.currentUserEmail, style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                MeshStatusPill(
                    "Rol actual: ${state.permissions.role}",
                    MeshHighlight,
                    MeshPrimaryContainer,
                )
            }

            MeshCard(padding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sincronización offline", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                    MeshStatusPill(
                        text = if (state.isOnline) "Conectado" else "Sin internet",
                        textColor = if (state.isOnline) MeshSuccess else MeshWarning,
                        backgroundColor = if (state.isOnline) MeshSuccessContainer else MeshWarningContainer,
                        icon = if (state.isOnline) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Operaciones en cola local (SQLite): ${state.pendingSyncCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MeshTextSecondary,
                )
                state.lastSyncMillis?.let {
                    Text("Última sincronización: ${formatDateTime(it)}", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                }
                if (!state.lastSyncError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Aviso: ${state.lastSyncError}", style = MaterialTheme.typography.bodySmall, color = MeshWarning)
                }
                Spacer(modifier = Modifier.height(10.dp))
                MeshSecondaryButton(
                    text = if (state.isSyncing) "Sincronizando..." else "Sincronizar ahora",
                    icon = Icons.Outlined.Sync,
                    enabled = !state.isSyncing,
                    onClick = onSyncNow,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            UpdateSettingsCard(
                status = updateStatus,
                onCheckUpdates = onCheckUpdates,
                onOpenUpdateModal = onOpenUpdateModal,
            )

            MeshCard(padding = 14.dp, onClick = onOpenBusinesses) {
                Text("Negocios e invitaciones", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                Text("Crear, editar o cambiar de negocio (${state.businesses.size})", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
            }

            if (state.activeBusiness != null) {
                MeshCard(padding = 14.dp, onClick = onOpenTeam) {
                    Text("Trabajadores, roles y auditoría", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                    Text("Administrar accesos de ${state.activeBusiness.name}", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                }
            }

            DividerLine()

            MeshSecondaryButton(
                text = "Cerrar sesión",
                icon = Icons.AutoMirrored.Outlined.Logout,
                contentColor = MeshError,
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth(),
                testTag = "sign_out_button",
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
