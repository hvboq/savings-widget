package com.hvboq.savingswidget.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.FreeDepositMode
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsStatus
import com.hvboq.savingswidget.model.SavingsType
import com.hvboq.savingswidget.widget.progressFooterDetail
import com.hvboq.savingswidget.widget.remainingPeriodLabel
import com.hvboq.savingswidget.widget.widgetAmountLabel
import com.hvboq.savingswidget.widget.widgetBadgeText
import com.hvboq.savingswidget.widget.widgetDisplayName
import java.time.LocalDate

enum class WidgetPreviewSize(val label: String) {
    Row("한 줄"),
    Small("소형"),
    Wide("와이드"),
}

@Composable
internal fun WidgetPreview(
    draft: Savings,
    status: SavingsStatus?,
    today: LocalDate = LocalDate.now(),
    initialSize: WidgetPreviewSize = WidgetPreviewSize.Small,
) {
    var size by rememberSaveable { mutableStateOf(initialSize) }
    val colors = MaterialTheme.colorScheme
    SectionTitle("홈 위젯 미리보기")
    SegmentedControl(WidgetPreviewSize.entries, size, { it.label }, { size = it })
    Box(
        Modifier
            .fillMaxWidth()
            .background(colors.primaryContainer, CupertinoTheme.cardShape)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val maxCardWidth = when (size) {
            WidgetPreviewSize.Row -> 320.dp
            WidgetPreviewSize.Small -> 184.dp
            WidgetPreviewSize.Wide -> 420.dp
        }
        Surface(
            Modifier
                .widthIn(max = maxCardWidth)
                .fillMaxWidth()
                .animateContentSize(),
            shape = RoundedCornerShape(22.dp),
            color = colors.surface,
            shadowElevation = 6.dp,
            border = BorderStroke(CupertinoTheme.hairline, colors.outlineVariant.copy(alpha = 0.45f)),
        ) {
            if (status == null) {
                Text(
                    "시작일과 만기일을 확인해 주세요.",
                    Modifier.padding(18.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                when (size) {
                    WidgetPreviewSize.Row -> PreviewRow(draft, status, today)
                    WidgetPreviewSize.Small -> Box(Modifier.padding(14.dp)) {
                        PreviewBalance(draft, status, today)
                    }
                    WidgetPreviewSize.Wide -> BoxWithConstraints(Modifier.padding(14.dp)) {
                        if (maxWidth >= 250.dp) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PreviewBalance(draft, status, today, Modifier.weight(1f))
                                PreviewDetails(draft, status, today, Modifier.weight(1f))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PreviewBalance(draft, status, today)
                                Hairline(inset = 0.dp)
                                PreviewDetails(draft, status, today)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRow(draft: Savings, status: SavingsStatus, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val isDeposit = draft.type == SavingsType.FIXED_DEPOSIT
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                widgetDisplayName(draft.name),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                Format.won(status.displayAmount),
                Modifier.fillMaxWidth(),
                maxLines = 1,
                style = MaterialTheme.typography.titleLarge,
                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 20.sp),
            )
        }
        val (topText, bottomText) = when {
            isDeposit -> remainingPeriodLabel(draft, status, today) to Format.dDay(status.daysToMaturity)
            draft.isOpenEnded -> (if (draft.finalAmount > 0L) Format.percent(status.progress) else "${status.paidCount}회차") to "청약"
            else -> Format.percent(status.progress) to Format.dDay(status.daysToMaturity)
        }
        Column(
            modifier = if (isDeposit) Modifier.widthIn(min = 78.dp, max = 110.dp) else Modifier,
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                topText,
                style = MaterialTheme.typography.titleMedium,
                color = colors.primary,
                textAlign = TextAlign.End,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 16.sp),
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                bottomText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PreviewBalance(
    draft: Savings,
    status: SavingsStatus,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().heightIn(min = 130.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                widgetDisplayName(draft.name),
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
            )
            Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Text(
                    widgetBadgeText(draft, status),
                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column {
            Text(
                widgetAmountLabel(draft, status),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                Format.won(status.displayAmount),
                Modifier.fillMaxWidth(),
                maxLines = 1,
                style = MaterialTheme.typography.headlineMedium,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 26.sp),
            )
            Spacer(Modifier.height(6.dp))
            ProgressTrack(status.progress)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Format.percent(status.progress),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                    maxLines = 1,
                )
                Text(
                    progressFooterDetail(draft, status, today),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.sp),
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PreviewDetails(
    draft: Savings,
    status: SavingsStatus,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            draft.type == SavingsType.FIXED_DEPOSIT -> {
                val maturityAmount = if (draft.finalAmount > 0L) draft.finalAmount else draft.currentAmount
                PreviewLine("만기 금액", Format.won(maturityAmount))
                PreviewLine(
                    "남은 기간",
                    remainingPeriodLabel(draft, status, today),
                )
                PreviewLine("연 이율", Format.rate(draft.interestRate))
                PreviewLine("만기일", Format.fullDate(draft.maturityDate))
                if (draft.finalAmount > 0L) {
                    PreviewLine("예상 이자", Format.won(status.expectedInterest))
                }
            }
            draft.isOpenEnded -> {
                PreviewLine("목표 금액", if (draft.finalAmount > 0L) Format.won(draft.finalAmount) else "미설정")
                PreviewLine("월 납입", if (draft.monthlyAmount > 0L) Format.compactWon(draft.monthlyAmount) else "자유 납입")
                PreviewLine("납입 회차", "${status.paidCount}회")
                if (status.nextDepositDate != null) {
                    PreviewLine("다음 납입", Format.shortDate(status.nextDepositDate))
                } else {
                    PreviewLine("가입일", Format.fullDate(draft.startDate))
                }
            }
            draft.type == SavingsType.FREE_INSTALLMENT && draft.freeDepositMode == FreeDepositMode.DIRECT -> {
                PreviewLine("목표 금액", if (draft.finalAmount > 0L) Format.won(draft.finalAmount) else "미설정")
                PreviewLine(
                    "남은 기간",
                    remainingPeriodLabel(draft, status, today),
                )
                PreviewLine("연 이율", Format.rate(draft.interestRate))
                PreviewLine("만기일", Format.fullDate(draft.maturityDate))
                if (draft.finalAmount > 0L) {
                    PreviewLine("예상 이자", Format.won(status.expectedInterest))
                }
            }
            else -> {
                PreviewLine("만기 금액", if (draft.finalAmount > 0L) Format.won(draft.finalAmount) else "미설정")
                PreviewLine("월 납입", Format.compactWon(draft.monthlyAmount))
                PreviewLine("연 이율", Format.rate(draft.interestRate))
                when {
                    status.isMatured -> PreviewLine("만기일", Format.fullDate(draft.maturityDate))
                    status.nextDepositDate != null -> PreviewLine("다음 납입", Format.shortDate(status.nextDepositDate))
                    else -> PreviewLine("만기일", Format.shortDate(draft.maturityDate))
                }
                if (draft.type == SavingsType.YOUTH_POLICY && draft.monthlyBenefit > 0L) {
                    PreviewLine("정부 기여", "월 ${Format.compactWon(draft.monthlyBenefit)}")
                }
                if (draft.finalAmount > 0L) {
                    PreviewLine("예상 이자", Format.won(status.expectedInterest))
                }
            }
        }
    }
}

@Composable
private fun PreviewLine(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            value,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.End,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 11.sp),
            overflow = TextOverflow.Ellipsis,
        )
    }
}
