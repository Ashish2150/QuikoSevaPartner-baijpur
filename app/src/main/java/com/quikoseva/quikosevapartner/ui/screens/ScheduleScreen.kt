package com.quikoseva.quikosevapartner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.TimeSlots
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import com.quikoseva.quikosevapartner.ui.components.AppButton
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppDateField
import com.quikoseva.quikosevapartner.ui.components.AppEmptyState
import com.quikoseva.quikosevapartner.ui.components.AppFilterChip
import com.quikoseva.quikosevapartner.ui.components.AppIconButton
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppSlotPicker
import com.quikoseva.quikosevapartner.ui.components.AppStatusBadge
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.components.BadgeTone
import com.quikoseva.quikosevapartner.ui.components.DateFormats
import com.quikoseva.quikosevapartner.ui.components.FormSection
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import com.quikoseva.quikosevapartner.ui.theme.Spacing
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Availability tab: the partner's regular working days and hours, plus dates or slots they cannot work.
 * Customers can only pick days and slots that are open here (and offered by the individual service).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleScreen(
    schedule: WorkingSchedule,
    unavailable: List<UnavailableEntry>,
    onToggleDay: (DayOfWeek) -> Unit,
    onToggleSlot: (String) -> Unit,
    onAddUnavailable: suspend (LocalDate, Set<String>) -> Boolean,
    onRemoveUnavailable: suspend (String) -> Boolean,
) {
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var submitting by remember { mutableStateOf(false) }
    var blockDate by remember { mutableStateOf<LocalDate?>(null) }
    var blockSlots by remember { mutableStateOf<Set<String>>(emptySet()) }
    var dateError by remember { mutableStateOf<String?>(null) }

    AppScreen(
        topBar = {
            AppTopBar(
                title = "Availability",
                subtitle = "${schedule.workingDays.size} working days · ${schedule.slots.size} time slots",
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.section),
        ) {
            FormSection(
                title = "Working days",
                hint = "Customers can only book you on these days. At least one day must stay selected.",
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DayOfWeek.entries.forEach { day ->
                        AppFilterChip(
                            label = DateFormats.dayLabel(day),
                            selected = day in schedule.workingDays,
                            onClick = { onToggleDay(day) },
                        )
                    }
                }
            }

            FormSection(
                title = "Working hours",
                hint = "Choose the time slots you are open for on a working day. Each service can offer a subset of these.",
            ) {
                AppSlotPicker(selected = schedule.slots, onToggle = onToggleSlot)
            }

            FormSection(
                title = "Mark as unavailable",
                hint = "Block a full date, or only specific slots on it. Customers cannot select blocked dates or slots.",
            ) {
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        AppDateField(
                            label = "Date",
                            value = blockDate,
                            onSelect = {
                                blockDate = it
                                dateError = null
                            },
                            error = dateError,
                        )
                        Text(
                            "Slots to block",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            if (blockSlots.isEmpty()) "No slot selected: the whole day will be blocked."
                            else "${blockSlots.size} slot(s) selected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AppSlotPicker(
                            selected = blockSlots,
                            onToggle = { slot -> blockSlots = if (slot in blockSlots) blockSlots - slot else blockSlots + slot },
                        )
                        AppButton(
                            text = if (blockSlots.isEmpty()) "Block whole day" else "Block selected slots",
                            onClick = {
                                val date = blockDate
                                if (date == null) {
                                    dateError = "Choose a date to block."
                                } else if (!submitting) {
                                    submitting = true
                                    val slots = blockSlots
                                    scope.launch {
                                        if (onAddUnavailable(date, slots)) {
                                            snackbar.show("${DateFormats.short(date)} marked unavailable.")
                                            blockDate = null
                                            blockSlots = emptySet()
                                        }
                                        submitting = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            FormSection(title = "Unavailable dates") {
                val entries = unavailable.sortedBy { it.date }
                if (entries.isEmpty()) {
                    AppEmptyState(
                        title = "No blocked dates",
                        message = "Dates and slots you block will appear here.",
                        icon = Icons.Rounded.EventBusy,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        entries.forEach { entry ->
                            UnavailableCard(entry) {
                                scope.launch {
                                    if (onRemoveUnavailable(entry.id)) {
                                        snackbar.show("${DateFormats.short(entry.date)} is available again.")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnavailableCard(entry: UnavailableEntry, onRemove: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(DateFormats.full(entry.date), style = MaterialTheme.typography.titleSmall)
                if (entry.wholeDay) {
                    AppStatusBadge("Whole day", BadgeTone.Error)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TimeSlots.all.filter { it in entry.slots }.forEach { AppStatusBadge(it, BadgeTone.Warning) }
                    }
                }
            }
            AppIconButton(
                Icons.Rounded.Delete,
                "Remove ${DateFormats.short(entry.date)}",
                onRemove,
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}
