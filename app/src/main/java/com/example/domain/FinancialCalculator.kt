package com.example.domain

import com.example.core.endOfDayMillis
import com.example.core.formatShortDay
import com.example.core.round2
import com.example.core.startOfDayMillis
import com.example.data.local.CashMovementEntity
import com.example.data.local.CashSessionEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.CustomerPaymentEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.SaleEntity

data class FinancialSummary(
    val totalSales: Double = 0.0,
    val totalCollected: Double = 0.0,
    val pendingReceivables: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val operatingExpenses: Double = 0.0,
    val productCostExpenses: Double = 0.0,
    val costOfGoodsSold: Double = 0.0,
    val grossProfit: Double = 0.0,
    val estimatedNetProfit: Double = 0.0,
    val salesCount: Int = 0,
    val cashCollected: Double = 0.0,
    val yapeCollected: Double = 0.0,
)

data class DaySalesPoint(
    val label: String,
    val dayStartMillis: Long,
    val sales: Double,
    val collected: Double,
    val expenses: Double,
)

data class CustomerSummary(
    val customer: CustomerEntity,
    val totalPurchases: Double,
    val totalPaid: Double,
    val pendingDebt: Double,
    val salesCount: Int,
    val lastActivityMillis: Long,
)

data class CashLiveStatus(
    val session: CashSessionEntity,
    val cashSalesIn: Double,
    val yapeSalesIn: Double,
    val cashPaymentsIn: Double,
    val yapePaymentsIn: Double,
    val cashExpensesOut: Double,
    val yapeExpensesOut: Double,
    val manualCashIn: Double,
    val manualYapeIn: Double,
    val manualCashOut: Double,
    val manualYapeOut: Double,
) {
    val expectedCash: Double
        get() = (session.openingCash + cashSalesIn + cashPaymentsIn + manualCashIn - cashExpensesOut - manualCashOut).round2()
    val expectedYape: Double
        get() = (session.openingYape + yapeSalesIn + yapePaymentsIn + manualYapeIn - yapeExpensesOut - manualYapeOut).round2()
    val totalExpected: Double
        get() = (expectedCash + expectedYape).round2()
}

/**
 * Pure financial engine implementing Mesh accounting rules:
 * 1. Ventas = valor total de productos vendidos (no anuladas)
 * 2. Cobros = dinero realmente recibido (ventas pagadas + pagos de deudas)
 * 3. Cuentas por cobrar = saldo pendiente de ventas activas al crédito
 * 4. Gastos = salidas operativas y costos registrados
 * 5. Caja = dinero real disponible separado en Efectivo y Yape (sin incluir deuda pendiente)
 * 6. Ganancia bruta = Ventas - Costo de productos vendidos
 * 7. Ganancia neta estimada = Ganancia bruta - Gastos operativos correspondientes
 * Regla clave: pagar una deuda anterior NO genera una nueva venta y NO se cuenta dos veces.
 */
object FinancialCalculator {

