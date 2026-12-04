package com.hvboq.savingswidget.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SavingsCalculatorTest {

    private val savings = Savings(
        id = "test",
        name = "청년 적금",
        startDate = LocalDate.of(2026, 1, 10),
        maturityDate = LocalDate.of(2027, 1, 10),
        currentAmount = 11_000_000,
        currentAmountDate = LocalDate.of(2026, 12, 4),
        monthlyAmount = 1_000_000,
        finalAmount = 12_300_000,
        interestRate = 4.5,
    )

    @Test
    fun depositDates_clampToMonthEnd_andExcludeMaturityDay() {
        val dates = SavingsCalculator.depositDates(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 5, 31))
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30),
            ),
            dates,
        )
    }

    @Test
    fun depositDates_emptyWhenMaturityNotAfterStart() {
        assertTrue(SavingsCalculator.depositDates(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 1)).isEmpty())
        assertTrue(SavingsCalculator.depositDates(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 2, 1)).isEmpty())
    }

    @Test
    fun status_onBaseDate_usesEnteredAmount() {
        val status = SavingsCalculator.status(savings, LocalDate.of(2026, 12, 4))
        assertEquals(11_000_000, status.estimatedPrincipal)
        assertEquals(11_000_000, status.displayAmount)
        assertEquals(11, status.paidCount)
        assertEquals(12, status.totalCount)
        assertEquals(37, status.daysToMaturity)
        assertEquals(LocalDate.of(2026, 12, 10), status.nextDepositDate)
        assertFalse(status.isMatured)
        assertEquals(300_000, status.expectedInterest)
        assertEquals("89%", Format.percent(status.progress))
    }

    @Test
    fun status_addsMonthlyAmountOnEachDepositDateAfterBase() {
        assertEquals(11_000_000, SavingsCalculator.status(savings, LocalDate.of(2026, 12, 9)).estimatedPrincipal)

        val onDepositDay = SavingsCalculator.status(savings, LocalDate.of(2026, 12, 10))
        assertEquals(12_000_000, onDepositDay.estimatedPrincipal)
        assertEquals(12, onDepositDay.paidCount)
        assertNull(onDepositDay.nextDepositDate)
        assertEquals(300_000, onDepositDay.expectedInterest)
    }

    @Test
    fun status_onAndAfterMaturity_showsFinalAmount() {
        val maturityDay = SavingsCalculator.status(savings, LocalDate.of(2027, 1, 10))
        assertTrue(maturityDay.isMatured)
        assertEquals(12_300_000, maturityDay.displayAmount)
        assertEquals(1.0, maturityDay.progress, 0.0)
        assertEquals(0, maturityDay.daysToMaturity)

        val afterMaturity = SavingsCalculator.status(savings, LocalDate.of(2027, 2, 1))
        assertEquals(-22, afterMaturity.daysToMaturity)
        assertEquals(12_300_000, afterMaturity.displayAmount)
    }

    @Test
    fun status_beforeStart_hasNoPaymentsYet() {
        val future = savings.copy(
            startDate = LocalDate.of(2026, 3, 15),
            maturityDate = LocalDate.of(2026, 9, 15),
            currentAmount = 0,
            currentAmountDate = LocalDate.of(2026, 3, 1),
            finalAmount = 6_100_000,
        )
        val status = SavingsCalculator.status(future, LocalDate.of(2026, 3, 1))
        assertEquals(0, status.estimatedPrincipal)
        assertEquals(0, status.paidCount)
        assertEquals(6, status.totalCount)
        assertEquals(LocalDate.of(2026, 3, 15), status.nextDepositDate)
        assertEquals(1_000_000, SavingsCalculator.status(future, LocalDate.of(2026, 3, 15)).estimatedPrincipal)
    }

    @Test
    fun progress_isClampedWhenAmountExceedsFinalAmount() {
        val status = SavingsCalculator.status(savings.copy(currentAmount = 20_000_000), LocalDate.of(2026, 12, 4))
        assertEquals(1.0, status.progress, 0.0)
        assertEquals("100%", Format.percent(status.progress))
        assertEquals(0, status.expectedInterest)
    }

    @Test
    fun scheduledPrincipal_countsDepositsUpToToday() {
        assertEquals(
            11_000_000,
            SavingsCalculator.scheduledPrincipal(savings.startDate, savings.maturityDate, 1_000_000, LocalDate.of(2026, 12, 4)),
        )
        assertEquals(
            0,
            SavingsCalculator.scheduledPrincipal(savings.startDate, savings.maturityDate, 1_000_000, LocalDate.of(2026, 1, 9)),
        )
    }

    @Test
    fun estimateFinalAmount_simpleInterestAfterTax() {
        assertEquals(12_247_455, SavingsCalculator.estimateFinalAmount(1_000_000, 4.5, 12))
        assertEquals(12_370_125, SavingsCalculator.estimateFinalAmount(500_000, 3.5, 24))
        assertEquals(12_000_000, SavingsCalculator.estimateFinalAmount(1_000_000, 0.0, 12))
    }

    @Test
    fun json_roundTrip_andInvalidInput() {
        val items = listOf(savings, savings.copy(id = "second", name = "두 번째"))
        assertEquals(items, SavingsJson.decode(SavingsJson.encode(items)))
        assertTrue(SavingsJson.decode(null).isEmpty())
        assertTrue(SavingsJson.decode("not json").isEmpty())
    }
}
