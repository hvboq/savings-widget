package com.hvboq.savingswidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.FreeDepositMode
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsType
import com.hvboq.savingswidget.widget.progressFooterDetail
import com.hvboq.savingswidget.widget.widgetBadgeText
import com.hvboq.savingswidget.widget.widgetDisplayName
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
    onPinPortfolioWidget: (() -> Unit)? = null,
) {
    val state = rememberLazyListState()
    val compact by remember { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    val scrolled by remember { derivedStateOf { state.canScrollBackward } }
    var filter by rememberSaveable { mutableStateOf(SavingsFilter.All) }
    var sort by rememberSaveable { mutableStateOf(SavingsSort.Default) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var pinMenuExpanded by remember { mutableStateOf(false) }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingIds by remember { mutableStateOf(emptySet<String>()) }
    val portfolio = remember(items, today) { items?.let { SavingsPortfolio(it, today) } }
    val visible = remember(portfolio, filter, sort) {
        portfolio?.visibleEntries(filter, sort).orEmpty()
    }
    val visibleWithKeys = remember(visible) {
        val counts = HashMap<String, Int>(visible.size)
        visible.map { entry ->
            val id = entry.savings.id
            val seen = counts[id] ?: 0
            counts[id] = seen + 1
            val itemKey = if (seen == 0) "account-$id" else "account-$id#$seen"
            entry to itemKey
        }
    }
    val pendingDelete = pendingDeleteId?.let { id -> items?.firstOrNull { it.id == id } }
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(items) {
        val loaded = items ?: return@LaunchedEffect
        val currentIds = loaded.mapTo(mutableSetOf()) { it.id }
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
                    if (onPinPortfolioWidget == null) {
                        CupertinoNavTextButton("위젯 추가", onClick = onPinWidget)
                    } else {
                        Box {
                            CupertinoNavTextButton("위젯 추가", onClick = { pinMenuExpanded = true })
                            DropdownMenu(
                                expanded = pinMenuExpanded,
                                onDismissRequest = { pinMenuExpanded = false },
                                shape = CupertinoTheme.groupShape,
                                containerColor = colors.surface,
                                shadowElevation = 8.dp,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("단일 적금 위젯", style = MaterialTheme.typography.bodyMedium) },
                                    onClick = {
                                        pinMenuExpanded = false
                                        onPinWidget()
                                    },
                                )
                                Hairline(inset = 12.dp)
                                DropdownMenuItem(
                                    text = { Text("적금 모아보기 위젯", style = MaterialTheme.typography.bodyMedium) },
                                    onClick = {
                                        pinMenuExpanded = false
                                        onPinPortfolioWidget()
                                    },
                                )
                            }
                        }
                    }
                }
                if (!items.isNullOrEmpty()) {
                    Box {
                        val sortActive = sort != SavingsSort.Default
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(if (sortActive) colors.primaryContainer else Color.Transparent, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_sort_circle),
                                    contentDescription = "적금 정렬 (${sort.label})",
                                    modifier = Modifier.size(22.dp),
                                    tint = colors.primary,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            shape = CupertinoTheme.groupShape,
                            containerColor = colors.surface,
                            shadowElevation = 8.dp,
                        ) {
                            SavingsSort.entries.forEachIndexed { index, option ->
                                val selected = option == sort
                                DropdownMenuItem(
                                    modifier = Modifier.semantics { this.selected = selected },
                                    text = {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            ),
                                            color = if (selected) colors.primary else colors.onSurface,
                                        )
                                    },
                                    trailingIcon = if (selected) {
                                        {
                                            Icon(
                                                painterResource(R.drawable.ic_check),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = colors.primary,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        if (sort != option) {
                                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            sort = option
                                        }
                                        sortMenuExpanded = false
                                    },
                                )
                                if (index < SavingsSort.entries.lastIndex) {
                                    Hairline()
                                }
                            }
                        }
                    }
                }
                IconButton(onClick = onAdd) {
                    Box(Modifier.size(28.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_add), "적금 추가", Modifier.size(20.dp), tint = colors.onPrimary)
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
                            CircularProgressIndicator(color = colors.primary)
                        }
                    }
                    portfolio.entries.isEmpty() -> item { EmptyState(onAdd) }
                    else -> {
                        item(key = "portfolio") { PortfolioCard(portfolio, today) }
                        item(key = "filter") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "적금 목록",
                                        modifier = Modifier.semantics { heading() },
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        "${visible.size}건",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                                SegmentedControl(SavingsFilter.entries, filter, { it.label }, { filter = it })
                                if (sort != SavingsSort.Default) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            "${sort.label}으로 정렬됨",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        Text(
                                            "기본순",
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable(role = Role.Button) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                                    sort = SavingsSort.Default
                                                }
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.primary,
                                        )
                                    }
                                }
                            }
                        }
                        if (visible.isEmpty()) {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = CupertinoTheme.cardShape,
                                    color = colors.surface,
                                ) {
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
                        items(visibleWithKeys, key = { (_, itemKey) -> itemKey }) { (entry, _) ->
                            SwipeableSavingsCard(
                                entry = entry,
                                today = today,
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
private fun PortfolioCard(portfolio: SavingsPortfolio, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val statusBadgeText = when {
        portfolio.activeCount > 0 && portfolio.maturedCount > 0 ->
            "진행 ${portfolio.activeCount} · 만기 ${portfolio.maturedCount}"
        portfolio.maturedCount > 0 -> "만기 ${portfolio.maturedCount}개"
        else -> "총 ${portfolio.entries.size}개"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CupertinoTheme.cardShape,
        color = colors.primaryContainer,
    ) {
        Box(Modifier.fillMaxWidth()) {
            CoinLinesWatermark(
                color = colors.primary.copy(alpha = 0.22f),
                modifier = Modifier.matchParentSize(),
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ic_savings_book), null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
                    Text("총 현재 예상 금액", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
                    Surface(
                        shape = CircleShape,
                        color = colors.onPrimaryContainer.copy(alpha = 0.1f),
                        contentColor = colors.onPrimaryContainer,
                    ) {
                        Text(
                            statusBadgeText,
                            Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        Format.won(portfolio.displayTotal),
                        Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onPrimaryContainer,
                        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 34.sp),
                        maxLines = 1,
                    )
                    if (portfolio.displayTotal != portfolio.principal) {
                        Text(
                            "납입 원금 ${Format.won(portfolio.principal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProgressTrack(
                        progress = portfolio.progress,
                        height = 6.dp,
                        trackColor = colors.onPrimaryContainer.copy(alpha = 0.14f),
                        progressColor = colors.primary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "목표 ${Format.won(portfolio.target)}",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp),
                            maxLines = 1,
                        )
                        Text(Format.percent(portfolio.progress), style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
                    }
                }
                HorizontalDivider(thickness = CupertinoTheme.hairline, color = colors.onPrimaryContainer.copy(alpha = 0.14f))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "예상 세후 이자",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                        Text(
                            Format.won(portfolio.interest),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onPrimaryContainer,
                            textAlign = TextAlign.End,
                            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp),
                            maxLines = 1,
                        )
                    }
                    val event = when {
                        portfolio.nextDeposit != null -> "다음 납입 ${Format.shortDate(portfolio.nextDeposit)}"
                        portfolio.nearestMaturity != null -> "가까운 만기 ${Format.dDay(portfolio.nearestMaturity)}"
                        portfolio.activeCount > 0 -> "진행 중"
                        else -> "모두 만기"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surface.copy(alpha = 0.72f),
                            contentColor = colors.onPrimaryContainer,
                        ) {
                            Text(event, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${Format.shortDate(today)} 기준",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimaryContainer.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeableSavingsCard(
    entry: SavingsEntry,
    today: LocalDate,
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
        modifier = Modifier.clip(CupertinoTheme.cardShape),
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
                    .background(if (reveal) colors.error else Color.Transparent, CupertinoTheme.cardShape)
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
            today = today,
            onClick = onEdit,
            onRequestDelete = onRequestDelete,
        )
    }
}

@Composable
private fun SavingsCard(
    entry: SavingsEntry,
    today: LocalDate,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val (savings, status) = entry
    val colors = MaterialTheme.colorScheme
    val amountLabel = when {
        status.isMatured && (savings.type == SavingsType.REGULAR_INSTALLMENT || savings.finalAmount > 0L) -> "만기 금액"
        savings.type == SavingsType.FIXED_DEPOSIT -> "정기예금 · 예치 원금"
        savings.type == SavingsType.REGULAR_INSTALLMENT -> "현재 예상 금액"
        else -> "${savings.type.shortTitle} · ${if (savings.usesAutoMonthlyAccrual) "현재 예상 금액" else "현재 금액"}"
    }
    val progressLeft = "${Format.percent(status.progress)} · ${progressFooterDetail(savings, status, today)}"
    val targetText = when {
        savings.type == SavingsType.FIXED_DEPOSIT ->
            if (savings.finalAmount > 0L) "만기 ${Format.compactWon(savings.finalAmount)}" else "원금 ${Format.compactWon(savings.currentAmount)}"
        savings.finalAmount <= 0L && (savings.isOpenEnded || savings.type == SavingsType.FREE_INSTALLMENT) -> "목표 미설정"
        else -> "목표 ${Format.compactWon(savings.finalAmount)}"
    }
    val metaText = when {
        savings.type == SavingsType.FIXED_DEPOSIT ->
            if (savings.taxType.isSkipped) "연 ${Format.rate(savings.interestRate)}" else "연 ${Format.rate(savings.interestRate)} · ${savings.taxType.shortTitle}"
        savings.type == SavingsType.FREE_INSTALLMENT && savings.freeDepositMode == FreeDepositMode.DIRECT ->
            "자유 납입 · 연 ${Format.rate(savings.interestRate)}"
        savings.isOpenEnded && savings.monthlyAmount <= 0L ->
            "자유 납입 · 연 ${Format.rate(savings.interestRate)}"
        savings.type == SavingsType.YOUTH_POLICY && savings.monthlyBenefit > 0L ->
            "월 ${Format.compactWon(savings.monthlyAmount)} (+${Format.compactWon(savings.monthlyBenefit)}) · 연 ${Format.rate(savings.interestRate)}"
        else -> "월 ${Format.compactWon(savings.monthlyAmount)} · 연 ${Format.rate(savings.interestRate)}"
    }
    val schedule = when {
        status.nextDepositDate != null -> "다음 납입 ${Format.shortDate(status.nextDepositDate)}"
        savings.isOpenEnded -> "만기 없음"
        else -> "만기 ${Format.shortDate(savings.maturityDate)}"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CupertinoTheme.cardShape,
        color = colors.surface,
    ) {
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
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    widgetDisplayName(savings.name),
                    Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                    Text(
                        widgetBadgeText(savings, status),
                        Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = CupertinoTheme.chevronColor(),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                amountLabel,
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                Format.won(status.displayAmount),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineMedium,
                autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = 28.sp),
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            ProgressTrack(status.progress)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    progressLeft,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    targetText,
                    Modifier.weight(1.2f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Hairline(Modifier.padding(vertical = 10.dp), inset = 0.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    metaText,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 13.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    schedule,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CupertinoTheme.cardShape,
        color = colors.surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 38.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.height(140.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(width = 150.dp, height = 91.dp)
                        .offset(y = (-6).dp)
                        .rotate(-12f)
                        .background(colors.primaryContainer, RoundedCornerShape(15.dp)),
                )
                Box(
                    Modifier
                        .size(width = 155.dp, height = 94.dp)
                        .rotate(5f)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(colors.primary, colors.primary.copy(alpha = 0.84f)),
                            ),
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    CoinLinesWatermark(Color.White.copy(alpha = 0.33f), Modifier.matchParentSize())
                    Icon(
                        painterResource(R.drawable.ic_savings_book),
                        contentDescription = null,
                        modifier = Modifier.padding(start = 20.dp).size(40.dp),
                        tint = Color.White,
                    )
                }
            }
            Text("첫 적금을 등록해 보세요", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                "납입할 때마다 쌓이는 원금과\n만기까지 남은 날을 확인할 수 있어요.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onAdd,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.padding(end = 6.dp).size(18.dp))
                Text("적금 추가", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
