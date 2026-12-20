package com.hvboq.savingswidget.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.FreeDepositMode
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import com.hvboq.savingswidget.model.SavingsType
import com.hvboq.savingswidget.model.TaxType
import com.hvboq.savingswidget.model.sanitizeDisplayText
import com.hvboq.savingswidget.widget.remainingPeriodLabel
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID

private val periods = listOf(6L, 12L, 24L, 36L)
private val ratePattern = Regex("""\A[0-9]{0,3}(\.[0-9]{0,3})?\z""")

internal enum class SavingsPreset(
    val label: String,
    val subtitle: String,
    val defaultName: String,
    val type: SavingsType,
    val months: Long?,
    val monthlyAmount: Long,
    val initialCurrentAmount: Long?,
    val finalAmount: Long?,
    val interestRate: Double?,
    val taxType: TaxType,
    val hasMaturity: Boolean,
    val freeDepositMode: FreeDepositMode,
    val monthlyBenefit: Long,
) {
    YOUTH_FUTURE(
        label = "청년미래적금",
        subtitle = "3년 · 월 50만 · 비과세",
        defaultName = "청년미래적금",
        type = SavingsType.YOUTH_POLICY,
        months = 36L,
        monthlyAmount = 500_000L,
        initialCurrentAmount = null,
        finalAmount = null,
        interestRate = null,
        taxType = TaxType.TAX_EXEMPT,
        hasMaturity = true,
        freeDepositMode = FreeDepositMode.DIRECT,
        monthlyBenefit = 30_000L,
    ),
    YOUTH_LEAP(
        label = "청년도약계좌",
        subtitle = "5년 · 월 70만 · 비과세",
        defaultName = "청년도약계좌",
        type = SavingsType.YOUTH_POLICY,
        months = 60L,
        monthlyAmount = 700_000L,
        initialCurrentAmount = null,
        finalAmount = null,
        interestRate = null,
        taxType = TaxType.TAX_EXEMPT,
        hasMaturity = true,
        freeDepositMode = FreeDepositMode.DIRECT,
        monthlyBenefit = 33_000L,
    ),
    HOUSING(
        label = "주택청약",
        subtitle = "만기 없음 · 월 10만",
        defaultName = "주택청약종합저축",
        type = SavingsType.HOUSING_SUBSCRIPTION,
        months = null,
        monthlyAmount = 100_000L,
        initialCurrentAmount = null,
        finalAmount = 6_000_000L,
        interestRate = null,
        taxType = TaxType.SKIPPED,
        hasMaturity = false,
        freeDepositMode = FreeDepositMode.DIRECT,
        monthlyBenefit = 0L,
    ),
    YOUTH_HOUSING_DREAM(
        label = "청년주택드림",
        subtitle = "만기 없음 · 월 25만 · 비과세",
        defaultName = "청년주택드림청약",
        type = SavingsType.HOUSING_SUBSCRIPTION,
        months = null,
        monthlyAmount = 250_000L,
        initialCurrentAmount = null,
        finalAmount = 15_000_000L,
        interestRate = null,
        taxType = TaxType.TAX_EXEMPT,
        hasMaturity = false,
        freeDepositMode = FreeDepositMode.DIRECT,
        monthlyBenefit = 0L,
    ),
    FIXED_DEPOSIT_1Y(
        label = "정기예금 1년",
        subtitle = "1년 · 연 3.5% · 일반과세",
        defaultName = "정기예금 1년",
        type = SavingsType.FIXED_DEPOSIT,
        months = 12L,
        monthlyAmount = 0L,
        initialCurrentAmount = 10_000_000L,
        finalAmount = null,
        interestRate = 3.5,
        taxType = TaxType.STANDARD,
        hasMaturity = true,
        freeDepositMode = FreeDepositMode.DIRECT,
        monthlyBenefit = 0L,
    ),
    FREE_INSTALLMENT(
        label = "자유적금",
        subtitle = "1년 · 직접 입력 · 목표 500만",
        defaultName = "자유적금",
        type = SavingsType.FREE_INSTALLMENT,
        months = 12L,
        monthlyAmount = 0L,
        initialCurrentAmount = null,
        finalAmount = 5_000_000L,
        interestRate = null,
        taxType = TaxType.STANDARD,
        hasMaturity = true,
        freeDepositMode = FreeDepositMode.DIRECT,
        monthlyBenefit = 0L,
    );

    fun applyTo(current: Savings): Savings {
        val nextMaturity = months?.let { current.startDate.plusMonths(it) }
            ?: if (current.maturityDate.isAfter(current.startDate)) {
                current.maturityDate
            } else {
                current.startDate.plusMonths(12)
            }
        val nextCurrent = if (initialCurrentAmount != null && current.currentAmount <= 0L) {
            initialCurrentAmount
        } else {
            current.currentAmount
        }
        val nextRate = interestRate ?: current.interestRate
        val nextFinal = when {
            finalAmount != null -> finalAmount
            type == SavingsType.FIXED_DEPOSIT && nextCurrent > 0L ->
                safeEstimateDepositFinalAmount(
                    principal = nextCurrent,
                    annualRatePercent = nextRate,
                    startDate = current.startDate,
                    maturityDate = nextMaturity,
                    taxRate = taxType.effectiveTaxRate,
                ) ?: nextCurrent
            else -> 0L
        }
        val trimmedName = sanitizeDisplayText(current.name)
        val isDefaultOrPresetName = trimmedName.isEmpty() ||
            trimmedName == "적금" ||
            trimmedName == "내 적금" ||
            SavingsType.entries.any { trimmedName == it.title || trimmedName == it.shortTitle } ||
            SavingsPreset.entries.any { trimmedName == it.defaultName }
        return current.copy(
            name = if (isDefaultOrPresetName) defaultName else current.name,
            maturityDate = nextMaturity,
            currentAmount = nextCurrent,
            monthlyAmount = monthlyAmount,
            finalAmount = nextFinal,
            interestRate = nextRate,
            type = type,
            freeDepositMode = freeDepositMode,
            taxType = taxType,
            hasMaturity = hasMaturity,
            monthlyBenefit = monthlyBenefit,
        )
    }
}

