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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.endOfDayMillis
import com.example.core.formatPen
import com.example.core.startOfDayMillis
import com.example.export.ReportExporter
import com.example.ui.MeshUiState
import com.example.ui.components.DividerLine
import com.example.ui.components.MeshCard
import com.example.ui.components.MeshEmptyState
import com.example.ui.components.MeshKpiCard
import com.example.ui.components.MeshPrimaryButton
import com.example.ui.components.MeshSalesBarChart
import com.example.ui.components.MeshSecondaryButton
import com.example.ui.components.MeshSegmentedToggle
import com.example.ui.components.MoneyRow
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MeshError
import com.example.ui.theme.MeshHighlight
import com.example.ui.theme.MeshSuccess
import com.example.ui.theme.MeshTextPrimary
import com.example.ui.theme.MeshTextSecondary
import com.example.ui.theme.MeshWarning

@Composable
fun ReportsScreen(state: MeshUiState) {
    val context = LocalContext.current
    if (!state.permissions.canViewReports) {
        MeshEmptyState(
            icon = Icons.Outlined.Lock,
            title = "Acceso financiero restringido",
            hint = "El propietario del negocio ha limitado el acceso a los reportes y ganancias para tu rol.",
        )
        return
    }

    var periodIndex by remember { mutableIntStateOf(0) } // 0=Hoy, 1=Semana, 2=Mes
    val periodLabel = listOf("Hoy", "Últimos 7 días", "Últimos 30 días")[periodIndex]
    val summary = when (periodIndex) {
        0 -> state.todaySummary
        1 -> state.weekSummary
        else -> state.monthSummary
    }

    val now = System.currentTimeMillis()
    val fromMillis = when (periodIndex) {
        0 -> startOfDayMillis(now)
        1 -> startOfDayMillis(now) - 6 * 86_400_000L
        else -> startOfDayMillis(now) - 29 * 86_400_000L
    }
    val toMillis = endOfDayMillis(now)
    val periodSales = remember(state.sales, fromMillis, toMillis) {
        state.sales.filter { it.occurredAtMillis in fromMillis..toMillis }
    }
    val periodExpenses = remember(state.expenses, fromMillis, toMillis) {
        state.expenses.filter { it.occurredAtMillis in fromMillis..toMillis }
    }
    val bizName = state.activeBusiness?.name ?: "Mesh"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Reportes", style = MaterialTheme.typography.headlineMedium, color = MeshTextPrimary)
            Spacer(modifier = Modifier.height(10.dp))
            MeshSegmentedToggle(
                options = listOf("Hoy", "7 días", "30 días"),
                selectedIndex = periodIndex,
                onSelect = { periodIndex = it },
            )
        }

        // Main KPIs
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MeshKpiCard(
                    label = "Ventas totales",
                    amount = summary.totalSales,
                    subtitle = "${summary.salesCount} ventas activas",
                    modifier = Modifier.weight(1f),
                )
                MeshKpiCard(
                    label = "Dinero cobrado",
                    amount = summary.totalCollected,
                    valueColor = MeshSuccess,
                    subtitle = "Realmente recibido",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MeshKpiCard(
                    label = "Deudas pendientes",
                    amount = summary.pendingReceivables,
                    valueColor = if (summary.pendingReceivables > 0) MeshWarning else MeshTextPrimary,
                    subtitle = "Total por cobrar",
                    modifier = Modifier.weight(1f),
                )
                MeshKpiCard(
                    label = "Gastos",
                    amount = summary.totalExpenses,
                    valueColor = if (summary.totalExpenses > 0) MeshError else MeshTextPrimary,
                    subtitle = "Registrados en periodo",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Profit Breakdown Card
        item {
            MeshCard(padding = 16.dp) {
                SectionHeader(title = "Estado de resultados ($periodLabel)")
                Spacer(modifier = Modifier.height(10.dp))
                MoneyRow("Ventas netas (sin anuladas)", summary.totalSales)
                MoneyRow("Costo de productos vendidos", -summary.costOfGoodsSold, valueColor = MeshTextSecondary)
                DividerLine(modifier = Modifier.padding(vertical = 4.dp))
                MoneyRow("Ganancia bruta", summary.grossProfit, valueColor = MeshHighlight, bold = true)
                MoneyRow("Gastos operativos", -summary.operatingExpenses, valueColor = MeshError)
                if (summary.productCostExpenses > 0.0) {
                    MoneyRow("Costos de producto (ref.)", summary.productCostExpenses, valueColor = MeshTextSecondary)
                }
                DividerLine(modifier = Modifier.padding(vertical = 6.dp))
                MoneyRow(
                    "Ganancia neta estimada",
                    summary.estimatedNetProfit,
                    valueColor = if (summary.estimatedNetProfit >= 0.0) MeshSuccess else MeshError,
                    bold = true,
                )
            }
        }

        // Payment Method Split
        item {
            MeshCard(padding = 16.dp) {
                SectionHeader(title = "Cobros por método")
                Spacer(modifier = Modifier.height(8.dp))
                MoneyRow("Efectivo recibido", summary.cashCollected, valueColor = MeshSuccess)
                MoneyRow("Yape recibido", summary.yapeCollected, valueColor = MeshHighlight)
                DividerLine(modifier = Modifier.padding(vertical = 4.dp))
                MoneyRow("Total cobrado", summary.totalCollected, bold = true)
            }
        }

        // Day-over-day comparison chart
        item {
            MeshCard(padding = 16.dp) {
                SectionHeader(title = "Comparación entre días (7 días)")
                Spacer(modifier = Modifier.height(10.dp))
                MeshSalesBarChart(points = state.last7Days, showExpenses = true)
                Spacer(modifier = Modifier.height(10.dp))
                val todayPts = state.last7Days.lastOrNull()
                val yesterdayPts = state.last7Days.getOrNull(state.last7Days.lastIndex - 1)
                if (todayPts != null && yesterdayPts != null) {
                    val diff = todayPts.sales - yesterdayPts.sales
                    Text(
                        text = if (diff >= 0) "Hoy vendiste ${formatPen(diff)} más que ayer."
                        else "Hoy vendiste ${formatPen(kotlin.math.abs(diff))} menos que ayer.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (diff >= 0) MeshSuccess else MeshWarning,
                    )
                }
            }
        }

        // Export & WhatsApp share
        item {
            MeshCard(padding = 16.dp) {
                SectionHeader(title = "Exportar y compartir")
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MeshSecondaryButton(
                        text = "Excel (CSV)",
                        icon = Icons.Outlined.TableChart,
                        onClick = {
                            ReportExporter.exportCsv(context, bizName, periodLabel, summary, periodSales, periodExpenses)
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "export_csv_button",
                    )
                    MeshSecondaryButton(
                        text = "PDF",
                        icon = Icons.Outlined.Description,
                        onClick = {
                            ReportExporter.exportPdf(context, bizName, periodLabel, summary, periodSales, periodExpenses)
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "export_pdf_button",
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                MeshPrimaryButton(
                    text = "Compartir por WhatsApp",
                    icon = Icons.Outlined.Share,
                    onClick = {
                        val msg = ReportExporter.buildReportWhatsAppText(bizName, periodLabel, summary)
                        ReportExporter.shareTextToWhatsApp(context, msg)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "share_whatsapp_button",
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
