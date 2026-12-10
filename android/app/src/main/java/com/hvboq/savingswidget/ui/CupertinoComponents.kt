package com.hvboq.savingswidget.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.hvboq.savingswidget.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CupertinoBar(
    title: String,
    showTitle: Boolean = true,
    showDivider: Boolean = true,
    navigation: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val barColor by animateColorAsState(
        targetValue = if (showDivider) colors.surface.copy(alpha = 0.94f) else colors.background,
        label = "상단 바 배경",
    )
    Column {
        CenterAlignedTopAppBar(
            expandedHeight = 46.dp,
            title = {
                AnimatedVisibility(showTitle, enter = fadeIn(), exit = fadeOut()) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            navigationIcon = navigation,
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = barColor),
        )
        HorizontalDivider(
            thickness = CupertinoTheme.hairline,
            color = if (showDivider) colors.outlineVariant else Color.Transparent,
        )
    }
}

@Composable
internal fun CupertinoBackButton(label: String = "뒤로", onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = null, Modifier.size(20.dp), tint = color)
        Spacer(Modifier.width(2.dp))
        Text(label, color = color, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun CupertinoNavTextButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    bold: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            color = if (enabled) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.4f),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = CupertinoTheme.groupShape, color = MaterialTheme.colorScheme.surface) {
        Column(content = content)
    }
}

@Composable
internal fun Hairline(modifier: Modifier = Modifier, inset: Dp = 16.dp) {
    HorizontalDivider(modifier.padding(start = inset), thickness = CupertinoTheme.hairline, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .padding(start = 16.dp, top = 2.dp, bottom = 2.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun DetailRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            Modifier.weight(1.35f),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
internal fun ProgressTrack(
    progress: Double,
    height: Dp = 5.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    progressColor: Color = MaterialTheme.colorScheme.primary,
) {
    val fraction = if (progress.isFinite()) progress.coerceIn(0.0, 1.0).toFloat() else 0f
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .progressSemantics(fraction)
            .clip(shape)
            .background(trackColor),
    ) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(progressColor, shape))
    }
}

@Composable
internal fun <T> SegmentedControl(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val thumbColor = CupertinoTheme.segmentedThumbColor()
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(CupertinoTheme.fillTertiary())
            .padding(2.dp),
    ) {
        val width = maxWidth / options.size
        val index = options.indexOf(selected)
        val offset by animateDpAsState(
            targetValue = width * index.coerceAtLeast(0),
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 500f),
            label = "선택 위치",
        )
        if (index >= 0) {
            Box(Modifier.matchParentSize()) {
                Surface(
                    modifier = Modifier
                        .offset { IntOffset(offset.roundToPx(), 0) }
                        .width(width)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(7.dp),
                    color = thumbColor,
                    shadowElevation = 1.5.dp,
                ) {}
            }
        }
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { optionIndex, option ->
                val isSelected = option == selected
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .selectable(selected = isSelected, role = Role.Tab, onClick = {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(option)
                            }
                        })
                        .heightIn(min = 32.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(option),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp),
                    )
                }
                if (optionIndex < options.lastIndex) {
                    val hideDivider = index == optionIndex || index == optionIndex + 1
                    Box(
                        Modifier
                            .width(CupertinoTheme.hairline)
                            .height(14.dp)
                            .background(if (hideDivider) Color.Transparent else colors.outlineVariant.copy(alpha = 0.7f)),
                    )
                }
            }
        }
    }
}

@Composable
internal fun Suggestion(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clickable(role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.size(18.dp).background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(12.dp), tint = colors.primary)
        }
        Text(
            text = text,
            color = colors.primary,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp),
        )
    }
}

@Composable
internal fun DeleteSavingsDialog(
    savingsName: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val displayName = deletionDisplayName(savingsName)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
            shape = CupertinoTheme.alertShape,
            color = colors.surface,
            shadowElevation = 12.dp,
        ) {
            Column {
                Text(
                    "적금을 삭제할까요?",
                    Modifier.fillMaxWidth().padding(top = 20.dp, start = 16.dp, end = 16.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    "‘$displayName’의 적금 기록이 삭제돼요.",
                    Modifier.fillMaxWidth().padding(top = 6.dp, start = 16.dp, end = 16.dp, bottom = 18.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Hairline(inset = 0.dp)
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "취소",
                            color = colors.primary,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                        )
                    }
                    VerticalDivider(
                        modifier = Modifier.fillMaxHeight(),
                        thickness = CupertinoTheme.hairline,
                        color = colors.outlineVariant,
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                onConfirm()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("삭제", color = colors.error, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

/** Apple Wallet 동전 카드 각인을 본뜬 동심원 워터마크. */
@Composable
internal fun CoinLinesWatermark(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val center = Offset(size.width, size.height * 0.12f)
        val stroke = 0.7.dp.toPx()
        for (n in 0 until 14) {
            drawCircle(
                color = color,
                radius = (22 + n * 7).dp.toPx(),
                center = center,
                style = Stroke(width = stroke),
            )
        }
    }
}
