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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.formatPen
import com.example.core.newEntityId
import com.example.core.parseMoneyInput
import com.example.data.local.CustomerEntity
import com.example.data.local.SaleLineItem
import com.example.ui.MeshUiState
import com.example.ui.components.DividerLine
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshSegmentedToggle
import com.example.ui.components.MeshTextField
import com.example.ui.components.MoneyRow
import com.example.ui.theme.MeshBorder
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshPrimaryContainer
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshSurface
import com.example.ui.theme.MeshSurfaceElevated
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewSaleSheet(
    state: MeshUiState,
    onDismiss: () -> Unit,
    onQuickCreateCustomer: (name: String, phone: String, onCreated: (CustomerEntity) -> Unit) -> Unit,
    onConfirmSale: (
        customer: CustomerEntity,
        items: List<SaleLineItem>,
        saleType: String,
        paymentMethod: String,
        initialPaid: Double,
    ) -> Unit,
) {
    var selectedCustomer by remember { mutableStateOf(state.customers.firstOrNull()) }
    var showNewCustomerDialog by remember { mutableStateOf(false) }
    var showManualItemDialog by remember { mutableStateOf(false) }

    val lineItems = remember { mutableStateListOf<SaleLineItem>() }
    var saleTypeIndex by remember { mutableIntStateOf(0) } // 0=Contado, 1=Crédito
    var methodIndex by remember { mutableIntStateOf(0) } // 0=Efectivo, 1=Yape
    var initialPaidText by remember { mutableStateOf("") }
    var editingItemIndex by remember { mutableStateOf<Int?>(null) }

    val total = lineItems.sumOf { it.subtotal }
    val totalCost = lineItems.sumOf { it.costTotal }
    val saleType = if (saleTypeIndex == 0) "CONTADO" else "CREDITO"
    val paymentMethod = if (methodIndex == 0) "EFECTIVO" else "YAPE"
    val initialPaid = if (saleType == "CONTADO") total else (parseMoneyInput(initialPaidText) ?: 0.0).coerceIn(0.0, total)
    val canSubmit = selectedCustomer != null && lineItems.isNotEmpty() && total > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MeshSurface,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "Nueva venta",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MeshTextPrimary,
                )
            }

            // Mandatory Customer selector
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cliente (obligatorio)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MeshTextSecondary,
                    )
                    TextButton(onClick = { showNewCustomerDialog = true }) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = MeshHighlight)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Crear", color = MeshHighlight)
                    }
                }
                if (state.customers.isEmpty()) {
                    MeshSecondaryButton(
                        text = "Agregar primer cliente",
                        icon = Icons.Outlined.PersonAdd,
                        onClick = { showNewCustomerDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.customers, key = { it.id }) { cust ->
                            val isSelected = selectedCustomer?.id == cust.id
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) MeshPrimaryContainer else MeshSurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (isSelected) MeshHighlight else MeshBorder,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { selectedCustomer = cust }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = cust.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MeshHighlight else MeshTextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Catalog quick add + Manual product entry
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Productos", style = MaterialTheme.typography.labelLarge, color = MeshTextSecondary)
                    TextButton(onClick = { showManualItemDialog = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = MeshHighlight)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Agregar manual", color = MeshHighlight)
                    }
                }
                if (state.products.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.products, key = { it.id }) { prod ->
                            Column(
                                modifier = Modifier
                                    .width(136.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MeshSurfaceElevated)
                                    .border(1.dp, MeshBorder, RoundedCornerShape(12.dp))
                                    .clickable {
                                        val idx = lineItems.indexOfFirst { it.productId == prod.id }
                                        if (idx >= 0) {
                                            val old = lineItems[idx]
                                            lineItems[idx] = old.copy(qty = old.qty + 1.0)
                                        } else {
                                            lineItems.add(
                                                SaleLineItem(
                                                    productId = prod.id,
                                                    name = prod.name,
                                                    qty = 1.0,
                                                    unitPrice = prod.salePrice,
                                                    unitCost = prod.costPrice,
                                                )
                                            )
                                        }
                                    }
                                    .padding(10.dp),
                            ) {
                                Text(
                                    text = prod.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MeshTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatPen(prod.salePrice),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MeshHighlight,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Usa \"Agregar manual\" o crea productos desde Ventas → Productos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                }
            }

            // Added line items with editable qty and manual price tap
            items(lineItems.size) { index ->
                val item = lineItems[index]
                MeshCard(containerColor = MeshSurfaceElevated, padding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editingItemIndex = index },
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MeshTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${formatPen(item.unitPrice)} c/u · Toca para editar precio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshHighlight,
                            )
                        }
                        IconButton(onClick = { lineItems.removeAt(index) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Quitar", tint = MeshError, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (item.qty > 1.0) lineItems[index] = item.copy(qty = item.qty - 1.0)
                                    else lineItems.removeAt(index)
                                },
                            ) {
                                Icon(Icons.Outlined.Remove, contentDescription = "Disminuir", tint = MeshTextPrimary, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = "${item.qty.toInt().takeIf { it.toDouble() == item.qty } ?: item.qty}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = MeshTextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            IconButton(
                                onClick = { lineItems[index] = item.copy(qty = item.qty + 1.0) },
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Aumentar", tint = MeshHighlight, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = formatPen(item.subtotal),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = MeshTextPrimary,
                        )
                    }
                }
            }

            // Sale type & payment method
            item {
                Text("Modalidad de pago", style = MaterialTheme.typography.labelLarge, color = MeshTextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                MeshSegmentedToggle(
                    options = listOf("Contado", "Crédito"),
                    selectedIndex = saleTypeIndex,
                    onSelect = { saleTypeIndex = it },
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("Método", style = MaterialTheme.typography.labelLarge, color = MeshTextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                MeshSegmentedToggle(
                    options = listOf("Efectivo", "Yape"),
                    selectedIndex = methodIndex,
                    onSelect = { methodIndex = it },
                )
                if (saleTypeIndex == 1) {
                    Spacer(modifier = Modifier.height(10.dp))
                    MeshTextField(
                        value = initialPaidText,
                        onValueChange = { initialPaidText = it },
                        label = "Adelanto recibido hoy (opcional)",
                        placeholder = "0.00",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                }
            }

            // Summary & CTA
            item {
                DividerLine()
                Spacer(modifier = Modifier.height(8.dp))
                MoneyRow("Total de la venta", total, bold = true)
                if (saleTypeIndex == 1) {
                    MoneyRow("Cobrado hoy", initialPaid, valueColor = MeshSuccess)
                    MoneyRow("Queda pendiente (deuda)", (total - initialPaid).coerceAtLeast(0.0), valueColor = MeshWarning)
                }
                if (state.permissions.canViewReports && totalCost > 0.0) {
                    MoneyRow("Ganancia bruta est.", total - totalCost, valueColor = MeshHighlight)
                }
                Spacer(modifier = Modifier.height(12.dp))
                MeshPrimaryButton(
                    text = "Registrar venta · ${formatPen(total)}",
                    enabled = canSubmit,
                    onClick = {
                        val cust = selectedCustomer ?: return@MeshPrimaryButton
                        onConfirmSale(cust, lineItems.toList(), saleType, paymentMethod, initialPaid)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "confirm_sale_button",
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showNewCustomerDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewCustomerDialog = false },
            containerColor = MeshSurface,
            title = { Text("Nuevo cliente", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshTextField(value = name, onValueChange = { name = it }, label = "Nombre completo")
                    MeshTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = "Teléfono / WhatsApp (opcional)",
                        keyboardType = KeyboardType.Phone,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        onQuickCreateCustomer(name.trim(), phone.trim()) { created ->
                            selectedCustomer = created
                        }
                        showNewCustomerDialog = false
                    },
                ) {
                    Text("Guardar", color = if (name.trim().isNotEmpty()) MeshHighlight else MeshTextSecondary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCustomerDialog = false }) {
                    Text("Cancelar", color = MeshTextSecondary)
                }
            },
        )
    }

    if (showManualItemDialog) {
        var name by remember { mutableStateOf("") }
        var priceText by remember { mutableStateOf("") }
        var costText by remember { mutableStateOf("") }
        var qtyText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showManualItemDialog = false },
            containerColor = MeshSurface,
            title = { Text("Producto manual", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshTextField(value = name, onValueChange = { name = it }, label = "Nombre del producto")
                    MeshTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = "Precio de venta",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                    MeshTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = "Costo unitario (opcional)",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                    MeshTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = "Cantidad",
                        keyboardType = KeyboardType.Decimal,
                    )
                }
            },
            confirmButton = {
                val p = parseMoneyInput(priceText)
                val q = parseMoneyInput(qtyText)?.takeIf { it > 0 } ?: 1.0
                TextButton(
                    enabled = name.trim().isNotEmpty() && p != null && p > 0.0,
                    onClick = {
                        lineItems.add(
                            SaleLineItem(
                                productId = newEntityId("man"),
                                name = name.trim(),
                                qty = q,
                                unitPrice = p ?: 0.0,
                                unitCost = parseMoneyInput(costText) ?: 0.0,
                            )
                        )
                        showManualItemDialog = false
                    },
                ) {
                    Text("Agregar", color = MeshHighlight)
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualItemDialog = false }) {
                    Text("Cancelar", color = MeshTextSecondary)
                }
            },
        )
    }

    editingItemIndex?.let { idx ->
        val current = lineItems.getOrNull(idx)
        if (current != null) {
            var priceText by remember(idx) { mutableStateOf("%.2f".format(current.unitPrice)) }
            AlertDialog(
                onDismissRequest = { editingItemIndex = null },
                containerColor = MeshSurface,
                title = { Text("Editar precio", color = MeshTextPrimary) },
                text = {
                    MeshTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = "Precio unitario (${current.name})",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                },
                confirmButton = {
                    val np = parseMoneyInput(priceText)
                    TextButton(
                        enabled = np != null && np >= 0.0,
                        onClick = {
                            if (np != null) lineItems[idx] = current.copy(unitPrice = np)
                            editingItemIndex = null
                        },
                    ) {
                        Text("Aplicar", color = MeshHighlight)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingItemIndex = null }) {
                        Text("Cancelar", color = MeshTextSecondary)
                    }
                },
            )
        }
    }
}
