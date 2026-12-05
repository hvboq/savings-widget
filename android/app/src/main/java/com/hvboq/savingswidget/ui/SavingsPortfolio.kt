package com.hvboq.savingswidget.ui

import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import java.time.LocalDate

internal enum class SavingsFilter(val label: String) {
    All("전체"), Active("진행중"), Matured("만기");

    fun includes(status: SavingsStatus) = when (this) {
        All -> true
        Active -> !status.isMatured
        Matured -> status.isMatured
    }
}

internal data class SavingsEntry(val savings: Savings, val status: SavingsStatus)

internal class SavingsPortfolio(items: List<Savings>, today: LocalDate) {
    val entries = items.map { SavingsEntry(it, SavingsCalculator.status(it, today)) }
    val principal = entries.sumOf { it.status.estimatedPrincipal }
    val target = items.sumOf { it.finalAmount }
    val interest = entries.sumOf { it.status.expectedInterest }
    // 만기 당일부터 해당 목표를 달성한 것으로 집계한다.
    val progress = if (target > 0) {
        (entries.sumOf { it.status.progress * it.savings.finalAmount } / target).coerceIn(0.0, 1.0)
    } else 0.0
    val nextDeposit = entries.mapNotNull { it.status.nextDepositDate }.minOrNull()
    val nearestMaturity = entries.map { it.status.daysToMaturity }.filter { it >= 0 }.minOrNull()
}