    fun calculateSummary(
        sales: List<SaleEntity>,
        payments: List<CustomerPaymentEntity>,
        expenses: List<ExpenseEntity>,
        fromMillis: Long,
        toMillis: Long,
    ): FinancialSummary {
        val periodSales = sales.filter { it.status == "ACTIVA" && it.occurredAtMillis in fromMillis..toMillis }
        val periodPayments = payments.filter { it.occurredAtMillis in fromMillis..toMillis }
        val periodExpenses = expenses.filter { it.occurredAtMillis in fromMillis..toMillis }

        val totalSales = periodSales.sumOf { it.total }.round2()
        val cogs = periodSales.sumOf { it.totalCost }.round2()

        // Avoid double counting: only count initial payments received directly on sales in this period
        // plus debt payments received via CustomerPayment (which are NEVER stored as initial sales!).
        // When a CustomerPayment is applied, sale.paidAmount increases, so initial POS cash/yape is
        // derived from payments linked vs total paidAmount OR by summing payments directly + CONTADO sales.
        val paymentsBySaleId = payments.filter { it.saleId.isNotBlank() }.groupBy { it.saleId }

        var cashFromInitialSales = 0.0
        var yapeFromInitialSales = 0.0
        periodSales.forEach { sale ->
            val laterPaymentsForSale = paymentsBySaleId[sale.id]?.sumOf { it.amount } ?: 0.0
            val initialPaidAtSale = (sale.paidAmount - laterPaymentsForSale).coerceAtLeast(0.0)
            if (sale.paymentMethod == "YAPE") {
                yapeFromInitialSales += initialPaidAtSale
            } else {
                cashFromInitialSales += initialPaidAtSale
            }
        }

        val cashFromDebtPayments = periodPayments.filter { it.paymentMethod == "EFECTIVO" }.sumOf { it.amount }
        val yapeFromDebtPayments = periodPayments.filter { it.paymentMethod == "YAPE" }.sumOf { it.amount }

        val totalCashCollected = (cashFromInitialSales + cashFromDebtPayments).round2()
        val totalYapeCollected = (yapeFromInitialSales + yapeFromDebtPayments).round2()
        val totalCollected = (totalCashCollected + totalYapeCollected).round2()

        // Total current receivables across all active sales (real-time owed balance)
        val pendingReceivables = sales.filter { it.status == "ACTIVA" }.sumOf { it.pendingDebt }.round2()

        val operatingExpenses = periodExpenses.filter { !it.productCost }.sumOf { it.amount }.round2()
        val productCostExpenses = periodExpenses.filter { it.productCost }.sumOf { it.amount }.round2()
        val totalExpenses = (operatingExpenses + productCostExpenses).round2()

        val grossProfit = (totalSales - cogs).round2()
        val estimatedNetProfit = (grossProfit - operatingExpenses).round2()

        return FinancialSummary(
            totalSales = totalSales,
            totalCollected = totalCollected,
            pendingReceivables = pendingReceivables,
            totalExpenses = totalExpenses,
            operatingExpenses = operatingExpenses,
            productCostExpenses = productCostExpenses,
            costOfGoodsSold = cogs,
            grossProfit = grossProfit,
            estimatedNetProfit = estimatedNetProfit,
            salesCount = periodSales.size,
            cashCollected = totalCashCollected,
            yapeCollected = totalYapeCollected,
        )
    }

