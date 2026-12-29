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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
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
import com.example.core.formatPen
import com.example.core.parseMoneyInput
import com.example.data.local.ExpenseEntity
import com.example.data.local.ProductEntity
import com.example.ui.MeshUiState
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSegmentedToggle
import com.example.ui.components.MeshStatusPill
import com.example.ui.components.MeshTextField
import com.example.ui.components.MethodBadge
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary

@Composable
fun ProductsScreen(
    state: MeshUiState,
    onBack: () -> Unit,
    onSaveProduct: (existingId: String?, name: String, salePrice: Double, costPrice: Double) -> Unit,
    onDeleteProduct: (ProductEntity) -> Unit,
) {
    BackHandler(onBack = onBack)
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver", tint = MeshTextPrimary)
                }
                Text("Productos", style = MaterialTheme.typography.headlineSmall, color = MeshTextPrimary)
            }
            if (state.permissions.canManageProducts) {
                MeshPrimaryButton(
                    text = "Agregar",
                    icon = Icons.Outlined.Add,
                    onClick = {
                        editingProduct = null
                        showDialog = true
                    },
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }

        Text(
            text = "Sin control de inventario. Solo precio de venta y costo para calcular tu ganancia.",
            style = MaterialTheme.typography.bodySmall,
            color = MeshTextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        if (state.products.isEmpty()) {
            MeshEmptyState(
                icon = Icons.Outlined.Inventory2,
                title = "Tu catálogo está vacío",
                hint = "Crea productos como Menú ejecutivo, Pollo broaster o Jugo de naranja.",
                actionLabel = if (state.permissions.canManageProducts) "Crear producto" else null,
                onAction = if (state.permissions.canManageProducts) ({ editingProduct = null; showDialog = true }) else null,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.products, key = { it.id }) { prod ->
                    val margin = prod.salePrice - prod.costPrice
                    MeshCard(padding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prod.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "Venta: ${formatPen(prod.salePrice)} · Costo: ${formatPen(prod.costPrice)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MeshTextSecondary,
                                )
                                Text(
                                    "Margen: ${formatPen(margin)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (margin >= 0) MeshSuccess else MeshError,
                                )
                            }
                            if (state.permissions.canManageProducts) {
                                Row {
                                    IconButton(onClick = { editingProduct = prod; showDialog = true }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Editar", tint = MeshHighlight, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { onDeleteProduct(prod) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar", tint = MeshError, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        var name by remember(editingProduct) { mutableStateOf(editingProduct?.name ?: "") }
        var priceText by remember(editingProduct) { mutableStateOf(editingProduct?.let { "%.2f".format(it.salePrice) } ?: "") }
        var costText by remember(editingProduct) { mutableStateOf(editingProduct?.let { "%.2f".format(it.costPrice) } ?: "") }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = MeshSurface,
            title = { Text(if (editingProduct == null) "Nuevo producto" else "Editar producto", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshTextField(value = name, onValueChange = { name = it }, label = "Nombre", placeholder = "Ej: Salchipapa")
                    MeshTextField(value = priceText, onValueChange = { priceText = it }, label = "Precio de venta", prefixText = "S/ ", keyboardType = KeyboardType.Decimal)
                    MeshTextField(value = costText, onValueChange = { costText = it }, label = "Costo de compra / producción", prefixText = "S/ ", keyboardType = KeyboardType.Decimal)
                }
            },
            confirmButton = {
                val p = parseMoneyInput(priceText)
                val c = parseMoneyInput(costText) ?: 0.0
                TextButton(
                    enabled = name.trim().isNotEmpty() && p != null,
                    onClick = {
                        onSaveProduct(editingProduct?.id, name.trim(), p ?: 0.0, c)
                        showDialog = false
                    },
                ) { Text("Guardar", color = MeshHighlight) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Cancelar", color = MeshTextSecondary) }
            },
        )
    }
}

@Composable
fun ExpensesScreen(
    state: MeshUiState,
    openAddImmediately: Boolean = false,
    onBack: () -> Unit,
    onRegisterExpense: (concept: String, amount: Double, method: String, productCost: Boolean, productName: String) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
) {
    BackHandler(onBack = onBack)
    var showAddDialog by remember { mutableStateOf(openAddImmediately) }
    val totalExpenses = state.expenses.sumOf { it.amount }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver", tint = MeshTextPrimary)
                }
                Text("Gastos", style = MaterialTheme.typography.headlineSmall, color = MeshTextPrimary)
            }
            if (state.permissions.canManageExpenses) {
                MeshPrimaryButton(
                    text = "Registrar",
                    icon = Icons.Outlined.Add,
                    onClick = { showAddDialog = true },
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            MeshCard(padding = 14.dp) {
                Text("Total registrado", style = MaterialTheme.typography.labelMedium, color = MeshTextSecondary)
                Text(
                    formatPen(totalExpenses),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = if (totalExpenses > 0) MeshError else MeshTextPrimary,
                )
                Text("Sin categorías obligatorias. Ej: Pollo S/ 45, Arroz S/ 20.", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
            }
        }

        if (state.expenses.isEmpty()) {
            MeshEmptyState(
                icon = Icons.Outlined.ReceiptLong,
                title = "Sin gastos registrados",
                hint = "Anota rápido tus compras diarias o gastos generales.",
                actionLabel = if (state.permissions.canManageExpenses) "Registrar gasto" else null,
                onAction = if (state.permissions.canManageExpenses) ({ showAddDialog = true }) else null,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.expenses, key = { it.id }) { exp ->
                    MeshCard(padding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exp.concept, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                                Text(
                                    "${formatDateTime(exp.occurredAtMillis)} · ${exp.workerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MeshTextSecondary,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MethodBadge(exp.paymentMethod)
                                    if (exp.productCost) {
                                        MeshStatusPill(
                                            exp.productName.ifBlank { "Costo producto" },
                                            MeshHighlight,
                                            MeshPrimaryContainer,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "-${formatPen(exp.amount)}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = MeshError,
                                )
                                if (state.permissions.canManageExpenses) {
                                    IconButton(onClick = { onDeleteExpense(exp) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar", tint = MeshTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var concept by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var methodIndex by remember { mutableIntStateOf(0) }
        var isProductCost by remember { mutableStateOf(false) }
        var productName by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MeshSurface,
            title = { Text("Nuevo gasto", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshTextField(value = concept, onValueChange = { concept = it }, label = "Concepto", placeholder = "Ej: Pollo, arroz, aceite, transporte")
                    MeshTextField(value = amountText, onValueChange = { amountText = it }, label = "Importe", prefixText = "S/ ", keyboardType = KeyboardType.Decimal)
                    MeshSegmentedToggle(
                        options = listOf("Efectivo", "Yape"),
                        selectedIndex = methodIndex,
                        onSelect = { methodIndex = it },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Costo individual de producto", style = MaterialTheme.typography.bodySmall, color = MeshTextPrimary)
                            Text("No se descuenta dos veces del margen.", style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
                        }
                        Switch(
                            checked = isProductCost,
                            onCheckedChange = { isProductCost = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = MeshHighlight, checkedTrackColor = MeshPrimaryContainer),
                        )
                    }
                    if (isProductCost) {
                        MeshTextField(value = productName, onValueChange = { productName = it }, label = "Producto (opcional)")
                    }
                }
            },
            confirmButton = {
                val amt = parseMoneyInput(amountText)
                TextButton(
                    enabled = concept.trim().isNotEmpty() && amt != null && amt > 0.0,
                    onClick = {
                        onRegisterExpense(
                            concept.trim(),
                            amt ?: 0.0,
                            if (methodIndex == 0) "EFECTIVO" else "YAPE",
                            isProductCost,
                            productName.trim(),
                        )
                        showAddDialog = false
                    },
                ) { Text("Guardar", color = MeshHighlight) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancelar", color = MeshTextSecondary) }
            },
        )
    }
}
