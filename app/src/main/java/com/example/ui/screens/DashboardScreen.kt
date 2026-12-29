package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.formatDateTime
import com.example.core.formatPen
import com.example.ui.MeshUiState
import com.example.ui.components.DividerLine
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshKpiCard
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSalesBarChart
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshStatusPill
import com.example.ui.components.MeshWordmark
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MeshBorder
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshErrorContainer
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSuccessContainer
import com.example.ui.theme.MeshSurfaceElevated
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshWarning
import com.example.ui.theme.MeshWarningContainer

private data class ActivityItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val isPositive: Boolean,
    val isNeutral: Boolean = false,
    val timestamp: Long,
)

@Composable
fun DashboardScreen(
    state: MeshUiState,
    onOpenNewSale: () -> Unit,
    onOpenNewExpense: () -> Unit,
    onOpenProducts: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenBusinesses: () -> Unit,
    onOpenTeam: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onGoToCash: () -> Unit,
    onGoToReports: () -> Unit,
    onGoToClients: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val biz = state.activeBusiness

    if (biz == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MeshWordmark(fontSize = 36.sp)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Crea tu primer negocio para empezar",
                style = MaterialTheme.typography.headlineSmall,
                color = MeshTextPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Administra ventas, cobros, deudas, gastos y caja desde un solo lugar. Todo funciona incluso sin internet.",
                style = MaterialTheme.typography.bodyMedium,
                color = MeshTextSecondary,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(modifier = Modifier.height(24.dp))
            MeshPrimaryButton(
                text = "Crear negocio",
                icon = Icons.Outlined.Add,
                onClick = onOpenBusinesses,
                modifier = Modifier.fillMaxWidth(),
                testTag = "create_first_business_button",
            )
            if (state.receivedInvitations.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                MeshSecondaryButton(
                    text = "Ver invitaciones (${state.receivedInvitations.size})",
                    icon = Icons.Outlined.Group,
                    onClick = onOpenBusinesses,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            MeshSecondaryButton(
                text = "Cuenta y configuración",
                icon = Icons.Outlined.Settings,
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }

    val recentActivities = buildList {
        state.sales.take(6).forEach { s ->
            add(
                ActivityItem(
                    id = "s_${s.id}",
                    title = if (s.status == "ANULADA") "Venta anulada · ${s.customerName}" else "Venta · ${s.customerName}",
                    subtitle = "${formatDateTime(s.occurredAtMillis)} · ${s.paymentMethod} · ${s.saleType}",
                    amount = s.total,
                    isPositive = s.status == "ACTIVA",
                    isNeutral = s.status == "ANULADA",
                    timestamp = s.occurredAtMillis,
                )
            )
        }
        state.payments.take(6).forEach { p ->
            add(
                ActivityItem(
                    id = "p_${p.id}",
                    title = "Cobro deuda · ${p.customerName}",
                    subtitle = "${formatDateTime(p.occurredAtMillis)} · ${p.paymentMethod}",
                    amount = p.amount,
                    isPositive = true,
                    timestamp = p.occurredAtMillis,
                )
            )
        }
        state.expenses.take(6).forEach { e ->
            add(
                ActivityItem(
                    id = "e_${e.id}",
                    title = "Gasto · ${e.concept}",
                    subtitle = "${formatDateTime(e.occurredAtMillis)} · ${e.paymentMethod}",
                    amount = e.amount,
                    isPositive = false,
                    timestamp = e.occurredAtMillis,
                )
            )
        }
    }.sortedByDescending { it.timestamp }.take(7)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    MeshWordmark(fontSize = 24.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenBusinesses)
                            .padding(vertical = 2.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Business,
                            contentDescription = null,
                            tint = MeshHighlight,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = biz.name,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MeshTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Cambiar negocio",
                            tint = MeshTextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val syncColor = when {
                        !state.isOnline -> MeshWarning
                        state.pendingSyncCount > 0 || state.isSyncing -> MeshHighlight
                        else -> MeshSuccess
                    }
                    val syncBg = when {
                        !state.isOnline -> MeshWarningContainer
                        state.pendingSyncCount > 0 || state.isSyncing -> MeshPrimaryContainer
                        else -> MeshSuccessContainer
                    }
                    val syncLabel = when {
                        state.isSyncing -> "Sync..."
                        !state.isOnline -> "Offline"
                        state.pendingSyncCount > 0 -> "${state.pendingSyncCount} pend."
                        else -> "Al día"
                    }
                    val syncIcon = when {
                        state.isSyncing -> Icons.Outlined.Sync
                        !state.isOnline -> Icons.Outlined.CloudOff
                        else -> Icons.Outlined.CloudDone
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable(onClick = onSyncNow),
                    ) {
                        MeshStatusPill(
                            text = syncLabel,
                            textColor = syncColor,
                            backgroundColor = syncBg,
                            icon = syncIcon,
                        )
                    }
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("notifications_button"),
                    ) {
                        Box {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Notificaciones",
                                tint = MeshTextPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                            if (state.unreadNotificationsCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MeshError)
                                        .align(Alignment.TopEnd)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Configuración",
                            tint = MeshTextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        // Pending invitation banner
        if (state.receivedInvitations.isNotEmpty()) {
            item {
                MeshCard(
                    containerColor = MeshPrimaryContainer,
                    borderColor = MeshHighlight.copy(alpha = 0.45f),
                    padding = 14.dp,
                    onClick = onOpenBusinesses,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tienes ${state.receivedInvitations.size} invitación(es) pendiente(s)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MeshHighlight,
                            )
                            Text(
                                text = "Toca para ver y aceptar acceso a otro negocio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshTextPrimary.copy(alpha = 0.85f),
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MeshHighlight,
                        )
                    }
                }
            }
        }

        // Quick actions row: Nueva venta / Nuevo gasto
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MeshPrimaryButton(
                    text = "Nueva venta",
                    icon = Icons.Outlined.Add,
                    onClick = onOpenNewSale,
                    modifier = Modifier.weight(1f),
                    testTag = "quick_new_sale_button",
                )
                MeshSecondaryButton(
                    text = "Nuevo gasto",
                    icon = Icons.Outlined.ReceiptLong,
                    onClick = onOpenNewExpense,
                    enabled = state.permissions.canManageExpenses,
                    modifier = Modifier.weight(1f),
                    testTag = "quick_new_expense_button",
                )
            }
        }

        // Hero Net Profit / Day Sales summary card
        item {
            val summary = state.todaySummary
            MeshCard(
                padding = 18.dp,
                onClick = if (state.permissions.canViewReports) onGoToReports else null,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Ventas de hoy",
                        style = MaterialTheme.typography.labelMedium,
                        color = MeshTextSecondary,
                    )
                    MeshStatusPill(
                        text = "${summary.salesCount} ops",
                        textColor = MeshHighlight,
                        backgroundColor = MeshPrimaryContainer,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatPen(summary.totalSales),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MeshTextPrimary,
                )
                Spacer(modifier = Modifier.height(14.dp))
                DividerLine()
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(
                            text = "Ganancia neta est.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MeshTextSecondary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (state.permissions.canViewReports) formatPen(summary.estimatedNetProfit) else "Restringido",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = when {
                                !state.permissions.canViewReports -> MeshTextSecondary
                                summary.estimatedNetProfit >= 0.0 -> MeshSuccess
                                else -> MeshError
                            },
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Efectivo · Yape cobrado",
                            style = MaterialTheme.typography.bodySmall,
                            color = MeshTextSecondary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${formatPen(summary.cashCollected)} · ${formatPen(summary.yapeCollected)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = MeshTextPrimary,
                        )
                    }
                }
            }
        }

        // KPI 2x2 grid
        item {
            val s = state.todaySummary
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeshKpiCard(
                        label = "Dinero cobrado",
                        amount = s.totalCollected,
                        valueColor = MeshSuccess,
                        subtitle = "Hoy en efectivo y Yape",
                        icon = Icons.Outlined.ArrowDownward,
                        iconTint = MeshSuccess,
                        modifier = Modifier.weight(1f),
                    )
                    MeshKpiCard(
                        label = "Dinero pendiente",
                        amount = s.pendingReceivables,
                        valueColor = if (s.pendingReceivables > 0) MeshWarning else MeshTextPrimary,
                        subtitle = "Cuentas por cobrar",
                        icon = Icons.Outlined.Schedule,
                        iconTint = MeshWarning,
                        modifier = Modifier.weight(1f),
                        onClick = onGoToClients,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MeshKpiCard(
                        label = "Gastos de hoy",
                        amount = s.totalExpenses,
                        valueColor = if (s.totalExpenses > 0) MeshError else MeshTextPrimary,
                        subtitle = "Operativos y costos",
                        icon = Icons.Outlined.ArrowUpward,
                        iconTint = MeshError,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenExpenses,
                    )
                    MeshKpiCard(
                        label = "Ganancia bruta",
                        amount = if (state.permissions.canViewReports) s.grossProfit else 0.0,
                        valueColor = MeshHighlight,
                        subtitle = if (state.permissions.canViewReports) "Ventas menos costo" else "Solo propietario/admin",
                        icon = Icons.Outlined.TrendingUp,
                        iconTint = MeshHighlight,
                        modifier = Modifier.weight(1f),
                        onClick = if (state.permissions.canViewReports) onGoToReports else null,
                    )
                }
            }
        }

        // Cash status card
        item {
            val liveCash = state.activeCashStatus
            MeshCard(onClick = onGoToCash, padding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (liveCash != null) MeshSuccessContainer else MeshSurfaceElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = if (liveCash != null) MeshSuccess else MeshTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Estado de caja",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MeshTextPrimary,
                            )
                            Text(
                                text = if (liveCash != null) {
                                    "Abierta por ${liveCash.session.openedByName}"
                                } else {
                                    "Caja cerrada · Toca para abrir"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshTextSecondary,
                            )
                        }
                    }
                    MeshStatusPill(
                        text = if (liveCash != null) "Abierta" else "Cerrada",
                        textColor = if (liveCash != null) MeshSuccess else MeshTextSecondary,
                        backgroundColor = if (liveCash != null) MeshSuccessContainer else MeshSurfaceElevated,
                    )
                }
                if (liveCash != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MeshSurfaceElevated)
                                .padding(10.dp),
                        ) {
                            Text("Efectivo disp.", style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
                            Text(
                                formatPen(liveCash.expectedCash),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = MeshSuccess,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MeshSurfaceElevated)
                                .padding(10.dp),
                        ) {
                            Text("Yape disp.", style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
                            Text(
                                formatPen(liveCash.expectedYape),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = MeshHighlight,
                            )
                        }
                    }
                }
            }
        }

        // Quick module shortcuts (Productos, Gastos, Equipo)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ShortcutTile(
                    icon = Icons.Outlined.Inventory2,
                    label = "Productos",
                    count = "${state.products.size}",
                    onClick = onOpenProducts,
                    modifier = Modifier.weight(1f),
                )
                ShortcutTile(
                    icon = Icons.Outlined.ReceiptLong,
                    label = "Gastos",
                    count = "${state.expenses.size}",
                    onClick = onOpenExpenses,
                    modifier = Modifier.weight(1f),
                )
                ShortcutTile(
                    icon = Icons.Outlined.Group,
                    label = "Equipo",
                    count = "${state.members.size.coerceAtLeast(1)}",
                    onClick = onOpenTeam,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 7-day sales chart
        item {
            MeshCard(padding = 16.dp) {
                SectionHeader(
                    title = "Últimos 7 días",
                    actionText = if (state.permissions.canViewReports) "Ver reportes" else null,
                    onAction = if (state.permissions.canViewReports) onGoToReports else null,
                )
                Spacer(modifier = Modifier.height(12.dp))
                MeshSalesBarChart(points = state.last7Days, showExpenses = true)
            }
        }

        // Recent activity
        item {
            SectionHeader(title = "Actividad reciente")
        }
        if (recentActivities.isEmpty()) {
            item {
                MeshCard(padding = 20.dp) {
                    Text(
                        text = "Sin movimientos aún",
                        style = MaterialTheme.typography.titleSmall,
                        color = MeshTextPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Registra una venta o un gasto para ver el resumen en tiempo real.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                }
            }
        } else {
            items(recentActivities, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MeshBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = if (item.isNeutral) MeshTextSecondary else MeshTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val prefix = when {
                            item.isNeutral -> ""
                            item.isPositive -> "+"
                            else -> "-"
                        }
                        Text(
                            text = "$prefix${formatPen(item.amount)}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = when {
                                item.isNeutral -> MeshTextSecondary
                                item.isPositive -> MeshSuccess
                                else -> MeshError
                            },
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun ShortcutTile(
    icon: ImageVector,
    label: String,
    count: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MeshBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MeshHighlight,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MeshTextPrimary,
            maxLines = 1,
        )
        Text(
            text = count,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MeshTextSecondary,
        )
    }
}
