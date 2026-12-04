package com.hvboq.savingswidget.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hvboq.savingswidget.model.Format
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 13자리(9조 원대)까지만 받아 Long 범위를 넘지 않게 한다. */
private const val MAX_AMOUNT_DIGITS = 13

/** 숫자만 입력받고 천 단위 쉼표와 "1억 2,345만원" 같은 읽기 쉬운 금액을 함께 보여준다. */
@Composable
fun AmountField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
) {
    val amount = value.toLongOrNull()
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            onValueChange(input.filter { it in '0'..'9' }.trimStart('0').take(MAX_AMOUNT_DIGITS))
        },
        label = { Text(label) },
        placeholder = { Text("0") },
        suffix = { Text("원") },
        supportingText = if (amount != null) {
            { Text(Format.koreanUnits(amount)) }
        } else {
            null
        },
        visualTransformation = ThousandsSeparatorTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}

/** "1234567" → "1,234,567" (커서 위치도 함께 변환) */
object ThousandsSeparatorTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        if (digits.length <= 3) return TransformedText(text, OffsetMapping.Identity)

        val out = StringBuilder()
        val originalToTransformed = IntArray(digits.length + 1)
        digits.forEachIndexed { index, c ->
            if (index > 0 && (digits.length - index) % 3 == 0) out.append(',')
            originalToTransformed[index] = out.length
            out.append(c)
        }
        originalToTransformed[digits.length] = out.length

        val transformedToOriginal = IntArray(out.length + 1)
        var count = 0
        for (i in 0..out.length) {
            transformedToOriginal[i] = count
            if (i < out.length && out[i] != ',') count++
        }

        return TransformedText(
            AnnotatedString(out.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) =
                    originalToTransformed[offset.coerceIn(0, digits.length)]

                override fun transformedToOriginal(offset: Int) =
                    transformedToOriginal[offset.coerceIn(0, out.length)]
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    OutlinedCard(onClick = { showPicker = true }, modifier = modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = Format.fullDate(date), style = MaterialTheme.typography.titleMedium)
        }
    }
    if (showPicker) {
        // DatePicker는 UTC 자정 기준 millis를 쓴다.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            onDateChange(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showPicker = false
                    },
                ) { Text("확인") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("취소") }
            },
        ) {
            DatePicker(state = state)
        }
    }
}
