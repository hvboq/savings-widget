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
        assertEquals("3.26%", Format.rate(3.255))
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
}
