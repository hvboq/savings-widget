package com.hvboq.savingswidget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hvboq.savingswidget.R
import com.hvboq.savingswidget.model.Format
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.model.SavingsCalculator
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

private val PERIOD_MONTHS = listOf(6, 12, 24, 36)
private val RATE_PATTERN = Regex("""^\d{0,3}(\.\d{0,3})?$""")

private fun Long.toInput(): String = if (this == 0L) "" else toString()
private fun String.toAmount(): Long = toLongOrNull() ?: 0L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SavingsEditScreen(
    initial: Savings?,
    today: LocalDate,
    onSave: (Savings) -> Unit,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
) {
    // 수정할 때 현재 금액은 오늘까지 자동 증가분을 반영한 값으로 채운다.
    val initialPrincipal = remember(initial) { initial?.let { SavingsCalculator.status(it, today).estimatedPrincipal } }

    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var startDate by rememberSaveable { mutableStateOf(initial?.startDate ?: today) }
    var maturityDate by rememberSaveable { mutableStateOf(initial?.maturityDate ?: today.plusMonths(12)) }
    var monthly by rememberSaveable { mutableStateOf(initial?.monthlyAmount?.toInput().orEmpty()) }
    var current by rememberSaveable { mutableStateOf(initialPrincipal?.toInput().orEmpty()) }
    var rate by rememberSaveable { mutableStateOf(initial?.interestRate?.let(Format::rateNumber).orEmpty()) }
    var finalAmount by rememberSaveable { mutableStateOf(initial?.finalAmount?.toInput().orEmpty()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val monthlyValue = monthly.toAmount()
    val rateValue = rate.toDoubleOrNull() ?: 0.0
    val finalValue = finalAmount.toAmount()
    val datesValid = maturityDate.isAfter(startDate)
    val depositCount = if (datesValid) SavingsCalculator.depositDates(startDate, maturityDate).size else 0
    val canSave = datesValid && finalValue > 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial == null) "적금 추가" else "적금 수정") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "뒤로")
                    }
                },
                actions = {
                    if (onDelete != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = "삭제")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                label = { Text("이름") },
                placeholder = { Text("적금") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField(
                    label = "시작일",
                    date = startDate,
                    onDateChange = { newStart ->
                        // 기간 칩으로 정한 기간이면 시작일을 바꿔도 기간을 유지한다.
                        val months = ChronoUnit.MONTHS.between(startDate, maturityDate)
                        if (months > 0 && startDate.plusMonths(months) == maturityDate) {
                            maturityDate = newStart.plusMonths(months)
                        }
                        startDate = newStart
                    },
                    modifier = Modifier.weight(1f),
                )
                DateField(
                    label = "만기일",
                    date = maturityDate,
                    onDateChange = { maturityDate = it },
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PERIOD_MONTHS.forEach { months ->
                    val target = startDate.plusMonths(months.toLong())
                    FilterChip(
                        selected = maturityDate == target,
                        onClick = { maturityDate = target },
                        label = { Text("${months}개월") },
                    )
                }
            }

            if (datesValid) {
                val day = startDate.dayOfMonth
                Text(
                    text = "총 ${depositCount}회 납입 · 매월 ${day}일" + if (day > 28) " (없는 달은 말일)" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "만기일은 시작일보다 뒤여야 해요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            AmountField(label = "월 납입액", value = monthly, onValueChange = { monthly = it })

            AmountField(label = "현재 금액", value = current, onValueChange = { current = it })
            if (datesValid && monthlyValue > 0) {
                val scheduled = SavingsCalculator.scheduledPrincipal(startDate, maturityDate, monthlyValue, today)
                if (scheduled != current.toAmount()) {
                    AssistChip(
                        onClick = { current = scheduled.toInput() },
                        label = { Text("일정대로 납입했다면 ${Format.won(scheduled)}") },
                    )
                }
            }
            Text(
                text = "앞으로 납입일마다 월 납입액만큼 자동으로 늘어나요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = rate,
                onValueChange = { input ->
                    val normalized = input.replace(',', '.')
                    if (RATE_PATTERN.matches(normalized)) rate = normalized
                },
                label = { Text("연 이자율") },
                placeholder = { Text("0") },
                suffix = { Text("%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            AmountField(
                label = "만기 금액 (이자 포함)",
                value = finalAmount,
                onValueChange = { finalAmount = it },
                imeAction = ImeAction.Done,
            )
            if (monthlyValue > 0 && depositCount > 0) {
                val estimate = SavingsCalculator.estimateFinalAmount(monthlyValue, rateValue, depositCount)
                if (estimate != finalValue) {
                    AssistChip(
                        onClick = { finalAmount = estimate.toInput() },
                        label = { Text("단리·세후(15.4%) 예상 ${Format.won(estimate)}") },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    onSave(
                        Savings(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            name = name.trim().ifEmpty { "적금" },
                            startDate = startDate,
                            maturityDate = maturityDate,
                            currentAmount = current.toAmount(),
                            currentAmountDate = today,
                            monthlyAmount = monthlyValue,
                            finalAmount = finalValue,
                            interestRate = rateValue,
                        ),
                    )
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("저장")
            }
            if (!canSave && datesValid) {
                Text(
                    text = "만기 금액을 입력해 주세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("적금 삭제") },
            text = { Text("'${initial?.name.orEmpty()}'을(를) 삭제할까요?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("취소") }
            },
        )
    }
}