internal fun isAllowedRateEdit(previous: String, current: String): Boolean {
    if (ratePattern.matches(current)) return true
    return current.length < previous.length &&
        current.count { it == '.' } <= 1 &&
        current.all { it in '0'..'9' || it == '.' }
}

internal val rateInput = InputTransformation {
    val normalized = asCharSequence().toString().replace(',', '.')
    if (!isAllowedRateEdit(originalText.toString(), normalized)) {
        revertAllChanges()
    } else if (asCharSequence().toString() != normalized) {
        for (i in 0 until length) {
            if (charAt(i) == ',') replace(i, i + 1, ".")
        }
    }
}

private fun Long.toInput() = if (this <= 0L) "" else toString()

/** 편집 화면 이율 입력 필드의 초기 문자열 (소수 3자리 보존, 0 이하/비유한 값은 빈 문자열). */
internal fun initialRateInput(rate: Double): String {
    if (rate <= 0.0) return ""
    val text = Format.rateNumber(rate)
    return if (text == "0") "" else text
}

internal fun moveStart(start: LocalDate, maturity: LocalDate, newStart: LocalDate): LocalDate {
    // 말일로 보정된 만기일도 같은 개월 수를 유지한다.
    val months = ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(maturity))
    return if (months > 0 && start.plusMonths(months) == maturity) {
        runCatching { newStart.plusMonths(months) }.getOrDefault(LocalDate.MAX)
    } else {
        maturity
    }
}

internal fun Savings.canSave(): Boolean {
    val datesValid = isOpenEnded || maturityDate.isAfter(startDate)
    if (!datesValid) return false
    if (currentAmount < 0L || monthlyAmount < 0L || monthlyBenefit < 0L) return false
    if (!interestRate.isFinite() || interestRate < 0.0 || finalAmount < 0L) return false
    return when (type) {
        SavingsType.REGULAR_INSTALLMENT,
        SavingsType.YOUTH_POLICY,
        -> finalAmount > 0L || (taxType.isSkipped && monthlyAmount > 0L && autoSkippedFinalAmount(this) != null)
        SavingsType.FIXED_DEPOSIT -> currentAmount > 0L || finalAmount > 0L
        SavingsType.FREE_INSTALLMENT,
        SavingsType.HOUSING_SUBSCRIPTION,
        -> true
    }
}

