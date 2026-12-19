package com.hvboq.savingswidget.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor

data class SavingsStatus(
    /** 오늘 기준 예상 납입 원금 (입력한 현재 금액 + 이후 납입일마다 자동 증가분) */
    val estimatedPrincipal: Long,
    /** 크게 보여줄 금액: 만기 전에는 예상 원금, 만기일부터는 만기 금액 */
    val displayAmount: Long,
    /** 만기 금액 대비 진행률 (0..1) */
    val progress: Double,
    /** 일정상 납입한 횟수 */
    val paidCount: Int,
    /** 총 납입 횟수 */
    val totalCount: Int,
    /** 만기일까지 남은 일수 (0 = 오늘 만기, 음수 = 만기 지남) */
    val daysToMaturity: Long,
    val nextDepositDate: LocalDate?,
    val isMatured: Boolean,
    /** 만기 금액에서 예상 원금과 정부기여금을 제외한 이자 (0 이상) */
    val expectedInterest: Long,
    val principalAtMaturity: Long = estimatedPrincipal,
    val totalBenefit: Long = 0L,
)

/**
 * 적금 계산 규칙 (iOS `SavingsCalculator.swift`와 동일하게 유지할 것).
 *
 * - 납입일: 시작일부터 매달 같은 날짜. 그 달에 없는 날짜면 말일 (1/31 → 2/28).
 *   만기일 당일과 그 이후는 납입일이 아니다.
 * - 예상 원금: 현재 금액 + 월 납입액 × (기준일 초과 ~ 오늘 이하 납입일 수)
 */
object SavingsCalculator {
    /** 잘못된 입력으로 인한 무한 반복 방지 (100년) */
    const val MAX_DEPOSITS = 1200

    /** 일반과세 이자소득세율 (소득세 14% + 지방소득세 1.4%) */
    const val INTEREST_TAX_RATE = 0.154

    /** 세금우대 이자소득세율 (9.5%) */
    const val PREFERENTIAL_TAX_RATE = 0.095

    fun depositDates(startDate: LocalDate, maturityDate: LocalDate): List<LocalDate> {
        val dates = ArrayList<LocalDate>()
        for (k in 0 until MAX_DEPOSITS) {
            val date = startDate.plusMonths(k.toLong())
            if (!date.isBefore(maturityDate)) break
            dates += date
        }
        return dates
    }

    fun openEndedDepositDates(startDate: LocalDate): List<LocalDate> =
        List(MAX_DEPOSITS) { startDate.plusMonths(it.toLong()) }

    fun projectedPrincipalAtMaturity(estimatedPrincipal: Long, remainingCount: Int, monthlyAmount: Long): Long =
        BigDecimal.valueOf(estimatedPrincipal)
            .add(BigDecimal.valueOf(monthlyAmount.coerceAtLeast(0L))
                .multiply(BigDecimal.valueOf(remainingCount.coerceAtLeast(0).toLong())))
            .coerceIn(BigDecimal.valueOf(Long.MIN_VALUE), BigDecimal.valueOf(Long.MAX_VALUE))
            .toLong()

    fun expectedInterest(finalAmount: Long, projectedPrincipal: Long, totalBenefit: Long = 0L): Long =
        BigDecimal.valueOf(finalAmount)
            .subtract(BigDecimal.valueOf(projectedPrincipal))
            .subtract(BigDecimal.valueOf(totalBenefit.coerceAtLeast(0L)))
            .coerceIn(BigDecimal.ZERO, BigDecimal.valueOf(Long.MAX_VALUE))
            .toLong()

