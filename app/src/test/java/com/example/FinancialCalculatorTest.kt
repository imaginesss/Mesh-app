package com.example

import com.example.data.local.CashMovementEntity
import com.example.data.local.CashSessionEntity
import com.example.data.local.CustomerPaymentEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.SaleEntity
import com.example.domain.FinancialCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class FinancialCalculatorTest {

    @Test
    fun debtPaymentDoesNotDoubleCountOrCreateNewSale() {
        val now = 1_700_000_000_000L
        val sale = SaleEntity(
            id = "s1",
            businessId = "b1",
            customerId = "c1",
            customerName = "Juan",
            itemsJson = "[]",
            total = 100.0,
            totalCost = 60.0,
            paidAmount = 70.0, // S/ 30 initial + S/ 40 later debt payment
            saleType = "CREDITO",
            paymentMethod = "EFECTIVO",
            status = "ACTIVA",
            workerUid = "u1",
            workerName = "Ana",
            occurredAtMillis = now,
            ownerUid = "u1",
            memberUidsCsv = "u1",
            updatedAtMillis = now,
        )
        val payment = CustomerPaymentEntity(
            id = "p1",
            businessId = "b1",
            customerId = "c1",
            customerName = "Juan",
            saleId = "s1",
            amount = 40.0,
            paymentMethod = "YAPE",
            workerUid = "u1",
            workerName = "Ana",
            occurredAtMillis = now + 5000L,
            ownerUid = "u1",
            memberUidsCsv = "u1",
            updatedAtMillis = now + 5000L,
        )
        val expense = ExpenseEntity(
            id = "e1",
            businessId = "b1",
            concept = "Transporte",
            amount = 10.0,
            paymentMethod = "EFECTIVO",
            productCost = false,
            workerUid = "u1",
            workerName = "Ana",
            occurredAtMillis = now + 2000L,
            ownerUid = "u1",
            memberUidsCsv = "u1",
            updatedAtMillis = now + 2000L,
        )

        val summary = FinancialCalculator.calculateSummary(
            sales = listOf(sale),
            payments = listOf(payment),
            expenses = listOf(expense),
            fromMillis = now - 1000L,
            toMillis = now + 10_000L,
        )

        assertEquals(100.0, summary.totalSales, 0.01)
        assertEquals(70.0, summary.totalCollected, 0.01)
        assertEquals(30.0, summary.cashCollected, 0.01)
        assertEquals(40.0, summary.yapeCollected, 0.01)
        assertEquals(30.0, summary.pendingReceivables, 0.01)
        assertEquals(40.0, summary.grossProfit, 0.01) // 100 - 60
        assertEquals(30.0, summary.estimatedNetProfit, 0.01) // 40 - 10

        val session = CashSessionEntity(
            id = "cs1",
            businessId = "b1",
            status = "ABIERTA",
            openingCash = 50.0,
            openingYape = 20.0,
            openedByUid = "u1",
            openedByName = "Ana",
            openedAtMillis = now - 1000L,
            ownerUid = "u1",
            memberUidsCsv = "u1",
            updatedAtMillis = now - 1000L,
        )
        val withdrawal = CashMovementEntity(
            id = "cm1",
            businessId = "b1",
            sessionId = "cs1",
            movementType = "RETIRO",
            paymentMethod = "EFECTIVO",
            amount = 15.0,
            concept = "Retiro",
            workerUid = "u1",
            workerName = "Ana",
            occurredAtMillis = now + 6000L,
            ownerUid = "u1",
            memberUidsCsv = "u1",
            updatedAtMillis = now + 6000L,
        )
        val live = FinancialCalculator.calculateCashLiveStatus(
            session = session,
            sales = listOf(sale),
            payments = listOf(payment),
            expenses = listOf(expense),
            movements = listOf(withdrawal),
        )
        // Cash: 50 opening + 30 sale - 10 expense - 15 withdrawal = 55 (NO S/ 30 debt included!)
        assertEquals(55.0, live.expectedCash, 0.01)
        // Yape: 20 opening + 40 debt payment = 60
        assertEquals(60.0, live.expectedYape, 0.01)
    }

    @Test
    fun voidedSaleExcludedFromTotalsAndDebt() {
        val now = 1_700_000_000_000L
        val voided = SaleEntity(
            id = "s2",
            businessId = "b1",
            customerId = "c1",
            customerName = "Luis",
            itemsJson = "[]",
            total = 80.0,
            totalCost = 50.0,
            paidAmount = 0.0,
            saleType = "CREDITO",
            paymentMethod = "EFECTIVO",
            status = "ANULADA",
            voidReason = "Error",
            workerUid = "u1",
            workerName = "Ana",
            occurredAtMillis = now,
            ownerUid = "u1",
            memberUidsCsv = "u1",
            updatedAtMillis = now,
        )
        val summary = FinancialCalculator.calculateSummary(listOf(voided), emptyList(), emptyList(), now - 1000L, now + 1000L)
        assertEquals(0.0, summary.totalSales, 0.01)
        assertEquals(0.0, summary.pendingReceivables, 0.01)
        assertEquals(0, summary.salesCount)
    }
}
