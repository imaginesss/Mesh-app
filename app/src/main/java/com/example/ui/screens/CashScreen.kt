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
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.MeshUiState
import com.example.ui.components.DividerLine
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshSegmentedToggle
import com.example.ui.components.MeshStatusPill
import com.example.ui.components.MeshTextField
import com.example.ui.components.MethodBadge
import com.example.ui.components.MoneyRow
import com.example.ui.components.SectionHeader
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

@Composable
fun CashScreen(
    state: MeshUiState,
    onOpenCash: (openingCash: Double, openingYape: Double) -> Unit,
    onAddMovement: (type: String, method: String, amount: Double, concept: String) -> Unit,
    onCloseCash: (countedCash: Double, countedYape: Double, note: String) -> Unit,
) {
    var showOpenDialog by remember { mutableStateOf(false) }
    var showMovementDialog by remember { mutableStateOf<String?>(null) } // INGRESO | EGRESO | RETIRO
    var showCloseDialog by remember { mutableStateOf(false) }

    val live = state.activeCashStatus
    val closedSessions = state.cashSessions.filter { it.status == "CERRADA" }
    val activeMoves = remember(state.cashMovements, live) {
        if (live == null) emptyList() else state.cashMovements.filter { it.sessionId == live.session.id }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Caja", style = MaterialTheme.typography.headlineMedium, color = MeshTextPrimary)
                MeshStatusPill(
                    text = if (live != null) "Abierta" else "Cerrada",
                    textColor = if (live != null) MeshSuccess else MeshTextSecondary,
                    backgroundColor = if (live != null) MeshSuccessContainer else MeshSurfaceElevated,
                    icon = if (live != null) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                )
            }
        }

        if (live == null) {
            item {
                MeshCard(padding = 20.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        androidx.compose.material3.Icon(
                            Icons.Outlined.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MeshHighlight,
                        )
                        Text(
                            "Caja compartida cerrada",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Abre la caja diaria indicando cuánto Efectivo y cuánto Yape tienes al iniciar. Todos los trabajadores autorizados verán el mismo saldo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    MeshPrimaryButton(
                        text = "Abrir caja del día",
                        icon = Icons.Outlined.LockOpen,
                        onClick = { showOpenDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "open_cash_button",
                    )
                }
            }
        } else {
            // Expected balance separated cleanly by Efectivo vs Yape
            item {
                MeshCard(padding = 16.dp) {
                    Text("Saldo total esperado", style = MaterialTheme.typography.labelMedium, color = MeshTextSecondary)
                    Text(
                        text = formatPen(live.totalExpected),
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MeshTextPrimary,
                    )
                    Text(
                        text = "Abierta por ${live.session.openedByName} · ${formatDateTime(live.session.openedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "No incluye deudas pendientes por cobrar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MeshWarning,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MeshCard(
                            containerColor = MeshSurfaceElevated,
                            padding = 12.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Efectivo esperado", style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                formatPen(live.expectedCash),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = MeshSuccess,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Inicio ${formatPen(live.session.openingCash)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshTextSecondary,
                            )
                        }
                        MeshCard(
                            containerColor = MeshSurfaceElevated,
                            padding = 12.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Yape esperado", style = MaterialTheme.typography.labelSmall, color = MeshTextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                formatPen(live.expectedYape),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = MeshHighlight,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Inicio ${formatPen(live.session.openingYape)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MeshTextSecondary,
                            )
                        }
                    }
                }
            }

            // Breakdown
            item {
                MeshCard(padding = 14.dp) {
                    Text("Resumen del turno", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MeshTextPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    MoneyRow("Ingresos por ventas (Ef.)", live.cashSalesIn, valueColor = MeshSuccess)
                    MoneyRow("Ingresos por ventas (Yape)", live.yapeSalesIn, valueColor = MeshHighlight)
                    MoneyRow("Cobros de deudas (Ef. + Yape)", live.cashPaymentsIn + live.yapePaymentsIn, valueColor = MeshSuccess)
                    MoneyRow("Otros ingresos manuales", live.manualCashIn + live.manualYapeIn)
                    DividerLine(modifier = Modifier.padding(vertical = 4.dp))
                    MoneyRow("Gastos pagados", -(live.cashExpensesOut + live.yapeExpensesOut), valueColor = MeshError)
                    MoneyRow("Egresos y retiros manuales", -(live.manualCashOut + live.manualYapeOut), valueColor = MeshError)
                }
            }

            // Manual movements + close register actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MeshSecondaryButton(
                        text = "Ingreso",
                        icon = Icons.Outlined.Add,
                        contentColor = MeshSuccess,
                        onClick = { showMovementDialog = "INGRESO" },
                        modifier = Modifier.weight(1f),
                    )
                    MeshSecondaryButton(
                        text = "Retiro",
                        icon = Icons.Outlined.Remove,
                        contentColor = MeshError,
                        onClick = { showMovementDialog = "RETIRO" },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (state.permissions.canCloseCash) {
                    Spacer(modifier = Modifier.height(8.dp))
                    MeshPrimaryButton(
                        text = "Cerrar caja del día",
                        icon = Icons.Outlined.Lock,
                        onClick = { showCloseDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "close_cash_button",
                    )
                }
            }

            // Movements history for current session
            item { SectionHeader(title = "Movimientos manuales (${activeMoves.size})") }
            if (activeMoves.isEmpty()) {
                item {
                    Text(
                        "Los ingresos por ventas, cobros de deuda y gastos se reflejan automáticamente aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                }
            } else {
                items(activeMoves, key = { it.id }) { m ->
                    val isIn = m.movementType == "INGRESO"
                    MeshCard(padding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${m.movementType} · ${m.concept}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MeshTextPrimary,
                                )
                                Text(
                                    "${formatDateTime(m.occurredAtMillis)} · ${m.workerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MeshTextSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${if (isIn) "+" else "-"}${formatPen(m.amount)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = if (isIn) MeshSuccess else MeshError,
                                )
                                MethodBadge(m.paymentMethod)
                            }
                        }
                    }
                }
            }
        }

        // Closed sessions history
        if (closedSessions.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeader(title = "Cierres anteriores")
            }
            items(closedSessions.take(10), key = { it.id }) { sess ->
                val diffCash = (sess.countedCash ?: 0.0) - (sess.expectedCash ?: 0.0)
                val diffYape = (sess.countedYape ?: 0.0) - (sess.expectedYape ?: 0.0)
                MeshCard(padding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            formatDateTime(sess.closedAtMillis ?: sess.openedAtMillis),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MeshTextPrimary,
                        )
                        Text(
                            "Cerró: ${sess.closedByName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MeshTextSecondary,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    MoneyRow("Efectivo contado (dif. ${formatPen(diffCash)})", sess.countedCash ?: 0.0)
                    MoneyRow("Yape contado (dif. ${formatPen(diffYape)})", sess.countedYape ?: 0.0)
                    if (sess.closingNote.isNotBlank()) {
                        Text("Nota: ${sess.closingNote}", style = MaterialTheme.typography.bodySmall, color = MeshTextSecondary)
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showOpenDialog) {
        var cashText by remember { mutableStateOf("0") }
        var yapeText by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showOpenDialog = false },
            containerColor = MeshSurface,
            title = { Text("Abrir caja", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshTextField(
                        value = cashText,
                        onValueChange = { cashText = it },
                        label = "Efectivo inicial",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                    MeshTextField(
                        value = yapeText,
                        onValueChange = { yapeText = it },
                        label = "Saldo inicial Yape",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onOpenCash(
                            parseMoneyInput(cashText) ?: 0.0,
                            parseMoneyInput(yapeText) ?: 0.0,
                        )
                        showOpenDialog = false
                    },
                ) { Text("Abrir caja", color = MeshHighlight) }
            },
            dismissButton = {
                TextButton(onClick = { showOpenDialog = false }) { Text("Cancelar", color = MeshTextSecondary) }
            },
        )
    }

    showMovementDialog?.let { initialType ->
        var typeIndex by remember { mutableIntStateOf(if (initialType == "INGRESO") 0 else if (initialType == "EGRESO") 1 else 2) }
        var methodIndex by remember { mutableIntStateOf(0) }
        var amountText by remember { mutableStateOf("") }
        var concept by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showMovementDialog = null },
            containerColor = MeshSurface,
            title = { Text("Movimiento de caja", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeshSegmentedToggle(
                        options = listOf("Ingreso", "Egreso", "Retiro"),
                        selectedIndex = typeIndex,
                        onSelect = { typeIndex = it },
                    )
                    MeshSegmentedToggle(
                        options = listOf("Efectivo", "Yape"),
                        selectedIndex = methodIndex,
                        onSelect = { methodIndex = it },
                    )
                    MeshTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = "Importe",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                    MeshTextField(
                        value = concept,
                        onValueChange = { concept = it },
                        label = "Concepto",
                        placeholder = "Ej: Sencillo, retiro propietario",
                    )
                }
            },
            confirmButton = {
                val amt = parseMoneyInput(amountText)
                TextButton(
                    enabled = amt != null && amt > 0.0 && concept.trim().isNotEmpty(),
                    onClick = {
                        onAddMovement(
                            listOf("INGRESO", "EGRESO", "RETIRO")[typeIndex],
                            if (methodIndex == 0) "EFECTIVO" else "YAPE",
                            amt ?: 0.0,
                            concept.trim(),
                        )
                        showMovementDialog = null
                    },
                ) { Text("Guardar", color = MeshHighlight) }
            },
            dismissButton = {
                TextButton(onClick = { showMovementDialog = null }) { Text("Cancelar", color = MeshTextSecondary) }
            },
        )
    }

    if (showCloseDialog && live != null) {
        var countedCashText by remember { mutableStateOf("%.2f".format(live.expectedCash.coerceAtLeast(0.0))) }
        var countedYapeText by remember { mutableStateOf("%.2f".format(live.expectedYape.coerceAtLeast(0.0))) }
        var note by remember { mutableStateOf("") }
        val countedCash = parseMoneyInput(countedCashText) ?: 0.0
        val countedYape = parseMoneyInput(countedYapeText) ?: 0.0
        val diffCash = countedCash - live.expectedCash
        val diffYape = countedYape - live.expectedYape

        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            containerColor = MeshSurface,
            title = { Text("Cerrar caja del día", color = MeshTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Esperado → Efectivo ${formatPen(live.expectedCash)} · Yape ${formatPen(live.expectedYape)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MeshTextSecondary,
                    )
                    MeshTextField(
                        value = countedCashText,
                        onValueChange = { countedCashText = it },
                        label = "Efectivo contado",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                    Text(
                        "Diferencia efectivo: ${formatPen(diffCash)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (kotlin.math.abs(diffCash) < 0.01) MeshSuccess else MeshWarning,
                    )
                    MeshTextField(
                        value = countedYapeText,
                        onValueChange = { countedYapeText = it },
                        label = "Yape verificado",
                        prefixText = "S/ ",
                        keyboardType = KeyboardType.Decimal,
                    )
                    Text(
                        "Diferencia Yape: ${formatPen(diffYape)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (kotlin.math.abs(diffYape) < 0.01) MeshSuccess else MeshWarning,
                    )
                    MeshTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = "Observación (opcional)",
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCloseCash(countedCash, countedYape, note.trim())
                        showCloseDialog = false
                    },
                ) { Text("Confirmar cierre", color = MeshHighlight) }
            },
            dismissButton = {
                TextButton(onClick = { showCloseDialog = false }) { Text("Cancelar", color = MeshTextSecondary) }
            },
        )
    }
}
