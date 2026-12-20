package com.hvboq.savingswidget.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity as actionStartIntentActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.hvboq.savingswidget.MainActivity
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.FreeDepositMode
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsStatus
import com.hvboq.savingswidget.model.SavingsType
import com.hvboq.savingswidget.model.isValidSavingsId
import com.hvboq.savingswidget.model.sanitizeDisplayText
import java.time.LocalDate

class SavingsAppWidget : GlanceAppWidget() {

    // 실제 위젯 크기를 받아 레이아웃(1줄 / 작은 / 넓은)을 고른다.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = SavingsRepository(context)
        val initial = repository.getAll()
        val fontScale = context.resources.configuration.fontScale
        provideContent {
            val items by repository.savings.collectAsState(initial)
            val selectedId = currentState(SAVINGS_ID_KEY)
            currentState(REFRESH_KEY) // 자정·시간 변경 갱신 시 다시 그리기 위해 구독
            val liveFontScale = androidx.glance.LocalContext.current.resources.configuration.fontScale
                .let { if (it.isFinite() && it > 0f) it else fontScale }
            val savings = resolveWidgetSavings(selectedId, items)
            SavingsWidgetTheme {
                SavingsWidgetContent(
                    savings = savings,
                    today = LocalDate.now(),
                    onClick = widgetTapAction(context, savingsDeepLinkUri(savings?.id)),
                    fontScale = liveFontScale,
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

internal val WIDGET_PADDING = 14.dp
internal val ROW_LAYOUT_MAX_HEIGHT = 100.dp
internal val WIDE_LAYOUT_MIN_WIDTH = 280.dp
internal val ROW_SIDE_MIN_WIDTH = 170.dp
private val INFO_COLUMN_WIDTH = 144.dp
private val ROW_SIDE_WIDTH = 54.dp
private val ROW_DEPOSIT_SIDE_WIDTH = 82.dp

internal fun widgetBadgeText(savings: Savings, status: SavingsStatus): String =
    if (savings.isOpenEnded) {
        if (status.paidCount > 0) "${status.paidCount}회차" else "청약"
    } else {
        Format.dDay(status.daysToMaturity)
    }

internal fun widgetAmountLabel(savings: Savings, status: SavingsStatus): String = when {
    status.isMatured && (savings.type == SavingsType.REGULAR_INSTALLMENT || savings.finalAmount > 0L) -> "만기 금액"
    savings.type == SavingsType.FIXED_DEPOSIT -> "예치 원금"
    savings.type == SavingsType.REGULAR_INSTALLMENT -> "현재 금액"
    savings.usesAutoMonthlyAccrual -> "현재 예상 금액"
    else -> "현재 금액"
}

/** 만기일 당일은 "오늘 만기", 지난 뒤에는 "만기 완료"로 표시하는 남은 기간 문구. */
internal fun remainingPeriodLabel(savings: Savings, status: SavingsStatus, today: LocalDate): String =
    if (status.daysToMaturity < 0L) "만기 완료" else Format.remainingPeriod(today, savings.maturityDate)

internal fun progressFooterDetail(savings: Savings, status: SavingsStatus, today: LocalDate): String = when {
    savings.isOpenEnded -> "${status.paidCount}회 납입"
    savings.type == SavingsType.FIXED_DEPOSIT ||
        (savings.type == SavingsType.FREE_INSTALLMENT && savings.freeDepositMode == FreeDepositMode.DIRECT) ->
        if (status.daysToMaturity > 0L) {
            "${Format.remainingPeriod(today, savings.maturityDate)} 남음"
        } else {
            remainingPeriodLabel(savings, status, today)
        }
    else -> "${status.paidCount}/${status.totalCount}회"
}

internal enum class WidgetCornerStyle(
    val radius: Dp,
    @param:DrawableRes val fallbackDrawable: Int,
) {
    Card(22.dp, R.drawable.widget_bg_card),
    Panel(12.dp, R.drawable.widget_bg_panel),
    Pill(20.dp, R.drawable.widget_bg_pill),
    Bar(3.dp, R.drawable.widget_bg_bar),
}

// 카드 외곽은 API 31+에서 시스템 위젯 모서리를 쓰고, 내부 패널·배지·막대는 모든 API에서 반경별 shape drawable로 선명하게 그린다.
internal fun GlanceModifier.roundedBackground(
    color: ColorProvider,
    corner: WidgetCornerStyle,
): GlanceModifier =
    if (corner == WidgetCornerStyle.Card && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        background(color).cornerRadius(corner.radius)
    } else {
        background(
            ImageProvider(corner.fallbackDrawable),
            ContentScale.FillBounds,
            ColorFilter.tint(color),
        )
    }

internal const val MAX_WIDGET_DISPLAY_NAME_LENGTH = 60

internal fun widgetDisplayName(name: String): String =
    sanitizeDisplayText(name).ifEmpty { "내 적금" }.take(MAX_WIDGET_DISPLAY_NAME_LENGTH)

internal fun resolveWidgetSavings(selectedId: String?, items: List<Savings>): Savings? {
    val validId = selectedId?.takeIf(::isValidSavingsId)
    return (if (validId != null) items.firstOrNull { it.id == validId } else null) ?: items.firstOrNull()
}

internal fun savingsDeepLinkString(
    savingsId: String?,
    encodeSegment: (String) -> String = { Uri.encode(it) },
): String =
    if (savingsId.isNullOrEmpty() || !isValidSavingsId(savingsId)) {
        "savingswidget://add"
    } else {
        "savingswidget://savings/${encodeSegment(savingsId)}"
    }

internal fun savingsDeepLinkUri(savingsId: String?): Uri =
    savingsDeepLinkString(savingsId).toUri()

internal fun portfolioDeepLinkString(isEmpty: Boolean): String =
    if (isEmpty) "savingswidget://add" else "savingswidget://portfolio"

internal fun portfolioDeepLinkUri(isEmpty: Boolean): Uri =
    portfolioDeepLinkString(isEmpty).toUri()

internal fun widgetDeepLinkIntent(context: Context, uri: Uri): Intent =
    Intent(Intent.ACTION_VIEW, uri)
        .setClass(context, MainActivity::class.java)
        .setFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )

internal fun widgetTapAction(context: Context, uri: Uri): Action =
    actionStartIntentActivity(widgetDeepLinkIntent(context, uri))

/** 고정 크기 위젯에서 시스템 글꼴 확대(fontScale)로 텍스트가 잘리지 않도록 유효 배율을 제한한다. */
internal fun widgetSp(baseSp: Float, fontScale: Float = 1f, maxEffectiveScale: Float = 1.05f): TextUnit {
    val safeBase = if (baseSp.isFinite()) baseSp.coerceAtLeast(1f) else 1f
    val scale = if (fontScale.isFinite()) fontScale.coerceAtLeast(1f) else 1f
    val safeMaxScale = if (maxEffectiveScale.isFinite()) maxEffectiveScale.coerceAtLeast(1f) else 1f
    val effectiveScale = scale.coerceAtMost(safeMaxScale)
    val result = safeBase * (effectiveScale / scale)
    return (if (result.isFinite()) result.coerceAtLeast(1f) else 1f).sp
}

@Composable
fun SavingsWidgetContent(
    savings: Savings?,
    today: LocalDate,
    onClick: Action = actionStartActivity<MainActivity>(),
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
        if (savings == null) {
            WidgetEmptyContent(fontScale)
        } else {
            val status = SavingsCalculator.status(savings, today)
            when {
                size.height < ROW_LAYOUT_MAX_HEIGHT -> RowContent(savings, status, today, size, fontScale)
                size.width >= WIDE_LAYOUT_MIN_WIDTH -> WideContent(savings, status, today, size, fontScale)
                else -> SmallContent(savings, status, today, size, fontScale)
            }
        }
    }
}

@Composable
private fun SmallContent(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
    size: DpSize,
    fontScale: Float,
) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = WIDGET_PADDING, vertical = widgetVerticalPadding(size)),
    ) {
        Summary(savings, status, today, size.width - WIDGET_PADDING * 2, size.height, fontScale)
    }
}

