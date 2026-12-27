package com.quikoseva.quikosevapartner.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.TimeSlots
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object DateFormats {
    private val full: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    private val short: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
    private val dateTime: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, hh:mm a", Locale.ENGLISH)
    fun dateTime(value: java.time.LocalDateTime): String = value.format(dateTime)
    val dayName: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
    val dayNum: DateTimeFormatter = DateTimeFormatter.ofPattern("d", Locale.ENGLISH)
    val month: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

    fun full(date: LocalDate): String = date.format(full)
    fun short(date: LocalDate): String = date.format(short)
    fun dayLabel(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    fun dayFullLabel(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
}

/** Read-only field that opens a calendar dialog. Dates before [minDate] cannot be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDateField(
    label: String,
    value: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    minDate: LocalDate = LocalDate.now(),
) {
    var open by remember { mutableStateOf(false) }
    val text = value?.let(DateFormats::full).orEmpty()
    Box(modifier.fillMaxWidth()) {
        AppTextField(
            value = text,
            onValueChange = {},
            label = label,
            error = error,
            placeholder = "Select date",
            leadingIcon = Icons.Rounded.CalendarMonth,
            readOnly = true,
        )
        // The text field is read-only; this overlay makes the whole field open the calendar.
        Box(
            Modifier
                .matchParentSize()
                .clickable(onClickLabel = "Choose $label") { open = true }
                .semantics { contentDescription = "$label, ${text.ifEmpty { "not set" }}" },
        )
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = value?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(minDate)
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onSelect(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

/**
 * Morning / afternoon / evening slot chips. When [selectable] is given, slots outside it are shown disabled, which
 * is how a customer would see them; otherwise every slot can be toggled.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppSlotPicker(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectable: Set<String>? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TimeSlots.groups.forEach { (label, slots) ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    slots.forEach { slot ->
                        AppFilterChip(
                            label = slot,
                            selected = slot in selected,
                            onClick = { onToggle(slot) },
                            modifier = Modifier.height(44.dp),
                            enabled = selectable == null || slot in selectable,
                        )
                    }
                }
            }
        }
    }
}
