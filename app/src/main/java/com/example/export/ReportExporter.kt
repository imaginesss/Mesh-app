package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.core.formatDateOnly
import com.example.core.formatDateTime
import com.example.core.formatPen
import com.example.data.local.ExpenseEntity
import com.example.data.local.SaleEntity
import com.example.domain.FinancialSummary
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    /** Generates an Excel-compatible UTF-8 BOM CSV spreadsheet. */
    fun exportCsv(
        context: Context,
        businessName: String,
        periodLabel: String,
        summary: FinancialSummary,
        sales: List<SaleEntity>,
        expenses: List<ExpenseEntity>,
    ) {
        val file = File(exportsDir(context), "mesh_reporte_${System.currentTimeMillis()}.csv")
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM so Excel opens Spanish accents cleanly
        sb.appendLine("Mesh - Reporte Comercial")
        sb.appendLine("Negocio,${escapeCsv(businessName)}")
        sb.appendLine("Periodo,${escapeCsv(periodLabel)}")
        sb.appendLine("Generado,${escapeCsv(formatDateTime(System.currentTimeMillis()))}")
        sb.appendLine()
        sb.appendLine("Resumen Financiero,Importe (PEN)")
        sb.appendLine("Ventas totales,${summary.totalSales}")
        sb.appendLine("Dinero cobrado,${summary.totalCollected}")
        sb.appendLine("  - Cobrado en Efectivo,${summary.cashCollected}")
        sb.appendLine("  - Cobrado en Yape,${summary.yapeCollected}")
        sb.appendLine("Deudas pendientes (por cobrar),${summary.pendingReceivables}")
        sb.appendLine("Costo de productos vendidos,${summary.costOfGoodsSold}")
        sb.appendLine("Ganancia bruta,${summary.grossProfit}")
        sb.appendLine("Gastos operativos,${summary.operatingExpenses}")
        sb.appendLine("Gastos de costo de producto,${summary.productCostExpenses}")
        sb.appendLine("Ganancia neta estimada,${summary.estimatedNetProfit}")
        sb.appendLine()
        sb.appendLine("Detalle de Ventas")
        sb.appendLine("Fecha,Cliente,Tipo,Metodo,Estado,Total,Pagado,Pendiente,Responsable")
        sales.forEach { s ->
            sb.appendLine(
                listOf(
                    escapeCsv(formatDateTime(s.occurredAtMillis)),
                    escapeCsv(s.customerName),
                    s.saleType,
                    s.paymentMethod,
                    s.status,
                    "%.2f".format(s.total),
                    "%.2f".format(s.paidAmount),
                    "%.2f".format(s.pendingDebt),
                    escapeCsv(s.workerName),
                ).joinToString(",")
            )
        }
        sb.appendLine()
        sb.appendLine("Detalle de Gastos")
        sb.appendLine("Fecha,Concepto,Tipo,Metodo,Importe,Responsable")
        expenses.forEach { e ->
            sb.appendLine(
                listOf(
                    escapeCsv(formatDateTime(e.occurredAtMillis)),
                    escapeCsv(e.concept),
                    if (e.productCost) "Costo producto" else "Gasto general",
                    e.paymentMethod,
                    "%.2f".format(e.amount),
                    escapeCsv(e.workerName),
                ).joinToString(",")
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "Exportar reporte a Excel / CSV")
    }

    /** Generates a clean PDF report using Android PdfDocument. */
    fun exportPdf(
        context: Context,
        businessName: String,
        periodLabel: String,
        summary: FinancialSummary,
        sales: List<SaleEntity>,
        expenses: List<ExpenseEntity>,
    ) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val bgPaint = Paint().apply { color = Color.parseColor("#FFFFFF") }
        canvas.drawRect(0f, 0f, 595f, 842f, bgPaint)

        val titlePaint = Paint().apply {
            color = Color.parseColor("#191621")
            textSize = 24f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#66528E")
            textSize = 12f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#29213D")
            textSize = 14f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#22202A")
            textSize = 11f
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#6B6478")
            textSize = 10f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E3DFEC")
            strokeWidth = 1f
        }

        var y = 48f
        canvas.drawText("Mesh", 40f, y, titlePaint)
        y += 18f
        canvas.drawText("Reporte Comercial · $businessName", 40f, y, subtitlePaint)
        y += 15f
        canvas.drawText("Periodo: $periodLabel  |  Fecha: ${formatDateOnly(System.currentTimeMillis())}", 40f, y, mutedPaint)
        y += 16f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 26f

        canvas.drawText("Resumen Financiero", 40f, y, sectionPaint)
        y += 20f
        val rows = listOf(
            "Ventas totales (${summary.salesCount})" to formatPen(summary.totalSales),
            "Dinero cobrado" to formatPen(summary.totalCollected),
            "  Efectivo cobrado" to formatPen(summary.cashCollected),
            "  Yape cobrado" to formatPen(summary.yapeCollected),
            "Deudas pendientes (por cobrar)" to formatPen(summary.pendingReceivables),
            "Costo de productos vendidos" to formatPen(summary.costOfGoodsSold),
            "Ganancia bruta" to formatPen(summary.grossProfit),
            "Gastos operativos" to formatPen(summary.operatingExpenses),
            "Ganancia neta estimada" to formatPen(summary.estimatedNetProfit),
        )
        rows.forEach { (label, value) ->
            canvas.drawText(label, 44f, y, bodyPaint)
            val vw = bodyPaint.measureText(value)
            canvas.drawText(value, 550f - vw, y, bodyPaint)
            y += 18f
        }

        y += 12f
        canvas.drawLine(40f, y, 555f, y, linePaint)
        y += 24f
        canvas.drawText("Últimas ventas (${sales.size})", 40f, y, sectionPaint)
        y += 18f
        sales.take(12).forEach { s ->
            val label = "${formatDateTime(s.occurredAtMillis)} · ${s.customerName.take(24)} (${s.paymentMethod})"
            canvas.drawText(label, 44f, y, mutedPaint)
            val amt = "${formatPen(s.total)}${if (s.status == "ANULADA") " [ANULADA]" else ""}"
            val aw = bodyPaint.measureText(amt)
            canvas.drawText(amt, 550f - aw, y, bodyPaint)
            y += 16f
        }

        if (expenses.isNotEmpty() && y < 740f) {
            y += 14f
            canvas.drawLine(40f, y, 555f, y, linePaint)
            y += 22f
            canvas.drawText("Últimos gastos (${expenses.size})", 40f, y, sectionPaint)
            y += 18f
            expenses.take(8).forEach { e ->
                if (y < 800f) {
                    canvas.drawText("${formatDateTime(e.occurredAtMillis)} · ${e.concept.take(30)}", 44f, y, mutedPaint)
                    val amt = formatPen(e.amount)
                    val aw = bodyPaint.measureText(amt)
                    canvas.drawText(amt, 550f - aw, y, bodyPaint)
                    y += 16f
                }
            }
        }

        doc.finishPage(page)
        val file = File(exportsDir(context), "mesh_reporte_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf", "Exportar reporte en PDF")
    }

    /** Shares a formatted summary or debt reminder directly via WhatsApp (with ShareSheet fallback). */
    fun shareTextToWhatsApp(context: Context, message: String, phone: String = "") {
        val cleanPhone = phone.filter { it.isDigit() }
        if (cleanPhone.length >= 9) {
            val fullPhone = if (cleanPhone.startsWith("51")) cleanPhone else "51$cleanPhone"
            val waIntent = Intent(Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse("https://wa.me/$fullPhone?text=${android.net.Uri.encode(message)}")
            }
            try {
                context.startActivity(waIntent)
                return
            } catch (_: Exception) {
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(fallback, "Compartir por WhatsApp"))
        }
    }

    fun buildReportWhatsAppText(
        businessName: String,
        periodLabel: String,
        summary: FinancialSummary,
    ): String = buildString {
        appendLine("*$businessName — Reporte ($periodLabel)*")
        appendLine("Ventas: ${formatPen(summary.totalSales)} (${summary.salesCount})")
        appendLine("Cobrado: ${formatPen(summary.totalCollected)} (Ef: ${formatPen(summary.cashCollected)} · Yape: ${formatPen(summary.yapeCollected)})")
        appendLine("Por cobrar: ${formatPen(summary.pendingReceivables)}")
        appendLine("Gastos: ${formatPen(summary.totalExpenses)}")
        appendLine("Ganancia bruta: ${formatPen(summary.grossProfit)}")
        appendLine("Ganancia neta estimada: ${formatPen(summary.estimatedNetProfit)}")
    }

    private fun escapeCsv(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