    fun calculateLastDays(
        sales: List<SaleEntity>,
        payments: List<CustomerPaymentEntity>,
        expenses: List<ExpenseEntity>,
        days: Int = 7,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<DaySalesPoint> {
        val todayStart = startOfDayMillis(nowMillis)
        return (days - 1 downTo 0).map { offset ->
            val dayStart = todayStart - offset * 86_400_000L
            val dayEnd = endOfDayMillis(dayStart)
            val s = calculateSummary(sales, payments, expenses, dayStart, dayEnd)
            DaySalesPoint(
                label = if (offset == 0) "Hoy" else formatShortDay(dayStart),
                dayStartMillis = dayStart,
                sales = s.totalSales,
                collected = s.totalCollected,
                expenses = s.totalExpenses,
            )
        }
    }

    fun calculateCustomerSummaries(
        customers: List<CustomerEntity>,
        sales: List<SaleEntity>,
        payments: List<CustomerPaymentEntity>,
    ): List<CustomerSummary> {
        val salesByCustomer = sales.filter { it.status == "ACTIVA" }.groupBy { it.customerId }
        val paymentsByCustomer = payments.groupBy { it.customerId }
        return customers.map { customer ->
            val cSales = salesByCustomer[customer.id].orEmpty()
            val cPayments = paymentsByCustomer[customer.id].orEmpty()
            val totalPurchases = cSales.sumOf { it.total }.round2()
            val pendingDebt = cSales.sumOf { it.pendingDebt }.round2()
            val totalPaid = (totalPurchases - pendingDebt).coerceAtLeast(0.0).round2()
            val lastSale = cSales.maxOfOrNull { it.occurredAtMillis } ?: 0L
            val lastPay = cPayments.maxOfOrNull { it.occurredAtMillis } ?: 0L
            CustomerSummary(
                customer = customer,
                totalPurchases = totalPurchases,
                totalPaid = totalPaid,
                pendingDebt = pendingDebt,
                salesCount = cSales.size,
                lastActivityMillis = maxOf(lastSale, lastPay, customer.updatedAtMillis),
            )
        }.sortedWith(compareByDescending<CustomerSummary> { it.pendingDebt > 0.0 }.thenByDescending { it.pendingDebt }.thenBy { it.customer.name.lowercase() })
    }

    fun calculateCashLiveStatus(
        session: CashSessionEntity,
        sales: List<SaleEntity>,
        payments: List<CustomerPaymentEntity>,
        expenses: List<ExpenseEntity>,
        movements: List<CashMovementEntity>,
    ): CashLiveStatus {
        val from = session.openedAtMillis
        val to = session.closedAtMillis ?: Long.MAX_VALUE

        val paymentsBySaleId = payments.filter { it.saleId.isNotBlank() }.groupBy { it.saleId }

        var cashSalesIn = 0.0
        var yapeSalesIn = 0.0
        sales.filter { it.status == "ACTIVA" && it.occurredAtMillis in from..to }.forEach { sale ->
            val laterPaymentsForSale = paymentsBySaleId[sale.id]?.sumOf { it.amount } ?: 0.0
            val initialPaid = (sale.paidAmount - laterPaymentsForSale).coerceAtLeast(0.0)
            if (sale.paymentMethod == "YAPE") yapeSalesIn += initialPaid else cashSalesIn += initialPaid
        }

        val sessionPayments = payments.filter { it.occurredAtMillis in from..to }
        val cashPaymentsIn = sessionPayments.filter { it.paymentMethod == "EFECTIVO" }.sumOf { it.amount }
        val yapePaymentsIn = sessionPayments.filter { it.paymentMethod == "YAPE" }.sumOf { it.amount }

        val sessionExpenses = expenses.filter { it.occurredAtMillis in from..to }
        val cashExpensesOut = sessionExpenses.filter { it.paymentMethod == "EFECTIVO" }.sumOf { it.amount }
        val yapeExpensesOut = sessionExpenses.filter { it.paymentMethod == "YAPE" }.sumOf { it.amount }

        val sessionMoves = movements.filter { it.sessionId == session.id }
        val manualCashIn = sessionMoves.filter { it.movementType == "INGRESO" && it.paymentMethod == "EFECTIVO" }.sumOf { it.amount }
        val manualYapeIn = sessionMoves.filter { it.movementType == "INGRESO" && it.paymentMethod == "YAPE" }.sumOf { it.amount }
        val manualCashOut = sessionMoves.filter { (it.movementType == "EGRESO" || it.movementType == "RETIRO") && it.paymentMethod == "EFECTIVO" }.sumOf { it.amount }
        val manualYapeOut = sessionMoves.filter { (it.movementType == "EGRESO" || it.movementType == "RETIRO") && it.paymentMethod == "YAPE" }.sumOf { it.amount }

        return CashLiveStatus(
            session = session,
            cashSalesIn = cashSalesIn.round2(),
            yapeSalesIn = yapeSalesIn.round2(),
            cashPaymentsIn = cashPaymentsIn.round2(),
            yapePaymentsIn = yapePaymentsIn.round2(),
            cashExpensesOut = cashExpensesOut.round2(),
            yapeExpensesOut = yapeExpensesOut.round2(),
            manualCashIn = manualCashIn.round2(),
            manualYapeIn = manualYapeIn.round2(),
            manualCashOut = manualCashOut.round2(),
            manualYapeOut = manualYapeOut.round2(),
        )
    }
}
