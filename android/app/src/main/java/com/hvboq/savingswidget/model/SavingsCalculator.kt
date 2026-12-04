package com.hvboq.savingswidget.model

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
    /** 만기 금액 - 만기 시 예상 원금 (0 이상) */
    val expectedInterest: Long,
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
    private const val MAX_DEPOSITS = 1200

    /** 일반과세 이자소득세율 (소득세 14% + 지방소득세 1.4%) */
    const val INTEREST_TAX_RATE = 0.154

    fun depositDates(startDate: LocalDate, maturityDate: LocalDate): List<LocalDate> {
        val dates = ArrayList<LocalDate>()
        for (k in 0 until MAX_DEPOSITS) {
            val date = startDate.plusMonths(k.toLong())
            if (!date.isBefore(maturityDate)) break
            dates += date
        }
        return dates
    }

    fun status(savings: Savings, today: LocalDate): SavingsStatus {
        val dates = depositDates(savings.startDate, savings.maturityDate)
        val paid = dates.count { !it.isAfter(today) }
        val sinceBase = dates.count { it.isAfter(savings.currentAmountDate) && !it.isAfter(today) }
        val principal = savings.currentAmount + savings.monthlyAmount * sinceBase
        val matured = !today.isBefore(savings.maturityDate)
        val progress = when {
            matured -> 1.0
            savings.finalAmount <= 0 -> 0.0
            else -> (principal.toDouble() / savings.finalAmount).coerceIn(0.0, 1.0)
        }
        val principalAtMaturity = principal + savings.monthlyAmount * (dates.size - paid)
        return SavingsStatus(
            estimatedPrincipal = principal,
            displayAmount = if (matured) savings.finalAmount else principal,
            progress = progress,
            paidCount = paid,
            totalCount = dates.size,
            daysToMaturity = ChronoUnit.DAYS.between(today, savings.maturityDate),
            nextDepositDate = dates.firstOrNull { it.isAfter(today) },
            isMatured = matured,
            expectedInterest = (savings.finalAmount - principalAtMaturity).coerceAtLeast(0),
        )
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
    ): Long {
        val n = depositCount.toDouble()
        val interest = monthlyAmount * annualRatePercent * n * (n + 1) / 2400.0
        return monthlyAmount * depositCount + floor(interest * (1 - taxRate) + 1e-6).toLong()
    }
}
