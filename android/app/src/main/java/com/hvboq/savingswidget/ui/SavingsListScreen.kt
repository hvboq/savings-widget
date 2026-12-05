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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import java.time.LocalDate

@Composable
fun SavingsListScreen(
    items: List<Savings>?,
    today: LocalDate,
    canPinWidget: Boolean,
    onAdd: () -> Unit,
    onEdit: (Savings) -> Unit,
    onPinWidget: () -> Unit,
) {
    val state = rememberLazyListState()
    val compact by remember { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    val scrolled by remember { derivedStateOf { state.canScrollBackward } }
    var filter by rememberSaveable { mutableStateOf(SavingsFilter.All) }
    val portfolio = remember(items, today) { items?.let { SavingsPortfolio(it, today) } }
    val visible = remember(portfolio, filter) { portfolio?.entries.orEmpty().filter { filter.includes(it.status) } }
    val colors = MaterialTheme.colorScheme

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
                    Text("내 적금", Modifier.padding(bottom = 4.dp).semantics { heading() },
                        style = MaterialTheme.typography.headlineLarge)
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
                                SectionTitle("적금 목록")
                                SegmentedControl(SavingsFilter.entries, filter, { it.label }, { filter = it })
                            }
                        }
                        if (visible.isEmpty()) {
                            item {
                                GroupCard {
                                    Text(if (filter == SavingsFilter.Matured) "만기된 적금이 없어요" else "진행 중인 적금이 없어요",
                                        Modifier.fillMaxWidth().padding(28.dp), textAlign = TextAlign.Center,
                                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        items(visible, key = { "account-${it.savings.id}" }) { entry ->
                            SavingsCard(entry) { onEdit(entry.savings) }
                        }
                        item {
                            Text("홈 화면을 길게 눌러 적금 위젯을 추가할 수 있어요. 위젯을 길게 누르면 표시할 적금을 바꿀 수 있어요.",
                                Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant)
                        }
                    }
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
            Text("현재 예상 원금", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer)
            Text(Format.won(portfolio.principal), Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineLarge, color = colors.onPrimaryContainer,
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 34.sp), maxLines = 1)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("전체 진행률", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant)
                Text(Format.percent(portfolio.progress), style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            ProgressTrack(portfolio.progress)
        }
        Hairline()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("만기 목표액", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(Format.won(portfolio.target), style = MaterialTheme.typography.labelLarge)
            }
            Column(Modifier.weight(1f)) {
                Text("예상 세후 이자", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(Format.won(portfolio.interest), style = MaterialTheme.typography.labelLarge)
            }
        }
        val event = when {
            portfolio.nextDeposit != null -> "다음 납입  ${Format.fullDate(portfolio.nextDeposit)}"
            portfolio.nearestMaturity != null -> "가까운 만기  ${Format.dDay(portfolio.nearestMaturity)}"
            else -> "모두 만기"
        }
        Surface(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
            Text(event, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SavingsCard(entry: SavingsEntry, onClick: () -> Unit) {
    val (savings, status) = entry
    val colors = MaterialTheme.colorScheme
    GroupCard {
        Column(Modifier.clickable(role = Role.Button, onClickLabel = "적금 수정", onClick = onClick).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(savings.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium)
                Text(Format.dDay(status.daysToMaturity), color = colors.primary, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(10.dp))
            Text(if (status.isMatured) "만기 금액" else "현재 금액",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text(Format.won(status.displayAmount), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            ProgressTrack(status.progress)
            Spacer(Modifier.height(6.dp))
            Text("${Format.percent(status.progress)} · ${status.paidCount}/${status.totalCount}회 · 목표 ${Format.won(savings.finalAmount)}",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Hairline(Modifier.padding(vertical = 10.dp), inset = 0.dp)
            val schedule = status.nextDepositDate?.let { "다음 납입 ${Format.shortDate(it)}" }
                ?: "만기일 ${Format.fullDate(savings.maturityDate)}"
            Text("월 ${Format.compactWon(savings.monthlyAmount)} · 연 ${Format.rate(savings.interestRate)} · $schedule",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    GroupCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(66.dp).background(colors.primaryContainer, CupertinoTheme.groupShape),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_savings_book), null, Modifier.size(38.dp), tint = colors.primary)
            }
            Text("등록된 적금이 없어요", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text("첫 적금을 추가하면 현재 원금과 다음 납입일을 홈 화면에서 확인할 수 있어요.",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
            Button(onClick = onAdd, shape = CupertinoTheme.groupShape) { Text("적금 추가") }
        }
    }
}