internal fun Savings.normalizedForSave(): Savings = when (type) {
    SavingsType.FIXED_DEPOSIT -> copy(
        monthlyAmount = 0L,
        monthlyBenefit = 0L,
        hasMaturity = true,
        freeDepositMode = FreeDepositMode.DIRECT,
        finalAmount = if (finalAmount == 0L) currentAmount else finalAmount,
    )
    SavingsType.FREE_INSTALLMENT -> copy(
        monthlyAmount = if (freeDepositMode == FreeDepositMode.DIRECT) 0L else monthlyAmount,
        monthlyBenefit = 0L,
        hasMaturity = true,
    )
    SavingsType.HOUSING_SUBSCRIPTION -> copy(
        monthlyBenefit = 0L,
        freeDepositMode = FreeDepositMode.DIRECT,
    )
    SavingsType.REGULAR_INSTALLMENT -> copy(
        monthlyBenefit = 0L,
        hasMaturity = true,
        freeDepositMode = FreeDepositMode.DIRECT,
        finalAmount = if (finalAmount == 0L && taxType.isSkipped) autoSkippedFinalAmount(this) ?: 0L else finalAmount,
    )
    SavingsType.YOUTH_POLICY -> copy(
        hasMaturity = true,
        freeDepositMode = FreeDepositMode.DIRECT,
        finalAmount = if (finalAmount == 0L && taxType.isSkipped) autoSkippedFinalAmount(this) ?: 0L else finalAmount,
    )
}

internal fun taxDescription(taxType: TaxType): String = when (taxType) {
    TaxType.STANDARD -> "일반과세 15.4% 공제"
    TaxType.PREFERENTIAL -> "세금우대 9.5% 공제"
    TaxType.TAX_EXEMPT -> "비과세(이자소득세 0%)"
    TaxType.SKIPPED -> "과세 계산을 건너뛰고 원금·직접 입력 기준으로 계산해요."
}

private fun estimateSuggestionLabel(taxType: TaxType, estimate: Long): String = when (taxType) {
    TaxType.STANDARD -> "단리·세후(15.4%) 예상 ${Format.won(estimate)} 적용"
    TaxType.PREFERENTIAL -> "단리·세금우대(9.5%) 예상 ${Format.won(estimate)} 적용"
    TaxType.TAX_EXEMPT -> "단리·비과세 예상 ${Format.won(estimate)} 적용"
    TaxType.SKIPPED -> "단리 예상(과세 미적용) ${Format.won(estimate)} 적용"
}

