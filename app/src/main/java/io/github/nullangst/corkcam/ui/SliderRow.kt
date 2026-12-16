package io.github.nullangst.corkcam.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

/**
 * A labelled slider with its value shown above it. Tap the value to reset it,
 * long-press the value to type an exact number.
 *
 * [displayScale] is how the label scales the stored value (100 for a fraction
 * shown as a percent), so a typed number means what the label shows.
 * Reset calls [onReset] when given, otherwise sets [default]; with neither,
 * tapping does nothing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    default: Float? = null,
    onReset: (() -> Unit)? = null,
    displayScale: Float = 1f,
    format: (Float) -> String = { "%.2f".format(it) },
) {
    val haptics = LocalHapticFeedback.current
    var typing by remember { mutableStateOf(false) }
    val reset: (() -> Unit)? = onReset ?: default?.let { d -> { onChange(d.coerceIn(range.start, range.endInclusive)) } }

    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                format(value),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .combinedClickable(
                        onClickLabel = if (reset != null) "Reset $label" else null,
                        onLongClickLabel = "Type a value for $label",
                        onClick = {
                            if (reset != null) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                reset()
                            }
                        },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            typing = true
                        },
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }

    if (typing) {
        ValueEntryDialog(label, value, range, displayScale, onDismiss = { typing = false }) { v ->
            onChange(v)
            typing = false
        }
    }
}

/** Number entry for one slider, in the units its label shows. */
@Composable
private fun ValueEntryDialog(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    displayScale: Float,
    onDismiss: () -> Unit,
    onSet: (Float) -> Unit,
) {
    val start = plain(value * displayScale)
    var text by remember { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val parsed = parseNumber(text.text)?.div(displayScale)
    val focus = remember { FocusRequester() }
    val lo = range.start * displayScale
    val hi = range.endInclusive * displayScale
    val apply = { parsed?.let { onSet(it.coerceIn(range.start, range.endInclusive)) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    isError = text.text.isNotBlank() && parsed == null,
                    supportingText = { Text("${plain(lo)} to ${plain(hi)}, out-of-range values are clamped") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { apply() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                // Some number pads have no minus key.
                if (lo < 0f) {
                    TextButton(onClick = {
                        val t = text.text.trim()
                        val flipped = if (t.startsWith("-")) t.drop(1) else "-$t"
                        text = TextFieldValue(flipped, TextRange(flipped.length))
                    }) { Text("Flip sign (+/-)") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { apply() }, enabled = parsed != null) { Text("Set") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

/** Reads a typed number, accepting a comma decimal and ignoring units like K, EV, % or f/. */
internal fun parseNumber(s: String): Float? {
    val cleaned = s.trim().removePrefix("f/").replace(',', '.').filter { it.isDigit() || it == '.' || it == '-' || it == '+' }
    return cleaned.toFloatOrNull()?.takeIf { it.isFinite() }
}

/** A number without trailing zeros, for the entry field and the range hint. */
private fun plain(v: Float): String {
    val s = "%.3f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
    return if (s == "-0") "0" else s
}
