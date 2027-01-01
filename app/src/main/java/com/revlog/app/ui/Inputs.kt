package com.revlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.revlog.app.R
import com.revlog.app.data.TimeUnit
import com.revlog.app.text.date
import com.revlog.app.text.parseDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import androidx.compose.material3.TextField as MaterialTextField

private val fieldShape = RoundedCornerShape(14.dp)

@Composable
private fun Help(error: String?, help: String?) {
    (error ?: help)?.let {
        Text(
            it, Modifier.padding(start = 4.dp, top = 6.dp), style = MaterialTheme.typography.bodySmall,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Modifier.fieldBorder(focused: Boolean, error: Boolean) = border(
    if (focused || error) 2.dp else 1.dp,
    when {
        error -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    },
    fieldShape,
)

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
    error: String?,
    help: String?,
    keyboard: KeyboardOptions,
    singleLine: Boolean = true,
    prefix: String? = null,
    suffix: String? = null,
) = Column(modifier.fillMaxWidth()) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val clear = Color.Transparent
    MaterialTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().fieldBorder(focused, error != null).semantics { if (error != null) error(error) },
        prefix = prefix?.let { { Text(it) } },
        // As an icon, because a suffix is hidden until the field is tapped.
        trailingIcon = suffix?.let { { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        isError = error != null,
        keyboardOptions = keyboard,
        singleLine = singleLine,
        shape = fieldShape,
        interactionSource = interaction,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            errorContainerColor = MaterialTheme.colorScheme.surface,
            focusedIndicatorColor = clear, unfocusedIndicatorColor = clear, errorIndicatorColor = clear,
        ),
    )
    Help(error, help)
}

@Composable
fun TextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    error: String? = null,
    help: String? = null,
    capitals: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    singleLine: Boolean = true,
) = Field(label, value, { onChange(it.take(500)) }, Modifier, error, help, KeyboardOptions(capitalization = capitals), singleLine)

@Composable
fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    prefix: String? = null,
    decimal: Boolean = false,
    error: String? = null,
    help: String? = null,
) = Field(
    label, value,
    { text ->
        // Seven digits is far beyond any odometer and keeps every sum inside an Int.
        if (decimal) { if (text.count { it == '.' } <= 1 && text.all { it in '0'..'9' || it == '.' }) onChange(text.take(10)) }
        else onChange(text.filter { it in '0'..'9' }.take(7))
    },
    modifier, error, help,
    KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number), prefix = prefix, suffix = suffix,
)

@Composable
fun CostField(cost: String, error: String?, onChange: (String) -> Unit) =
    NumberField("Cost (optional)", cost, onChange, prefix = "₹", decimal = true, error = error)

/** Zero when left blank, or null when it is not an amount. */
fun parseCost(typed: String): Long? = if (typed.isBlank()) 0L else parseDecimal(typed, 2)

fun costError(typed: String): String? = if (parseCost(typed) == null) "Enter an amount such as 500 or 500.50." else null

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    value: LocalDate?,
    onChange: (LocalDate) -> Unit,
    allowFuture: Boolean = false,
    onClear: (() -> Unit)? = null,
    error: String? = null,
    help: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(fieldShape).background(MaterialTheme.colorScheme.surface).fieldBorder(false, error != null)
                .clickable(role = Role.Button, onClickLabel = "choose a date") { open = true }
                .semantics { if (error != null) error(error) }
                .heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value?.let(::date) ?: "Choose a date")
            }
            Chevron()
        }
        Help(error, help)
    }
    if (open) {
        val today = LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (value ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = allowFuture || !toDate(utcTimeMillis).isAfter(today)
                override fun isSelectableYear(year: Int) = allowFuture || year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = { state.selectedDateMillis?.let { onChange(toDate(it)) }; open = false }) { Text("OK") }
            },
            dismissButton = {
                Row {
                    if (onClear != null) TextButton(onClick = { onClear(); open = false }) { Text("Clear") }
                    TextButton(onClick = { open = false }) { Text("Cancel") }
                }
            },
        ) { DatePicker(state, Modifier.verticalScroll(rememberScrollState())) }
    }
}

private fun toDate(utcMillis: Long): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
fun isLargeText(): Boolean = LocalDensity.current.fontScale > 1.3f

/** Equal choices side by side, or in rows of [largeTextColumns] when the user has made text larger. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, role: Role, largeTextColumns: Int, onSelect: (T) -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .padding(3.dp).selectableGroup(),
) {
    options.chunked(if (isLargeText()) largeTextColumns else options.size).forEach { row ->
        Row {
            row.forEach { (value, text) ->
                val on = value == selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                        .background(if (on) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent)
                        .selectable(on, role = role) { onSelect(value) }.heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.Center) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(label: String?, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) = Column {
    if (label != null) Text(label, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
    if (options.size == 2) Segmented(options, selected, Role.RadioButton, 1, onSelect)
    else FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(if (isLargeText()) 8.dp else 0.dp),
    ) {
        options.forEach { (value, text) ->
            val on = value == selected
            FilterChip(
                selected = on, onClick = { onSelect(value) },
                label = { Text(text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyLarge) },
                leadingIcon = if (on) { { Icon(painterResource(R.drawable.ic_check), null) } } else null,
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface, labelColor = MaterialTheme.colorScheme.onSurface,
                    selectedContainerColor = ButtonBlue, selectedLabelColor = Color.White, selectedLeadingIconColor = Color.White,
                ),
            )
        }
    }
}

@Composable
fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) = Row(
    Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 52.dp).padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Checkbox(checked, onCheckedChange = null)
    Column {
        Text(text)
        if (detail != null) Text(
            detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

val unitOptions = listOf(TimeUnit.MONTHS to "Months", TimeUnit.DAYS to "Days")
