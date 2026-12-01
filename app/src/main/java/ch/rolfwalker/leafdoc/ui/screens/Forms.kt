package ch.rolfwalker.leafdoc.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.api.ApiDates
import ch.rolfwalker.leafdoc.api.boolValue
import ch.rolfwalker.leafdoc.api.intArray
import ch.rolfwalker.leafdoc.api.intValue
import ch.rolfwalker.leafdoc.api.numberValue
import ch.rolfwalker.leafdoc.api.stringValue
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.core.epochMs
import ch.rolfwalker.leafdoc.core.localDate
import ch.rolfwalker.leafdoc.store.CustomField
import ch.rolfwalker.leafdoc.ui.ListRow
import ch.rolfwalker.leafdoc.ui.Tok
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/** Date picker dialog; works with local calendar days (epoch ms at local midnight). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val utc = initial.localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = utc)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().epochMs) }
                onDismiss()
            }) { Text(L("Fertig")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L("Abbrechen")) } },
    ) { DatePicker(state) }
}

/** Row "Label ..... date" that opens the date picker. */
@Composable
fun DateRow(title: String, value: Long, leading: (@Composable () -> Unit)? = null, onChange: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ListRow(title, leading = leading, trailing = { Text(AppFormat.date(value), color = Tok.accent) }) { open = true }
    if (open) DatePickDialog(value, { open = false }, onChange)
}

/**
 * Inline text input right-aligned in a row. Commits on «done» and when focus leaves (not on every keystroke).
 */
@Composable
fun InlineField(
    value: String,
    placeholder: String = "–",
    keyboard: KeyboardType = KeyboardType.Text,
    align: TextAlign = TextAlign.End,
    modifier: Modifier = Modifier,
    onCommit: (String) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    Box(modifier.widthIn(min = 60.dp)) {
        if (text.isEmpty()) Text(placeholder, color = Tok.tertiary, textAlign = align, modifier = Modifier.fillMaxWidth())
        BasicTextField(
            text, { text = it },
            textStyle = TextStyle(color = Tok.label, fontSize = 16.sp, textAlign = align),
            cursorBrush = SolidColor(Tok.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (text != value) onCommit(text) }),
            modifier = Modifier.fillMaxWidth().onFocusChanged { f -> if (focused && !f.isFocused && text != value) onCommit(text); focused = f.isFocused },
        )
    }
}

/** Editor for a single custom field, depending on the data type. */
@Composable
fun CustomFieldRow(field: CustomField, value: JsonElement?, onChange: (JsonElement?) -> Unit) {
    val leading: @Composable () -> Unit = { Icon(field.icon, null, tint = Tok.secondary, modifier = Modifier.size(20.dp)) }
    when (field.dataType) {
        "boolean" -> ListRow(field.name, leading = leading, trailing = { Switch(value.boolValue ?: false, { onChange(JsonPrimitive(it)) }) })
        "date" -> DateRow(field.name, value.stringValue?.let { ApiDates.parseDay(it) } ?: System.currentTimeMillis(), leading) { onChange(JsonPrimitive(ApiDates.dateString(it))) }
        "monetary" -> {
            val currency = value.stringValue?.takeWhile { it.isLetter() }?.ifEmpty { null } ?: "CHF"
            ListRow(field.name, leading = leading, trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(currency, color = Tok.secondary)
                    InlineField(value.numberValue?.let { String.format(Locale.US, "%.2f", it) } ?: "", keyboard = KeyboardType.Decimal, modifier = Modifier.widthIn(max = 120.dp)) {
                        val n = it.replace(",", ".").toDoubleOrNull() ?: 0.0
                        onChange(JsonPrimitive(currency + String.format(Locale.US, "%.2f", n)))
                    }
                }
            })
        }
        "integer" -> ListRow(field.name, leading = leading, trailing = {
            InlineField(value.intValue?.toString() ?: "", keyboard = KeyboardType.Number, modifier = Modifier.widthIn(max = 140.dp)) { onChange(it.toIntOrNull()?.let { n -> JsonPrimitive(n) }) }
        })
        "float" -> ListRow(field.name, leading = leading, trailing = {
            InlineField(value.numberValue?.toString() ?: "", keyboard = KeyboardType.Decimal, modifier = Modifier.widthIn(max = 140.dp)) {
                onChange(it.replace(",", ".").toDoubleOrNull()?.let { n -> JsonPrimitive(n) })
            }
        })
        "select" -> {
            var open by remember { mutableStateOf(false) }
            val current = field.options.firstOrNull { it.id == value.stringValue }?.label
            Box {
                ListRow(field.name, leading = leading, trailing = { Text(current ?: L("Keine"), color = Tok.accent) }) { open = true }
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem(text = { Text(L("Keine")) }, onClick = { onChange(null); open = false })
                    field.options.forEach { o -> DropdownMenuItem(text = { Text(o.label) }, onClick = { onChange(JsonPrimitive(o.id)); open = false }) }
                }
            }
        }
        "documentlink" -> ListRow(field.name, leading = leading, trailing = {
            Text((value.intArray ?: emptyList()).joinToString(", ") { "#$it" }, color = Tok.secondary)
        })
        else -> ListRow(field.name, leading = leading, trailing = {
            InlineField(value.stringValue ?: "", keyboard = if (field.dataType == "url") KeyboardType.Uri else KeyboardType.Text, modifier = Modifier.widthIn(max = 200.dp)) {
                onChange(JsonPrimitive(it))
            }
        })
    }
}

/** Default value when a field is added. */
fun defaultValue(f: CustomField): JsonElement = when (f.dataType) {
    "boolean" -> JsonPrimitive(false)
    "monetary" -> JsonPrimitive("CHF0.00")
    "date" -> JsonPrimitive(ApiDates.dateString(System.currentTimeMillis()))
    "integer" -> JsonPrimitive(0)
    "float" -> JsonPrimitive(0.0)
    else -> JsonPrimitive("")
}

