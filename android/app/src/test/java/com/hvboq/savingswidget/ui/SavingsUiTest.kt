package com.hvboq.savingswidget.ui

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange
import com.hvboq.savingswidget.model.Savings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SavingsUiTest {
    private val start = LocalDate.of(2025, 1, 31)
    private val today = start.plusMonths(1)
    private val savings = Savings(
        id = "a", name = "여행", startDate = start, maturityDate = start.plusMonths(3),
        currentAmount = 100, currentAmountDate = start, monthlyAmount = 100,
        finalAmount = 330, interestRate = 4.0,
    )

    @Test fun portfolioUsesTodaysPrincipalAndWeightsEachGoal() {
        val matured = savings.copy(id = "b", maturityDate = today, monthlyAmount = 0,
            currentAmount = 1_000, finalAmount = 1_200)
        val portfolio = SavingsPortfolio(listOf(savings, matured), today)
        assertEquals(1_200L, portfolio.principal)
        assertEquals(1_530L, portfolio.target)
        assertEquals(230L, portfolio.interest)
        assertEquals(1_400.0 / 1_530, portfolio.progress, 1e-9)
        assertEquals(start.plusMonths(2), portfolio.nextDeposit)
        assertEquals(0L, portfolio.nearestMaturity)
        assertEquals(listOf("a"), portfolio.entries.filter { SavingsFilter.Active.includes(it.status) }.map { it.savings.id })
        assertEquals(listOf("b"), portfolio.entries.filter { SavingsFilter.Matured.includes(it.status) }.map { it.savings.id })
        assertTrue(portfolio.entries.all { SavingsFilter.All.includes(it.status) })
    }

    @Test fun countdownCoversTheLastMonthAndEmptyPortfolios() {
        val lastPayment = start.plusMonths(2)
        val portfolio = SavingsPortfolio(listOf(savings), lastPayment)
        assertNull(portfolio.nextDeposit)
        assertEquals(30L, portfolio.nearestMaturity)
        val empty = SavingsPortfolio(emptyList(), today)
        assertEquals(0.0, empty.progress, 0.0)
        assertNull(empty.nearestMaturity)
        assertNull(SavingsPortfolio(listOf(savings), savings.maturityDate.plusDays(1)).nearestMaturity)
    }

    @Test fun zeroTargetAndOverfundingHaveBoundedProgress() {
        assertEquals(0.0, SavingsPortfolio(listOf(savings.copy(finalAmount = 0)), today).progress, 0.0)
        assertEquals(1.0, SavingsPortfolio(listOf(savings.copy(finalAmount = 1)), today).progress, 0.0)
    }

    @Test fun movingStartKeepsMonthEndTermsAndCustomDates() {
        val newStart = LocalDate.of(2025, 3, 4)
        assertEquals(newStart.plusMonths(3), moveStart(start, start.plusMonths(3), newStart))
        val custom = start.plusMonths(3).minusDays(1)
        assertEquals(custom, moveStart(start, custom, newStart))
    }

    @Test fun savingRequiresAValidTermAndPositiveTarget() {
        assertTrue(savings.copy(currentAmount = 0, monthlyAmount = 0).canSave())
        assertFalse(savings.copy(maturityDate = start).canSave())
        assertFalse(savings.copy(maturityDate = start.minusDays(1)).canSave())
        assertFalse(savings.copy(finalAmount = 0).canSave())
        assertFalse(savings.copy(currentAmount = -1).canSave())
        assertFalse(savings.copy(monthlyAmount = -1).canSave())
        // 자동 납입으로 입력 한도를 넘은 원금도 수정 시 보존한다.
        assertTrue(savings.copy(currentAmount = MAX_INPUT_AMOUNT + 1).canSave())
        assertFalse(savings.copy(interestRate = -1.0).canSave())
    }

    @Test fun amountPasteStripsGroupingAndOutputKeepsRawDigits() {
        val state = TextFieldState()
        state.edit {
            append("001,234,567원")
            with(amountInput) { transformInput() }
        }
        assertEquals("1234567", state.text.toString())
        state.edit {
            with(groupedAmount) { transformOutput() }
            assertEquals("1,234,567", asCharSequence().toString())
            revertAllChanges()
        }
        assertEquals("1234567", state.text.toString())
    }

    @Test fun insertionAtLimitPreservesTheTailAndCursor() {
        val digits = MAX_INPUT_AMOUNT.toString()
        val state = TextFieldState(initialText = digits, initialSelection = TextRange(4))
        state.edit {
            insert(4, "1")
            with(amountInput) { transformInput() }
        }
        assertEquals(digits, state.text.toString())
        assertEquals(TextRange(4), state.selection)
        state.edit {
            replace(3, 5, "10")
            with(amountInput) { transformInput() }
        }
        assertEquals(digits.replaceRange(3, 5, "10"), state.text.toString())
    }

    @Test fun oversizedPasteKeepsThirteenDigitsAndNegativePasteIsRejected() {
        val state = TextFieldState()
        state.edit {
            append("1,234,567,890,123,456")
            with(amountInput) { transformInput() }
        }
        assertEquals("1234567890123", state.text.toString())
        state.edit {
            replace(0, length, "-100")
            with(amountInput) { transformInput() }
        }
        assertEquals("1234567890123", state.text.toString())
    }
}
