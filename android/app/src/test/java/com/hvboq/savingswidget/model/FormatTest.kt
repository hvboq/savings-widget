package com.hvboq.savingswidget.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FormatTest {

    @Test
    fun amounts() {
        assertEquals("0원", Format.won(0))
        assertEquals("12,345,678원", Format.won(12_345_678))
        assertEquals("100만원", Format.compactWon(1_000_000))
        assertEquals("1,234,567원", Format.compactWon(1_234_567))
        assertEquals("5,000원", Format.compactWon(5_000))
    }

    @Test
    fun koreanUnits() {
        assertEquals("0원", Format.koreanUnits(0))
        assertEquals("1억 2,345만 6,789원", Format.koreanUnits(123_456_789))
        assertEquals("1억원", Format.koreanUnits(100_000_000))
        assertEquals("1,230만원", Format.koreanUnits(12_300_000))
        assertEquals("9,999원", Format.koreanUnits(9_999))
    }

    @Test
    fun rates() {
        assertEquals("4.5%", Format.rate(4.5))
        assertEquals("4%", Format.rate(4.0))
        assertEquals("3.255%", Format.rate(3.255))
        assertEquals("3.256%", Format.rate(3.2555))
        assertEquals("0%", Format.rate(0.0))
    }

    @Test
    fun percentRoundsDown() {
        assertEquals("89%", Format.percent(0.8943))
        assertEquals("99%", Format.percent(0.99999))
        assertEquals("100%", Format.percent(1.0))
        assertEquals("0%", Format.percent(0.0))
    }

    @Test
    fun dDayAndDates() {
        assertEquals("D-37", Format.dDay(37))
        assertEquals("D-Day", Format.dDay(0))
        assertEquals("만기", Format.dDay(-3))
        assertEquals("1/5", Format.shortDate(LocalDate.of(2027, 1, 5)))
        assertEquals("2027.01.05", Format.fullDate(LocalDate.of(2027, 1, 5)))
    }

    @Test
    fun koreanUnitsAndRateNumber_handleExtremeAndNonFiniteValuesSafely() {
        assertEquals("-1억 6,789원", Format.koreanUnits(-100_006_789))
        assertEquals("-원", Format.koreanUnits(Long.MIN_VALUE))
        assertEquals("92,233,720,368억 5,477만 5,807원", Format.koreanUnits(Long.MAX_VALUE))
        assertEquals("", Format.rateNumber(Double.NaN))
        assertEquals("", Format.rateNumber(Double.POSITIVE_INFINITY))
        assertEquals("", Format.rateNumber(Double.NEGATIVE_INFINITY))
        assertEquals("-0.004", Format.rateNumber(-0.004))
        assertEquals("0", Format.rateNumber(-0.0004))
    }

    @Test
    fun remainingPeriod_formatsYearsMonthsDaysAndBoundaries() {
        assertEquals("만기", Format.remainingPeriod(LocalDate.of(2026, 4, 11), LocalDate.of(2026, 4, 10)))
        assertEquals("오늘 만기", Format.remainingPeriod(LocalDate.of(2026, 4, 10), LocalDate.of(2026, 4, 10)))
        assertEquals("27일", Format.remainingPeriod(LocalDate.of(2026, 3, 14), LocalDate.of(2026, 4, 10)))
        assertEquals("1개월 6일", Format.remainingPeriod(LocalDate.of(2026, 3, 4), LocalDate.of(2026, 4, 10)))
        assertEquals("4개월", Format.remainingPeriod(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 5, 31)))
        assertEquals("1년", Format.remainingPeriod(LocalDate.of(2026, 1, 10), LocalDate.of(2027, 1, 10)))
        assertEquals("1년 5일", Format.remainingPeriod(LocalDate.of(2026, 1, 10), LocalDate.of(2027, 1, 15)))
        assertEquals("1년 6개월", Format.remainingPeriod(LocalDate.of(2026, 1, 10), LocalDate.of(2027, 7, 10)))
    }

    @Test
    fun remainingPeriod_handlesMonthEndAndLeapYearEdges() {
        assertEquals("1개월", Format.remainingPeriod(LocalDate.of(2024, 1, 31), LocalDate.of(2024, 2, 29)))
        assertEquals("1년", Format.remainingPeriod(LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 28)))
        assertEquals("1개월", Format.remainingPeriod(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)))
        assertEquals("2년 3일", Format.remainingPeriod(LocalDate.of(2024, 2, 29), LocalDate.of(2026, 3, 3)))
    }
}
