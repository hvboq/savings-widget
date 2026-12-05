package com.hvboq.savingswidget.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import com.hvboq.savingswidget.model.Savings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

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
    }
}
