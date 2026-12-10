package com.hvboq.savingswidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import com.hvboq.savingswidget.MainActivity
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class SavingsPortfolioAppWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = SavingsRepository(context)
        val initial = repository.getAll()
        val fontScale = context.resources.configuration.fontScale
        provideContent {
            val items by repository.savings.collectAsState(initial)
            currentState(REFRESH_KEY) // 자정·시간 변경 갱신 시 다시 그리기 위해 구독
            val liveFontScale = androidx.glance.LocalContext.current.resources.configuration.fontScale
                .let { if (it.isFinite() && it > 0f) it else fontScale }
            SavingsWidgetTheme {
                SavingsPortfolioWidgetContent(
                    items = items,
                    today = LocalDate.now(),
                    onClick = widgetTapAction(context, portfolioDeepLinkUri(items.isEmpty())),
                    onItemClick = { savingsId -> widgetTapAction(context, savingsDeepLinkUri(savingsId)) },
                    fontScale = liveFontScale,
                )
            }
        }
    }

    companion object {
        val REFRESH_KEY = longPreferencesKey("refreshed_at")
    }
}

internal data class PortfolioSavingsRecord(
    val savings: Savings,
    val status: SavingsStatus,
) {
    val name: String get() = savings.name.trim().ifEmpty { "내 적금" }
}

/** iOS `WidgetPortfolioSnapshot`과 동일한 규칙으로 전체 적금을 집계한다. */
internal class WidgetPortfolioSnapshot(items: List<Savings>, today: LocalDate) {
    val totalDisplayAmount: Long
    val totalFinalAmount: Long
    val totalExpectedInterest: Long
    val progress: Double
    val totalCount: Int
    val maturedCount: Int
    val activeCount: Int get() = totalCount - maturedCount
    val nextDeposit: LocalDate?
    val nextMaturity: LocalDate?
    val topSavings: List<PortfolioSavingsRecord>

    init {
        val records = items.map { PortfolioSavingsRecord(it, SavingsCalculator.status(it, today)) }
        var currentSum = BigDecimal.ZERO
        var goalSum = BigDecimal.ZERO
        var interestSum = BigDecimal.ZERO
        for (record in records) {
            currentSum = currentSum.add(BigDecimal.valueOf(record.status.displayAmount))
            goalSum = goalSum.add(BigDecimal.valueOf(record.savings.finalAmount))
            interestSum = interestSum.add(BigDecimal.valueOf(record.status.expectedInterest))
        }
        // 진행률은 포화 전 BigDecimal 합계로 계산하고 표시 금액만 Long 범위로 제한한다.
        totalDisplayAmount = currentSum.saturateToLong()
        totalFinalAmount = goalSum.saturateToLong()
        totalExpectedInterest = interestSum.saturateToLong()
        totalCount = records.size
        maturedCount = records.count { it.status.isMatured }
        progress = when {
            goalSum > BigDecimal.ZERO ->
                currentSum.divide(goalSum, 12, RoundingMode.HALF_UP).toDouble().coerceIn(0.0, 1.0)
            totalCount > 0 && maturedCount == totalCount -> 1.0
            else -> 0.0
        }
        nextDeposit = records.mapNotNull { it.status.nextDepositDate }.minOrNull()
        nextMaturity = records.filter { !it.savings.isOpenEnded }
            .map { it.savings.maturityDate }
            .filter { !it.isBefore(today) }
            .minOrNull()
        topSavings = records.sortedByDescending { it.status.displayAmount }.take(5)
    }

    fun maturityBadgeText(today: LocalDate): String = when {
        nextMaturity != null -> Format.dDay(ChronoUnit.DAYS.between(today, nextMaturity))
        activeCount > 0 -> "진행 중"
        else -> "모두 만기"
    }

    companion object {
        private val LONG_MIN = BigDecimal.valueOf(Long.MIN_VALUE)
        private val LONG_MAX = BigDecimal.valueOf(Long.MAX_VALUE)

        private fun BigDecimal.saturateToLong(): Long = when {
            this > LONG_MAX -> Long.MAX_VALUE
            this < LONG_MIN -> Long.MIN_VALUE
            else -> toLong()
        }
    }
}

