package com.hvboq.savingswidget.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
    val start = if (length > 0 && charAt(0) == '-') 1 else 0
    for (i in length - 3 downTo start + 1 step 3) insert(i, ",")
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
    val focusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(interactionSource = interactionSource, indication = null) {
                focusRequester.requestFocus()
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val stacked = fontScale >= 1.5f || maxWidth < 220.dp
        if (stacked) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                GroupFieldInput(
                    label = label,
                    state = state,
                    placeholder = placeholder,
                    keyboard = keyboard,
                    input = input,
                    output = output,
                    suffix = suffix,
                    focusRequester = focusRequester,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            val labelMaxWidth = (maxWidth - 116.dp).coerceAtLeast(96.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = label,
                    modifier = Modifier.widthIn(max = labelMaxWidth),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                GroupFieldInput(
                    label = label,
                    state = state,
                    placeholder = placeholder,
                    keyboard = keyboard,
                    input = input,
                    output = output,
                    suffix = suffix,
                    focusRequester = focusRequester,
                    modifier = Modifier.weight(1f).widthIn(min = 104.dp),
                )
            }
        }
    }
}

@Composable
private fun GroupFieldInput(
    label: String,
    state: TextFieldState,
    placeholder: String,
    keyboard: KeyboardOptions,
    input: InputTransformation,
    output: OutputTransformation?,
    suffix: String?,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (state.text.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = CupertinoTheme.placeholderColor(),
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
            BasicTextField(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = label },
                lineLimits = TextFieldLineLimits.SingleLine,
                inputTransformation = input,
                outputTransformation = output,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = colors.onSurface,
                    textAlign = TextAlign.End,
                ),
                keyboardOptions = keyboard,
                cursorBrush = SolidColor(colors.primary),
            )
        }
        if (suffix != null) {
            Spacer(Modifier.width(4.dp))
            Text(suffix, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun AmountField(label: String, state: TextFieldState, imeAction: ImeAction = ImeAction.Next) {
    Column {
        GroupField(
            label = label,
            state = state,
            placeholder = "0",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
            input = amountInput,
            output = groupedAmount,
            suffix = "원",
        )
        state.text.toString().toLongOrNull()?.takeIf { it > 0L }?.let { amount ->
            Text(
                text = Format.koreanUnits(amount),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateField(label: String, date: LocalDate, onDateChange: (LocalDate) -> Unit) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { showPicker = true }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Surface(shape = RoundedCornerShape(8.dp), color = CupertinoTheme.fillTertiary()) {
            Text(
                text = Format.fullDate(date),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
            )
        }
    }
    if (showPicker) {
        // 달력 선택값은 시간대와 관계없이 UTC 자정이다.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = minOf(1900, date.year)..maxOf(2100, date.year),
        )
        val pickerColors = DatePickerDefaults.colors(
            containerColor = colors.surface,
            selectedDayContainerColor = colors.primary,
            todayDateBorderColor = colors.primary,
            todayContentColor = colors.primary,
        )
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
                }) { Text("완료", color = colors.primary) }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("취소", color = colors.primary) } },
        ) {
            DatePicker(state, title = {
                Text(label, Modifier.padding(start = 24.dp, top = 16.dp), style = MaterialTheme.typography.titleMedium)
            }, colors = pickerColors)
        }
    }
}
