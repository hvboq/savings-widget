package com.hvboq.savingswidget.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.ImageProvider
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.hvboq.savingswidget.MainActivity
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import java.time.LocalDate

class SavingsAppWidget : GlanceAppWidget() {

    // 실제 위젯 크기를 받아 레이아웃(1줄 / 작은 / 넓은)을 고른다.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = SavingsRepository(context)
        val initial = repository.getAll()
        provideContent {
            val items by repository.savings.collectAsState(initial)
            val selectedId = currentState(SAVINGS_ID_KEY)
            currentState(REFRESH_KEY) // 자정 갱신 시 다시 그리기 위해 구독
            SavingsWidgetTheme {
                SavingsWidgetContent(
                    // 선택한 적금이 없거나 삭제됐으면 첫 번째 적금을 보여준다.
                    savings = items.firstOrNull { it.id == selectedId } ?: items.firstOrNull(),
                    today = LocalDate.now(),
                )
            }
        }
    }

    companion object {
        val SAVINGS_ID_KEY = stringPreferencesKey("savings_id")
        val REFRESH_KEY = longPreferencesKey("refreshed_at")
    }
}

private val WidgetColors = ColorProviders(light = WidgetLightColors, dark = WidgetDarkColors)

@Composable
fun SavingsWidgetTheme(content: @Composable () -> Unit) {
    GlanceTheme(colors = WidgetColors, content = content)
}

private val PADDING = 14.dp
private val ROW_LAYOUT_MAX_HEIGHT = 100.dp
private val WIDE_LAYOUT_MIN_WIDTH = 280.dp
private val INFO_COLUMN_WIDTH = 140.dp
private val ROW_SIDE_WIDTH = 54.dp
private val ROW_SIDE_MIN_WIDTH = 170.dp

// Android 12 미만에서는 RemoteViews가 cornerRadius를 지원하지 않아 둥근 drawable을 쓴다.
private fun GlanceModifier.roundedBackground(color: ColorProvider, radius: Dp): GlanceModifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        background(color).cornerRadius(radius)
    } else {
        background(ImageProvider(R.drawable.widget_preview_background), ContentScale.FillBounds, ColorFilter.tint(color))
    }

@Composable
fun SavingsWidgetContent(savings: Savings?, today: LocalDate) {
    val size = LocalSize.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .roundedBackground(GlanceTheme.colors.surface, 22.dp)
            .appWidgetBackground()
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        if (savings == null) {
            EmptyContent()
        } else {
            val status = SavingsCalculator.status(savings, today)
            when {
                size.height < ROW_LAYOUT_MAX_HEIGHT -> RowContent(savings, status, size)
                size.width >= WIDE_LAYOUT_MIN_WIDTH -> WideContent(savings, status, size)
                else -> SmallContent(savings, status, size)
            }
        }
    }
}

@Composable
private fun SmallContent(savings: Savings, status: SavingsStatus, size: DpSize) {
    Column(modifier = GlanceModifier.fillMaxSize().padding(horizontal = PADDING, vertical = verticalPadding(size))) {
        Summary(savings, status, size.width - PADDING * 2, size.height)
    }
}

private fun verticalPadding(size: DpSize) = if (size.height < 136.dp) 4.dp else PADDING

@Composable
private fun ColumnScope.Summary(savings: Savings, status: SavingsStatus, width: Dp, height: Dp) {
    val amount = Format.won(status.displayAmount)
    Header(savings.name, status)
    Spacer(GlanceModifier.defaultWeight())
    AmountLabel(status)
    Text(
        text = amount,
        style = textStyle(fittedFontSize(amount, width, max = if (height < 136.dp) 18f else 26f), bold = true),
        maxLines = 1,
    )
    Spacer(GlanceModifier.height(if (height < 136.dp) 2.dp else 8.dp))
    Progress(status.progress, width)
    Spacer(GlanceModifier.height(if (height < 136.dp) 2.dp else 6.dp))
    ProgressFooter(status)
}

@Composable
private fun WideContent(savings: Savings, status: SavingsStatus, size: DpSize) {
    val leftWidth = size.width - PADDING * 2 - INFO_COLUMN_WIDTH - 10.dp
    Row(modifier = GlanceModifier.fillMaxSize().padding(horizontal = PADDING, vertical = verticalPadding(size))) {
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            Summary(savings, status, leftWidth, size.height)
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(
            modifier = GlanceModifier.width(INFO_COLUMN_WIDTH).fillMaxHeight()
                .roundedBackground(GlanceTheme.colors.background, 12.dp).padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InfoRow("만기 금액", Format.won(savings.finalAmount))
            InfoRow("월 납입", Format.compactWon(savings.monthlyAmount))
            InfoRow("연 이율", Format.rate(savings.interestRate))
            val next = status.nextDepositDate
            when {
                status.isMatured -> InfoRow("만기일", Format.fullDate(savings.maturityDate))
                next != null -> InfoRow("다음 납입", Format.shortDate(next))
                else -> InfoRow("만기일", Format.shortDate(savings.maturityDate))
            }
            if (size.height >= 156.dp) {
                InfoRow("예상 이자", Format.won(status.expectedInterest))
            }
        }
    }
}

