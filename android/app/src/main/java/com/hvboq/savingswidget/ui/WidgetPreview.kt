package com.hvboq.savingswidget.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsStatus

internal enum class WidgetPreviewSize(val label: String) {
    Row("한 줄"),
    Small("소형"),
    Wide("와이드"),
}

@Composable
internal fun WidgetPreview(draft: Savings, status: SavingsStatus?) {
    var size by rememberSaveable { mutableStateOf(WidgetPreviewSize.Small) }
    val colors = MaterialTheme.colorScheme
    SectionTitle("홈 위젯 미리보기")
    SegmentedControl(WidgetPreviewSize.entries, size, { it.label }, { size = it })
    Box(
        Modifier
            .fillMaxWidth()
            .background(colors.primaryContainer, CupertinoTheme.groupShape)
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
            shape = CupertinoTheme.groupShape,
            color = colors.surface,
        ) {
            if (status == null) {
                Text(
                    "시작일과 만기일을 확인해 주세요.",
                    Modifier.padding(18.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                when (size) {
                    WidgetPreviewSize.Row -> PreviewRow(draft, status)
                    WidgetPreviewSize.Small -> Box(Modifier.padding(14.dp)) {
                        PreviewBalance(draft, status)
                    }
                    WidgetPreviewSize.Wide -> BoxWithConstraints(Modifier.padding(14.dp)) {
                        if (maxWidth >= 240.dp * LocalDensity.current.fontScale) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PreviewBalance(draft, status, Modifier.weight(1.1f))
                                PreviewDetails(draft, status, Modifier.weight(1f))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                PreviewBalance(draft, status)
                                Hairline(inset = 0.dp)
                                PreviewDetails(draft, status)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRow(draft: Savings, status: SavingsStatus) {
    val colors = MaterialTheme.colorScheme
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
                draft.name,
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
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                Format.percent(status.progress),
                style = MaterialTheme.typography.titleMedium,
                color = colors.primary,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
            Text(
                Format.dDay(status.daysToMaturity),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PreviewBalance(draft: Savings, status: SavingsStatus, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().heightIn(min = 130.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                draft.name,
                Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
            )
            Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Text(
                    Format.dDay(status.daysToMaturity),
                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column {
            Text(
                if (status.isMatured) "만기 금액" else "현재 금액",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    Format.percent(status.progress),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                )
                Text(
                    "${status.paidCount}/${status.totalCount}회",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PreviewDetails(draft: Savings, status: SavingsStatus, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PreviewLine("만기 금액", Format.won(draft.finalAmount))
        PreviewLine("월 납입", Format.compactWon(draft.monthlyAmount))
        PreviewLine("연 이율", Format.rate(draft.interestRate))
        when {
            status.isMatured -> PreviewLine("만기일", Format.fullDate(draft.maturityDate))
            status.nextDepositDate != null -> PreviewLine("다음 납입", Format.shortDate(status.nextDepositDate))
            else -> PreviewLine("만기일", Format.shortDate(draft.maturityDate))
        }
        if (draft.finalAmount > 0L) {
            PreviewLine("예상 이자", Format.won(status.expectedInterest))
        }
    }
}

@Composable
private fun PreviewLine(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
            overflow = TextOverflow.Ellipsis,
        )
    }
}
