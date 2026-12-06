package com.hvboq.savingswidget.ui

import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import java.math.BigDecimal
import java.time.LocalDate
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

/** 단리·세후 예상 만기 금액 제안을 오버플로 없이 계산한다. 입력 한도(1..MAX_INPUT_AMOUNT) 밖이면 null. */
internal fun safeEstimateFinalAmount(
    monthlyAmount: Long,
    annualRatePercent: Double,
    totalCount: Int,
): Long? {
    if (monthlyAmount !in 1..MAX_INPUT_AMOUNT || totalCount <= 0) return null
    if (!annualRatePercent.isFinite() || annualRatePercent < 0.0) return null
    val principal = BigDecimal.valueOf(monthlyAmount).multiply(BigDecimal.valueOf(totalCount.toLong()))
    if (principal > MAX_INPUT_DECIMAL) return null
    val estimate = SavingsCalculator.estimateFinalAmount(monthlyAmount, annualRatePercent, totalCount)
    return estimate.takeIf { it in 1..MAX_INPUT_AMOUNT }
}

/** 오늘 이후 다가오는 납입 일정을 최대 [limit]회까지 반환한다. */
internal fun upcomingDeposits(savings: Savings, today: LocalDate, limit: Int = 3): List<LocalDate> {
    if (limit <= 0 || !savings.maturityDate.isAfter(savings.startDate)) return emptyList()
    return SavingsCalculator.depositDates(savings.startDate, savings.maturityDate)
        .filter { it.isAfter(today) }
        .take(limit)
}

/**
 * 25% · 50% · 75% · 만기(100%) 달성 마일스톤 예정일을 계산한다.
 *
 * 만기 금액이 설정되어 있으면 현재 원금과 남은 월 납입액을 BigDecimal로 누적해 각 목표 비율을
 * 처음 달성하는 납입일(또는 이자 합산 시점인 만기일)을 계산한다.
 * 만기 금액 입력 전에는 납입 회차 일정 기준으로 예정일을 안내한다.
 */
internal fun buildMilestones(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
): List<SavingsMilestone> {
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
