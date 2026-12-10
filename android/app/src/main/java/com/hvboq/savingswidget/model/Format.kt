package com.hvboq.savingswidget.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

object Format {
    fun grouped(value: Long): String = String.format(Locale.US, "%,d", value)

    /** 1234567 → "1,234,567원" */
    fun won(amount: Long): String = grouped(amount) + "원"

    /** 만원 단위로 떨어지면 "100만원", 아니면 [won] */
    fun compactWon(amount: Long): String =
        if (amount >= 10_000 && amount % 10_000 == 0L) grouped(amount / 10_000) + "만원" else won(amount)

    /** 123456789 → "1억 2,345만 6,789원" */
    fun koreanUnits(amount: Long): String {
        if (amount == 0L) return "0원"
        var rest = abs(amount)
        val eok = rest / 100_000_000
        rest %= 100_000_000
        val man = rest / 10_000
        val won = rest % 10_000
        val parts = buildList {
            if (eok > 0) add(grouped(eok) + "억")
            if (man > 0) add(grouped(man) + "만")
            if (won > 0) add(grouped(won))
        }
        return (if (amount < 0) "-" else "") + parts.joinToString(" ") + "원"
    }

    /** 4.5 → "4.5", 4.0 → "4", 3.25 → "3.25" */
    fun rateNumber(percent: Double): String {
        if (!percent.isFinite()) return ""
        val rounded = BigDecimal.valueOf(percent).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (rounded.compareTo(BigDecimal.ZERO) == 0) "0" else rounded.toPlainString()
    }

    fun rate(percent: Double): String = rateNumber(percent) + "%"

    /** 진행률은 내림해서 만기 전 100%로 보이지 않게 한다. */
    fun percent(progress: Double): String = "${floor(progress * 100 + 1e-9).toInt()}%"

    fun dDay(daysToMaturity: Long): String = when {
        daysToMaturity > 0 -> "D-$daysToMaturity"
        daysToMaturity == 0L -> "D-Day"
        else -> "만기"
    }

    /** 만기까지 남은 기간을 연·개월·일 단위로 표시한다. */
    fun remainingPeriod(today: LocalDate, maturityDate: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, maturityDate)
        if (days < 0L) return "만기"
        if (days == 0L) return "오늘 만기"
        val rawMonths = (maturityDate.year.toLong() - today.year.toLong()) * 12L +
            (maturityDate.monthValue - today.monthValue).toLong()
        val months = when {
            rawMonths <= 0L -> 0L
            today.plusMonths(rawMonths).isAfter(maturityDate) -> rawMonths - 1L
            else -> rawMonths
        }
        val anchor = if (months > 0L) today.plusMonths(months) else today
        val remDays = ChronoUnit.DAYS.between(anchor, maturityDate)
        val years = months / 12L
        val remMonths = months % 12L
        return when {
            years > 0L -> when {
                remMonths > 0L -> "${years}년 ${remMonths}개월"
                remDays > 0L -> "${years}년 ${remDays}일"
                else -> "${years}년"
            }
            months > 0L -> if (remDays > 0L) "${months}개월 ${remDays}일" else "${months}개월"
            else -> "${remDays}일"
        }
    }

    fun shortDate(date: LocalDate): String = "${date.monthValue}/${date.dayOfMonth}"

    fun fullDate(date: LocalDate): String =
        String.format(Locale.US, "%04d.%02d.%02d", date.year, date.monthValue, date.dayOfMonth)
}