private val PORTFOLIO_ROW_SIDE_WIDTH = 62.dp

@Composable
fun SavingsPortfolioWidgetContent(
    items: List<Savings>,
    today: LocalDate,
    onClick: Action = actionStartActivity<MainActivity>(),
    onItemClick: (String) -> Action = { onClick },
    fontScale: Float = 1f,
) {
    val size = LocalSize.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .roundedBackground(GlanceTheme.colors.surface, WidgetCornerStyle.Card)
            .appWidgetBackground()
            .clickable(onClick),
    ) {
        if (items.isEmpty()) {
            WidgetEmptyContent(fontScale)
        } else {
            val snapshot = WidgetPortfolioSnapshot(items, today)
            when {
                size.height < ROW_LAYOUT_MAX_HEIGHT -> PortfolioRowContent(snapshot, today, size, fontScale)
                size.width >= WIDE_LAYOUT_MIN_WIDTH -> PortfolioWideContent(snapshot, today, size, onItemClick, fontScale)
                else -> PortfolioSmallContent(snapshot, today, size, fontScale)
            }
        }
    }
}

@Composable
private fun PortfolioSmallContent(
    snapshot: WidgetPortfolioSnapshot,
    today: LocalDate,
    size: DpSize,
    fontScale: Float,
) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = WIDGET_PADDING, vertical = widgetVerticalPadding(size)),
    ) {
        PortfolioSummary(
            snapshot = snapshot,
            today = today,
            width = (size.width - WIDGET_PADDING * 2).coerceAtLeast(60.dp),
            height = size.height,
            fontScale = fontScale,
        )
    }
}

@Composable
private fun ColumnScope.PortfolioSummary(
    snapshot: WidgetPortfolioSnapshot,
    today: LocalDate,
    width: Dp,
    height: Dp,
    fontScale: Float,
) {
    val amount = Format.won(snapshot.totalDisplayAmount)
    val title = "전체 적금 ${snapshot.totalCount}개"
    val badge = snapshot.maturityBadgeText(today)
    val estimatedBadgeWidth = if (badge == "모두 만기" || badge == "진행 중") 62.dp else 48.dp
    val titleWidth = (width - estimatedBadgeWidth - 6.dp).coerceAtLeast(56.dp)
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = widgetTextStyle(fittedFontSize(title, titleWidth, max = 12f, fontScale = fontScale), bold = true),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(6.dp))
        WidgetBadgePill(badge, fontScale)
    }
    Spacer(GlanceModifier.defaultWeight())
    Text(
        text = "총 현재 예상 금액",
        style = widgetTextStyle(widgetSp(11f, fontScale), GlanceTheme.colors.onSurfaceVariant),
        maxLines = 1,
    )
    Text(
        text = amount,
        style = widgetTextStyle(
            fittedFontSize(amount, width, max = if (height < 136.dp) 18f else 24f, fontScale = fontScale),
            bold = true,
        ),
        maxLines = 1,
    )
    Spacer(GlanceModifier.height(if (height < 136.dp) 2.dp else 8.dp))
    WidgetProgressBar(snapshot.progress, width)
    Spacer(GlanceModifier.height(if (height < 136.dp) 2.dp else 6.dp))
    PortfolioFooter(snapshot, width, fontScale)
}

@Composable
private fun PortfolioFooter(snapshot: WidgetPortfolioSnapshot, width: Dp, fontScale: Float) {
    val percent = Format.percent(snapshot.progress)
    val summary = "진행 ${snapshot.activeCount} · 만기 ${snapshot.maturedCount}"
    val summarySize = fittedFontSize(summary, (width - 42.dp).coerceAtLeast(52.dp), max = 11f, fontScale = fontScale)
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = percent,
            style = widgetTextStyle(widgetSp(11f, fontScale), GlanceTheme.colors.primary, bold = true),
            maxLines = 1,
        )
        Text(" · ", style = widgetTextStyle(widgetSp(11f, fontScale), GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
        Text(
            text = summary,
            style = widgetTextStyle(summarySize, GlanceTheme.colors.onSurfaceVariant),
            maxLines = 1,
        )
    }
}

