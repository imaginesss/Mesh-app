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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatDateTime
import com.example.core.formatPen
import com.example.data.local.SaleEntity
import com.example.ui.MeshUiState
import com.example.ui.components.DividerLine
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshStatusPill
import com.example.ui.components.MeshTextField
import com.example.ui.components.MethodBadge
import com.example.ui.components.MoneyRow
import com.example.ui.theme.MeshBorder
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshErrorContainer
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshWarning
import com.example.ui.theme.MeshWarningContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesScreen(
    state: MeshUiState,
    onOpenNewSale: () -> Unit,
    onOpenProducts: () -> Unit,
    onVoidSale: (SaleEntity, String) -> Unit,
) {
    var filterIndex by remember { mutableIntStateOf(0) } // 0=Todas, 1=Contado, 2=Crédito, 3=Anuladas
    var query by remember { mutableStateOf("") }
    var selectedSale by remember { mutableStateOf<SaleEntity?>(null) }
    var saleToVoid by remember { mutableStateOf<SaleEntity?>(null) }
    var voidReason by remember { mutableStateOf("") }

    val filteredSales = remember(state.sales, filterIndex, query) {
        state.sales.filter { s ->
            val matchFilter = when (filterIndex) {
                1 -> s.status == "ACTIVA" && s.saleType == "CONTADO"
                2 -> s.status == "ACTIVA" && s.saleType == "CREDITO"
                3 -> s.status == "ANULADA"
                else -> true
            }
            val q = query.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                s.customerName.lowercase().contains(q) ||
                s.workerName.lowercase().contains(q) ||
                s.items.any { it.name.lowercase().contains(q) }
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Ventas",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MeshTextPrimary,
                )
                MeshSecondaryButton(
                    text = "Productos",
                    icon = Icons.Outlined.Inventory2,
                    onClick = onOpenProducts,
                    testTag = "open_products_button",
                )
            }

            MeshPrimaryButton(
                text = "Nueva venta",
                icon = Icons.Outlined.Add,
                onClick = onOpenNewSale,
                modifier = Modifier.fillMaxWidth(),
                testTag = "sales_new_sale_button",
            )

            MeshTextField(
                value = query,
                onValueChange = { query = it },
                label = "Buscar cliente, producto o trabajador",
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Todas", "Contado", "Crédito", "Anuladas").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = filterIndex == idx,
                        onClick = { filterIndex = idx },
                        label = { Text(label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MeshPrimaryContainer,
                            selectedLabelColor = MeshHighlight,
                            labelColor = MeshTextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = filterIndex == idx,
                            borderColor = MeshBorder,
                            selectedBorderColor = MeshHighlight.copy(alpha = 0.5f),
                        ),
                    )
                }
            }
        }

        if (filteredSales.isEmpty()) {
            MeshEmptyState(
                icon = Icons.Outlined.PointOfSale,
                title = "Sin ventas en esta vista",
                hint = "Registra tu primera venta al contado o al crédito con efectivo o Yape.",
                actionLabel = "Registrar venta",
                onAction = onOpenNewSale,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filteredSales, key = { it.id }) { sale ->
                    MeshCard(
                        padding = 14.dp,
                        onClick = { selectedSale = sale },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sale.customerName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (sale.status == "ANULADA") MeshTextSecondary else MeshTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${formatDateTime(sale.occurredAtMillis)} · ${sale.workerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MeshTextSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatPen(sale.total),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = if (sale.status == "ANULADA") MeshTextSecondary else MeshTextPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = sale.items.joinToString(", ") { "${it.qty.toInt().takeIf { q -> q.toDouble() == it.qty } ?: it.qty}× ${it.name}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MeshTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MethodBadge(sale.paymentMethod)
                            if (sale.status == "ANULADA") {
                                MeshStatusPill("Anulada", MeshError, MeshErrorContainer)
                            } else if (sale.pendingDebt > 0.005) {
                                MeshStatusPill(
                                    "Debe ${formatPen(sale.pendingDebt)}",
                                    MeshWarning,
                                    MeshWarningContainer,
                                )
                            } else {
                                MeshStatusPill(
                                    if (sale.saleType == "CREDITO") "Crédito pagado" else "Contado",
                                    MeshSuccess,
                                    MeshPrimaryContainer,
                                )
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    selectedSale?.let { sale ->
        ModalBottomSheet(
            onDismissRequest = { selectedSale = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MeshSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sale.customerName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MeshTextPrimary,
                    )
                    MethodBadge(sale.paymentMethod)
                }
                Text(
                    text = "${formatDateTime(sale.occurredAtMillis)} · Atendió: ${sale.workerName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MeshTextSecondary,
                )
                DividerLine()
                sale.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${item.qty.toInt().takeIf { it.toDouble() == item.qty } ?: item.qty}× ${item.name} (${formatPen(item.unitPrice)})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MeshTextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatPen(item.subtotal),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                            color = MeshTextPrimary,
                        )
                    }
                }
                DividerLine()
                MoneyRow("Total de venta", sale.total, bold = true)
                MoneyRow("Cobrado", sale.paidAmount, valueColor = MeshSuccess)
                if (sale.pendingDebt > 0.005) {
                    MoneyRow("Saldo pendiente", sale.pendingDebt, valueColor = MeshWarning)
                }
                if (state.permissions.canViewReports) {
                    MoneyRow("Ganancia bruta est.", sale.total - sale.totalCost, valueColor = MeshHighlight)
                }
                if (sale.status == "ANULADA") {
                    MeshCard(containerColor = MeshErrorContainer, borderColor = MeshError.copy(alpha = 0.4f), padding = 12.dp) {
                        Text("Venta anulada por ${sale.voidedByName}", style = MaterialTheme.typography.labelMedium, color = MeshError)
                        Text("Motivo: ${sale.voidReason}", style = MaterialTheme.typography.bodySmall, color = MeshTextPrimary)
                    }
                } else if (state.permissions.canVoidSales) {
                    MeshSecondaryButton(
                        text = "Anular venta",
                        icon = Icons.Outlined.Cancel,
                        contentColor = MeshError,
                        onClick = {
                            saleToVoid = sale
                            voidReason = ""
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    saleToVoid?.let { sale ->
        AlertDialog(
            onDismissRequest = { saleToVoid = null },
            containerColor = MeshSurface,
            title = { Text("Anular venta", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Venta a ${sale.customerName} por ${formatPen(sale.total)}. Indica el motivo obligatorio:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeshTextSecondary,
                    )
                    MeshTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = "Motivo de anulación",
                        placeholder = "Ej: Error de digitación, cliente canceló",
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = voidReason.trim().isNotEmpty(),
                    onClick = {
                        onVoidSale(sale, voidReason.trim())
                        saleToVoid = null
                        selectedSale = null
                    },
                ) {
                    Text("Confirmar anulación", color = if (voidReason.trim().isNotEmpty()) MeshError else MeshTextSecondary)
                }
            },
            dismissButton = {
                TextButton(onClick = { saleToVoid = null }) {
                    Text("Cancelar", color = MeshTextSecondary)
                }
            },
        )
    }
}
