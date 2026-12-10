package com.hvboq.savingswidget.ui

import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.FreeDepositMode
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import com.hvboq.savingswidget.model.SavingsType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

private val MAX_INPUT_DECIMAL = BigDecimal.valueOf(MAX_INPUT_AMOUNT)
private val MIN_LONG_DECIMAL = BigDecimal.valueOf(Long.MIN_VALUE)
private val MAX_LONG_DECIMAL = BigDecimal.valueOf(Long.MAX_VALUE)
private val HUNDRED_DECIMAL = BigDecimal.valueOf(100L)

internal data class SavingsMilestone(
    val percent: Int,
    val label: String,
    val targetDate: LocalDate?,
    val reached: Boolean,
)

/** 삭제 확인 다이얼로그에 표시할 적금 이름 (공백·빈 문자열은 '적금'으로 폴백). */
internal fun deletionDisplayName(name: String?): String =
    name?.trim().orEmpty().ifEmpty { "적금" }

/** 기준일(`fromDate`) 초과 ~ 대상일(`toDate`) 이하 납입분을 오버플로 없이 더해 원금을 재계산한다. */
internal fun safeRebasedPrincipal(
    savings: Savings,
    fromDate: LocalDate,
    toDate: LocalDate,
): Long? {
    if (!savings.isOpenEnded && !savings.maturityDate.isAfter(savings.startDate)) return null
    if (savings.currentAmount < 0L || savings.monthlyAmount < 0L) return null
    if (!savings.usesAutoMonthlyAccrual) return savings.currentAmount
    val dates = if (savings.isOpenEnded) {
        SavingsCalculator.openEndedDepositDates(savings.startDate)
    } else {
        SavingsCalculator.depositDates(savings.startDate, savings.maturityDate)
    }
    val sinceBase = dates.count { it.isAfter(fromDate) && !it.isAfter(toDate) }
    val exact = BigDecimal.valueOf(savings.currentAmount)
        .add(BigDecimal.valueOf(savings.monthlyAmount).multiply(BigDecimal.valueOf(sinceBase.toLong())))
    return if (exact >= BigDecimal.ZERO && exact <= MAX_LONG_DECIMAL) exact.toLong() else null
}

/** 오버플로 없이 일정대로 납입한 원금 제안을 계산한다. 입력 한도 초과 시 null을 반환한다. */
internal fun safeScheduledPrincipal(paidCount: Int, monthlyAmount: Long): Long? {
    if (paidCount < 0 || monthlyAmount <= 0L) return null
    val exact = BigDecimal.valueOf(monthlyAmount).multiply(BigDecimal.valueOf(paidCount.toLong()))
    if (exact > MAX_INPUT_DECIMAL) return null
    return exact.toLong()
}

/** 오버플로 없이 만기 시점 예상 원금을 계산하고 Long 범위로 포화한다. */
internal fun projectedPrincipalAtMaturity(
    estimatedPrincipal: Long,
    remainingCount: Int,
    monthlyAmount: Long,
): Long {
    val base = BigDecimal.valueOf(estimatedPrincipal)
    val remaining = BigDecimal.valueOf(remainingCount.coerceAtLeast(0).toLong())
    val monthly = BigDecimal.valueOf(monthlyAmount.coerceAtLeast(0L))
    return base.add(remaining.multiply(monthly))
        .coerceIn(MIN_LONG_DECIMAL, MAX_LONG_DECIMAL)
        .toLong()
}

/** 오버플로 없이 만기 시점 예상 세후 이자를 계산하고 0..Long.MAX_VALUE 범위로 포화한다. */
internal fun safeExpectedInterest(finalAmount: Long, projectedPrincipal: Long): Long {
    if (finalAmount <= projectedPrincipal) return 0L
    return BigDecimal.valueOf(finalAmount)
        .subtract(BigDecimal.valueOf(projectedPrincipal))
        .min(MAX_LONG_DECIMAL)
        .toLong()
}

