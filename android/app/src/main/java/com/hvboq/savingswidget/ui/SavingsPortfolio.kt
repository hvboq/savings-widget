package com.hvboq.savingswidget.ui

import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate

private val PORTFOLIO_MIN_LONG = BigDecimal.valueOf(Long.MIN_VALUE)
private val PORTFOLIO_MAX_LONG = BigDecimal.valueOf(Long.MAX_VALUE)

internal enum class SavingsFilter(val label: String) {
    All("전체"), Active("진행중"), Matured("만기");

    fun includes(status: SavingsStatus) = when (this) {
        All -> true
        Active -> !status.isMatured
        Matured -> status.isMatured
    }
}

internal enum class SavingsSort(val label: String) {
    Default("기본순"),
    MaturitySoon("만기 임박순"),
    AmountHigh("금액순"),
    ProgressHigh("진행률순");

    fun sort(entries: List<SavingsEntry>): List<SavingsEntry> = when (this) {
        Default -> entries
        MaturitySoon -> entries.sortedWith(
            compareBy<SavingsEntry> {
                when {
                    it.status.isMatured -> 2
                    it.savings.isOpenEnded -> 1
                    else -> 0
                }
            }
                .thenComparator { a, b ->
                    when {
                        a.status.isMatured -> b.status.daysToMaturity.compareTo(a.status.daysToMaturity)
                        a.savings.isOpenEnded -> 0
                        else -> a.status.daysToMaturity.compareTo(b.status.daysToMaturity)
                    }
                }
                .thenComparator { a, b ->
                    if (a.savings.isOpenEnded) 0 else a.savings.maturityDate.compareTo(b.savings.maturityDate)
                }
                .thenComparator { a, b ->
                    if (a.savings.isOpenEnded) 0 else a.savings.name.compareTo(b.savings.name)
                },
        )
        AmountHigh -> entries.sortedWith(
            compareByDescending<SavingsEntry> { it.status.displayAmount }
                .thenByDescending { it.savings.finalAmount }
                .thenBy { it.savings.name },
        )
        ProgressHigh -> entries.sortedWith(
            compareByDescending<SavingsEntry> { it.status.progress }
                .thenByDescending { it.status.displayAmount }
                .thenBy { it.savings.name },
        )
    }
}

internal data class SavingsEntry(val savings: Savings, val status: SavingsStatus)

internal class SavingsPortfolio(items: List<Savings>, today: LocalDate) {
    val entries: List<SavingsEntry> = items.map { SavingsEntry(it, SavingsCalculator.status(it, today)) }

    private val displayTotalExact: BigDecimal = entries.fold(BigDecimal.ZERO) { acc, entry ->
        acc.add(BigDecimal.valueOf(entry.status.displayAmount))
    }
    private val principalExact: BigDecimal = entries.fold(BigDecimal.ZERO) { acc, entry ->
        acc.add(BigDecimal.valueOf(entry.status.estimatedPrincipal))
    }
    private val targetExact: BigDecimal = items.fold(BigDecimal.ZERO) { acc, savings ->
        acc.add(BigDecimal.valueOf(savings.finalAmount))
    }
    private val interestExact: BigDecimal = entries.fold(BigDecimal.ZERO) { acc, entry ->
        acc.add(BigDecimal.valueOf(entry.status.expectedInterest))
    }

    /** 만기 적금은 만기 금액, 진행 중 적금은 예상 원금을 합산한 대표 현재 예상 금액 (Long 포화). */
    val displayTotal: Long = displayTotalExact.clampToLong()

    /** 전체 적금의 예상 원금 합계 (Long 포화). */
    val principal: Long = principalExact.clampToLong()

    /** 전체 적금의 만기 목표 금액 합계 (Long 포화). */
    val target: Long = targetExact.clampToLong()

    /** 전체 적금의 예상 세후 이자 합계 (Long 포화). */
    val interest: Long = interestExact.clampToLong()

    val maturedCount: Int = entries.count { it.status.isMatured }
    val activeCount: Int = entries.size - maturedCount

    // iOS PortfolioSummary와 동일하게 원래 BigDecimal 합계로 진행률을 계산하고,
    // 목표 합계가 0 이하인 경우 모든 적금이 만기일 때만 1.0으로 집계한다.
    val progress: Double = when {
        targetExact > BigDecimal.ZERO ->
            displayTotalExact.divide(targetExact, MathContext.DECIMAL64).toDouble().coerceIn(0.0, 1.0)
        entries.isNotEmpty() && entries.all { it.status.isMatured } -> 1.0
        else -> 0.0
    }

    val nextDeposit: LocalDate? = entries.mapNotNull { it.status.nextDepositDate }.minOrNull()
    val nearestMaturity: Long? = entries
        .filter { !it.savings.isOpenEnded }
        .map { it.status.daysToMaturity }
        .filter { it >= 0 }
        .minOrNull()

    fun visibleEntries(filter: SavingsFilter, sort: SavingsSort = SavingsSort.Default): List<SavingsEntry> =
        sort.sort(entries.filter { filter.includes(it.status) })
}

private fun BigDecimal.clampToLong(): Long =
    coerceIn(PORTFOLIO_MIN_LONG, PORTFOLIO_MAX_LONG).toLong()
