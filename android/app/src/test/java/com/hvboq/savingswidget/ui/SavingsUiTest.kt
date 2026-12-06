package com.hvboq.savingswidget.ui

import android.content.Intent
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.shouldHandleDeepLinkIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate

class SavingsUiTest {
    private val start = LocalDate.of(2025, 1, 31)
    private val today = start.plusMonths(1)
    private val savings = Savings(
        id = "a", name = "여행", startDate = start, maturityDate = start.plusMonths(3),
        currentAmount = 100, currentAmountDate = start, monthlyAmount = 100,
        finalAmount = 330, interestRate = 4.0,
    )

    @Test fun portfolioUsesDisplayTotalAndWeightsEachGoal() {
        val matured = savings.copy(
            id = "b", maturityDate = today, monthlyAmount = 0,
            currentAmount = 1_000, finalAmount = 1_200,
        )
        val portfolio = SavingsPortfolio(listOf(savings, matured), today)
        assertEquals(1_400L, portfolio.displayTotal)
        assertEquals(1_200L, portfolio.principal)
        assertEquals(1_530L, portfolio.target)
        assertEquals(230L, portfolio.interest)
        assertEquals(1_400.0 / 1_530, portfolio.progress, 1e-9)
        assertEquals(1, portfolio.activeCount)
        assertEquals(1, portfolio.maturedCount)
        assertEquals(start.plusMonths(2), portfolio.nextDeposit)
        assertEquals(0L, portfolio.nearestMaturity)
        assertEquals(listOf("a"), portfolio.visibleEntries(SavingsFilter.Active).map { it.savings.id })
        assertEquals(listOf("b"), portfolio.visibleEntries(SavingsFilter.Matured).map { it.savings.id })
        assertTrue(portfolio.entries.all { SavingsFilter.All.includes(it.status) })
    }

    @Test fun countdownCoversTheLastMonthAndEmptyPortfolios() {
        val lastPayment = start.plusMonths(2)
        val portfolio = SavingsPortfolio(listOf(savings), lastPayment)
        assertNull(portfolio.nextDeposit)
        assertEquals(30L, portfolio.nearestMaturity)
        val empty = SavingsPortfolio(emptyList(), today)
        assertEquals(0L, empty.displayTotal)
        assertEquals(0.0, empty.progress, 0.0)
        assertNull(empty.nearestMaturity)
        assertNull(SavingsPortfolio(listOf(savings), savings.maturityDate.plusDays(1)).nearestMaturity)
    }

    @Test fun zeroTargetAndOverfundingMatchIosPortfolioRules() {
        assertEquals(0.0, SavingsPortfolio(listOf(savings.copy(finalAmount = 0)), today).progress, 0.0)
        assertEquals(1.0, SavingsPortfolio(listOf(savings.copy(finalAmount = 1)), today).progress, 0.0)

        val maturedZeroTarget = savings.copy(id = "m1", maturityDate = today, finalAmount = 0)
        val activeZeroTarget = savings.copy(id = "a1", maturityDate = today.plusDays(10), finalAmount = 0)
        assertEquals(1.0, SavingsPortfolio(listOf(maturedZeroTarget), today).progress, 0.0)
        assertEquals(0.0, SavingsPortfolio(listOf(maturedZeroTarget, activeZeroTarget), today).progress, 0.0)
    }

    @Test fun portfolioHandlesLargeAmountsWithoutLongOverflow() {
        val hugeCurrent = 5_000_000_000_000_000_000L
        val hugeTarget = Long.MAX_VALUE
        val item1 = savings.copy(
            id = "h1", currentAmount = hugeCurrent, currentAmountDate = today,
            monthlyAmount = 0, finalAmount = hugeTarget,
        )
        val item2 = item1.copy(id = "h2")
        val portfolio = SavingsPortfolio(listOf(item1, item2), today)

        assertEquals(Long.MAX_VALUE, portfolio.displayTotal)
        assertEquals(Long.MAX_VALUE, portfolio.principal)
        assertEquals(Long.MAX_VALUE, portfolio.target)
        assertTrue(portfolio.interest > 0L)
        val expectedProgress = BigDecimal.valueOf(hugeCurrent).multiply(BigDecimal.valueOf(2))
            .divide(BigDecimal.valueOf(hugeTarget).multiply(BigDecimal.valueOf(2)), MathContext.DECIMAL64)
            .toDouble()
        assertEquals(expectedProgress, portfolio.progress, 1e-12)

        val thirteenDigitItems = List(20) { index ->
            savings.copy(
                id = "t$index",
                currentAmount = MAX_INPUT_AMOUNT,
                currentAmountDate = today,
                monthlyAmount = 0,
                finalAmount = MAX_INPUT_AMOUNT,
            )
        }
        val bigPortfolio = SavingsPortfolio(thirteenDigitItems, today)
        assertEquals(MAX_INPUT_AMOUNT * 20L, bigPortfolio.displayTotal)
        assertEquals(MAX_INPUT_AMOUNT * 20L, bigPortfolio.target)
        assertEquals(1.0, bigPortfolio.progress, 1e-12)
    }