/** 단리·세후 예상 만기 금액 제안을 오버플로 없이 계산한다. 입력 한도(1..MAX_INPUT_AMOUNT) 밖이면 null. */
internal fun safeEstimateFinalAmount(
    monthlyAmount: Long,
    annualRatePercent: Double,
    totalCount: Int,
    taxRate: Double = SavingsCalculator.INTEREST_TAX_RATE,
    monthlyBenefit: Long = 0L,
): Long? {
    if (monthlyAmount !in 1..MAX_INPUT_AMOUNT || totalCount <= 0) return null
    if (monthlyBenefit < 0L || monthlyBenefit > MAX_INPUT_AMOUNT) return null
    if (!annualRatePercent.isFinite() || annualRatePercent < 0.0) return null
    if (!taxRate.isFinite() || taxRate !in 0.0..1.0) return null
    val baseTotal = BigDecimal.valueOf(monthlyAmount)
        .add(BigDecimal.valueOf(monthlyBenefit))
        .multiply(BigDecimal.valueOf(totalCount.toLong()))
    if (baseTotal > MAX_INPUT_DECIMAL) return null
    val estimate = SavingsCalculator.estimateFinalAmount(
        monthlyAmount = monthlyAmount,
        annualRatePercent = annualRatePercent,
        depositCount = totalCount,
        taxRate = taxRate,
        monthlyBenefit = monthlyBenefit,
    )
    return estimate.takeIf { it in baseTotal.toLong()..MAX_INPUT_AMOUNT }
}

/** 정기예금 단리·세후 예상 만기 금액 제안을 오버플로 없이 계산한다. 입력 한도 밖이면 null. */
internal fun safeEstimateDepositFinalAmount(
    principal: Long,
    annualRatePercent: Double,
    startDate: LocalDate,
    maturityDate: LocalDate,
    taxRate: Double = SavingsCalculator.INTEREST_TAX_RATE,
): Long? {
    if (principal !in 1..MAX_INPUT_AMOUNT || !maturityDate.isAfter(startDate)) return null
    if (!annualRatePercent.isFinite() || annualRatePercent < 0.0) return null
    if (!taxRate.isFinite() || taxRate !in 0.0..1.0) return null
    val estimate = SavingsCalculator.estimateDepositFinalAmount(
        principal = principal,
        annualRatePercent = annualRatePercent,
        startDate = startDate,
        maturityDate = maturityDate,
        taxRate = taxRate,
    )
    return estimate.takeIf { it in principal..MAX_INPUT_AMOUNT }
}

/** 과세 스킵 시 만기 금액이 0원인 적립식 적금의 자동 원금(+기여금) 합계를 계산한다. 한도 초과 시 null. */
internal fun autoSkippedFinalAmount(savings: Savings): Long? {
    if (!savings.maturityDate.isAfter(savings.startDate) || savings.monthlyAmount <= 0L) return null
    val totalCount = SavingsCalculator.depositDates(savings.startDate, savings.maturityDate).size
    if (totalCount <= 0) return null
    val benefit = if (savings.type == SavingsType.YOUTH_POLICY) savings.monthlyBenefit.coerceAtLeast(0L) else 0L
    val exact = BigDecimal.valueOf(savings.monthlyAmount)
        .add(BigDecimal.valueOf(benefit))
        .multiply(BigDecimal.valueOf(totalCount.toLong()))
    return if (exact > BigDecimal.ZERO && exact <= MAX_INPUT_DECIMAL) exact.toLong() else null
}