@Composable
private fun PortfolioWideContent(
    snapshot: WidgetPortfolioSnapshot,
    today: LocalDate,
    size: DpSize,
    onItemClick: (String) -> Action,
    fontScale: Float,
) {
    val panelWidth = if (size.width >= 320.dp) 144.dp else 124.dp
    val leftWidth = (size.width - WIDGET_PADDING * 2 - panelWidth - 10.dp).coerceAtLeast(80.dp)
    val barWidth = (panelWidth - 16.dp).coerceAtLeast(40.dp)
    val rowLimit = if (size.height < 136.dp) 2 else 3
    Row(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = WIDGET_PADDING, vertical = widgetVerticalPadding(size)),
    ) {
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            PortfolioSummary(snapshot, today, leftWidth, size.height, fontScale)
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(
            modifier = GlanceModifier
                .width(panelWidth)
                .fillMaxHeight()
                .roundedBackground(GlanceTheme.colors.background, WidgetCornerStyle.Panel)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "보유 금액순",
                style = widgetTextStyle(widgetSp(10.5f, fontScale, maxEffectiveScale = 1f), GlanceTheme.colors.onSurfaceVariant, bold = true),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            snapshot.topSavings.take(rowLimit).forEachIndexed { index, record ->
                if (index > 0) Spacer(GlanceModifier.height(5.dp))
                PortfolioMiniRow(record, barWidth, onItemClick(record.savings.id), fontScale)
            }
        }
    }
}

@Composable
private fun PortfolioMiniRow(
    record: PortfolioSavingsRecord,
    barWidth: Dp,
    onClick: Action,
    fontScale: Float,
) {
    Column(modifier = GlanceModifier.fillMaxWidth().clickable(onClick)) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = record.name,
                style = widgetTextStyle(widgetSp(11f, fontScale, maxEffectiveScale = 1f), bold = true),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Spacer(GlanceModifier.width(4.dp))
            Text(
                text = Format.percent(record.status.progress),
                style = widgetTextStyle(widgetSp(10.5f, fontScale, maxEffectiveScale = 1f), GlanceTheme.colors.onSurfaceVariant, bold = true),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.height(2.dp))
        WidgetProgressBar(record.status.progress, barWidth, height = 4.dp)
    }
}

@Composable
private fun PortfolioRowContent(
    snapshot: WidgetPortfolioSnapshot,
    today: LocalDate,
    size: DpSize,
    fontScale: Float,
) {
    val amount = Format.won(snapshot.totalDisplayAmount)
    val showSide = size.width >= ROW_SIDE_MIN_WIDTH
    val compact = size.height < 50.dp
    val amountWidth = (size.width - WIDGET_PADDING * 2 - if (showSide) PORTFOLIO_ROW_SIDE_WIDTH else 0.dp)
        .coerceAtLeast(48.dp)
    Row(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = WIDGET_PADDING, vertical = if (compact) 0.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = "전체 적금 ${snapshot.totalCount}개",
                style = widgetTextStyle(widgetSp(11f, fontScale), GlanceTheme.colors.onSurfaceVariant, bold = true),
                maxLines = 1,
            )
            Text(
                text = amount,
                style = widgetTextStyle(
                    fittedFontSize(amount, amountWidth, max = if (compact) 15f else 18f, fontScale = fontScale),
                    bold = true,
                ),
                maxLines = 1,
            )
        }
        if (showSide) {
            Column(
                modifier = GlanceModifier.width(PORTFOLIO_ROW_SIDE_WIDTH),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = Format.percent(snapshot.progress),
                    style = widgetTextStyle(
                        widgetSp(15f, fontScale),
                        GlanceTheme.colors.primary,
                        bold = true,
                        align = TextAlign.End,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = snapshot.maturityBadgeText(today),
                    style = widgetTextStyle(
                        widgetSp(11f, fontScale),
                        GlanceTheme.colors.onSurfaceVariant,
                        align = TextAlign.End,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