    @Test fun portfolioSortingOrdersActiveMaturedAmountAndProgress() {
        val soon = savings.copy(
            id = "soon", name = "단기", maturityDate = today.plusDays(5),
            currentAmount = 300, currentAmountDate = today, monthlyAmount = 0, finalAmount = 1_000,
        )
        val later = savings.copy(
            id = "later", name = "장기", maturityDate = today.plusDays(90),
            currentAmount = 800, currentAmountDate = today, monthlyAmount = 0, finalAmount = 1_000,
        )
        val maturedRecent = savings.copy(
            id = "matured-recent", name = "오늘만기", maturityDate = today,
            currentAmount = 400, currentAmountDate = today, monthlyAmount = 0, finalAmount = 500,
        )
        val maturedOld = savings.copy(
            id = "matured-old", name = "이전만기", maturityDate = today.minusDays(10),
            currentAmount = 900, currentAmountDate = today, monthlyAmount = 0, finalAmount = 1_500,
        )
        val portfolio = SavingsPortfolio(listOf(later, maturedOld, soon, maturedRecent), today)

        assertEquals(
            listOf("later", "matured-old", "soon", "matured-recent"),
            portfolio.visibleEntries(SavingsFilter.All, SavingsSort.Default).map { it.savings.id },
        )
        assertEquals(
            listOf("soon", "later", "matured-recent", "matured-old"),
            portfolio.visibleEntries(SavingsFilter.All, SavingsSort.MaturitySoon).map { it.savings.id },
        )
        assertEquals(
            listOf("matured-old", "later", "matured-recent", "soon"),
            portfolio.visibleEntries(SavingsFilter.All, SavingsSort.AmountHigh).map { it.savings.id },
        )
        assertEquals(
            listOf("matured-old", "matured-recent", "later", "soon"),
            portfolio.visibleEntries(SavingsFilter.All, SavingsSort.ProgressHigh).map { it.savings.id },
        )
        assertEquals(
            listOf("soon", "later"),
            portfolio.visibleEntries(SavingsFilter.Active, SavingsSort.MaturitySoon).map { it.savings.id },
        )
    }

    @Test fun deepLinkParserHandlesValidAndPercentEncodedUris() {
        assertEquals(SavingsDeepLink.Add, parseSavingsDeepLink("savingswidget://add"))
        assertEquals(SavingsDeepLink.Add, parseSavingsDeepLink("SAVINGSWIDGET://ADD"))
        assertEquals(SavingsDeepLink.Portfolio, parseSavingsDeepLink("savingswidget://portfolio"))
        assertEquals(SavingsDeepLink.Portfolio, parseSavingsDeepLink("SAVINGSWIDGET://PORTFOLIO"))
        assertEquals(SavingsDeepLink.Edit("abc-123"), parseSavingsDeepLink("savingswidget://savings/abc-123"))
        assertEquals(
            SavingsDeepLink.Edit("my savings/1"),
            parseSavingsDeepLink("savingswidget://savings/my%20savings%2F1"),
        )
        assertEquals(
            SavingsDeepLink.Edit("a+b"),
            parseSavingsDeepLink("savingswidget://savings/a+b"),
        )
        assertEquals(
            SavingsDeepLink.Edit("적금-1"),
            parseSavingsDeepLink("savingswidget://savings/%EC%A0%81%EA%B8%88-1"),
        )
    }