/** 오늘 이후 다가오는 납입 일정을 최대 [limit]회까지 반환한다. */
internal fun upcomingDeposits(savings: Savings, today: LocalDate, limit: Int = 3): List<LocalDate> {
    if (limit <= 0 || !savings.usesAutoMonthlyAccrual) return emptyList()
    if (savings.isOpenEnded) {
        if (savings.monthlyAmount <= 0L) return emptyList()
        return SavingsCalculator.openEndedDepositDates(savings.startDate)
            .filter { it.isAfter(today) }
            .take(limit)
    }
    if (!savings.maturityDate.isAfter(savings.startDate)) return emptyList()
    if (savings.type == SavingsType.HOUSING_SUBSCRIPTION && savings.monthlyAmount <= 0L) return emptyList()
    return SavingsCalculator.depositDates(savings.startDate, savings.maturityDate)
        .filter { it.isAfter(today) }
        .take(limit)
}

/**
 * 25% · 50% · 75% · 만기(100%) 달성 마일스톤 예정일을 계산한다.
 */
internal fun buildMilestones(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
): List<SavingsMilestone> {
    if (savings.type == SavingsType.FIXED_DEPOSIT) {
        if (!savings.maturityDate.isAfter(savings.startDate)) return emptyList()
        return buildElapsedDayMilestones(savings, status, today)
    }

    if (savings.type == SavingsType.FREE_INSTALLMENT && savings.freeDepositMode == FreeDepositMode.DIRECT) {
        if (!savings.maturityDate.isAfter(savings.startDate)) return emptyList()
        if (savings.finalAmount <= 0L) {
            return buildElapsedDayMilestones(savings, status, today)
        }
        val thresholds = listOf(25 to "25%", 50 to "50%", 75 to "75%")
        val intermediate = thresholds.map { (percent, label) ->
            val targetScaled = BigDecimal.valueOf(savings.finalAmount).multiply(BigDecimal.valueOf(percent.toLong()))
            val currentScaled = BigDecimal.valueOf(status.displayAmount).multiply(HUNDRED_DECIMAL)
            val reached = status.isMatured || currentScaled >= targetScaled
            SavingsMilestone(
                percent = percent,
                label = label,
                targetDate = if (reached) null else savings.maturityDate,
                reached = reached,
            )
        }
        return intermediate + SavingsMilestone(
            percent = 100,
            label = "만기",
            targetDate = savings.maturityDate,
            reached = status.isMatured,
        )
    }

    if (savings.isOpenEnded) {
        if (savings.finalAmount <= 0L) return emptyList()
        val futureDates = SavingsCalculator.openEndedDepositDates(savings.startDate).filter { it.isAfter(today) }
        val thresholds = listOf(25 to "25%", 50 to "50%", 75 to "75%", 100 to "목표")
        return thresholds.map { (percent, label) ->
            val targetScaled = BigDecimal.valueOf(savings.finalAmount).multiply(BigDecimal.valueOf(percent.toLong()))
            val currentScaled = BigDecimal.valueOf(status.displayAmount).multiply(HUNDRED_DECIMAL)
            if (currentScaled >= targetScaled) {
                SavingsMilestone(percent = percent, label = label, targetDate = null, reached = true)
            } else {
                val projected = findOpenEndedProjectedMilestoneDate(
                    estimatedPrincipal = status.estimatedPrincipal,
                    monthlyAmount = savings.monthlyAmount,
                    targetScaled = targetScaled,
                    futureDates = futureDates,
                )
                SavingsMilestone(percent = percent, label = label, targetDate = projected, reached = false)
            }
        }
    }

    if (!savings.maturityDate.isAfter(savings.startDate)) return emptyList()
    val dates = SavingsCalculator.depositDates(savings.startDate, savings.maturityDate)
    val futureDates = dates.filter { it.isAfter(today) }
    val thresholds = listOf(25 to "25%", 50 to "50%", 75 to "75%")

    val intermediate = thresholds.map { (percent, label) ->
        when {
            status.isMatured -> SavingsMilestone(
                percent = percent,
                label = label,
                targetDate = scheduleMilestoneDate(dates, percent) ?: savings.maturityDate,
                reached = true,
            )
            savings.finalAmount > 0L -> {
                val targetScaled = BigDecimal.valueOf(savings.finalAmount).multiply(BigDecimal.valueOf(percent.toLong()))
                val currentScaled = BigDecimal.valueOf(status.displayAmount).multiply(HUNDRED_DECIMAL)
                if (currentScaled >= targetScaled) {
                    SavingsMilestone(
                        percent = percent,
                        label = label,
                        targetDate = null,
                        reached = true,
                    )
                } else {
                    val projected = findProjectedMilestoneDate(
                        estimatedPrincipal = status.estimatedPrincipal,
                        monthlyAmount = savings.monthlyAmount,
                        targetScaled = targetScaled,
                        futureDates = futureDates,
                        maturityDate = savings.maturityDate,
                    )
                    SavingsMilestone(
                        percent = percent,
                        label = label,
                        targetDate = projected,
                        reached = false,
                    )
                }
            }
            else -> SavingsMilestone(
                percent = percent,
                label = label,
                targetDate = scheduleMilestoneDate(dates, percent) ?: savings.maturityDate,
                reached = false,
            )
        }
    }

    return intermediate + SavingsMilestone(
        percent = 100,
        label = "만기",
        targetDate = savings.maturityDate,
        reached = status.isMatured,
    )
}