@Composable
private fun RowContent(savings: Savings, status: SavingsStatus, size: DpSize) {
    val amount = Format.won(status.displayAmount)
    val showSide = size.width >= ROW_SIDE_MIN_WIDTH
    val compact = size.height < 50.dp
    val amountWidth = size.width - PADDING * 2 - if (showSide) ROW_SIDE_WIDTH else 0.dp
    Row(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = PADDING, vertical = if (compact) 0.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = savings.name,
                style = textStyle(11.sp, GlanceTheme.colors.onSurfaceVariant, bold = true),
                maxLines = 1,
            )
            Text(
                text = amount,
                style = textStyle(fittedFontSize(amount, amountWidth, max = if (compact) 15f else 18f), bold = true),
                maxLines = 1,
            )
        }
        if (showSide) {
            Column(
                modifier = GlanceModifier.width(ROW_SIDE_WIDTH),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = Format.percent(status.progress),
                    style = textStyle(15.sp, GlanceTheme.colors.primary, bold = true, align = TextAlign.End),
                    maxLines = 1,
                )
                Text(
                    text = Format.dDay(status.daysToMaturity),
                    style = textStyle(11.sp, GlanceTheme.colors.onSurfaceVariant, align = TextAlign.End),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EmptyContent() {
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = PADDING, vertical = verticalPadding(LocalSize.current)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "등록된 적금이 없어요",
            style = textStyle(13.sp, bold = true, align = TextAlign.Center),
            maxLines = 2,
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = "탭해서 적금을 추가하세요",
            style = textStyle(11.sp, GlanceTheme.colors.onSurfaceVariant, align = TextAlign.Center),
            maxLines = 2,
        )
    }
}

@Composable
private fun Header(name: String, status: SavingsStatus) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            style = textStyle(12.sp, bold = true),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = Format.dDay(status.daysToMaturity),
            style = textStyle(11.sp, GlanceTheme.colors.onPrimaryContainer, bold = true),
            modifier = GlanceModifier.roundedBackground(GlanceTheme.colors.primaryContainer, 20.dp)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun AmountLabel(status: SavingsStatus) {
    Text(
        text = if (status.isMatured) "만기 금액" else "현재 금액",
        style = textStyle(11.sp, GlanceTheme.colors.onSurfaceVariant),
        maxLines = 1,
    )
}

@Composable
private fun Progress(progress: Double, width: Dp) {
    Box(
        GlanceModifier.fillMaxWidth().height(6.dp)
            .roundedBackground(GlanceTheme.colors.surfaceVariant, 3.dp)
            .semantics { contentDescription = "진행률 ${Format.percent(progress)}" },
    ) {
        if (progress > 0) {
            Box(GlanceModifier.width(width * progress.toFloat()).height(6.dp)
                .roundedBackground(GlanceTheme.colors.primary, 3.dp)) {}
        }
    }
}

@Composable
private fun ProgressFooter(status: SavingsStatus) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            text = Format.percent(status.progress),
            style = textStyle(11.sp, GlanceTheme.colors.primary, bold = true),
            maxLines = 1,
        )
        Text(" · ", style = textStyle(11.sp, GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
        Text(
            text = "${status.paidCount}/${status.totalCount}회",
            style = textStyle(11.sp, GlanceTheme.colors.onSurfaceVariant),
            maxLines = 1,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = textStyle(11.sp, GlanceTheme.colors.onSurfaceVariant),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(
            text = value,
            style = textStyle(fittedFontSize(value, INFO_COLUMN_WIDTH - 58.dp, max = 12f), bold = true),
            maxLines = 1,
        )
    }
}

@Composable
private fun textStyle(
    size: TextUnit,
    color: ColorProvider = GlanceTheme.colors.onSurface,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Start,
) = TextStyle(
    color = color,
    fontSize = size,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    textAlign = align,
)

/** Glance에는 글자 자동 축소가 없어서, 글자 폭을 대략 추정해 한 줄에 들어가는 크기를 고른다. */
internal fun fittedFontSize(text: String, availableWidth: Dp, max: Float): TextUnit {
    val em = text.sumOf { c ->
        when {
            c.isDigit() -> 0.6
            c == ',' || c == '.' || c == ' ' -> 0.3
            c.code < 128 -> 0.6
            else -> 1.0
        }
    }
    if (em <= 0.0) return max.sp
    return (availableWidth.value * 0.92f / em.toFloat()).coerceIn(1f, max).sp
}