@Composable
fun SavingsEditScreen(
    initial: Savings?,
    today: LocalDate,
    onSave: (Savings) -> Unit,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
    initialPreviewSize: WidgetPreviewSize = WidgetPreviewSize.Small,
) {
    val id = rememberSaveable { initial?.id ?: UUID.randomUUID().toString() }
    val (initialCurrentAmount, initialAppliedDate) = remember(initial) {
        if (initial == null) {
            null to today
        } else if (today.isAfter(initial.currentAmountDate)) {
            val rebased = safeRebasedPrincipal(initial, initial.currentAmountDate, today)
            if (rebased != null && rebased <= MAX_INPUT_AMOUNT) {
                rebased to today
            } else {
                initial.currentAmount to initial.currentAmountDate
            }
        } else {
            initial.currentAmount to initial.currentAmountDate
        }
    }
    val initialCurrentText = initialCurrentAmount?.toInput().orEmpty()
    var appliedDate by rememberSaveable { mutableStateOf(initialAppliedDate) }
    var lastProgrammaticCurrentText by rememberSaveable { mutableStateOf(initialCurrentText) }
    var type by rememberSaveable { mutableStateOf(initial?.type ?: SavingsType.REGULAR_INSTALLMENT) }
    var freeDepositMode by rememberSaveable { mutableStateOf(initial?.freeDepositMode ?: FreeDepositMode.DIRECT) }
    var taxType by rememberSaveable { mutableStateOf(initial?.taxType ?: TaxType.STANDARD) }
    var hasMaturity by rememberSaveable { mutableStateOf(initial?.hasMaturity ?: true) }
    var presetsSkipped by rememberSaveable { mutableStateOf(initial != null) }
    var userEditedTaxType by rememberSaveable { mutableStateOf(initial != null) }
    val name = rememberTextFieldState(initial?.name.orEmpty())
    val monthly = rememberTextFieldState(initial?.monthlyAmount?.toInput().orEmpty())
    val benefit = rememberTextFieldState(initial?.monthlyBenefit?.toInput().orEmpty())
    val current = rememberTextFieldState(initialCurrentText)
    val rate = rememberTextFieldState(initial?.interestRate?.let(::initialRateInput).orEmpty())
    val finalAmount = rememberTextFieldState(initial?.finalAmount?.toInput().orEmpty())
    var start by rememberSaveable { mutableStateOf(initial?.startDate ?: today) }
    var maturity by rememberSaveable { mutableStateOf(initial?.maturityDate ?: today.plusMonths(12)) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val effectiveMonthly = when {
        type == SavingsType.FIXED_DEPOSIT -> 0L
        type == SavingsType.FREE_INSTALLMENT && freeDepositMode == FreeDepositMode.DIRECT -> 0L
        else -> monthly.text.toString().toLongOrNull() ?: 0L
    }
    val effectiveBenefit = if (type == SavingsType.YOUTH_POLICY) {
        benefit.text.toString().toLongOrNull() ?: 0L
    } else {
        0L
    }
    val draft = Savings(
        id = id,
        name = sanitizeDisplayText(name.text.toString()).ifEmpty { "적금" },
        startDate = start,
        maturityDate = maturity,
        currentAmountDate = appliedDate,
        currentAmount = current.text.toString().toLongOrNull() ?: 0L,
        monthlyAmount = effectiveMonthly,
        finalAmount = finalAmount.text.toString().toLongOrNull() ?: 0L,
        interestRate = rate.text.toString().toDoubleOrNull() ?: 0.0,
        type = type,
        freeDepositMode = if (type == SavingsType.FREE_INSTALLMENT) freeDepositMode else FreeDepositMode.DIRECT,
        taxType = taxType,
        hasMaturity = if (type == SavingsType.HOUSING_SUBSCRIPTION) hasMaturity else true,
        monthlyBenefit = effectiveBenefit,
    )
    val datesValid = draft.isOpenEnded || maturity.isAfter(start)
    val latestToday by rememberUpdatedState(today)
    LaunchedEffect(current) {
        snapshotFlow { current.text.toString() }.collect { text ->
            if (text != lastProgrammaticCurrentText) {
                lastProgrammaticCurrentText = text
                if (latestToday.isAfter(appliedDate)) {
                    appliedDate = latestToday
                }
            }
        }
    }
    LaunchedEffect(today) {
        if (today.isAfter(appliedDate)) {
            val previousAmount = current.text.toString().toLongOrNull() ?: 0L
            val previousDraft = draft.copy(currentAmount = previousAmount, currentAmountDate = appliedDate)
            val updatedPrincipal = safeRebasedPrincipal(previousDraft, appliedDate, today)
            if (updatedPrincipal != null && updatedPrincipal <= MAX_INPUT_AMOUNT) {
                val nextText = updatedPrincipal.toInput()
                lastProgrammaticCurrentText = nextText
                current.setTextAndPlaceCursorAtEnd(nextText)
                appliedDate = today
            }
        }
    }
    val status = remember(draft, today, datesValid) {
        if (datesValid) SavingsCalculator.status(draft, today) else null
    }
    val upcoming = remember(draft, today, status) {
        if (status != null) upcomingDeposits(draft, today) else emptyList()
    }
    val milestones = remember(draft, status, today) {
        if (status != null) buildMilestones(draft, status, today) else emptyList()
    }
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()

    fun applyPreset(preset: SavingsPreset) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        val applied = preset.applyTo(draft.copy(name = name.text.toString()))
        type = applied.type
        freeDepositMode = applied.freeDepositMode
        taxType = applied.taxType
        hasMaturity = applied.hasMaturity
        userEditedTaxType = true
        maturity = applied.maturityDate
        name.setTextAndPlaceCursorAtEnd(applied.name)
        monthly.setTextAndPlaceCursorAtEnd(applied.monthlyAmount.toInput())
        benefit.setTextAndPlaceCursorAtEnd(applied.monthlyBenefit.toInput())
        val nextCurrentText = applied.currentAmount.toInput()
        lastProgrammaticCurrentText = nextCurrentText
        current.setTextAndPlaceCursorAtEnd(nextCurrentText)
        rate.setTextAndPlaceCursorAtEnd(initialRateInput(applied.interestRate))
        finalAmount.setTextAndPlaceCursorAtEnd(applied.finalAmount.toInput())
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            CupertinoBar(
                if (initial == null) "적금 추가" else "적금 수정",
                showDivider = scroll.canScrollBackward,
                navigation = {
                    if (initial == null) {
                        CupertinoNavTextButton("취소", onClick = onBack)
                    } else {
                        CupertinoBackButton("뒤로", onClick = onBack)
                    }
                },
            ) {
                CupertinoNavTextButton(
                    text = "저장",
                    enabled = draft.canSave(),
                    bold = true,
                    onClick = {
                        val saveDate = LocalDate.now()
                        val normalized = draft.normalizedForSave()
                        val saved = if (saveDate.isAfter(normalized.currentAmountDate)) {
                            val rebased = safeRebasedPrincipal(normalized, normalized.currentAmountDate, saveDate)
                            if (rebased != null && rebased <= MAX_INPUT_AMOUNT) {
                                normalized.copy(currentAmount = rebased, currentAmountDate = saveDate)
                            } else {
                                normalized
                            }
                        } else {
                            normalized
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onSave(saved)
                    },
                )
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
                WidgetPreview(draft, status, today = today, initialSize = initialPreviewSize)
                Spacer(Modifier.height(4.dp))
                PresetSection(
                    skipped = presetsSkipped,
                    onSkip = { presetsSkipped = true },
                    onShow = { presetsSkipped = false },
                    onApply = ::applyPreset,
                )
                Spacer(Modifier.height(2.dp))
                SectionTitle("유형 선택")
                SavingsTypeChipRow(
                    selected = type,
                    onSelect = { newType ->
                        if (type != newType) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            type = newType
                            // 기존 주택청약으로 돌아오면 원래 만기 설정을, 새로 고르면 무기한을 기본으로 한다.
                            hasMaturity = if (newType == SavingsType.HOUSING_SUBSCRIPTION) {
                                initial?.takeIf { it.type == SavingsType.HOUSING_SUBSCRIPTION }?.hasMaturity ?: false
                            } else {
                                true
                            }
                            if (hasMaturity && !maturity.isAfter(start)) {
                                maturity = start.plusMonths(12)
                            }
                            if (initial == null && newType == SavingsType.YOUTH_POLICY && !userEditedTaxType) {
                                taxType = TaxType.TAX_EXEMPT
                            }
                        }
                    },
                )
                Spacer(Modifier.height(2.dp))
                SectionTitle("적금 정보")
                GroupCard {
                    GroupField(
                        "이름", name, "적금", KeyboardOptions(imeAction = ImeAction.Next),
                        input = InputTransformation.maxLengthTrim(30),
                    )
                    if (type == SavingsType.FREE_INSTALLMENT) {
                        Hairline()
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "납입 방식",
                                Modifier.padding(horizontal = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onSurfaceVariant,
                            )
                            SegmentedControl(
                                options = FreeDepositMode.entries,
                                selected = freeDepositMode,
                                label = { it.title },
                                onSelect = { freeDepositMode = it },
                            )
                        }
                    }
                    if (type == SavingsType.HOUSING_SUBSCRIPTION) {
                        Hairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                "만기·목표일 설정",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Switch(
                                checked = hasMaturity,
                                onCheckedChange = { checked ->
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    hasMaturity = checked
                                    if (checked && !maturity.isAfter(start)) {
                                        maturity = start.plusMonths(12)
                                    }
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = colors.primary),
                            )
                        }
                    }
                    Hairline()
                    DateField("시작일", start) { newStart ->
                        maturity = moveStart(start, maturity, newStart)
                        start = newStart
                    }
                    if (!draft.isOpenEnded) {
                        Hairline()
                        DateField("만기일", maturity) { maturity = it }
                        Hairline()
                        SegmentedControl(
                            periods,
                            periods.find { start.plusMonths(it) == maturity },
                            { "${it}개월" },
                            { maturity = start.plusMonths(it) },
                            Modifier.padding(12.dp),
                        )
                    }
                }
                when {
                    !datesValid -> Text(
                        "만기일은 시작일보다 뒤여야 해요.",
                        Modifier.padding(horizontal = 16.dp),
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    draft.isOpenEnded -> Text(
                        "매월 ${start.dayOfMonth}일 납입 · 만기 없음",
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    type == SavingsType.FIXED_DEPOSIT -> Text(
                        if (!maturity.isAfter(today)) {
                            Format.remainingPeriod(today, maturity)
                        } else {
                            "남은 기간 ${Format.remainingPeriod(today, maturity)}"
                        },
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    type == SavingsType.FREE_INSTALLMENT && freeDepositMode == FreeDepositMode.DIRECT -> Text(
                        if (!maturity.isAfter(today)) {
                            "만기일 ${Format.fullDate(maturity)} · ${Format.remainingPeriod(today, maturity)}"
                        } else {
                            "만기일 ${Format.fullDate(maturity)} · 남은 기간 ${Format.remainingPeriod(today, maturity)}"
                        },
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    status != null -> Text(
                        "매월 ${start.dayOfMonth}일 · 총 ${status.totalCount}회 납입" +
                            if (start.dayOfMonth > 28) " · 없는 달은 말일" else "",
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                SectionTitle("납입 금액")
                GroupCard {
                    val showMonthlyField = type != SavingsType.FIXED_DEPOSIT &&
                        !(type == SavingsType.FREE_INSTALLMENT && freeDepositMode == FreeDepositMode.DIRECT)
                    if (showMonthlyField) {
                        AmountField("월 납입액", monthly)
                        Hairline()
                    }
                    AmountField(
                        label = if (type == SavingsType.FIXED_DEPOSIT) "예치 원금" else "현재 금액",
                        state = current,
                    )
                    if (type == SavingsType.YOUTH_POLICY) {
                        Hairline()
                        AmountField("월 정부기여금 (선택)", benefit)
                    }
                    if (status != null && draft.usesAutoMonthlyAccrual) {
                        val scheduled = safeScheduledPrincipal(status.paidCount, draft.monthlyAmount)
                        if (scheduled != null && scheduled != draft.currentAmount) {
                            Hairline()
                            Suggestion("일정대로 납입한 ${Format.won(scheduled)} 적용") {
                                val nextText = scheduled.toInput()
                                lastProgrammaticCurrentText = nextText
                                current.setTextAndPlaceCursorAtEnd(nextText)
                                if (today.isAfter(appliedDate)) {
                                    appliedDate = today
                                }
                            }
                        }
                    }
                }
                val depositFooter = when {
                    type == SavingsType.FIXED_DEPOSIT -> "거치식 정기예금은 월 자동 납입 없이 예치 원금을 유지해요."
                    type == SavingsType.FREE_INSTALLMENT && freeDepositMode == FreeDepositMode.DIRECT ->
                        "자동 납입 없이 입금할 때마다 현재 금액을 직접 수정해요."
                    else -> "입력한 현재 금액에 다음 납입일부터 월 납입액을 더해요."
                }
                Text(
                    depositFooter,
                    Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                SectionTitle("만기 금액 · 과세")
                GroupCard {
                    GroupField(
                        "연 이자율", rate, "0",
                        KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        input = rateInput, suffix = "%",
                    )
                    Hairline()
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "이자 과세 (선택)",
                            Modifier.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                        SegmentedControl(
                            options = TaxType.entries,
                            selected = taxType,
                            label = { it.shortTitle },
                            onSelect = {
                                taxType = it
                                userEditedTaxType = true
                            },
                        )
                        Text(
                            taxDescription(taxType),
                            Modifier.padding(horizontal = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Hairline()
                    val finalLabel = when {
                        draft.isOpenEnded -> "목표 금액 (선택)"
                        type == SavingsType.FREE_INSTALLMENT -> "목표·만기 금액 (선택)"
                        type == SavingsType.FIXED_DEPOSIT -> "만기 금액 (이자 포함)"
                        else -> "만기 금액 (이자 포함)"
                    }
                    AmountField(finalLabel, finalAmount, imeAction = ImeAction.Done)
                    if (status != null) {
                        val estimate = when {
                            type == SavingsType.FIXED_DEPOSIT -> safeEstimateDepositFinalAmount(
                                principal = draft.currentAmount,
                                annualRatePercent = draft.interestRate,
                                startDate = start,
                                maturityDate = maturity,
                                taxRate = taxType.effectiveTaxRate,
                            )
                            !draft.isOpenEnded && draft.usesAutoMonthlyAccrual && draft.monthlyAmount > 0L ->
                                safeEstimateFinalAmount(
                                    monthlyAmount = draft.monthlyAmount,
                                    annualRatePercent = draft.interestRate,
                                    totalCount = status.totalCount,
                                    taxRate = taxType.effectiveTaxRate,
                                    monthlyBenefit = effectiveBenefit,
                                )
                            else -> null
                        }
                        if (estimate != null && estimate != draft.finalAmount) {
                            Hairline()
                            Suggestion(estimateSuggestionLabel(taxType, estimate)) {
                                finalAmount.setTextAndPlaceCursorAtEnd(estimate.toString())
                            }
                        }
                    }
                }
                val validationHint = when {
                    !datesValid -> null
                    draft.canSave() -> null
                    type == SavingsType.FIXED_DEPOSIT && draft.currentAmount <= 0L && draft.finalAmount <= 0L ->
                        "저장하려면 예치 원금 또는 만기 금액을 입력해 주세요."
                    (type == SavingsType.REGULAR_INSTALLMENT || type == SavingsType.YOUTH_POLICY) && draft.finalAmount <= 0L ->
                        if (taxType.isSkipped) {
                            "과세 스킵 시 월 납입액(총 원금 13자리 이하) 또는 만기 금액을 입력해 주세요."
                        } else {
                            "저장하려면 만기 금액을 입력해 주세요."
                        }
                    else -> "금액과 이율을 확인해 주세요."
                }
                if (validationHint != null) {
                    Text(
                        validationHint,
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (draft.finalAmount <= 0L && type != SavingsType.FIXED_DEPOSIT) {
                            colors.onSurfaceVariant
                        } else {
                            colors.error
                        },
                    )
                }
                if (status != null) {
                    Spacer(Modifier.height(6.dp))
                    SectionTitle(if (draft.isOpenEnded) "청약 요약" else "만기 예상")
                    GroupCard {
                        when {
                            type == SavingsType.FIXED_DEPOSIT -> {
                                DetailRow("예치 원금", Format.won(status.estimatedPrincipal))
                                Hairline()
                                DetailRow(
                                    "남은 기간",
                                    remainingPeriodLabel(draft, status, today),
                                )
                                Hairline()
                                DetailRow(
                                    "예상 세후 이자",
                                    if (draft.finalAmount > 0L) Format.won(status.expectedInterest) else "만기 금액 입력 전",
                                )
                                if (milestones.isNotEmpty()) {
                                    Hairline()
                                    MilestoneTimelineInsight(milestones = milestones, today = today)
                                }
                            }
                            type == SavingsType.FREE_INSTALLMENT && freeDepositMode == FreeDepositMode.DIRECT -> {
                                DetailRow("현재 금액", Format.won(status.estimatedPrincipal))
                                Hairline()
                                DetailRow(
                                    "남은 기간",
                                    remainingPeriodLabel(draft, status, today),
                                )
                                Hairline()
                                DetailRow(
                                    "예상 세후 이자",
                                    if (draft.finalAmount > 0L) Format.won(status.expectedInterest) else "목표 금액 미설정",
                                )
                                if (milestones.isNotEmpty()) {
                                    Hairline()
                                    MilestoneTimelineInsight(milestones = milestones, today = today)
                                }
                            }
                            draft.isOpenEnded -> {
                                DetailRow("현재 납입 원금", Format.won(status.estimatedPrincipal))
                                Hairline()
                                DetailRow("누적 납입 회차", "${status.paidCount}회")
                                Hairline()
                                val day = start.dayOfMonth
                                val schedule = if (draft.monthlyAmount > 0L) {
                                    "매월 ${day}일" + (if (day > 28) " (없는 달은 말일)" else "") +
                                        " · ${Format.compactWon(draft.monthlyAmount)}"
                                } else {
                                    "자유 납입 · 만기 없음"
                                }
                                DetailRow("납입 일정", schedule)
                                if (draft.monthlyAmount > 0L) {
                                    Hairline()
                                    UpcomingDepositsInsight(upcoming = upcoming, isMatured = false, today = today)
                                }
                                if (milestones.isNotEmpty()) {
                                    Hairline()
                                    MilestoneTimelineInsight(milestones = milestones, today = today)
                                }
                            }
                            else -> {
                                val remaining = (status.totalCount - status.paidCount).coerceAtLeast(0)
                                DetailRow("예상 원금", Format.won(status.principalAtMaturity))
                                if (type == SavingsType.YOUTH_POLICY && effectiveBenefit > 0L) {
                                    Hairline()
                                    DetailRow("예상 정부기여금", Format.won(status.totalBenefit))
                                }
                                Hairline()
                                DetailRow("예상 세후 이자", if (draft.finalAmount > 0L) Format.won(status.expectedInterest) else "만기 금액 입력 전")
                                Hairline()
                                DetailRow("총 납입 횟수", "${status.totalCount}회 · 남은 ${remaining}회")
                                Hairline()
                                val day = start.dayOfMonth
                                val schedule = "매월 ${day}일" + if (day > 28) " (없는 달은 말일)" else ""
                                DetailRow("납입 일정", "$schedule · ${Format.compactWon(draft.monthlyAmount)}")
                                if (!(type == SavingsType.HOUSING_SUBSCRIPTION && draft.monthlyAmount <= 0L)) {
                                    Hairline()
                                    UpcomingDepositsInsight(upcoming = upcoming, isMatured = status.isMatured, today = today)
                                }
                                if (milestones.isNotEmpty()) {
                                    Hairline()
                                    MilestoneTimelineInsight(milestones = milestones, today = today)
                                }
                            }
                        }
                    }
                }
                if (onDelete != null) {
                    Spacer(Modifier.height(6.dp))
                    GroupCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) { confirmDelete = true }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text("적금 삭제", color = colors.error, style = MaterialTheme.typography.bodyLarge)
                        }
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
private fun PresetSection(
    skipped: Boolean,
    onSkip: () -> Unit,
    onShow: () -> Unit,
    onApply: (SavingsPreset) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    if (skipped) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "빠른 프리셋",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                "프리셋 보기",
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onShow)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "빠른 프리셋 (선택)",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    "건너뛰기",
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onSkip)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SavingsPreset.entries.forEach { preset ->
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.Button) { onApply(preset) },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = BorderStroke(CupertinoTheme.hairline, colors.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavingsTypeChipRow(
    selected: SavingsType,
    onSelect: (SavingsType) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SavingsType.entries.forEach { option ->
            val isSelected = option == selected
            Surface(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .selectable(selected = isSelected, role = Role.Tab) { onSelect(option) },
                shape = CircleShape,
                color = if (isSelected) colors.primary else colors.surface,
                border = if (isSelected) null else BorderStroke(CupertinoTheme.hairline, colors.outlineVariant),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) colors.onPrimary else colors.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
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
                    milestone.reached -> "달성"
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
