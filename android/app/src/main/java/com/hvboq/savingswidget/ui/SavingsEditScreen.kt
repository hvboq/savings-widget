package com.hvboq.savingswidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID

private val periods = listOf(6L, 12L, 24L, 36L)
private val ratePattern = Regex("""^\d{0,3}(\.\d{0,3})?$""")
private val rateInput = InputTransformation {
    val raw = asCharSequence().toString()
    val normalized = raw.replace(',', '.')
    if (!ratePattern.matches(normalized)) revertAllChanges()
    else if (raw != normalized) {
        val comma = raw.indexOf(',')
        replace(comma, comma + 1, ".")
    }
}

private fun Long.toInput() = if (this == 0L) "" else toString()

/** 편집 화면 이율 입력 필드의 초기 문자열 (소수 3자리 보존, 0 이하/비유한 값은 빈 문자열). */
internal fun initialRateInput(rate: Double): String {
    if (rate <= 0.0 || !rate.isFinite()) return ""
    return BigDecimal.valueOf(rate).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}

internal fun moveStart(start: LocalDate, maturity: LocalDate, newStart: LocalDate): LocalDate {
    // 말일로 보정된 만기일도 같은 개월 수를 유지한다.
    val months = ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(maturity))
    return if (months > 0 && start.plusMonths(months) == maturity) newStart.plusMonths(months) else maturity
}

internal fun Savings.canSave() = maturityDate.isAfter(startDate) && finalAmount > 0 &&
    monthlyAmount >= 0 && currentAmount >= 0 &&
    interestRate.isFinite() && interestRate >= 0