    @Test fun deepLinkParserRejectsInvalidUris() {
        val invalid = listOf(
            null,
            "",
            "   ",
            "https://savings/abc",
            "savingswidget:add",
            "savingswidget://",
            "savingswidget://unknown",
            "savingswidget://add/",
            "savingswidget://add/extra",
            "savingswidget://portfolio/",
            "savingswidget://portfolio/extra",
            "savingswidget://savings",
            "savingswidget://savings/",
            "savingswidget://savings/a/b",
            "savingswidget://add?foo=1",
            "savingswidget://portfolio#top",
            "savingswidget://savings/abc?x=1",
            "savingswidget://savings/abc#frag",
            "savingswidget://user@add",
            "savingswidget://add:8080",
            "savingswidget://add:",
            "savingswidget://savings/%2",
            "savingswidget://savings/%ZZ",
            "savingswidget://savings/%FF",
            "savingswidget://savings/has space",
        )
        invalid.forEach { raw ->
            assertNull("Expected null for '$raw'", parseSavingsDeepLink(raw))
        }
    }

    @Test fun deepLinkResolutionDefersWhileLoadingAndIgnoresMissingId() {
        assertEquals(DeepLinkResolution.OpenAdd, resolveDeepLink(SavingsDeepLink.Add, null))
        assertEquals(DeepLinkResolution.OpenPortfolio, resolveDeepLink(SavingsDeepLink.Portfolio, null))
        assertEquals(DeepLinkResolution.Defer, resolveDeepLink(SavingsDeepLink.Edit("a"), null))
        assertEquals(DeepLinkResolution.OpenEdit("a"), resolveDeepLink(SavingsDeepLink.Edit("a"), listOf(savings)))
        assertEquals(DeepLinkResolution.Ignore, resolveDeepLink(SavingsDeepLink.Edit("missing"), listOf(savings)))
        assertEquals(DeepLinkResolution.Ignore, resolveDeepLink(SavingsDeepLink.Edit("a"), emptyList()))
    }