internal fun widgetVerticalPadding(size: DpSize): Dp = if (size.height < 136.dp) 4.dp else WIDGET_PADDING

@Composable
private fun ColumnScope.Summary(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
    width: Dp,
    height: Dp,
    fontScale: Float,
) {
    val amount = Format.won(status.displayAmount)
    Header(widgetDisplayName(savings.name), savings, status, fontScale)
    Spacer(GlanceModifier.defaultWeight())
    AmountLabel(savings, status, fontScale)
    Text(
        text = amount,
        style = widgetTextStyle(
            fittedFontSize(amount, width, max = if (height < 136.dp) 18f else 26f, fontScale = fontScale),
            bold = true,
        ),
        maxLines = 1,
    )
    Spacer(GlanceModifier.height(if (height < 136.dp) 2.dp else 8.dp))
    WidgetProgressBar(status.progress, width)
    Spacer(GlanceModifier.height(if (height < 136.dp) 2.dp else 6.dp))
    ProgressFooter(savings, status, today, width, fontScale)
}

@Composable
private fun WideContent(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
    size: DpSize,
    fontScale: Float,
) {
    val leftWidth = (size.width - WIDGET_PADDING * 2 - INFO_COLUMN_WIDTH - 10.dp).coerceAtLeast(60.dp)
    Row(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = WIDGET_PADDING, vertical = widgetVerticalPadding(size)),
    ) {
        Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            Summary(savings, status, today, leftWidth, size.height, fontScale)
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(
            modifier = GlanceModifier.width(INFO_COLUMN_WIDTH).fillMaxHeight()
                .roundedBackground(GlanceTheme.colors.background, WidgetCornerStyle.Panel)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                savings.type == SavingsType.FIXED_DEPOSIT -> {
                    val maturityAmount = if (savings.finalAmount > 0L) savings.finalAmount else savings.currentAmount
                    InfoRow("만기 금액", Format.won(maturityAmount), fontScale)
                    InfoRow(
                        "남은 기간",
                        remainingPeriodLabel(savings, status, today),
                        fontScale,
                    )
                    InfoRow("연 이율", Format.rate(savings.interestRate), fontScale)
                    InfoRow("만기일", Format.fullDate(savings.maturityDate), fontScale)
                    if (size.height >= 156.dp && savings.finalAmount > 0L) {
                        InfoRow("예상 이자", Format.won(status.expectedInterest), fontScale)
                    }
                }
                savings.isOpenEnded -> {
                    InfoRow("목표 금액", if (savings.finalAmount > 0L) Format.won(savings.finalAmount) else "미설정", fontScale)
                    InfoRow("월 납입", if (savings.monthlyAmount > 0L) Format.compactWon(savings.monthlyAmount) else "자유 납입", fontScale)
                    InfoRow("납입 회차", "${status.paidCount}회", fontScale)
                    val next = status.nextDepositDate
                    if (next != null) {
                        InfoRow("다음 납입", Format.shortDate(next), fontScale)
                    } else {
                        InfoRow("가입일", Format.fullDate(savings.startDate), fontScale)
                    }
                }
                savings.type == SavingsType.FREE_INSTALLMENT && savings.freeDepositMode == FreeDepositMode.DIRECT -> {
                    InfoRow("목표 금액", if (savings.finalAmount > 0L) Format.won(savings.finalAmount) else "미설정", fontScale)
                    InfoRow(
                        "남은 기간",
                        remainingPeriodLabel(savings, status, today),
                        fontScale,
                    )
                    InfoRow("연 이율", Format.rate(savings.interestRate), fontScale)
                    InfoRow("만기일", Format.fullDate(savings.maturityDate), fontScale)
                    if (size.height >= 156.dp && savings.finalAmount > 0L) {
                        InfoRow("예상 이자", Format.won(status.expectedInterest), fontScale)
                    }
                }
                else -> {
                    InfoRow("만기 금액", if (savings.finalAmount > 0L) Format.won(savings.finalAmount) else "미설정", fontScale)
                    InfoRow("월 납입", Format.compactWon(savings.monthlyAmount), fontScale)
                    InfoRow("연 이율", Format.rate(savings.interestRate), fontScale)
                    val next = status.nextDepositDate
                    when {
                        status.isMatured -> InfoRow("만기일", Format.fullDate(savings.maturityDate), fontScale)
                        next != null -> InfoRow("다음 납입", Format.shortDate(next), fontScale)
                        else -> InfoRow("만기일", Format.shortDate(savings.maturityDate), fontScale)
                    }
                    if (size.height >= 156.dp) {
                        if (savings.type == SavingsType.YOUTH_POLICY && savings.monthlyBenefit > 0L) {
                            InfoRow("정부 기여", "월 ${Format.compactWon(savings.monthlyBenefit)}", fontScale)
                        } else if (savings.finalAmount > 0L) {
                            InfoRow("예상 이자", Format.won(status.expectedInterest), fontScale)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowContent(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
    size: DpSize,
    fontScale: Float,
) {
    val amount = Format.won(status.displayAmount)
    val showSide = size.width >= ROW_SIDE_MIN_WIDTH
    val compact = size.height < 50.dp
    val sideWidth = if (savings.type == SavingsType.FIXED_DEPOSIT) ROW_DEPOSIT_SIDE_WIDTH else ROW_SIDE_WIDTH
    val amountWidth = (size.width - WIDGET_PADDING * 2 - if (showSide) sideWidth else 0.dp).coerceAtLeast(48.dp)
    Row(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = WIDGET_PADDING, vertical = if (compact) 0.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = widgetDisplayName(savings.name),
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
                modifier = GlanceModifier.width(sideWidth),
                horizontalAlignment = Alignment.End,
            ) {
                val (topText, bottomText, topSize) = when {
                    savings.type == SavingsType.FIXED_DEPOSIT -> {
                        val period = remainingPeriodLabel(savings, status, today)
                        Triple(
                            period,
                            Format.dDay(status.daysToMaturity),
                            fittedFontSize(period, sideWidth, max = 13.5f, fontScale = fontScale),
                        )
                    }
                    savings.isOpenEnded -> {
                        val top = if (savings.finalAmount > 0L) Format.percent(status.progress) else "${status.paidCount}회차"
                        Triple(
                            top,
                            "청약",
                            fittedFontSize(top, sideWidth, max = 15f, fontScale = fontScale),
                        )
                    }
                    else -> Triple(
                        Format.percent(status.progress),
                        Format.dDay(status.daysToMaturity),
                        widgetSp(15f, fontScale),
                    )
                }
                Text(
                    text = topText,
                    style = widgetTextStyle(
                        topSize,
                        GlanceTheme.colors.primary,
                        bold = true,
                        align = TextAlign.End,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = bottomText,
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

@Composable
internal fun WidgetEmptyContent(fontScale: Float = 1f) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .padding(horizontal = WIDGET_PADDING, vertical = widgetVerticalPadding(LocalSize.current)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "등록된 적금이 없어요",
            style = widgetTextStyle(widgetSp(13f, fontScale, maxEffectiveScale = 1f), bold = true, align = TextAlign.Center),
            maxLines = 2,
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = "탭해서 적금을 추가하세요",
            style = widgetTextStyle(
                widgetSp(11f, fontScale, maxEffectiveScale = 1f),
                GlanceTheme.colors.onSurfaceVariant,
                align = TextAlign.Center,
            ),
            maxLines = 2,
        )
    }
}

@Composable
internal fun WidgetBadgePill(text: String, fontScale: Float = 1f) {
    Box(
        modifier = GlanceModifier
            .roundedBackground(GlanceTheme.colors.primaryContainer, WidgetCornerStyle.Pill)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = widgetTextStyle(widgetSp(10.5f, fontScale, maxEffectiveScale = 1f), GlanceTheme.colors.onPrimaryContainer, bold = true),
            maxLines = 1,
        )
    }
}

@Composable
private fun Header(name: String, savings: Savings, status: SavingsStatus, fontScale: Float) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            style = widgetTextStyle(widgetSp(12f, fontScale), bold = true),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(6.dp))
        WidgetBadgePill(widgetBadgeText(savings, status), fontScale)
    }
}

@Composable
private fun AmountLabel(savings: Savings, status: SavingsStatus, fontScale: Float) {
    Text(
        text = widgetAmountLabel(savings, status),
        style = widgetTextStyle(widgetSp(11f, fontScale), GlanceTheme.colors.onSurfaceVariant),
        maxLines = 1,
    )
}

@Composable
internal fun WidgetProgressBar(progress: Double, width: Dp, height: Dp = 6.dp) {
    val clamped = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
    val safeWidth = if (width.value.isFinite()) width.coerceAtLeast(0.dp) else 0.dp
    val safeHeight = if (height.value.isFinite()) height.coerceAtLeast(0.dp) else 0.dp
    Box(
        GlanceModifier.fillMaxWidth().height(safeHeight)
            .roundedBackground(GlanceTheme.colors.surfaceVariant, WidgetCornerStyle.Bar)
            .semantics { contentDescription = "진행률 ${Format.percent(clamped)}" },
    ) {
        if (clamped > 0.0 && safeWidth > 0.dp) {
            Box(
                GlanceModifier
                    .width(safeWidth * clamped.toFloat())
                    .height(safeHeight)
                    .roundedBackground(GlanceTheme.colors.primary, WidgetCornerStyle.Bar),
            ) {}
        }
    }
}

@Composable
private fun ProgressFooter(
    savings: Savings,
    status: SavingsStatus,
    today: LocalDate,
    width: Dp,
    fontScale: Float,
) {
    val detail = progressFooterDetail(savings, status, today)
    val detailSize = fittedFontSize(detail, (width - 42.dp).coerceAtLeast(52.dp), max = 11f, fontScale = fontScale)
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = Format.percent(status.progress),
            style = widgetTextStyle(widgetSp(11f, fontScale), GlanceTheme.colors.primary, bold = true),
            maxLines = 1,
        )
        Text(" · ", style = widgetTextStyle(widgetSp(11f, fontScale), GlanceTheme.colors.onSurfaceVariant), maxLines = 1)
        Text(
            text = detail,
            style = widgetTextStyle(detailSize, GlanceTheme.colors.onSurfaceVariant),
            maxLines = 1,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String, fontScale: Float) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = widgetTextStyle(widgetSp(10.5f, fontScale, maxEffectiveScale = 1f), GlanceTheme.colors.onSurfaceVariant),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            text = value,
            style = widgetTextStyle(
                fittedFontSize(value, INFO_COLUMN_WIDTH - 64.dp, max = 11.5f, fontScale = fontScale),
                bold = true,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun widgetTextStyle(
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

/** Glance에는 글자 자동 축소가 없어서, 글자 폭과 시스템 fontScale을 반영해 한 줄에 들어가는 크기를 고른다. */
internal fun fittedFontSize(
    text: String,
    availableWidth: Dp,
    max: Float,
    fontScale: Float = 1f,
): TextUnit {
    val scale = if (fontScale.isFinite()) fontScale.coerceAtLeast(1f) else 1f
    val safeMax = if (max.isFinite()) max.coerceAtLeast(1f) else 1f
    val upper = (safeMax / scale).coerceAtLeast(1f)
    if (!availableWidth.value.isFinite() || availableWidth.value <= 0f) return 1f.sp
    val em = text.sumOf { c ->
        when {
            c.isDigit() -> 0.6
            c == ',' || c == '.' || c == ' ' -> 0.3
            c.code < 128 -> 0.6
            else -> 1.0
        }
    }
    if (em <= 0.0) return upper.coerceIn(1f, upper).sp
    val raw = availableWidth.value * 0.92f / (em.toFloat() * scale)
    return (if (raw.isFinite()) raw.coerceIn(1f, upper) else upper).sp
}