@Composable
fun SavingsEditScreen(
    initial: Savings?,
    today: LocalDate,
    onSave: (Savings) -> Unit,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val id = rememberSaveable { initial?.id ?: UUID.randomUUID().toString() }
    val principal = remember(initial, today) { initial?.let { SavingsCalculator.status(it, today).estimatedPrincipal } }
    val name = rememberTextFieldState(initial?.name.orEmpty())
    val monthly = rememberTextFieldState(initial?.monthlyAmount?.toInput().orEmpty())
    val current = rememberTextFieldState(principal?.toInput().orEmpty())
    val rate = rememberTextFieldState(initial?.interestRate?.let(::initialRateInput).orEmpty())
    val finalAmount = rememberTextFieldState(initial?.finalAmount?.toInput().orEmpty())
    var start by rememberSaveable { mutableStateOf(initial?.startDate ?: today) }
    var maturity by rememberSaveable { mutableStateOf(initial?.maturityDate ?: today.plusMonths(12)) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val draft = Savings(
        id = id, name = name.text.toString().trim().ifEmpty { "적금" },
        startDate = start, maturityDate = maturity, currentAmountDate = today,
        currentAmount = current.text.toString().toLongOrNull() ?: 0,
        monthlyAmount = monthly.text.toString().toLongOrNull() ?: 0,
        finalAmount = finalAmount.text.toString().toLongOrNull() ?: 0,
        interestRate = rate.text.toString().toDoubleOrNull() ?: 0.0,
    )
    val status = remember(draft, today) {
        if (maturity.isAfter(start)) SavingsCalculator.status(draft, today) else null
    }
    val upcoming = remember(draft, today) {
        if (status != null) upcomingDeposits(draft, today) else emptyList()
    }
    val milestones = remember(draft, status, today) {
        if (status != null) buildMilestones(draft, status, today) else emptyList()
    }
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    Scaffold(
        containerColor = colors.background,
        topBar = {
            CupertinoBar(
                if (initial == null) "적금 추가" else "적금 수정",
                showDivider = scroll.canScrollBackward,
                navigation = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), "뒤로", tint = colors.secondary) }
                },
            ) {
                TextButton(enabled = draft.canSave(), onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSave(draft)
                }) { Text("저장", style = MaterialTheme.typography.titleMedium) }
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(scroll)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WidgetPreview(draft, status)
                Spacer(Modifier.height(4.dp))
                SectionTitle("적금 정보")
                GroupCard {
                    GroupField(
                        "이름", name, "적금", KeyboardOptions(imeAction = ImeAction.Next),
                        input = InputTransformation.maxLengthTrim(30),
                    )
                    Hairline()
                    DateField("시작일", start) { newStart ->
                        maturity = moveStart(start, maturity, newStart)
                        start = newStart
                    }
                    Hairline()
                    DateField("만기일", maturity) { maturity = it }
                    SegmentedControl(
                        periods,
                        periods.find { start.plusMonths(it) == maturity },
                        { "${it}개월" },
                        { maturity = start.plusMonths(it) },
                        Modifier.padding(12.dp),
                    )
                }
                if (status == null) {
                    Text("만기일은 시작일보다 뒤여야 해요.", color = colors.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(4.dp))
                SectionTitle("납입 금액")
                GroupCard {
                    AmountField("월 납입액", monthly)
                    Hairline()
                    AmountField("현재 금액", current)
                    if (status != null) {
                        val scheduled = safeScheduledPrincipal(status.paidCount, draft.monthlyAmount)
                        if (scheduled != null && scheduled != draft.currentAmount) {
                            Suggestion("일정대로 납입한 ${Format.won(scheduled)} 적용") {
                                current.setTextAndPlaceCursorAtEnd(scheduled.toInput())
                            }
                        }
                    }
                }
                Text(
                    "입력한 현재 금액에 다음 납입일부터 월 납입액을 더해요.",
                    Modifier.padding(horizontal = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                SectionTitle("만기 금액")
                GroupCard {
                    GroupField(
                        "연 이자율", rate, "0",
                        KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        input = rateInput, suffix = "%",
                    )
                    Hairline()
                    AmountField("만기 금액 (이자 포함)", finalAmount, imeAction = ImeAction.Done)
                    if (status != null) {
                        val estimate = safeEstimateFinalAmount(draft.monthlyAmount, draft.interestRate, status.totalCount)
                        if (estimate != null && estimate != draft.finalAmount) {
                            Suggestion("단리·세후(15.4%) 예상 ${Format.won(estimate)} 적용") {
                                finalAmount.setTextAndPlaceCursorAtEnd(estimate.toString())
                            }
                        }
                    }
                }
                if (draft.finalAmount <= 0) {
                    Text(
                        "저장하려면 만기 금액을 입력해 주세요.",
                        Modifier.padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                } else if (status != null && !draft.canSave()) {
                    Text("금액과 이율을 확인해 주세요.", color = colors.error, style = MaterialTheme.typography.bodySmall)
                }
                if (status != null) {
                    Spacer(Modifier.height(4.dp))
                    SectionTitle("만기 예상")
                    GroupCard {
                        val remaining = (status.totalCount - status.paidCount).coerceAtLeast(0)
                        val projectedPrincipal = projectedPrincipalAtMaturity(
                            estimatedPrincipal = status.estimatedPrincipal,
                            remainingCount = remaining,
                            monthlyAmount = draft.monthlyAmount,
                        )
                        DetailRow("예상 원금", Format.won(projectedPrincipal))
                        Hairline()
                        DetailRow("예상 세후 이자", if (draft.finalAmount > 0) Format.won(status.expectedInterest) else "만기 금액 입력 전")
                        Hairline()
                        DetailRow("총 납입 횟수", "${status.totalCount}회 · 남은 ${remaining}회")
                        Hairline()
                        val day = start.dayOfMonth
                        val schedule = "매월 ${day}일" + if (day > 28) " (없는 달은 말일)" else ""
                        DetailRow("납입 일정", "$schedule · ${Format.compactWon(draft.monthlyAmount)}")
                        Hairline()
                        UpcomingDepositsInsight(upcoming = upcoming, isMatured = status.isMatured, today = today)
                        if (milestones.isNotEmpty()) {
                            Hairline()
                            MilestoneTimelineInsight(milestones = milestones, today = today)
                        }
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_delete), null, Modifier.padding(end = 6.dp).size(17.dp), tint = colors.error)
                        Text("적금 삭제", color = colors.error)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        DeleteSavingsDialog(
            savingsName = initial?.name,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
        )
    }
}

@Composable
private fun UpcomingDepositsInsight(
    upcoming: List<LocalDate>,
    isMatured: Boolean,
    today: LocalDate,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("다가오는 납입", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (upcoming.isEmpty()) {
                Text(
                    if (isMatured) "만기 완료" else "남은 납입 없음",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isMatured) colors.primary else colors.onSurfaceVariant,
                )
            } else {
                Text(
                    "최대 3회",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (upcoming.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                upcoming.forEachIndexed { index, date ->
                    val highlighted = index == 0
                    Surface(
                        shape = CircleShape,
                        color = if (highlighted) colors.primaryContainer else colors.surfaceVariant,
                        contentColor = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
                    ) {
                        Text(
                            formatInsightDate(date, today),
                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MilestoneTimelineInsight(
    milestones: List<SavingsMilestone>,
    today: LocalDate,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("달성 마일스톤", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            milestones.forEachIndexed { index, milestone ->
                val prevReached = index > 0 && milestones[index - 1].reached && milestone.reached
                val nextReached = index < milestones.lastIndex && milestone.reached && milestones[index + 1].reached
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                when {
                                    index == 0 -> Color.Transparent
                                    prevReached -> colors.primary
                                    else -> colors.surfaceVariant
                                },
                            ),
                    )
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(
                                if (milestone.reached) colors.primary else colors.surfaceVariant,
                                CircleShape,
                            ),
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height(2.dp)
                            .background(
                                when {
                                    index == milestones.lastIndex -> Color.Transparent
                                    nextReached -> colors.primary
                                    else -> colors.surfaceVariant
                                },
                            ),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            milestones.forEach { milestone ->
                Text(
                    milestone.label,
                    Modifier.weight(1f).padding(horizontal = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (milestone.reached) colors.primary else colors.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            milestones.forEach { milestone ->
                val subtitle = when {
                    milestone.reached && milestone.percent < 100 -> "달성"
                    milestone.reached && milestone.targetDate != null -> formatInsightDate(milestone.targetDate, today)
                    milestone.targetDate != null -> formatInsightDate(milestone.targetDate, today)
                    else -> "—"
                }
                Text(
                    subtitle,
                    Modifier.weight(1f).padding(horizontal = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (milestone.reached) colors.primary else colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
