package com.hvboq.savingswidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SavingsListScreen(
    items: List<Savings>?,
    today: LocalDate,
    canPinWidget: Boolean,
    onAdd: () -> Unit,
    onEdit: (Savings) -> Unit,
    onDelete: (Savings) -> Unit = {},
    onPinWidget: () -> Unit,
) {
    val state = rememberLazyListState()
    val compact by remember { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    val scrolled by remember { derivedStateOf { state.canScrollBackward } }
    var filter by rememberSaveable { mutableStateOf(SavingsFilter.All) }
    var sort by rememberSaveable { mutableStateOf(SavingsSort.Default) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingIds by remember { mutableStateOf(emptySet<String>()) }
    val portfolio = remember(items, today) { items?.let { SavingsPortfolio(it, today) } }
    val visible = remember(portfolio, filter, sort) {
        portfolio?.visibleEntries(filter, sort).orEmpty()
    }
    val pendingDelete = pendingDeleteId?.let { id -> items?.firstOrNull { it.id == id } }
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(items) {
        val currentIds = items?.mapTo(mutableSetOf()) { it.id }.orEmpty()
        val remaining = deletingIds.intersect(currentIds)
        if (remaining.size != deletingIds.size) {
            deletingIds = remaining
        }
    }

    // 비동기 삭제가 실패하거나 반영되지 않는 예외 상황에서도 카드가 영구 잠기지 않도록 보호한다.
    LaunchedEffect(deletingIds) {
        if (deletingIds.isNotEmpty()) {
            delay(2_000L)
            deletingIds = emptySet()
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            CupertinoBar("내 적금", showTitle = compact, showDivider = scrolled) {
                if (canPinWidget && !items.isNullOrEmpty()) {
                    TextButton(onClick = onPinWidget) { Text("위젯 추가", color = colors.secondary) }
                }
                IconButton(onClick = onAdd) {
                    Box(Modifier.size(30.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_add), "적금 추가", Modifier.size(22.dp), tint = colors.onPrimary)
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = state,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "title") {
                    Text(
                        "내 적금",
                        Modifier.padding(bottom = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge,
                    )
                }
                when {
                    portfolio == null -> item {
                        Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    portfolio.entries.isEmpty() -> item { EmptyState(onAdd) }
                    else -> {
                        item(key = "portfolio") { PortfolioCard(portfolio, today) }
                        item(key = "filter") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    SectionTitle("적금 목록")
                                    Text(
                                        "${visible.size}건",
                                        Modifier.padding(end = 4.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                SegmentedControl(SavingsFilter.entries, filter, { it.label }, { filter = it })
                                SortPillRow(selected = sort, onSelect = { sort = it })
                            }
                        }
                        if (visible.isEmpty()) {
                            item {
                                GroupCard {
                                    Text(
                                        if (filter == SavingsFilter.Matured) "만기된 적금이 없어요" else "진행 중인 적금이 없어요",
                                        Modifier.fillMaxWidth().padding(28.dp),
                                        textAlign = TextAlign.Center,
                                        color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                        items(visible, key = { "account-${it.savings.id}" }) { entry ->
                            SwipeableSavingsCard(
                                entry = entry,
                                isPendingDelete = pendingDeleteId == entry.savings.id,
                                isDeleting = entry.savings.id in deletingIds,
                                onEdit = { onEdit(entry.savings) },
                                onRequestDelete = {
                                    if (entry.savings.id !in deletingIds) {
                                        pendingDeleteId = entry.savings.id
                                    }
                                },
                            )
                        }
                        item {
                            Text(
                                "카드를 왼쪽으로 밀어 적금을 삭제할 수 있어요. 홈 화면을 길게 눌러 적금 위젯을 추가해 보세요.",
                                Modifier.padding(horizontal = 4.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingDelete != null) {
        DeleteSavingsDialog(
            savingsName = pendingDelete.name,
            onDismiss = { pendingDeleteId = null },
            onConfirm = {
                val target = pendingDelete
                deletingIds = deletingIds + target.id
                pendingDeleteId = null
                onDelete(target)
            },
        )
    }
}

@Composable
private fun SortPillRow(selected: SavingsSort, onSelect: (SavingsSort) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SavingsSort.entries.forEach { option ->
            val isSelected = option == selected
            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        onClick = {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(option)
                            }
                        },
                    )
                    .heightIn(min = 36.dp),
                shape = CircleShape,
                color = if (isSelected) colors.primaryContainer else colors.surface,
                contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            ) {
                Box(
                    Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(option.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PortfolioCard(portfolio: SavingsPortfolio, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    GroupCard {
        Column(Modifier.fillMaxWidth().background(colors.primaryContainer).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_savings_book), null, Modifier.size(22.dp), tint = colors.onPrimaryContainer)
                Text("포트폴리오", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
                Text("${Format.shortDate(today)} 기준", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer)
            }
            Spacer(Modifier.height(20.dp))
            Text("총 현재 예상 금액", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer)
            Text(
                Format.won(portfolio.displayTotal),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onPrimaryContainer,
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 34.sp),
                maxLines = 1,
            )
            if (portfolio.displayTotal != portfolio.principal) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "납입 원금 ${Format.won(portfolio.principal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onPrimaryContainer.copy(alpha = 0.82f),
                )
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "전체 진행률",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Text(Format.percent(portfolio.progress), style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            ProgressTrack(portfolio.progress)
        }
        Hairline()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("만기 목표액", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(
                    Format.won(portfolio.target),
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelLarge,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp),
                    maxLines = 1,
                )
            }
            Column(Modifier.weight(1f)) {
                Text("예상 세후 이자", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(
                    Format.won(portfolio.interest),
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelLarge,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp),
                    maxLines = 1,
                )
            }
        }
        val event = when {
            portfolio.nextDeposit != null -> "다음 납입  ${Format.fullDate(portfolio.nextDeposit)}"
            portfolio.nearestMaturity != null -> "가까운 만기  ${Format.dDay(portfolio.nearestMaturity)}"
            else -> "모두 만기"
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                Text(event, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
            }
            if (portfolio.maturedCount > 0 && portfolio.activeCount > 0) {
                Surface(shape = CircleShape, color = colors.surfaceVariant, contentColor = colors.onSurfaceVariant) {
                    Text(
                        "진행 ${portfolio.activeCount} · 만기 ${portfolio.maturedCount}",
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeableSavingsCard(
    entry: SavingsEntry,
    isPendingDelete: Boolean,
    isDeleting: Boolean,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState()
    val keepDismissed = isPendingDelete || isDeleting

    LaunchedEffect(keepDismissed, dismissState.currentValue) {
        if (!keepDismissed && dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            try {
                dismissState.reset()
            } finally {
                if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                    withContext(NonCancellable) {
                        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                    }
                }
            }
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.clip(CupertinoTheme.groupShape),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        gesturesEnabled = !isDeleting,
        onDismiss = { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart && !keepDismissed) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onRequestDelete()
            }
        },
        backgroundContent = {
            val reveal = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart ||
                dismissState.currentValue == SwipeToDismissBoxValue.EndToStart
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (reveal) colors.error else Color.Transparent, CupertinoTheme.groupShape)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (reveal) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(18.dp), tint = Color.White)
                        Text("삭제", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        },
    ) {
        SavingsCard(
            entry = entry,
            onClick = onEdit,
            onRequestDelete = onRequestDelete,
        )
    }
}

@Composable
private fun SavingsCard(
    entry: SavingsEntry,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val (savings, status) = entry
    val colors = MaterialTheme.colorScheme
    GroupCard {
        Column(
            Modifier
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("적금 삭제") {
                            onRequestDelete()
                            true
                        },
                    )
                }
                .clickable(role = Role.Button, onClickLabel = "적금 수정", onClick = onClick)
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    savings.name,
                    Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                    Text(
                        Format.dDay(status.daysToMaturity),
                        Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (status.isMatured) "만기 금액" else "현재 금액",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                Format.won(status.displayAmount),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineMedium,
                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 28.sp),
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            ProgressTrack(status.progress)
            Spacer(Modifier.height(6.dp))
            Text(
                "${Format.percent(status.progress)} · ${status.paidCount}/${status.totalCount}회 · 목표 ${Format.won(savings.finalAmount)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Hairline(Modifier.padding(vertical = 10.dp), inset = 0.dp)
            val schedule = status.nextDepositDate?.let { "다음 납입 ${Format.shortDate(it)}" }
                ?: "만기일 ${Format.fullDate(savings.maturityDate)}"
            Text(
                "월 ${Format.compactWon(savings.monthlyAmount)} · 연 ${Format.rate(savings.interestRate)} · $schedule",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    GroupCard {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(66.dp).background(colors.primaryContainer, CupertinoTheme.groupShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_savings_book), null, Modifier.size(38.dp), tint = colors.primary)
            }
            Text("등록된 적금이 없어요", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                "첫 적금을 추가하면 현재 원금과 다음 납입일을 홈 화면에서 확인할 수 있어요.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onAdd, shape = CupertinoTheme.groupShape) { Text("적금 추가") }
        }
    }
}