    @Test fun deepLinkIntentGuardSkipsHistoryReplays() {
        assertTrue(shouldHandleDeepLinkIntent(0))
        assertTrue(shouldHandleDeepLinkIntent(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        assertFalse(shouldHandleDeepLinkIntent(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertFalse(
            shouldHandleDeepLinkIntent(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            ),
        )
    }

    @Test fun initialRateInputPreservesThreeDecimalsAndBlanksNonPositiveOrNonFinite() {
        assertEquals("", initialRateInput(0.0))
        assertEquals("", initialRateInput(-0.0))
        assertEquals("", initialRateInput(-1.0))
        assertEquals("", initialRateInput(Double.NaN))
        assertEquals("", initialRateInput(Double.POSITIVE_INFINITY))
        assertEquals("", initialRateInput(Double.NEGATIVE_INFINITY))
        assertEquals("4", initialRateInput(4.0))
        assertEquals("3.5", initialRateInput(3.5))
        assertEquals("3.25", initialRateInput(3.25))
        assertEquals("3.125", initialRateInput(3.125))
    }

    @Test fun editArithmeticPreventsOverflowAndFallbacksBlankDeleteName() {
        assertEquals(300_000L, safeScheduledPrincipal(3, 100_000L))
        assertEquals(0L, safeScheduledPrincipal(0, 100_000L))
        assertNull(safeScheduledPrincipal(1200, MAX_INPUT_AMOUNT))
        assertNull(safeScheduledPrincipal(10, Long.MAX_VALUE / 2))
        assertNull(safeScheduledPrincipal(3, 0L))
        assertNull(safeScheduledPrincipal(-1, 100_000L))

        assertEquals(300L, projectedPrincipalAtMaturity(200L, 1, 100L))
        assertEquals(Long.MAX_VALUE, projectedPrincipalAtMaturity(Long.MAX_VALUE - 10L, 10, 1_000_000L))
        assertEquals(Long.MAX_VALUE, projectedPrincipalAtMaturity(0L, 1200, Long.MAX_VALUE / 2))

        val expectedEstimate = SavingsCalculator.estimateFinalAmount(100_000L, 4.0, 12)
        assertEquals(expectedEstimate, safeEstimateFinalAmount(100_000L, 4.0, 12))
        assertNull(safeEstimateFinalAmount(MAX_INPUT_AMOUNT, 4.0, 1200))
        assertNull(safeEstimateFinalAmount(Long.MAX_VALUE / 2, 4.0, 12))
        assertNull(safeEstimateFinalAmount(100_000L, Double.NaN, 12))
        assertNull(safeEstimateFinalAmount(100_000L, -1.0, 12))

        assertEquals("청년 적금", deletionDisplayName("청년 적금"))
        assertEquals("여행", deletionDisplayName("  여행  "))
        assertEquals("적금", deletionDisplayName(""))
        assertEquals("적금", deletionDisplayName("   "))
        assertEquals("적금", deletionDisplayName(null))
    }

    @Test fun upcomingDepositsReturnsAtMostThreeFutureDates() {
        val twelveMonth = Savings(
            id = "u1", name = "1년 적금",
            startDate = LocalDate.of(2026, 1, 31),
            maturityDate = LocalDate.of(2027, 1, 31),
            currentAmount = 100_000, currentAmountDate = LocalDate.of(2026, 1, 31),
            monthlyAmount = 100_000, finalAmount = 1_220_000, interestRate = 4.0,
        )
        assertEquals(
            listOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
            upcomingDeposits(twelveMonth, LocalDate.of(2026, 1, 1)),
        )
        assertEquals(
            listOf(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30)),
            upcomingDeposits(twelveMonth, LocalDate.of(2026, 1, 31)),
        )
        assertEquals(
            listOf(LocalDate.of(2026, 12, 31)),
            upcomingDeposits(twelveMonth, LocalDate.of(2026, 12, 1)),
        )
        assertTrue(upcomingDeposits(twelveMonth, LocalDate.of(2026, 12, 31)).isEmpty())
        assertTrue(upcomingDeposits(twelveMonth, LocalDate.of(2027, 1, 31)).isEmpty())
        assertTrue(upcomingDeposits(twelveMonth.copy(maturityDate = twelveMonth.startDate), LocalDate.of(2026, 1, 1)).isEmpty())
    }

    @Test fun milestonesProjectAchievementDatesAndHandleEdgeCases() {
        val plan = Savings(
            id = "m1", name = "연간 적금",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 100_000, currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 100_000, finalAmount = 1_220_000, interestRate = 4.0,
        )
        val day1 = LocalDate.of(2026, 1, 10)
        val milestones = buildMilestones(plan, SavingsCalculator.status(plan, day1), day1)
        assertEquals(listOf(25, 50, 75, 100), milestones.map { it.percent })
        assertEquals(listOf(false, false, false, false), milestones.map { it.reached })
        // 25%=305k(4회차 4/10), 50%=610k(7회차 7/10), 75%=915k(10회차 10/10), 만기=2027-01-10
        assertEquals(
            listOf(
                LocalDate.of(2026, 4, 10),
                LocalDate.of(2026, 7, 10),
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2027, 1, 10),
            ),
            milestones.map { it.targetDate },
        )

        val midDay = LocalDate.of(2026, 7, 10)
        val midMilestones = buildMilestones(plan, SavingsCalculator.status(plan, midDay), midDay)
        assertEquals(listOf(true, true, false, false), midMilestones.map { it.reached })
        assertEquals(LocalDate.of(2026, 10, 10), midMilestones[2].targetDate)

        val zeroMonthly = plan.copy(currentAmount = 0, monthlyAmount = 0)
        val zeroMonthlyMilestones = buildMilestones(zeroMonthly, SavingsCalculator.status(zeroMonthly, day1), day1)
        assertTrue(zeroMonthlyMilestones.all { it.targetDate == plan.maturityDate && !it.reached })

        val maturedDay = LocalDate.of(2027, 1, 10)
        val maturedMilestones = buildMilestones(plan, SavingsCalculator.status(plan, maturedDay), maturedDay)
        assertTrue(maturedMilestones.all { it.reached })

        val noTarget = plan.copy(finalAmount = 0)
        val noTargetMilestones = buildMilestones(noTarget, SavingsCalculator.status(noTarget, day1), day1)
        assertEquals(4, noTargetMilestones.size)
        assertTrue(noTargetMilestones.none { it.reached })
        assertEquals(LocalDate.of(2026, 3, 10), noTargetMilestones[0].targetDate)

        val hugePlan = plan.copy(currentAmount = 0, monthlyAmount = MAX_INPUT_AMOUNT / 12, finalAmount = MAX_INPUT_AMOUNT)
        val hugeMilestones = buildMilestones(hugePlan, SavingsCalculator.status(hugePlan, day1), day1)
        assertEquals(4, hugeMilestones.size)
        assertFalse(hugeMilestones[0].reached)

        assertEquals("4/10", formatInsightDate(LocalDate.of(2026, 4, 10), day1))
        assertEquals("27.1.10", formatInsightDate(LocalDate.of(2027, 1, 10), day1))
        assertEquals("00.1.10", formatInsightDate(LocalDate.of(2100, 1, 10), day1))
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
