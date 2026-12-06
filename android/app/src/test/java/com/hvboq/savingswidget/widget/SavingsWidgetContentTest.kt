package com.hvboq.savingswidget.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import com.hvboq.savingswidget.model.Savings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class SavingsWidgetContentTest {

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
    private val secondSavings = Savings(
        id = "home",
        name = "우리 집 마련",
        startDate = LocalDate.of(2026, 7, 1),
        maturityDate = LocalDate.of(2027, 7, 1),
        currentAmount = 3_000_000,
        currentAmountDate = LocalDate.of(2026, 12, 4),
        monthlyAmount = 500_000,
        finalAmount = 6_100_000,
        interestRate = 3.8,
    )
    private val maturedSavings = Savings(
        id = "trip",
        name = "여행 적금",
        startDate = LocalDate.of(2025, 11, 1),
        maturityDate = LocalDate.of(2026, 11, 1),
        currentAmount = 1_200_000,
        currentAmountDate = LocalDate.of(2026, 11, 1),
        monthlyAmount = 100_000,
        finalAmount = 1_225_000,
        interestRate = 4.0,
    )
    private val today = LocalDate.of(2026, 12, 4)

    @Test
    fun smallLayout_showsAmountProgressAndDday() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable { SavingsWidgetContent(savings, today) }

        onNode(hasTextEqualTo("청년 적금")).assertExists()
        onNode(hasTextEqualTo("현재 금액")).assertExists()
        onNode(hasTextEqualTo("11,000,000원")).assertExists()
        onNode(hasTextEqualTo("D-37")).assertExists()
        onNode(hasTextEqualTo("89%")).assertExists()
        onNode(hasTextEqualTo("11/12회")).assertExists()
        onNode(hasTextEqualTo("월 납입")).assertDoesNotExist()
    }

    @Test
    fun wideLayout_showsDetails() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(280.dp, 160.dp))
        provideComposable { SavingsWidgetContent(savings, today) }

        onNode(hasTextEqualTo("11,000,000원")).assertExists()
        onNode(hasTextEqualTo("12,300,000원")).assertExists()
        onNode(hasTextEqualTo("100만원")).assertExists()
        onNode(hasTextEqualTo("4.5%")).assertExists()
        onNode(hasTextEqualTo("다음 납입")).assertExists()
        onNode(hasTextEqualTo("12/10")).assertExists()
        onNode(hasTextEqualTo("예상 이자")).assertExists()
    }

    @Test
    fun rowLayout_showsCompactSummary() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(170.dp, 60.dp))
        provideComposable { SavingsWidgetContent(savings, today) }

        onNode(hasTextEqualTo("11,000,000원")).assertExists()
        onNode(hasTextEqualTo("89%")).assertExists()
        onNode(hasTextEqualTo("D-37")).assertExists()
        onNode(hasTextEqualTo("11/12회")).assertDoesNotExist()
    }

    @Test
    fun maturedSavings_showsFinalAmount() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable { SavingsWidgetContent(savings, LocalDate.of(2027, 1, 10)) }

        onNode(hasTextEqualTo("만기 금액")).assertExists()
        onNode(hasTextEqualTo("12,300,000원")).assertExists()
        onNode(hasTextEqualTo("D-Day")).assertExists()
        onNode(hasTextEqualTo("100%")).assertExists()
    }

    @Test
    fun noSavings_showsEmptyState() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable { SavingsWidgetContent(null, today) }

        onNode(hasText("등록된 적금이 없어요")).assertExists()
        onNode(hasTextEqualTo("탭해서 적금을 추가하세요")).assertExists()
    }

    @Test
    fun narrowRow_keepsTheAmountAndOmitsSideDetails() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(169.dp, 60.dp))
        provideComposable { SavingsWidgetContent(savings, today) }

        onNode(hasTextEqualTo("청년 적금")).assertExists()
        onNode(hasTextEqualTo("11,000,000원")).assertExists()
        onNode(hasTextEqualTo("89%")).assertDoesNotExist()
        onNode(hasTextEqualTo("D-37")).assertDoesNotExist()
    }

    @Test
    fun longestAmount_fitsNarrowRowAndStopsAtMaximumSize() {
        val text = "9,999,999,999,999원"
        // 숫자 13개, 쉼표 4개, 원 단위의 예상 폭은 총 10em이다.
        val size = fittedFontSize(text, 82.dp, max = 18f).value
        assertTrue(size in 7f..8.2f)
        assertEquals(18f, fittedFontSize(text, 220.dp, max = 18f).value, 0f)
        // 시스템 글꼴 확대(1.3x)에서도 실제 렌더 폭이 영역을 넘지 않도록 sp를 축소한다.
        val scaled = fittedFontSize("15,225,000원", 142.dp, max = 24f, fontScale = 1.3f).value
        assertTrue(scaled * 1.3f <= 21f)
    }

    @Test
    fun deepLinkStrings_formatSavingsAndPortfolioUris() {
        val encoder: (String) -> String = { URLEncoder.encode(it, StandardCharsets.UTF_8.name()).replace("+", "%20") }
        assertEquals("savingswidget://add", savingsDeepLinkString(null, encoder))
        assertEquals("savingswidget://savings/a-b", savingsDeepLinkString("a-b", encoder))
        assertEquals("savingswidget://savings/id%2F1%20%23", savingsDeepLinkString("id/1 #", encoder))
        assertEquals("savingswidget://add", portfolioDeepLinkString(isEmpty = true))
        assertEquals("savingswidget://portfolio", portfolioDeepLinkString(isEmpty = false))
    }

    @Test
    fun resolveWidgetSavings_matchesIdOrFallsBackToFirst() {
        val items = listOf(savings, secondSavings)
        assertEquals(secondSavings, resolveWidgetSavings("home", items))
        assertEquals(savings, resolveWidgetSavings("deleted", items))
        assertEquals(savings, resolveWidgetSavings(null, items))
        assertNull(resolveWidgetSavings("test", emptyList()))
    }

    @Test
    fun delayUntilNextMidnight_targetsOneMinuteAfterNextLocalDay() {
        val seoul = ZoneId.of("Asia/Seoul")
        val now = ZonedDateTime.of(2026, 12, 4, 23, 59, 0, 0, seoul)
        assertEquals(Duration.ofMinutes(2), MidnightRefreshWorker.delayUntilNextMidnight(now))

        val la = ZoneId.of("America/Los_Angeles")
        val springForward = ZonedDateTime.of(2026, 3, 8, 0, 0, 30, 0, la)
        assertEquals(Duration.ofHours(23).plusSeconds(30), MidnightRefreshWorker.delayUntilNextMidnight(springForward))
    }

    @Test
    fun portfolioSnapshot_computesMixedTotalsAndWeightedProgress() {
        val snapshot = WidgetPortfolioSnapshot(listOf(maturedSavings, savings, secondSavings), today)
        assertEquals(3, snapshot.totalCount)
        assertEquals(2, snapshot.activeCount)
        assertEquals(1, snapshot.maturedCount)
        assertEquals(15_225_000L, snapshot.totalDisplayAmount)
        assertEquals(19_625_000L, snapshot.totalFinalAmount)
        assertEquals(15_225_000.0 / 19_625_000.0, snapshot.progress, 1e-9)
        assertEquals(savings.maturityDate, snapshot.nextMaturity)
        assertEquals("D-37", snapshot.maturityBadgeText(today))
        assertEquals(listOf("test", "home", "trip"), snapshot.topSavings.map { it.savings.id })
    }

    @Test
    fun portfolioSnapshot_largeTotalsSaturateAfterComputingWeightedProgress() {
        val huge = savings.copy(
            monthlyAmount = 0,
            finalAmount = Long.MAX_VALUE,
            currentAmount = Long.MAX_VALUE / 2,
        )
        val snapshot = WidgetPortfolioSnapshot(listOf(huge, huge, huge), today)
        assertEquals(Long.MAX_VALUE, snapshot.totalDisplayAmount)
        assertEquals(Long.MAX_VALUE, snapshot.totalFinalAmount)
        assertEquals(0.5, snapshot.progress, 1e-9)

        val negative = huge.copy(currentAmount = Long.MIN_VALUE)
        assertEquals(Long.MIN_VALUE, WidgetPortfolioSnapshot(listOf(negative, negative), today).totalDisplayAmount)
    }

    @Test
    fun portfolioSnapshot_rankingCapsAtFiveAndPreservesOrderForTies() {
        val balances = listOf(2L, 6L, 2L, 4L, 1L, 3L, 0L)
        val items = balances.mapIndexed { index, balance ->
            savings.copy(id = index.toString(), currentAmount = balance)
        }
        val snapshot = WidgetPortfolioSnapshot(items, today)
        assertEquals(7, snapshot.totalCount)
        assertEquals(listOf("1", "3", "5", "0", "2"), snapshot.topSavings.map { it.savings.id })
    }

    @Test
    fun portfolioSmallLayout_showsSummaryAndActiveMaturedCounts() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(170.dp, 170.dp))
        provideComposable {
            SavingsPortfolioWidgetContent(listOf(savings, secondSavings, maturedSavings), today)
        }

        onNode(hasTextEqualTo("전체 적금 3개")).assertExists()
        onNode(hasTextEqualTo("D-37")).assertExists()
        onNode(hasTextEqualTo("총 현재 예상 금액")).assertExists()
        onNode(hasTextEqualTo("15,225,000원")).assertExists()
        onNode(hasTextEqualTo("77%")).assertExists()
        onNode(hasTextEqualTo("진행 2 · 만기 1")).assertExists()
        onNode(hasTextEqualTo("보유 금액순")).assertDoesNotExist()
    }

    @Test
    fun portfolioSmallLayout_allMaturedShowsAllMaturedBadge() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(170.dp, 170.dp))
        provideComposable {
            SavingsPortfolioWidgetContent(listOf(maturedSavings), today)
        }

        onNode(hasTextEqualTo("전체 적금 1개")).assertExists()
        onNode(hasTextEqualTo("모두 만기")).assertExists()
        onNode(hasTextEqualTo("1,225,000원")).assertExists()
        onNode(hasTextEqualTo("100%")).assertExists()
        onNode(hasTextEqualTo("진행 0 · 만기 1")).assertExists()
    }

    @Test
    fun portfolioWideLayout_showsTopThreeInInsetPanel() = runGlanceAppWidgetUnitTest {
        val fourth = savings.copy(id = "fourth", name = "비상금", currentAmount = 100_000, finalAmount = 1_000_000)
        setAppWidgetSize(DpSize(340.dp, 170.dp))
        provideComposable {
            SavingsPortfolioWidgetContent(listOf(fourth, maturedSavings, secondSavings, savings), today)
        }

        onNode(hasTextEqualTo("전체 적금 4개")).assertExists()
        onNode(hasTextEqualTo("보유 금액순")).assertExists()
        onNode(hasTextEqualTo("청년 적금")).assertExists()
        onNode(hasTextEqualTo("우리 집 마련")).assertExists()
        onNode(hasTextEqualTo("여행 적금")).assertExists()
        onNode(hasTextEqualTo("비상금")).assertDoesNotExist()
    }

    @Test
    fun portfolioRowLayout_showsCompactSummary() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(240.dp, 70.dp))
        provideComposable {
            SavingsPortfolioWidgetContent(listOf(savings, secondSavings, maturedSavings), today)
        }

        onNode(hasTextEqualTo("전체 적금 3개")).assertExists()
        onNode(hasTextEqualTo("15,225,000원")).assertExists()
        onNode(hasTextEqualTo("77%")).assertExists()
        onNode(hasTextEqualTo("D-37")).assertExists()
    }

    @Test
    fun portfolioNarrowRow_omitsSideDetails() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 60.dp))
        provideComposable {
            SavingsPortfolioWidgetContent(listOf(savings, secondSavings, maturedSavings), today)
        }

        onNode(hasTextEqualTo("전체 적금 3개")).assertExists()
        onNode(hasTextEqualTo("15,225,000원")).assertExists()
        onNode(hasTextEqualTo("77%")).assertDoesNotExist()
        onNode(hasTextEqualTo("D-37")).assertDoesNotExist()
    }

    @Test
    fun portfolioEmptyLayout_showsEmptyState() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(170.dp, 170.dp))
        provideComposable {
            SavingsPortfolioWidgetContent(emptyList(), today)
        }

        onNode(hasText("등록된 적금이 없어요")).assertExists()
        onNode(hasTextEqualTo("탭해서 적금을 추가하세요")).assertExists()
    }

    @Test
    fun widgetSp_handlesNonFiniteAndBoundaryInputsSafely() {
        val edgeScales = listOf(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            0f,
            -2f,
            1.3f,
            20f,
        )
        for (scale in edgeScales) {
            val sp = widgetSp(11f, fontScale = scale).value
            assertTrue("scale=$scale -> $sp", sp.isFinite() && sp >= 1f)
        }
        assertEquals(11f, widgetSp(11f, fontScale = Float.NaN).value, 0f)
        assertEquals(11f, widgetSp(11f, fontScale = Float.POSITIVE_INFINITY).value, 0f)
        assertEquals(11f, widgetSp(11f, fontScale = Float.NEGATIVE_INFINITY).value, 0f)
        assertEquals(11f, widgetSp(11f, fontScale = 0f).value, 0f)
        assertEquals(11f, widgetSp(11f, fontScale = -2f).value, 0f)
        assertEquals(11f * (1.05f / 1.3f), widgetSp(11f, fontScale = 1.3f).value, 1e-4f)

        for (badBase in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0f, -5f)) {
            val sp = widgetSp(badBase, fontScale = 1.3f, maxEffectiveScale = badBase).value
            assertTrue("base=$badBase -> $sp", sp.isFinite() && sp >= 1f)
        }
    }

    @Test
    fun fittedFontSize_handlesNonFiniteReversedRangeAndInvalidWidthsSafely() {
        val edgeScales = listOf(
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY,
            0f,
            -2f,
            1.3f,
            12f, // fontScale > max (11.5f)
        )
        for (scale in edgeScales) {
            val normal = fittedFontSize("12,300,000원", 140.dp, max = 11.5f, fontScale = scale).value
            assertTrue("normal scale=$scale -> $normal", normal.isFinite() && normal >= 1f)
            val empty = fittedFontSize("", 140.dp, max = 11.5f, fontScale = scale).value
            assertTrue("empty scale=$scale -> $empty", empty.isFinite() && empty >= 1f)
        }
        // fontScale > max 시 범위 역전 없이 1f.sp로 안전하게 클램핑된다.
        assertEquals(1f, fittedFontSize("12,300,000원", 140.dp, max = 11.5f, fontScale = 12f).value, 0f)
        assertEquals(1f, fittedFontSize("", 140.dp, max = 11.5f, fontScale = 12f).value, 0f)

        val badWidths = listOf(
            Dp(Float.NaN),
            Dp(Float.POSITIVE_INFINITY),
            Dp(Float.NEGATIVE_INFINITY),
            0.dp,
            (-10).dp,
        )
        for (width in badWidths) {
            val sp = fittedFontSize("12,300,000원", width, max = 18f, fontScale = 1.3f).value
            assertEquals("width=$width", 1f, sp, 0f)
        }

        for (badMax in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0f, -4f)) {
            val sp = fittedFontSize("12,300,000원", 140.dp, max = badMax, fontScale = 1.3f).value
            assertEquals("max=$badMax", 1f, sp, 0f)
        }
    }

    @Test
    fun progressBar_clampsOutOfRangeValuesSafely() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable {
            SavingsWidgetTheme {
                WidgetProgressBar(progress = -0.5, width = 120.dp)
                WidgetProgressBar(progress = 1.8, width = 120.dp)
            }
        }

        onNode(hasContentDescriptionEqualTo("진행률 0%")).assertExists()
        onNode(hasContentDescriptionEqualTo("진행률 100%")).assertExists()
    }

    @Test
    fun progressBar_clampsNonFiniteValuesToZeroPercent() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable {
            SavingsWidgetTheme {
                WidgetProgressBar(progress = Double.NaN, width = 120.dp)
                WidgetProgressBar(progress = Double.POSITIVE_INFINITY, width = Dp(Float.NaN))
                WidgetProgressBar(progress = Double.NEGATIVE_INFINITY, width = Dp(Float.POSITIVE_INFINITY))
            }
        }

        onAllNodes(hasContentDescriptionEqualTo("진행률 0%")).assertCountEquals(3)
    }
}
