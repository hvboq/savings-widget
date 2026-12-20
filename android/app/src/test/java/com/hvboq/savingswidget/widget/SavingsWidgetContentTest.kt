package com.hvboq.savingswidget.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import com.hvboq.savingswidget.model.FreeDepositMode
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsType
import com.hvboq.savingswidget.model.TaxType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun widgetConfig_waitsForSavedSelectionBeforeShowingItems() {
        val items = listOf(savings, secondSavings)
        assertNull(widgetConfigItems(items, initialSelectionLoaded = false))
        assertNull(widgetConfigItems(emptyList(), initialSelectionLoaded = false))
        val loadedItems = widgetConfigItems(items, initialSelectionLoaded = true)!!
        assertEquals(secondSavings, resolveWidgetSavings("home", loadedItems))
        assertEquals(savings, resolveWidgetSavings("deleted", loadedItems))
        assertEquals(emptyList<Savings>(), widgetConfigItems(emptyList(), initialSelectionLoaded = true))
        assertNull(widgetConfigItems(null, initialSelectionLoaded = true))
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

    @Test
    fun blankNamesAndEmptyIds_fallbackToDefaultLabelAndAddDeepLink() = runGlanceAppWidgetUnitTest {
        assertEquals("savingswidget://add", savingsDeepLinkString(""))
        val blankPortfolioRecord = PortfolioSavingsRecord(savings.copy(name = " \t\n "), SavingsCalculator.status(savings, today))
        assertEquals("내 적금", blankPortfolioRecord.name)

        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable { SavingsWidgetContent(savings.copy(name = "  \n "), today) }

        onNode(hasTextEqualTo("내 적금")).assertExists()
    }

    @Test
    fun fixedDeposit_smallWideAndRow_showRemainingPeriodAndDepositPrincipal() {
        val deposit = Savings(
            id = "dep-widget",
            name = "정기예금 1년",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 10_000_000L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 0L,
            finalAmount = 10_296_100L,
            interestRate = 3.5,
            type = SavingsType.FIXED_DEPOSIT,
        )
        val checkDate = LocalDate.of(2026, 12, 4) // 1개월 6일 남음, D-37

        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(160.dp, 160.dp))
            provideComposable { SavingsWidgetContent(deposit, checkDate) }
            onNode(hasTextEqualTo("예치 원금")).assertExists()
            onNode(hasTextEqualTo("10,000,000원")).assertExists()
            onNode(hasTextEqualTo("1개월 6일 남음")).assertExists()
            onNode(hasTextEqualTo("D-37")).assertExists()
        }

        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(300.dp, 160.dp))
            provideComposable { SavingsWidgetContent(deposit, checkDate) }
            onNode(hasTextEqualTo("남은 기간")).assertExists()
            onNode(hasTextEqualTo("1개월 6일")).assertExists()
            onNode(hasTextEqualTo("2027.01.10")).assertExists()
        }

        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(220.dp, 60.dp))
            provideComposable { SavingsWidgetContent(deposit, checkDate) }
            onNode(hasTextEqualTo("1개월 6일")).assertExists()
            onNode(hasTextEqualTo("D-37")).assertExists()
        }
    }

    @Test
    fun fixedDeposit_matured_showsCompletedAndFinalAmount() {
        val deposit = Savings(
            id = "dep-matured",
            name = "정기예금 만기",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 10_000_000L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 0L,
            finalAmount = 10_296_100L,
            interestRate = 3.5,
            type = SavingsType.FIXED_DEPOSIT,
        )
        // 만기일 당일은 "오늘 만기", 다음 날부터 "만기 완료"
        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(160.dp, 160.dp))
            provideComposable { SavingsWidgetContent(deposit, LocalDate.of(2027, 1, 10)) }
            onNode(hasTextEqualTo("만기 금액")).assertExists()
            onNode(hasTextEqualTo("10,296,100원")).assertExists()
            onNode(hasTextEqualTo("오늘 만기")).assertExists()
        }
        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(160.dp, 160.dp))
            provideComposable { SavingsWidgetContent(deposit, LocalDate.of(2027, 1, 11)) }
            onNode(hasTextEqualTo("10,296,100원")).assertExists()
            onNode(hasTextEqualTo("만기 완료")).assertExists()
        }
        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(220.dp, 60.dp))
            provideComposable { SavingsWidgetContent(deposit, LocalDate.of(2027, 1, 11)) }
            onNode(hasTextEqualTo("만기 완료")).assertExists()
            onNode(hasTextEqualTo("만기")).assertExists()
        }
    }

    @Test
    fun openEndedHousing_smallWideAndRow_showInstallmentBadgeAndNoMaturity() {
        val housing = Savings(
            id = "house-widget",
            name = "주택청약종합저축",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 100_000L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 100_000L,
            finalAmount = 0L,
            interestRate = 2.8,
            type = SavingsType.HOUSING_SUBSCRIPTION,
            hasMaturity = false,
            taxType = TaxType.SKIPPED,
        )
        val checkDate = LocalDate.of(2026, 4, 10) // 4회차

        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(160.dp, 160.dp))
            provideComposable { SavingsWidgetContent(housing, checkDate) }
            onNode(hasTextEqualTo("4회차")).assertExists()
            onNode(hasTextEqualTo("4회 납입")).assertExists()
        }

        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(300.dp, 160.dp))
            provideComposable { SavingsWidgetContent(housing, checkDate) }
            onNode(hasTextEqualTo("목표 금액")).assertExists()
            onNode(hasTextEqualTo("미설정")).assertExists()
            onNode(hasTextEqualTo("납입 회차")).assertExists()
            onNode(hasTextEqualTo("4회")).assertExists()
        }

        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(220.dp, 60.dp))
            provideComposable { SavingsWidgetContent(housing, checkDate) }
            onNode(hasTextEqualTo("4회차")).assertExists()
            onNode(hasTextEqualTo("청약")).assertExists()
        }

        // 만기일을 설정했지만 목표 금액이 없으면 와이드 위젯에 0원 대신 "미설정"을 표시한다.
        runGlanceAppWidgetUnitTest {
            setAppWidgetSize(DpSize(300.dp, 160.dp))
            provideComposable { SavingsWidgetContent(housing.copy(hasMaturity = true), checkDate) }
            onNode(hasTextEqualTo("만기 금액")).assertExists()
            onNode(hasTextEqualTo("미설정")).assertExists()
            onNode(hasTextEqualTo("0원")).assertDoesNotExist()
        }
    }

    @Test
    fun portfolioSnapshot_excludesOpenEndedHousingFromNextMaturityAndShowsActiveBadge() = runGlanceAppWidgetUnitTest {
        val openHousing = Savings(
            id = "open-h",
            name = "청약",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2026, 12, 10), // 가까워 보이지만 무기한이라 제외되어야 함
            currentAmount = 1_200_000L,
            currentAmountDate = today,
            monthlyAmount = 100_000L,
            finalAmount = 6_000_000L,
            interestRate = 2.8,
            type = SavingsType.HOUSING_SUBSCRIPTION,
            hasMaturity = false,
            freeDepositMode = FreeDepositMode.DIRECT,
        )
        val snapshotOnlyOpen = WidgetPortfolioSnapshot(listOf(openHousing), today)
        assertNull(snapshotOnlyOpen.nextMaturity)
        assertEquals("진행 중", snapshotOnlyOpen.maturityBadgeText(today))

        val snapshotMixed = WidgetPortfolioSnapshot(listOf(openHousing, savings), today)
        assertEquals(savings.maturityDate, snapshotMixed.nextMaturity)

        setAppWidgetSize(DpSize(170.dp, 170.dp))
        provideComposable { SavingsPortfolioWidgetContent(listOf(openHousing), today) }
        onNode(hasTextEqualTo("진행 중")).assertExists()
    }

    @Test
    fun widgetConfigRequest_requiresConfigureActionPositiveIdAndMatchingProvider() {
        val expectedProvider = SavingsWidgetReceiver::class.java.name
        val otherProvider = SavingsPortfolioWidgetReceiver::class.java.name

        assertTrue(
            isValidWidgetConfigRequest(
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE,
                appWidgetId = 1,
                provider = expectedProvider,
                expectedProvider = expectedProvider,
            ),
        )
        assertFalse(
            isValidWidgetConfigRequest(
                action = null,
                appWidgetId = 1,
                provider = expectedProvider,
                expectedProvider = expectedProvider,
            ),
        )
        assertFalse(
            isValidWidgetConfigRequest(
                action = Intent.ACTION_MAIN,
                appWidgetId = 1,
                provider = expectedProvider,
                expectedProvider = expectedProvider,
            ),
        )
        assertFalse(
            isValidWidgetConfigRequest(
                action = Intent.ACTION_VIEW,
                appWidgetId = 1,
                provider = expectedProvider,
                expectedProvider = expectedProvider,
            ),
        )
        assertFalse(
            isValidWidgetConfigRequest(
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE,
                appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID,
                provider = expectedProvider,
                expectedProvider = expectedProvider,
            ),
        )
        assertFalse(
            isValidWidgetConfigRequest(
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE,
                appWidgetId = -1,
                provider = expectedProvider,
                expectedProvider = expectedProvider,
            ),
        )
        assertFalse(
            isValidWidgetConfigRequest(
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE,
                appWidgetId = 1,
                provider = null,
                expectedProvider = expectedProvider,
            ),
        )
        assertFalse(
            isValidWidgetConfigRequest(
                action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE,
                appWidgetId = 1,
                provider = otherProvider,
                expectedProvider = expectedProvider,
            ),
        )
    }

    @Test
    fun widgetDeepLinkAndDisplayName_guardInvalidIdsAndCapLongNames() {
        assertEquals("savingswidget://add", savingsDeepLinkString("bad\nid"))
        assertEquals("savingswidget://add", savingsDeepLinkString("bad\u202Eid"))
        assertEquals("savingswidget://add", savingsDeepLinkString("a".repeat(129)))
        assertEquals(savings, resolveWidgetSavings("bad\nid", listOf(savings, secondSavings)))

        val longName = "가".repeat(200)
        assertEquals(MAX_WIDGET_DISPLAY_NAME_LENGTH, widgetDisplayName(longName).length)
        val record = PortfolioSavingsRecord(savings.copy(name = longName), SavingsCalculator.status(savings, today))
        assertEquals(MAX_WIDGET_DISPLAY_NAME_LENGTH, record.name.length)
    }

    @Test
    fun widgetDisplayName_stripsControlAndUnicodeBidiSpoofingChars() = runGlanceAppWidgetUnitTest {
        val bidiChars = "\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069\u200E\u200F\u061C\u0000\u0007\u007F\u0085\u2028\u2029"
        assertEquals("청년 적금", widgetDisplayName("  청년${bidiChars} 적금  "))
        assertEquals("내 적금", widgetDisplayName(bidiChars))
        assertEquals("내 적금", widgetDisplayName("\u202E\u0000   "))

        val spoofed = savings.copy(name = "\u202E청년\u2066 적금\u061C")
        val portfolioRecord = PortfolioSavingsRecord(spoofed, SavingsCalculator.status(spoofed, today))
        assertEquals("청년 적금", portfolioRecord.name)

        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable { SavingsWidgetContent(spoofed, today) }
        onNode(hasTextEqualTo("청년 적금")).assertExists()
    }

    @Test
    fun widgetBroadcastActionAllowlist_blocksDebugLambdaAndUnexpectedActions() {
        for (action in listOf(
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            AppWidgetManager.ACTION_APPWIDGET_DELETED,
            AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
            AppWidgetManager.ACTION_APPWIDGET_ENABLED,
            AppWidgetManager.ACTION_APPWIDGET_DISABLED,
            AppWidgetManager.ACTION_APPWIDGET_RESTORED,
            Intent.ACTION_LOCALE_CHANGED,
        )) {
            assertTrue("single receiver must allow $action", isAllowedWidgetBroadcastAction(action, includeSystemRefresh = true))
            assertTrue("portfolio receiver must allow $action", isAllowedWidgetBroadcastAction(action, includeSystemRefresh = false))
        }

        for (action in SavingsWidgetReceiver.SYSTEM_REFRESH_ACTIONS) {
            assertTrue("single receiver must allow $action", isAllowedWidgetBroadcastAction(action, includeSystemRefresh = true))
            assertFalse("portfolio receiver must reject $action", isAllowedWidgetBroadcastAction(action, includeSystemRefresh = false))
        }

        for (blocked in listOf(
            null,
            "",
            GlanceAppWidgetReceiver.ACTION_DEBUG_UPDATE,
            "ACTION_TRIGGER_LAMBDA",
            Intent.ACTION_VIEW,
            "com.example.SPOOFED_ACTION",
        )) {
            assertFalse("single receiver must reject $blocked", isAllowedWidgetBroadcastAction(blocked, includeSystemRefresh = true))
            assertFalse("portfolio receiver must reject $blocked", isAllowedWidgetBroadcastAction(blocked, includeSystemRefresh = false))
        }
    }

    @Test
    fun filterOwnedAppWidgetIds_keepsOnlyPositiveOwnedIdsWithoutDuplicates() {
        assertArrayEquals(
            intArrayOf(7, 3),
            filterOwnedAppWidgetIds(
                requestedIds = intArrayOf(0, -1, 7, 99, 3, 7, AppWidgetManager.INVALID_APPWIDGET_ID),
                ownedIds = intArrayOf(0, -2, 3, 7, 12),
            ),
        )
        assertArrayEquals(
            IntArray(0),
            filterOwnedAppWidgetIds(
                requestedIds = intArrayOf(99, 100),
                ownedIds = intArrayOf(3, 7),
            ),
        )
        assertArrayEquals(
            IntArray(0),
            filterOwnedAppWidgetIds(
                requestedIds = intArrayOf(3, 7),
                ownedIds = IntArray(0),
            ),
        )
        assertArrayEquals(
            IntArray(0),
            filterOwnedAppWidgetIds(
                requestedIds = IntArray(0),
                ownedIds = intArrayOf(3, 7),
            ),
        )
    }

    @Test
    fun filterDeletedAppWidgetIds_blocksActiveOwnedNonPositiveAndExcessiveIds() {
        // 활성 소유 ID(3, 7)와 0/음수 ID는 차단하고 실제 제거된 양수 ID만 중복 없이 통과시킨다.
        assertArrayEquals(
            intArrayOf(99, 100),
            filterDeletedAppWidgetIds(
                requestedIds = intArrayOf(0, -1, 3, 99, 7, 99, 100, AppWidgetManager.INVALID_APPWIDGET_ID),
                ownedIds = intArrayOf(3, 7, 12),
            ),
        )
        assertArrayEquals(
            IntArray(0),
            filterDeletedAppWidgetIds(
                requestedIds = intArrayOf(3, 7),
                ownedIds = intArrayOf(3, 7),
            ),
        )
        assertArrayEquals(
            IntArray(0),
            filterDeletedAppWidgetIds(
                requestedIds = intArrayOf(0, -5),
                ownedIds = IntArray(0),
            ),
        )
        val flooded = IntArray(MAX_DELETED_WIDGET_IDS + 50) { it + 1000 }
        val capped = filterDeletedAppWidgetIds(requestedIds = flooded, ownedIds = intArrayOf(3))
        assertEquals(MAX_DELETED_WIDGET_IDS, capped.size)
        assertEquals(1000, capped.first())
    }

    @Test
    fun combineOwnedAppWidgetIds_blocksCrossReceiverDeletionSpoofing() {
        val singleOwned = intArrayOf(0, -1, 11, 22)
        val portfolioOwned = intArrayOf(22, 33, 44)
        val allOwned = combineOwnedAppWidgetIds(singleOwned, portfolioOwned)
        assertArrayEquals(intArrayOf(11, 22, 33, 44), allOwned)

        // 포트폴리오 리시버로 단일 위젯 활성 ID(11) 삭제를 위조해도 차단되고, 실제 제거된 ID(55)만 통과한다.
        assertArrayEquals(
            intArrayOf(55),
            filterDeletedAppWidgetIds(
                requestedIds = intArrayOf(11, 33, 55),
                ownedIds = allOwned,
            ),
        )
    }

    @Test
    fun sanitizeWidgetBroadcastSpec_dropsMalformedExtrasAndPreventsFrameworkNpe() {
        // 1. LOCALE_CHANGED: extra 없으면 통과, 유효 IntArray 통과, 비배열/빈 배열 extra는 NPE 방지를 위해 차단
        val localeNoExtra = sanitizeWidgetBroadcastSpec(
            action = Intent.ACTION_LOCALE_CHANGED,
            includeSystemRefresh = true,
            hasAppWidgetIdsExtra = false,
        )
        assertEquals(Intent.ACTION_LOCALE_CHANGED, localeNoExtra?.action)
        assertNull(localeNoExtra?.appWidgetIds)

        val localeValidIds = sanitizeWidgetBroadcastSpec(
            action = Intent.ACTION_LOCALE_CHANGED,
            includeSystemRefresh = false,
            hasAppWidgetIdsExtra = true,
            appWidgetIds = intArrayOf(5, 9),
        )
        assertArrayEquals(intArrayOf(5, 9), localeValidIds?.appWidgetIds)

        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = Intent.ACTION_LOCALE_CHANGED,
                includeSystemRefresh = true,
                hasAppWidgetIdsExtra = true,
                appWidgetIds = null,
            ),
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = Intent.ACTION_LOCALE_CHANGED,
                includeSystemRefresh = true,
                hasAppWidgetIdsExtra = true,
                appWidgetIds = IntArray(0),
            ),
        )

        // 2. OPTIONS_CHANGED: 양수 ID 필수 + 항상 안전한 빈 Bundle 옵션으로 정규화
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
                includeSystemRefresh = true,
                appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID,
            ),
        )
        val validOptions = sanitizeWidgetBroadcastSpec(
            action = AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
            includeSystemRefresh = false,
            appWidgetId = 12,
        )
        assertEquals(
            SanitizedWidgetBroadcast(
                action = AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
                appWidgetId = 12,
                includeEmptyOptions = true,
            ),
            validOptions,
        )

        // 3. RESTORED: oldIds·newIds 모두 비어 있지 않은 IntArray여야 onUpdate(..., null) NPE 차단
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_RESTORED,
                includeSystemRefresh = true,
                appWidgetIds = null,
                oldAppWidgetIds = intArrayOf(1),
            ),
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_RESTORED,
                includeSystemRefresh = false,
                appWidgetIds = intArrayOf(1),
                oldAppWidgetIds = null,
            ),
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_RESTORED,
                includeSystemRefresh = true,
                appWidgetIds = intArrayOf(2),
                oldAppWidgetIds = IntArray(0),
            ),
        )
        val validRestored = sanitizeWidgetBroadcastSpec(
            action = AppWidgetManager.ACTION_APPWIDGET_RESTORED,
            includeSystemRefresh = true,
            appWidgetIds = intArrayOf(20),
            oldAppWidgetIds = intArrayOf(10),
        )
        assertArrayEquals(intArrayOf(20), validRestored?.appWidgetIds)
        assertArrayEquals(intArrayOf(10), validRestored?.oldAppWidgetIds)

        // 4. UPDATE / DELETED / ENABLED / DISABLED / SYSTEM_REFRESH / 차단 액션
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE,
                includeSystemRefresh = true,
                appWidgetIds = null,
            ),
        )
        assertArrayEquals(
            intArrayOf(7),
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE,
                includeSystemRefresh = false,
                appWidgetIds = intArrayOf(7),
            )?.appWidgetIds,
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_DELETED,
                includeSystemRefresh = true,
                appWidgetId = -1,
            ),
        )
        assertEquals(
            8,
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_DELETED,
                includeSystemRefresh = false,
                appWidgetId = 8,
            )?.appWidgetId,
        )
        assertEquals(
            AppWidgetManager.ACTION_APPWIDGET_ENABLED,
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_ENABLED,
                includeSystemRefresh = false,
            )?.action,
        )
        assertEquals(
            Intent.ACTION_DATE_CHANGED,
            sanitizeWidgetBroadcastSpec(
                action = Intent.ACTION_DATE_CHANGED,
                includeSystemRefresh = true,
            )?.action,
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = Intent.ACTION_DATE_CHANGED,
                includeSystemRefresh = false,
            ),
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = GlanceAppWidgetReceiver.ACTION_DEBUG_UPDATE,
                includeSystemRefresh = true,
            ),
        )
    }

    @Test
    fun sanitizeWidgetBroadcastSpec_enforcesMaxBroadcastWidgetIdsLimit() {
        val exactLimit = IntArray(MAX_BROADCAST_WIDGET_IDS) { it + 1 }
        val overLimit = IntArray(MAX_BROADCAST_WIDGET_IDS + 1) { it + 1 }

        // 128건 이하는 정상 통과하고 129건 이상은 DoS 방어를 위해 차단한다.
        assertEquals(
            MAX_BROADCAST_WIDGET_IDS,
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE,
                includeSystemRefresh = true,
                appWidgetIds = exactLimit,
            )?.appWidgetIds?.size,
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE,
                includeSystemRefresh = true,
                appWidgetIds = overLimit,
            ),
        )

        val validRestored = sanitizeWidgetBroadcastSpec(
            action = AppWidgetManager.ACTION_APPWIDGET_RESTORED,
            includeSystemRefresh = false,
            appWidgetIds = exactLimit,
            oldAppWidgetIds = exactLimit,
        )
        assertEquals(MAX_BROADCAST_WIDGET_IDS, validRestored?.appWidgetIds?.size)
        assertEquals(MAX_BROADCAST_WIDGET_IDS, validRestored?.oldAppWidgetIds?.size)
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_RESTORED,
                includeSystemRefresh = false,
                appWidgetIds = overLimit,
                oldAppWidgetIds = intArrayOf(1),
            ),
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = AppWidgetManager.ACTION_APPWIDGET_RESTORED,
                includeSystemRefresh = false,
                appWidgetIds = intArrayOf(1),
                oldAppWidgetIds = overLimit,
            ),
        )

        assertEquals(
            MAX_BROADCAST_WIDGET_IDS,
            sanitizeWidgetBroadcastSpec(
                action = Intent.ACTION_LOCALE_CHANGED,
                includeSystemRefresh = true,
                hasAppWidgetIdsExtra = true,
                appWidgetIds = exactLimit,
            )?.appWidgetIds?.size,
        )
        assertNull(
            sanitizeWidgetBroadcastSpec(
                action = Intent.ACTION_LOCALE_CHANGED,
                includeSystemRefresh = true,
                hasAppWidgetIdsExtra = true,
                appWidgetIds = overLimit,
            ),
        )
    }

    @Test
    fun fixedDepositWideLayout_hidesExpectedInterestWhenFinalAmountIsZero() = runGlanceAppWidgetUnitTest {
        val depositNoFinal = Savings(
            id = "dep-no-final",
            name = "정기예금 원금만",
            startDate = LocalDate.of(2026, 1, 10),
            maturityDate = LocalDate.of(2027, 1, 10),
            currentAmount = 10_000_000L,
            currentAmountDate = LocalDate.of(2026, 1, 10),
            monthlyAmount = 0L,
            finalAmount = 0L,
            interestRate = 3.5,
            type = SavingsType.FIXED_DEPOSIT,
        )
        setAppWidgetSize(DpSize(300.dp, 160.dp))
        provideComposable { SavingsWidgetContent(depositNoFinal, today) }

        onNode(hasTextEqualTo("만기 금액")).assertExists()
        onNode(hasTextEqualTo("남은 기간")).assertExists()
        onNode(hasTextEqualTo("예상 이자")).assertDoesNotExist()
    }

    @Test
    fun unicodeWhitespaceName_fallsBackToDefaultLabel() = runGlanceAppWidgetUnitTest {
        assertEquals("내 적금", widgetDisplayName("\u3000\u00A0"))
        val record = PortfolioSavingsRecord(
            savings.copy(name = "\u3000\u00A0"),
            SavingsCalculator.status(savings, today),
        )
        assertEquals("내 적금", record.name)

        setAppWidgetSize(DpSize(160.dp, 160.dp))
        provideComposable { SavingsWidgetContent(savings.copy(name = "\u3000\u00A0"), today) }
        onNode(hasTextEqualTo("내 적금")).assertExists()
    }
}
