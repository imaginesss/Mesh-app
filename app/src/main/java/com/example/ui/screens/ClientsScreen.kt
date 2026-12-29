package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatDateTime
import com.example.core.formatPen
import com.example.core.parseMoneyInput
import com.example.data.local.CustomerEntity
import com.example.domain.CustomerSummary
import com.example.export.ReportExporter
import com.example.ui.MeshUiState
import com.example.ui.components.DividerLine
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshSegmentedToggle
import com.example.ui.components.MeshStatusPill
import com.example.ui.components.MeshTextField
import com.example.ui.components.MethodBadge
import com.example.ui.components.MoneyRow
import com.example.ui.theme.MeshBorder
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSuccessContainer
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshWarning
import com.example.ui.theme.MeshWarningContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientsScreen(
    state: MeshUiState,
    onSaveCustomer: (existingId: String?, name: String, phone: String, notes: String) -> Unit,
    onRegisterPayment: (CustomerEntity, Double, String, String) -> Unit,
    onCreateReminder: (title: String, body: String, customerId: String) -> Unit,
) {
    val context = LocalContext.current
    var filterDebtsOnly by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedSummary by remember { mutableStateOf<CustomerSummary?>(null) }
    var payTarget by remember { mutableStateOf<CustomerSummary?>(null) }

    val totalPending = state.customerSummaries.sumOf { it.pendingDebt }
    val debtorsCount = state.customerSummaries.count { it.pendingDebt > 0.005 }

    val filtered = remember(state.customerSummaries, filterDebtsOnly, query) {
        state.customerSummaries.filter { cs ->
            val matchFilter = !filterDebtsOnly || cs.pendingDebt > 0.005
            val q = query.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                cs.customer.name.lowercase().contains(q) ||
                cs.customer.phone.lowercase().contains(q)
            matchFilter && matchQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Clientes", style = MaterialTheme.typography.headlineMedium, color = MeshTextPrimary)
                MeshPrimaryButton(
                    text = "Nuevo",
                    icon = Icons.Outlined.PersonAdd,
                    onClick = { showCreateDialog = true },
                    testTag = "add_customer_button",
                )
            }

            MeshCard(padding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Total por cobrar", style = MaterialTheme.typography.labelMedium, color = MeshTextSecondary)
                        Text(
                            text = formatPen(totalPending),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (totalPending > 0.005) MeshWarning else MeshSuccess,
                        )
                    }
                    MeshStatusPill(
                        text = "$debtorsCount con deuda",
                        textColor = if (debtorsCount > 0) MeshWarning else MeshSuccess,
                        backgroundColor = if (debtorsCount > 0) MeshWarningContainer else MeshSuccessContainer,
                    )
                }
            }

            MeshTextField(
                value = query,
                onValueChange = { query = it },
                label = "Buscar cliente",
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !filterDebtsOnly,
                    onClick = { filterDebtsOnly = false },
                    label = { Text("Todos (${state.customerSummaries.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MeshPrimaryContainer,
                        selectedLabelColor = MeshHighlight,
                        labelColor = MeshTextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = !filterDebtsOnly,
                        borderColor = MeshBorder,
                        selectedBorderColor = MeshHighlight.copy(alpha = 0.5f),
                    ),
                )
                FilterChip(
                    selected = filterDebtsOnly,
                    onClick = { filterDebtsOnly = true },
                    label = { Text("Con deuda ($debtorsCount)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MeshWarningContainer,
                        selectedLabelColor = MeshWarning,
                        labelColor = MeshTextSecondary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = filterDebtsOnly,
                        borderColor = MeshBorder,
                        selectedBorderColor = MeshWarning.copy(alpha = 0.5f),
                    ),
                )
            }
        }

        if (filtered.isEmpty()) {
            MeshEmptyState(
                icon = Icons.Outlined.PeopleOutline,
                title = if (filterDebtsOnly) "Sin deudas pendientes" else "Aún no tienes clientes",
                hint = if (filterDebtsOnly) "Todos tus clientes están al día."
                else "Crea tus clientes frecuentes para registrar ventas y controlar créditos.",
                actionLabel = if (!filterDebtsOnly) "Agregar cliente" else null,
                onAction = if (!filterDebtsOnly) ({ showCreateDialog = true }) else null,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.customer.id }) { cs ->
                    MeshCard(padding = 14.dp, onClick = { selectedSummary = cs }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cs.customer.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MeshTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append("${cs.salesCount} compras · ${formatPen(cs.totalPurchases)}")
                                        if (cs.customer.phone.isNotBlank()) append(" · ${cs.customer.phone}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MeshTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (cs.pendingDebt > 0.005) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Debe", style = MaterialTheme.typography.labelSmall, color = MeshWarning)
                                    Text(
                                        text = formatPen(cs.pendingDebt),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MeshWarning,
                                    )
                                }
                            } else {
                                MeshStatusPill("Al día", MeshSuccess, MeshSuccessContainer)
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = MeshSurface,
            title = { Text("Nuevo cliente", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshTextField(value = name, onValueChange = { name = it }, label = "Nombre")
                    MeshTextField(value = phone, onValueChange = { phone = it }, label = "Teléfono / WhatsApp", keyboardType = KeyboardType.Phone)
                    MeshTextField(value = notes, onValueChange = { notes = it }, label = "Nota (opcional)")
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        onSaveCustomer(null, name.trim(), phone.trim(), notes.trim())
                        showCreateDialog = false
                    },
                ) {
                    Text("Guardar", color = MeshHighlight)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar", color = MeshTextSecondary) }
            },
        )
    }

    // Customer detail bottom sheet
    selectedSummary?.let { initial ->
        val cs = state.customerSummaries.firstOrNull { it.customer.id == initial.customer.id } ?: initial
        val cSales = state.sales.filter { it.customerId == cs.customer.id }
        val cPayments = state.payments.filter { it.customerId == cs.customer.id }

        ModalBottomSheet(
            onDismissRequest = { selectedSummary = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MeshSurface,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(cs.customer.name, style = MaterialTheme.typography.headlineSmall, color = MeshTextPrimary)
                    if (cs.customer.phone.isNotBlank()) {
                        Text(cs.customer.phone, style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    MoneyRow("Total de compras", cs.totalPurchases)
                    MoneyRow("Total pagado", cs.totalPaid, valueColor = MeshSuccess)
                    MoneyRow("Deuda pendiente", cs.pendingDebt, valueColor = if (cs.pendingDebt > 0) MeshWarning else MeshSuccess, bold = true)
                }

                if (cs.pendingDebt > 0.005) {
                    item {
                        MeshPrimaryButton(
                            text = "Registrar pago / Liquidar",
                            icon = Icons.Outlined.Payments,
                            onClick = { payTarget = cs },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeshSecondaryButton(
                                text = "WhatsApp",
                                icon = Icons.Outlined.Share,
                                onClick = {
                                    val bizName = state.activeBusiness?.name ?: "Mesh"
                                    val msg = "Hola ${cs.customer.name}, te saludamos de *$bizName*. Tienes un saldo pendiente de *${formatPen(cs.pendingDebt)}*. ¡Gracias!"
                                    ReportExporter.shareTextToWhatsApp(context, msg, cs.customer.phone)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            MeshSecondaryButton(
                                text = "Recordatorio",
                                icon = Icons.Outlined.NotificationsActive,
                                onClick = {
                                    onCreateReminder(
                                        "Cobrar a ${cs.customer.name}",
                                        "Deuda pendiente de ${formatPen(cs.pendingDebt)}.",
                                        cs.customer.id,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                item {
                    DividerLine()
                    Text("Historial de compras (${cSales.size})", style = MaterialTheme.typography.titleSmall, color = MeshTextPrimary)
                }
                items(cSales.take(15), key = { "cs_${it.id}" }) { s ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${formatDateTime(s.occurredAtMillis)} · ${s.saleType}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshTextPrimary,
                            )
                            if (s.pendingDebt > 0.005) {
                                Text("Pendiente: ${formatPen(s.pendingDebt)}", style = MaterialTheme.typography.labelSmall, color = MeshWarning)
                            }
                        }
                        Text(formatPen(s.total), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = MeshTextPrimary)
                    }
                }

                item {
                    DividerLine()
                    Text("Historial de pagos (${cPayments.size})", style = MaterialTheme.typography.titleSmall, color = MeshTextPrimary)
                }
                if (cPayments.isEmpty()) {
                    item {
                        Text("Sin abonos registrados.", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                    }
                } else {
                    items(cPayments.take(15), key = { "cp_${it.id}" }) { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(formatDateTime(p.occurredAtMillis), style = MaterialTheme.typography.bodySmall, color = MeshTextPrimary)
                                if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MethodBadge(p.paymentMethod)
                                Text(
                                    "+${formatPen(p.amount)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = MeshSuccess,
                                )
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    // Partial payment / settle debt dialog
    payTarget?.let { cs ->
        var amountText by remember(cs.customer.id) { mutableStateOf("%.2f".format(cs.pendingDebt)) }
        var methodIndex by remember { mutableIntStateOf(0) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payTarget = null },
            containerColor = MeshSurface,
            title = { Text("Registrar pago de deuda", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${cs.customer.name} · Deuda actual: ${formatPen(cs.pendingDebt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshWarning,
                    )
                    Text(
                        "Este abono reduce la deuda y entra a caja sin crear una nueva venta.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                    MeshTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = "Monto recibido",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                    MeshSegmentedToggle(
                        options = listOf("Efectivo", "Yape"),
                        selectedIndex = methodIndex,
                        onSelect = { methodIndex = it },
                    )
                    MeshTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = "Nota (opcional)",
                        placeholder = "Ej: Abono parcial",
                    )
                }
            },
            confirmButton = {
                val amt = parseMoneyInput(amountText)
                TextButton(
                    enabled = amt != null && amt > 0.0,
                    onClick = {
                        onRegisterPayment(
                            cs.customer,
                            amt ?: 0.0,
                            if (methodIndex == 0) "EFECTIVO" else "YAPE",
                            note.trim(),
                        )
                        payTarget = null
                    },
                ) {
                    Text("Registrar pago", color = MeshHighlight)
                }
            },
            dismissButton = {
                TextButton(onClick = { payTarget = null }) { Text("Cancelar", color = MeshTextSecondary) }
            },
        )
    }
}
