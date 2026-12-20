package com.hvboq.savingswidget.ui

import android.content.Intent
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange
import com.hvboq.savingswidget.model.FreeDepositMode
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import com.hvboq.savingswidget.model.SavingsType
import com.hvboq.savingswidget.model.TaxType
import com.hvboq.savingswidget.shouldHandleDeepLinkIntent
import com.hvboq.savingswidget.widget.WidgetPortfolioSnapshot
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

    @Test fun youthInterestMatchesEditListAndPortfolioWidget() {
        val day = LocalDate.of(2026, 12, 4)
        val youth = savings.copy(
            type = SavingsType.YOUTH_POLICY, startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10), currentAmountDate = day,
            currentAmount = 11_000_000, monthlyAmount = 1_000_000,
            monthlyBenefit = 30_000, finalAmount = 12_660_000,
        )
        val status = SavingsCalculator.status(youth, day)
        assertEquals(12_000_000L, status.principalAtMaturity)
        assertEquals(360_000L, status.totalBenefit)
        assertEquals(300_000L, status.expectedInterest)
        assertEquals(status.expectedInterest, SavingsPortfolio(listOf(youth), day).interest)
        assertEquals(status.expectedInterest, WidgetPortfolioSnapshot(listOf(youth), day).totalExpectedInterest)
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

    @Test fun deepLinkParserRejectsOversizedAndControlCharacterUris() {
        assertEquals(
            SavingsDeepLink.Edit("a".repeat(MAX_SAVINGS_ID_LENGTH)),
            parseSavingsDeepLink("savingswidget://savings/" + "a".repeat(MAX_SAVINGS_ID_LENGTH)),
        )
        assertNull(parseSavingsDeepLink("savingswidget://savings/" + "a".repeat(MAX_SAVINGS_ID_LENGTH + 1)))
        assertNull(parseSavingsDeepLink("savingswidget://savings/" + "a".repeat(MAX_DEEP_LINK_URI_LENGTH)))
        listOf("id%0A1", "id%001", "id%7F1").forEach { raw ->
            assertNull("Expected null for '$raw'", parseSavingsDeepLink("savingswidget://savings/$raw"))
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
        assertTrue(shouldHandleDeepLinkIntent(0, Intent.ACTION_VIEW))
        assertFalse(shouldHandleDeepLinkIntent(0, Intent.ACTION_MAIN))
        assertFalse(shouldHandleDeepLinkIntent(0, null))
        assertTrue(shouldHandleDeepLinkIntent(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        assertFalse(shouldHandleDeepLinkIntent(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        assertFalse(
            shouldHandleDeepLinkIntent(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            ),
        )
    }

    @Test fun deepLinkParserRejectsBidiAndLoneSurrogatesAndUtf8Overflow() {
        listOf(
            "savingswidget://savings/id\u202E1",
            "savingswidget://savings/id%E2%80%AE1",
            "savingswidget://savings/id\uD8001",
            "savingswidget://savings/" + "가".repeat(43), // 129 UTF-8 bytes
        ).forEach { raw ->
            assertNull("Expected null for '$raw'", parseSavingsDeepLink(raw))
        }
        assertEquals(
            SavingsDeepLink.Edit("가".repeat(42)), // 126 UTF-8 bytes
            parseSavingsDeepLink("savingswidget://savings/" + "가".repeat(42)),
        )
        assertEquals("청년적금", deletionDisplayName("  청년\u202E적금\u0000  "))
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
        assertEquals("", initialRateInput(0.0004))
        assertEquals("0.001", initialRateInput(0.0005))
    }

    @Test fun editArithmeticPreventsOverflowAndFallbacksBlankDeleteName() {
        assertEquals(300_000L, safeScheduledPrincipal(3, 100_000L))
        assertEquals(0L, safeScheduledPrincipal(0, 100_000L))
        assertNull(safeScheduledPrincipal(1200, MAX_INPUT_AMOUNT))
        assertNull(safeScheduledPrincipal(10, Long.MAX_VALUE / 2))
        assertNull(safeScheduledPrincipal(3, 0L))
        assertNull(safeScheduledPrincipal(-1, 100_000L))

        assertEquals(300L, SavingsCalculator.projectedPrincipalAtMaturity(200L, 1, 100L))
        assertEquals(Long.MAX_VALUE, SavingsCalculator.projectedPrincipalAtMaturity(Long.MAX_VALUE - 10L, 10, 1_000_000L))
        assertEquals(Long.MAX_VALUE, SavingsCalculator.projectedPrincipalAtMaturity(0L, 1200, Long.MAX_VALUE / 2))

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

    @Test fun rateInputRejectsNonAsciiDigitsAndAllowsBackspaceFromOversizedValue() {
        val state = TextFieldState()
        state.edit {
            append("3,125")
            with(rateInput) { transformInput() }
        }
        assertEquals("3.125", state.text.toString())

        state.edit {
            replace(0, length, "١٢.٣")
            with(rateInput) { transformInput() }
        }
        assertEquals("3.125", state.text.toString())

        val oversized = TextFieldState(initialText = "12345")
        oversized.edit {
            append("9")
            with(rateInput) { transformInput() }
        }
        assertEquals("12345", oversized.text.toString())
        oversized.edit {
            delete(4, 5)
            with(rateInput) { transformInput() }
        }
        assertEquals("1234", oversized.text.toString())

        val negSmall = TextFieldState("-100")
        negSmall.edit {
            with(groupedAmount) { transformOutput() }
            assertEquals("-100", asCharSequence().toString())
            revertAllChanges()
        }
        val negGrouped = TextFieldState("-1234")
        negGrouped.edit {
            with(groupedAmount) { transformOutput() }
            assertEquals("-1,234", asCharSequence().toString())
            revertAllChanges()
        }
    }

    @Test fun deepLinkParserEnforcesUtf8ByteLimitForMultibyteIds() {
        val maxMultibyte = "가".repeat(42) // 126 UTF-8 bytes
        val overMultibyte = "가".repeat(43) // 129 UTF-8 bytes (43 UTF-16 chars)
        assertEquals(SavingsDeepLink.Edit(maxMultibyte), parseSavingsDeepLink("savingswidget://savings/$maxMultibyte"))
        assertNull(parseSavingsDeepLink("savingswidget://savings/$overMultibyte"))
    }

    @Test fun maturitySoonSortHandlesExtremeNegativeDaysWithoutOverflow() {
        val recentMatured = SavingsEntry(
            savings.copy(id = "recent", name = "최근만기"),
            SavingsStatus(
                estimatedPrincipal = 300L,
                displayAmount = 330L,
                progress = 1.0,
                paidCount = 3,
                totalCount = 3,
                daysToMaturity = 0L,
                nextDepositDate = null,
                isMatured = true,
                expectedInterest = 30L,
            ),
        )
        val extremeMatured = SavingsEntry(
            savings.copy(id = "min-days", name = "극단만기"),
            recentMatured.status.copy(daysToMaturity = Long.MIN_VALUE),
        )
        val sorted = SavingsSort.MaturitySoon.sort(listOf(extremeMatured, recentMatured))
        assertEquals(listOf("recent", "min-days"), sorted.map { it.savings.id })
    }

    @Test fun safeRebasedPrincipalHandlesDepositAccrualAndRejectsLongOverflow() {
        val base = savings.copy(
            startDate = LocalDate.of(2026, 1, 31),
            maturityDate = LocalDate.of(2027, 1, 31),
            currentAmount = 100_000L,
            currentAmountDate = LocalDate.of(2026, 1, 31),
            monthlyAmount = 100_000L,
        )
        assertEquals(200_000L, safeRebasedPrincipal(base, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)))
        assertEquals(
            Long.MAX_VALUE - 100L,
            safeRebasedPrincipal(
                base.copy(currentAmount = Long.MAX_VALUE - 500L, monthlyAmount = 400L),
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
            ),
        )
        assertNull(
            safeRebasedPrincipal(
                base.copy(currentAmount = Long.MAX_VALUE - 100L, monthlyAmount = 200L),
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
            ),
        )
        assertNull(safeRebasedPrincipal(base.copy(currentAmount = -1L), LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28)))
        assertNull(
            safeRebasedPrincipal(
                base.copy(maturityDate = base.startDate),
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
            ),
        )
    }

    @Test fun safeExpectedInterestClampsOverflowAndNegativeDifferences() {
        assertEquals(Long.MAX_VALUE, SavingsCalculator.expectedInterest(1L, Long.MIN_VALUE))
        assertEquals(Long.MAX_VALUE, SavingsCalculator.expectedInterest(Long.MAX_VALUE, Long.MIN_VALUE))
        assertEquals(Long.MAX_VALUE, SavingsCalculator.expectedInterest(0L, Long.MIN_VALUE))
        assertEquals(0L, SavingsCalculator.expectedInterest(100L, 100L))
        assertEquals(0L, SavingsCalculator.expectedInterest(50L, 100L))
        assertEquals(0L, SavingsCalculator.expectedInterest(-5L, -1L))
        assertEquals(300_000L, SavingsCalculator.expectedInterest(12_300_000L, 12_000_000L))
        assertEquals(300_000L, SavingsCalculator.expectedInterest(12_660_000L, 12_000_000L, 360_000L))
        assertEquals(0L, SavingsCalculator.expectedInterest(12_360_000L, 12_000_000L, 360_000L))
        assertEquals(0L, SavingsCalculator.expectedInterest(12_300_000L, 12_000_000L, 360_000L))
        assertEquals(Long.MAX_VALUE - 1L, SavingsCalculator.expectedInterest(Long.MAX_VALUE, 1L))
    }

    @Test fun deepLinkPreservesNonBmpUnicodeAndRejectsNewlineRate() {
        assertEquals(SavingsDeepLink.Edit("💰-1"), parseSavingsDeepLink("savingswidget://savings/💰-1"))
        assertEquals(
            SavingsDeepLink.Edit("💰 적금/1"),
            parseSavingsDeepLink("savingswidget://savings/💰%20적금%2F1"),
        )
        assertNull(parseSavingsDeepLink("savingswidget://savings/💰%2"))
        assertNull(parseSavingsDeepLink("savingswidget://savings/\uD83D"))
        assertFalse(isAllowedRateEdit("4.5", "4.5\n"))
        assertFalse(isAllowedRateEdit("", "4.5\n"))
        assertTrue(isAllowedRateEdit("4", "4.5"))
    }

    @Test fun canSave_andNormalizedForSave_followFiveTypesAndTaxSkipRules() {
        // 정기적금: 과세 스킵 시 월 납입액으로 자동 원금 채움 허용 (한도 초과 시 차단)
        val regularSkip = savings.copy(finalAmount = 0L, monthlyAmount = 100_000L, taxType = TaxType.SKIPPED)
        assertTrue(regularSkip.canSave())
        assertEquals(300_000L, regularSkip.normalizedForSave().finalAmount)
        assertFalse(regularSkip.copy(monthlyAmount = 0L).canSave())
        assertFalse(regularSkip.copy(monthlyAmount = MAX_INPUT_AMOUNT).canSave())

        // 청년·정책적금: 과세 스킵 시 월 납입액 + 정부기여금 합산
        val youthSkip = savings.copy(
            type = SavingsType.YOUTH_POLICY,
            taxType = TaxType.SKIPPED,
            monthlyAmount = 500_000L,
            monthlyBenefit = 30_000L,
            finalAmount = 0L,
        )
        assertTrue(youthSkip.canSave())
        assertEquals(1_590_000L, youthSkip.normalizedForSave().finalAmount)

        // 정기예금: 원금 또는 만기 금액 중 하나만 있어도 저장 가능, 저장 시 월 납입액/기여금 0, 만기 금액 미입력 시 원금으로 채움
        val depositOnlyPrincipal = savings.copy(
            type = SavingsType.FIXED_DEPOSIT,
            currentAmount = 10_000_000L,
            monthlyAmount = 500_000L,
            monthlyBenefit = 10_000L,
            finalAmount = 0L,
        )
        assertTrue(depositOnlyPrincipal.canSave())
        val normalizedDeposit = depositOnlyPrincipal.normalizedForSave()
        assertEquals(0L, normalizedDeposit.monthlyAmount)
        assertEquals(0L, normalizedDeposit.monthlyBenefit)
        assertEquals(10_000_000L, normalizedDeposit.finalAmount)
        assertFalse(depositOnlyPrincipal.copy(currentAmount = 0L, finalAmount = 0L).canSave())

        // 자유적금: 만기 금액 0 스킵 허용, 직접 입력 모드 시 월 납입액 0 정규화
        val freeDirect = savings.copy(
            type = SavingsType.FREE_INSTALLMENT,
            freeDepositMode = FreeDepositMode.DIRECT,
            monthlyAmount = 200_000L,
            finalAmount = 0L,
        )
        assertTrue(freeDirect.canSave())
        assertEquals(0L, freeDirect.normalizedForSave().monthlyAmount)

        // 주택청약 무기한: 시작일==만기일이어도 저장 허용, 목표·월 납입 0 허용
        val openHousing = savings.copy(
            type = SavingsType.HOUSING_SUBSCRIPTION,
            hasMaturity = false,
            maturityDate = start,
            monthlyAmount = 0L,
            finalAmount = 0L,
        )
        assertTrue(openHousing.canSave())
    }

    @Test fun presets_applyExpectedTemplatesAndPreserveExistingDepositPrincipal() {
        val blank = Savings(
            id = "preset-test",
            name = "",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 0L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 0L,
            finalAmount = 0L,
            interestRate = 0.0,
        )
        val youthFuture = SavingsPreset.YOUTH_FUTURE.applyTo(blank)
        assertEquals(SavingsType.YOUTH_POLICY, youthFuture.type)
        assertEquals(LocalDate.of(2029, 1, 10), youthFuture.maturityDate)
        assertEquals(500_000L, youthFuture.monthlyAmount)
        assertEquals(30_000L, youthFuture.monthlyBenefit)
        assertEquals(TaxType.TAX_EXEMPT, youthFuture.taxType)

        val housing = SavingsPreset.HOUSING.applyTo(blank)
        assertEquals("주택청약종합저축", housing.name)
        assertTrue(housing.isOpenEnded)
        assertEquals(100_000L, housing.monthlyAmount)
        assertEquals(6_000_000L, housing.finalAmount)
        assertEquals(TaxType.SKIPPED, housing.taxType)

        val depositBlank = SavingsPreset.FIXED_DEPOSIT_1Y.applyTo(blank)
        assertEquals(SavingsType.FIXED_DEPOSIT, depositBlank.type)
        assertEquals(10_000_000L, depositBlank.currentAmount)
        assertEquals(10_296_100L, depositBlank.finalAmount)
        assertEquals(3.5, depositBlank.interestRate, 0.0)

        val depositWithExisting = SavingsPreset.FIXED_DEPOSIT_1Y.applyTo(blank.copy(currentAmount = 20_000_000L))
        assertEquals(20_000_000L, depositWithExisting.currentAmount)
    }

    @Test fun freeDepositMode_andOpenEndedHousing_controlRebaseAndUpcomingDeposits() {
        val baseDate = LocalDate.of(2026, 1, 10)
        val laterDate = LocalDate.of(2026, 4, 10)

        val directFree = savings.copy(
            startDate = baseDate,
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 500_000L,
            currentAmountDate = baseDate,
            monthlyAmount = 200_000L,
            type = SavingsType.FREE_INSTALLMENT,
            freeDepositMode = FreeDepositMode.DIRECT,
        )
        assertEquals(500_000L, safeRebasedPrincipal(directFree, baseDate, laterDate))
        assertTrue(upcomingDeposits(directFree, baseDate).isEmpty())

        val scheduledFree = directFree.copy(freeDepositMode = FreeDepositMode.SCHEDULED)
        assertEquals(1_100_000L, safeRebasedPrincipal(scheduledFree, baseDate, laterDate))
        assertEquals(
            listOf(LocalDate.of(2026, 2, 10), LocalDate.of(2026, 3, 10), LocalDate.of(2026, 4, 10)),
            upcomingDeposits(scheduledFree, baseDate),
        )

        val openHousing = directFree.copy(
            type = SavingsType.HOUSING_SUBSCRIPTION,
            hasMaturity = false,
            monthlyAmount = 100_000L,
        )
        assertEquals(800_000L, safeRebasedPrincipal(openHousing, baseDate, laterDate))
        assertEquals(
            listOf(LocalDate.of(2026, 5, 10), LocalDate.of(2026, 6, 10), LocalDate.of(2026, 7, 10)),
            upcomingDeposits(openHousing, laterDate),
        )
        assertTrue(upcomingDeposits(openHousing.copy(monthlyAmount = 0L), laterDate).isEmpty())
    }

    @Test fun milestones_coverFixedDepositDirectFreeAndOpenEndedHousing() {
        val dStart = LocalDate.of(2026, 1, 10)
        val dEnd = LocalDate.of(2027, 1, 10)
        val dMid = LocalDate.of(2026, 7, 15) // > 50% elapsed

        val deposit = savings.copy(
            startDate = dStart,
            maturityDate = dEnd,
            currentAmount = 10_000_000L,
            currentAmountDate = dStart,
            monthlyAmount = 0L,
            finalAmount = 10_296_100L,
            type = SavingsType.FIXED_DEPOSIT,
        )
        val depositMilestones = buildMilestones(deposit, SavingsCalculator.status(deposit, dMid), dMid)
        assertEquals(listOf(true, true, false, false), depositMilestones.map { it.reached })
        assertEquals(dEnd, depositMilestones.last().targetDate)

        val directFreeWithGoal = deposit.copy(
            type = SavingsType.FREE_INSTALLMENT,
            freeDepositMode = FreeDepositMode.DIRECT,
            currentAmount = 3_000_000L,
            finalAmount = 5_000_000L,
        )
        val freeMilestones = buildMilestones(
            directFreeWithGoal,
            SavingsCalculator.status(directFreeWithGoal, dMid),
            dMid,
        )
        assertEquals(listOf(true, true, false, false), freeMilestones.map { it.reached })

        val openNoGoal = deposit.copy(
            type = SavingsType.HOUSING_SUBSCRIPTION,
            hasMaturity = false,
            monthlyAmount = 100_000L,
            finalAmount = 0L,
        )
        assertTrue(buildMilestones(openNoGoal, SavingsCalculator.status(openNoGoal, dStart), dStart).isEmpty())

        val openWithGoal = openNoGoal.copy(currentAmount = 100_000L, finalAmount = 1_000_000L)
        val openMilestones = buildMilestones(openWithGoal, SavingsCalculator.status(openWithGoal, dStart), dStart)
        assertEquals(listOf(25, 50, 75, 100), openMilestones.map { it.percent })
        assertEquals("목표", openMilestones.last().label)
        assertEquals(LocalDate.of(2026, 10, 10), openMilestones.last().targetDate)
    }

    @Test fun portfolioSortingAndNearestMaturity_handleOpenEndedHousing() {
        val activeShort = savings.copy(id = "short", maturityDate = today.plusDays(10))
        val openHousing = savings.copy(
            id = "open",
            type = SavingsType.HOUSING_SUBSCRIPTION,
            hasMaturity = false,
            maturityDate = today.plusDays(1), // 무기한이므로 만기 정렬·가까운 만기에서 제외
            monthlyAmount = 100_000L,
        )
        val matured = savings.copy(id = "done", maturityDate = today.minusDays(5))
        val portfolio = SavingsPortfolio(listOf(matured, openHousing, activeShort), today)

        assertEquals(10L, portfolio.nearestMaturity)
        assertEquals(
            listOf("short", "open", "done"),
            portfolio.visibleEntries(SavingsFilter.All, SavingsSort.MaturitySoon).map { it.savings.id },
        )
        assertNull(SavingsPortfolio(listOf(openHousing), today).nearestMaturity)
    }

    @Test fun deepLinkParserRejectsQueryParamsBidiAndInvalidEncodingBoundaries() {
        val multibyteOver512Bytes = "savingswidget://savings/" + "가".repeat(170) // 24 + 510 = 534 UTF-8 bytes (< 512 chars)
        val invalid = listOf(
            "savingswidget://add?",
            "savingswidget://add#",
            "savingswidget://portfolio?",
            "savingswidget://portfolio#",
            "savingswidget://savings/abc?",
            "savingswidget://savings/abc?a=1&b=2&c=3",
            "savingswidget://savings/abc#",
            multibyteOver512Bytes,
            "savingswidget://savings/%C0%AF",
            "savingswidget://savings/%ED%A0%80",
            "savingswidget://savings/id%E2%80%AE1",
            "savingswidget://savings/id%E2%81%A61",
            "savingswidget://savings/id%D8%9C1",
            "savingswidget://savings/id%E2%80%8E1",
            "savingswidget://savings/id%E2%80%8F1",
            "savingswidget://savings/id%C2%851",
            "savingswidget://savings/id\u202E1",
        )
        invalid.forEach { raw ->
            assertNull("Expected null for '$raw'", parseSavingsDeepLink(raw))
        }
        assertEquals("청년 적금", deletionDisplayName(" \u202E청년\u2066 적금\u200F\u061C\n "))
        assertEquals("적금", deletionDisplayName("\u202E\u2066\u200F\u061C\u0000\u0085"))
    }

    @Test fun moveStartHandlesExtremeDatesWithoutOverflow() {
        val baseStart = LocalDate.of(2025, 1, 10)
        val baseMaturity = LocalDate.of(2026, 1, 10)
        assertEquals(LocalDate.MAX, moveStart(baseStart, baseMaturity, LocalDate.MAX))
        assertEquals(LocalDate.MAX, moveStart(baseStart, baseMaturity, LocalDate.of(LocalDate.MAX.year, 6, 1)))

        val customMaturity = LocalDate.of(2026, 1, 9)
        assertEquals(customMaturity, moveStart(baseStart, customMaturity, LocalDate.MAX))
    }

    @Test fun unicodeWhitespaceNameFallsBackInDeletionAndPreset() {
        assertEquals("적금", deletionDisplayName("\u3000\u00A0"))
        assertEquals("적금", deletionDisplayName("\u3000\u202E\u00A0"))

        val appliedBlank = SavingsPreset.HOUSING.applyTo(savings.copy(name = "\u3000\u00A0"))
        assertEquals("주택청약종합저축", appliedBlank.name)

        val appliedDefaultWithBidi = SavingsPreset.HOUSING.applyTo(savings.copy(name = "\u3000\u202E적금\u00A0"))
        assertEquals("주택청약종합저축", appliedDefaultWithBidi.name)
    }
}
