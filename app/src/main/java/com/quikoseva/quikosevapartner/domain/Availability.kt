package com.quikoseva.quikosevapartner.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** Bookable start times. Labels are identical to the customer app so both apps share one slot vocabulary. */
object TimeSlots {
    val all: List<String> = listOf(
        "08:00 AM", "09:00 AM", "10:00 AM", "11:00 AM",
        "12:00 PM", "01:00 PM", "02:00 PM", "03:00 PM", "04:00 PM",
        "05:00 PM", "06:00 PM", "07:00 PM",
    )

    /** Hour of day (0-23) for a slot label. Malformed labels map to 0 instead of throwing. */
    fun hour24(slot: String): Int {
        val h = slot.substringBefore(":").trim().toIntOrNull() ?: return 0
        val pm = slot.endsWith("PM")
        return when {
            h == 12 -> if (pm) 12 else 0
            pm -> h + 12
            else -> h
        }
    }

    /** "10:00 AM" -> "10:00 AM - 12:00 PM", the window label the customer app shows. */
    fun window(slot: String): String {
        val end = all.getOrNull(all.indexOf(slot) + 2) ?: return slot
        return "$slot - $end"
    }

    val morning: List<String> get() = all.filter { hour24(it) < 12 }
    val afternoon: List<String> get() = all.filter { hour24(it) in 12..16 }
    val evening: List<String> get() = all.filter { hour24(it) >= 17 }

    val groups: List<Pair<String, List<String>>>
        get() = listOf("Morning" to morning, "Afternoon" to afternoon, "Evening" to evening)
}

/** The partner's regular week: which days they work and which time slots they are open for. */
data class WorkingSchedule(
    val workingDays: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
    ),
    val slots: Set<String> = TimeSlots.all.toSet(),
)

/** A date (or only some slots on a date) on which the partner cannot take bookings. */
data class UnavailableEntry(
    val id: String,
    val date: LocalDate,
    /** Blocked slots. Empty means the whole day is blocked. */
    val slots: Set<String> = emptySet(),
) {
    val wholeDay: Boolean get() = slots.isEmpty()
}

object AvailabilityRules {
    fun isWorkingDay(date: LocalDate, schedule: WorkingSchedule): Boolean = date.dayOfWeek in schedule.workingDays

    fun isWholeDayBlocked(date: LocalDate, entries: List<UnavailableEntry>): Boolean =
        entries.any { it.date == date && it.wholeDay }

    fun blockedSlots(date: LocalDate, entries: List<UnavailableEntry>): Set<String> =
        entries.filter { it.date == date }.flatMap { it.slots }.toSet()

    /** True when the customer app may offer [date] for [service] at all. */
    fun isDateBookable(
        service: PartnerService,
        date: LocalDate,
        schedule: WorkingSchedule,
        entries: List<UnavailableEntry>,
        now: LocalDateTime = LocalDateTime.now(),
    ): Boolean {
        if (!service.active) return false
        if (date.isBefore(now.toLocalDate())) return false
        if (!isWorkingDay(date, schedule)) return false
        if (isWholeDayBlocked(date, entries)) return false
        return !service.bookingModel.needsTimeSlot || availableSlots(service, date, schedule, entries, now).isNotEmpty()
    }

    /**
     * Slots the customer app may let a customer select. A slot is offered only if the service offers it, the
     * partner is open for it, it is not blocked, and (for today) it has not already started.
     */
    fun availableSlots(
        service: PartnerService,
        date: LocalDate,
        schedule: WorkingSchedule,
        entries: List<UnavailableEntry>,
        now: LocalDateTime = LocalDateTime.now(),
    ): List<String> {
        if (!service.active || !service.bookingModel.needsTimeSlot) return emptyList()
        if (date.isBefore(now.toLocalDate())) return emptyList()
        if (!isWorkingDay(date, schedule) || isWholeDayBlocked(date, entries)) return emptyList()
        val blocked = blockedSlots(date, entries)
        return TimeSlots.all.filter { slot ->
            slot in service.timeSlots &&
                slot in schedule.slots &&
                slot !in blocked &&
                (date.isAfter(now.toLocalDate()) || TimeSlots.hour24(slot) > now.hour)
        }
    }
}