private fun buildElapsedDayMilestones(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
): List<SavingsMilestone> {
    val totalDays = ChronoUnit.DAYS.between(savings.startDate, savings.maturityDate)
    if (totalDays <= 0L) return emptyList()
    val elapsedDays = ChronoUnit.DAYS.between(savings.startDate, today).coerceAtLeast(0L)
    val thresholds = listOf(25 to "25%", 50 to "50%", 75 to "75%")
    val intermediate = thresholds.map { (percent, label) ->
        val offset = ((totalDays * percent + 99L) / 100L).coerceIn(1L, totalDays)
        val reached = status.isMatured || elapsedDays * 100L >= totalDays * percent
        SavingsMilestone(
            percent = percent,
            label = label,
            targetDate = savings.startDate.plusDays(offset),
            reached = reached,
        )
    }
    return intermediate + SavingsMilestone(
        percent = 100,
        label = "만기",
        targetDate = savings.maturityDate,
        reached = status.isMatured,
    )
}

internal fun formatInsightDate(date: LocalDate, today: LocalDate): String =
    if (date.year == today.year) {
        Format.shortDate(date)
    } else {
        String.format(Locale.US, "%02d.%d.%d", Math.floorMod(date.year, 100), date.monthValue, date.dayOfMonth)
    }

private fun scheduleMilestoneDate(dates: List<LocalDate>, percent: Int): LocalDate? {
    if (dates.isEmpty()) return null
    val index = ((dates.size * percent + 99) / 100 - 1).coerceIn(0, dates.lastIndex)
    return dates[index]
}

private fun findProjectedMilestoneDate(
    estimatedPrincipal: Long,
    monthlyAmount: Long,
    targetScaled: BigDecimal,
    futureDates: List<LocalDate>,
    maturityDate: LocalDate,
): LocalDate {
    if (monthlyAmount <= 0L) return maturityDate
    var running = BigDecimal.valueOf(estimatedPrincipal)
    val monthly = BigDecimal.valueOf(monthlyAmount)
    for (date in futureDates) {
        running = running.add(monthly)
        if (running.multiply(HUNDRED_DECIMAL) >= targetScaled) {
            return date
        }
    }
    return maturityDate
}

private fun findOpenEndedProjectedMilestoneDate(
    estimatedPrincipal: Long,
    monthlyAmount: Long,
    targetScaled: BigDecimal,
    futureDates: List<LocalDate>,
): LocalDate? {
    if (monthlyAmount <= 0L) return null
    var running = BigDecimal.valueOf(estimatedPrincipal)
    val monthly = BigDecimal.valueOf(monthlyAmount)
    for (date in futureDates) {
        running = running.add(monthly)
        if (running.multiply(HUNDRED_DECIMAL) >= targetScaled) {
            return date
        }
    }
    return null
}