    fun status(savings: Savings, today: LocalDate): SavingsStatus = when {
        savings.type == SavingsType.FIXED_DEPOSIT -> {
            val principal = savings.currentAmount
            val matured = !today.isBefore(savings.maturityDate)
            val daysToMaturity = ChronoUnit.DAYS.between(today, savings.maturityDate)
            val totalDays = ChronoUnit.DAYS.between(savings.startDate, savings.maturityDate)
            val elapsedDays = ChronoUnit.DAYS.between(savings.startDate, today)
            val progress = when {
                matured -> 1.0
                totalDays <= 0L -> 0.0
                else -> (elapsedDays.toDouble() / totalDays.toDouble()).coerceIn(0.0, 1.0)
            }
            SavingsStatus(
                estimatedPrincipal = principal,
                displayAmount = if (matured && savings.finalAmount > 0L) savings.finalAmount else principal,
                progress = progress,
                paidCount = 0,
                totalCount = 0,
                daysToMaturity = daysToMaturity,
                nextDepositDate = null,
                isMatured = matured,
                expectedInterest = expectedInterest(savings.finalAmount, principal),
            )
        }
        savings.isOpenEnded -> {
            val dates = openEndedDepositDates(savings.startDate)
            val paid = dates.count { !it.isAfter(today) }
            val sinceBase = dates.count { it.isAfter(savings.currentAmountDate) && !it.isAfter(today) }
            val principal = savings.currentAmount + savings.monthlyAmount * sinceBase
            val progress = if (savings.finalAmount > 0L) {
                (principal.toDouble() / savings.finalAmount.toDouble()).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            SavingsStatus(
                estimatedPrincipal = principal,
                displayAmount = principal,
                progress = progress,
                paidCount = paid,
                totalCount = paid,
                daysToMaturity = 0L,
                nextDepositDate = if (savings.monthlyAmount > 0L) dates.firstOrNull { it.isAfter(today) } else null,
                isMatured = false,
                expectedInterest = expectedInterest(savings.finalAmount, principal),
            )
        }
        savings.type == SavingsType.FREE_INSTALLMENT && savings.freeDepositMode == FreeDepositMode.DIRECT -> {
            val principal = savings.currentAmount
            val matured = !today.isBefore(savings.maturityDate)
            val daysToMaturity = ChronoUnit.DAYS.between(today, savings.maturityDate)
            val totalDays = ChronoUnit.DAYS.between(savings.startDate, savings.maturityDate)
            val elapsedDays = ChronoUnit.DAYS.between(savings.startDate, today)
            val progress = when {
                matured -> 1.0
                savings.finalAmount > 0L -> (principal.toDouble() / savings.finalAmount.toDouble()).coerceIn(0.0, 1.0)
                totalDays > 0L -> (elapsedDays.toDouble() / totalDays.toDouble()).coerceIn(0.0, 1.0)
                else -> 0.0
            }
            SavingsStatus(
                estimatedPrincipal = principal,
                displayAmount = if (matured && savings.finalAmount > 0L) savings.finalAmount else principal,
                progress = progress,
                paidCount = 0,
                totalCount = 0,
                daysToMaturity = daysToMaturity,
                nextDepositDate = null,
                isMatured = matured,
                expectedInterest = expectedInterest(savings.finalAmount, principal),
            )
        }
        else -> {
            val dates = depositDates(savings.startDate, savings.maturityDate)
            val paid = dates.count { !it.isAfter(today) }
            val sinceBase = dates.count { it.isAfter(savings.currentAmountDate) && !it.isAfter(today) }
            val principal = savings.currentAmount + savings.monthlyAmount * sinceBase
            val matured = !today.isBefore(savings.maturityDate)
            val progress = when {
                matured -> 1.0
                savings.finalAmount > 0L -> (principal.toDouble() / savings.finalAmount).coerceIn(0.0, 1.0)
                savings.type != SavingsType.REGULAR_INSTALLMENT && dates.isNotEmpty() ->
                    (paid.toDouble() / dates.size).coerceIn(0.0, 1.0)
                else -> 0.0
            }
            val principalAtMaturity = projectedPrincipalAtMaturity(principal, dates.size - paid, savings.monthlyAmount)
            val benefit = if (savings.type == SavingsType.YOUTH_POLICY) {
                projectedPrincipalAtMaturity(0L, dates.size, savings.monthlyBenefit)
            } else {
                0L
            }
            val showFinalAmount = matured && (savings.type == SavingsType.REGULAR_INSTALLMENT || savings.finalAmount > 0L)
            SavingsStatus(
                estimatedPrincipal = principal,
                displayAmount = if (showFinalAmount) savings.finalAmount else principal,
                progress = progress,
                paidCount = paid,
                totalCount = dates.size,
                daysToMaturity = ChronoUnit.DAYS.between(today, savings.maturityDate),
                nextDepositDate = if (savings.type == SavingsType.HOUSING_SUBSCRIPTION && savings.monthlyAmount <= 0L) {
                    null
                } else {
                    dates.firstOrNull { it.isAfter(today) }
                },
                isMatured = matured,
                expectedInterest = expectedInterest(savings.finalAmount, principalAtMaturity, benefit),
                principalAtMaturity = principalAtMaturity,
                totalBenefit = benefit,
            )
        }
    }

    /** 일정대로 납입했다고 가정한 오늘까지의 원금 */
    fun scheduledPrincipal(
        startDate: LocalDate,
        maturityDate: LocalDate,
        monthlyAmount: Long,
        today: LocalDate,
    ): Long = monthlyAmount * depositDates(startDate, maturityDate).count { !it.isAfter(today) }

    /**
     * 정액적립식 적금의 단리 기준 예상 만기 금액(세후).
     * 이자 = 월 납입액 × 연이율 × n(n+1)/2 ÷ 12
     */
    fun estimateFinalAmount(
        monthlyAmount: Long,
        annualRatePercent: Double,
        depositCount: Int,
        taxRate: Double = INTEREST_TAX_RATE,
        monthlyBenefit: Long = 0L,
    ): Long {
        val n = depositCount.toDouble()
        val interest = monthlyAmount * annualRatePercent * n * (n + 1) / 2400.0
        val benefit = monthlyBenefit.coerceAtLeast(0L) * depositCount.coerceAtLeast(0)
        val netWon = if (depositCount in 0..MAX_DEPOSITS) {
            exactInterest(monthlyAmount, annualRatePercent, depositCount.toLong() * (depositCount + 1L), 2400L, taxRate)
        } else null
        return monthlyAmount * depositCount + benefit + (netWon ?: floor(interest * (1 - taxRate) + 1e-6).toLong())
    }

    /**
     * 거치식 정기예금의 단리 기준 예상 만기 금액(세후).
     * 정개월 만기이면 월할(개월 ÷ 12), 그 외에는 일할(일수 ÷ 365)로 계산한다.
     */
    fun estimateDepositFinalAmount(
        principal: Long,
        annualRatePercent: Double,
        startDate: LocalDate,
        maturityDate: LocalDate,
        taxRate: Double = INTEREST_TAX_RATE,
    ): Long {
        if (!maturityDate.isAfter(startDate) || principal <= 0L) return principal.coerceAtLeast(0L)
        val rawMonths = (maturityDate.year.toLong() - startDate.year.toLong()) * 12L +
            (maturityDate.monthValue - startDate.monthValue).toLong()
        val wholeMonths = rawMonths in 1L..MAX_DEPOSITS.toLong() && startDate.plusMonths(rawMonths) == maturityDate
        val duration = if (wholeMonths) rawMonths else ChronoUnit.DAYS.between(startDate, maturityDate)
        val divisor = if (wholeMonths) 1200L else 36500L
        val netWon = exactInterest(principal, annualRatePercent, duration, divisor, taxRate)
        val gross = principal * annualRatePercent * duration / divisor.toDouble()
        return principal + (netWon ?: floor(gross * (1 - taxRate) + 1e-6).toLong())
    }

    // 입력 가능한 금액과 소수 세 자리 이율·세율만 십진수로 계산한다.
    private fun exactInterest(amount: Long, rate: Double, duration: Long, divisor: Long, taxRate: Double): Long? {
        if (amount !in 0L..9_999_999_999_999L || rate !in 0.0..999.999 || taxRate !in 0.0..1.0) return null
        val rateDecimal = BigDecimal.valueOf(rate).stripTrailingZeros()
        val taxDecimal = BigDecimal.valueOf(taxRate).stripTrailingZeros()
        if (rateDecimal.scale() > 3 || taxDecimal.scale() > 3) return null
        val divisorDecimal = BigDecimal.valueOf(divisor)
        val numerator = BigDecimal.valueOf(amount).multiply(rateDecimal)
            .multiply(BigDecimal.valueOf(duration)).multiply(BigDecimal.ONE.subtract(taxDecimal))
            .add(divisorDecimal.movePointLeft(6))
        return numerator.divide(divisorDecimal, 0, RoundingMode.FLOOR)
            .min(BigDecimal.valueOf(Long.MAX_VALUE)).toLong()
    }
}
