package com.hvboq.savingswidget.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CupertinoBar(
    title: String,
    showTitle: Boolean = true,
    showDivider: Boolean = true,
    navigation: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column {
        CenterAlignedTopAppBar(
            expandedHeight = 48.dp,
            title = {
                AnimatedVisibility(showTitle, enter = fadeIn(), exit = fadeOut()) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
            },
            navigationIcon = navigation,
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        HorizontalDivider(
            thickness = CupertinoTheme.hairline,
            color = if (showDivider) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.background,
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
        text, Modifier.padding(start = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
internal fun DetailRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.35f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
    }
}

@Composable
internal fun ProgressTrack(progress: Double) {
    val fraction = progress.coerceIn(0.0, 1.0).toFloat()
    val shape = RoundedCornerShape(50)
    Box(Modifier.fillMaxWidth().height(5.dp).progressSemantics(fraction)
        .clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary, shape))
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
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .background(colors.surfaceVariant).padding(3.dp)) {
        val width = maxWidth / options.size
        val index = options.indexOf(selected)
        val offset by animateDpAsState(width * index.coerceAtLeast(0), label = "선택 위치")
        if (index >= 0) {
            Box(Modifier.matchParentSize()) {
                Box(Modifier.offset { IntOffset(offset.roundToPx(), 0) }.width(width).fillMaxHeight()
                    .background(colors.surfaceContainerHigh, RoundedCornerShape(9.dp)))
            }
        }
        Row(Modifier.selectableGroup()) {
            options.forEach { option ->
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                        .selectable(selected = option == selected, role = Role.Tab, onClick = {
                            if (option != selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(option)
                            }
                        })
                        .heightIn(min = 44.dp).padding(horizontal = 2.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(option), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun Suggestion(text: String, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    TextButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onClick()
        },
        modifier = Modifier.padding(start = 8.dp, end = 8.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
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
        GroupCard(Modifier.widthIn(max = 320.dp)) {
            Text(
                "적금을 삭제할까요?",
                Modifier.fillMaxWidth().padding(top = 22.dp, start = 16.dp, end = 16.dp),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                "‘$displayName’의 저축 기록이 삭제돼요.",
                Modifier.fillMaxWidth().padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Hairline(inset = 0.dp)
            Row {
                TextButton(onClick = onDismiss, Modifier.weight(1f)) {
                    Text("취소", color = colors.secondary)
                }
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onConfirm()
                    },
                    Modifier.weight(1f),
                ) {
                    Text("삭제", color = colors.error)
                }
            }
        }
    }
}
