package com.hvboq.savingswidget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hvboq.savingswidget.model.Format
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal const val MAX_INPUT_AMOUNT = 9_999_999_999_999L

internal val amountInput = InputTransformation {
    if ('-' in asCharSequence()) {
        revertAllChanges()
    } else {
        for (i in length - 1 downTo 0) {
            if (charAt(i) !in '0'..'9') delete(i, i + 1)
        }
        val zeros = asCharSequence().takeWhile { it == '0' }.length
        if (zeros > 0) delete(0, zeros)
    }
}.then(InputTransformation.maxLengthTrim(13))

internal val groupedAmount = OutputTransformation {
    for (i in length - 3 downTo 1 step 3) insert(i, ",")
}

@Composable
internal fun GroupField(
    label: String,
    state: TextFieldState,
    placeholder: String,
    keyboard: KeyboardOptions,
    input: InputTransformation,
    output: OutputTransformation? = null,
    suffix: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        suffix = suffix?.let { { Text(it) } },
        lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = input,
        outputTransformation = output,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = keyboard,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedLabelColor = colors.primary, unfocusedLabelColor = colors.onSurfaceVariant,
        ),
    )
}

@Composable
internal fun AmountField(label: String, state: TextFieldState, imeAction: ImeAction = ImeAction.Next) {
    Column {
        GroupField(label, state, "0", KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
            input = amountInput, output = groupedAmount, suffix = "원")
        state.text.toString().toLongOrNull()?.let { amount ->
            Text(Format.koreanUnits(amount), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateField(label: String, date: LocalDate, onDateChange: (LocalDate) -> Unit) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { showPicker = true }
        .padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(Format.fullDate(date), style = MaterialTheme.typography.labelLarge, color = colors.secondary)
    }
    if (showPicker) {
        // 달력 선택값은 시간대와 관계없이 UTC 자정이다.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = minOf(1900, date.year)..maxOf(2100, date.year),
        )
        val pickerColors = DatePickerDefaults.colors(containerColor = colors.surface)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            shape = CupertinoTheme.groupShape,
            colors = pickerColors,
            tonalElevation = 0.dp,
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let {
                        onDateChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    showPicker = false
                }) { Text("완료", color = colors.secondary) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("취소", color = colors.secondary) } },
        ) {
            DatePicker(state, title = {
                Text(label, Modifier.padding(start = 24.dp, top = 16.dp), style = MaterialTheme.typography.titleMedium)
            }, colors = pickerColors)
        }
    }
}
