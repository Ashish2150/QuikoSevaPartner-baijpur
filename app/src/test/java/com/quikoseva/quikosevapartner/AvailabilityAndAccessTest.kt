package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.data.InMemoryPartnerSettingsRepository
import kotlinx.coroutines.runBlocking
import com.quikoseva.quikosevapartner.domain.AvailabilityRules
import com.quikoseva.quikosevapartner.domain.BlockResult
import com.quikoseva.quikosevapartner.domain.BookingModel
import com.quikoseva.quikosevapartner.domain.CustomerAccessPolicy
import com.quikoseva.quikosevapartner.domain.EmailRules
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.ServiceDraft
import com.quikoseva.quikosevapartner.domain.ServiceRadius
import com.quikoseva.quikosevapartner.domain.TimeSlots
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvailabilityAndAccessTest {
    // 2030-01-07 is a Monday; 2030-01-13 is a Sunday.
    private val monday = LocalDate.of(2030, 1, 7)
    private val sunday = LocalDate.of(2030, 1, 13)
    private val now = LocalDateTime.of(2030, 1, 1, 9, 30)
    private val schedule = WorkingSchedule()

    private fun service(
        model: BookingModel = BookingModel.FIXED,
        slots: Set<String> = TimeSlots.all.toSet(),
        active: Boolean = true,
    ): PartnerService = ServiceDraft(
        name = "Fan installation",
        categoryId = "c",
        shortDescription = "Short",
        description = "A certified electrician installs your fan.",
        images = listOf("img"),
        bookingModel = model,
        startingPrice = "299",
        timeSlots = slots,
        active = active,
    ).toService("s1")

    @Test
    fun `default schedule works Monday to Saturday`() = runBlocking<Unit> {
        assertTrue(AvailabilityRules.isWorkingDay(monday, schedule))
        assertFalse(AvailabilityRules.isWorkingDay(sunday, schedule))
    }

    @Test
    fun `non working day is not bookable`() = runBlocking<Unit> {
        assertFalse(AvailabilityRules.isDateBookable(service(), sunday, schedule, emptyList(), now))
        assertTrue(AvailabilityRules.availableSlots(service(), sunday, schedule, emptyList(), now).isEmpty())
    }

    @Test
    fun `whole day block removes the date`() = runBlocking<Unit> {
        val entries = listOf(UnavailableEntry("u1", monday))

        assertFalse(AvailabilityRules.isDateBookable(service(), monday, schedule, entries, now))
        assertTrue(AvailabilityRules.availableSlots(service(), monday, schedule, entries, now).isEmpty())
    }

    @Test
    fun `blocked slot is not offered but the rest are`() = runBlocking<Unit> {
        val entries = listOf(UnavailableEntry("u1", monday, setOf("10:00 AM")))
        val slots = AvailabilityRules.availableSlots(service(), monday, schedule, entries, now)

        assertFalse("10:00 AM" in slots)
        assertTrue("11:00 AM" in slots)
        assertTrue(AvailabilityRules.isDateBookable(service(), monday, schedule, entries, now))
    }

    @Test
    fun `slots are limited to both the service and the partner hours`() = runBlocking<Unit> {
        val limited = WorkingSchedule(slots = setOf("09:00 AM", "10:00 AM", "11:00 AM"))
        val svc = service(slots = setOf("10:00 AM", "11:00 AM", "03:00 PM"))

        assertEquals(listOf("10:00 AM", "11:00 AM"), AvailabilityRules.availableSlots(svc, monday, limited, emptyList(), now))
    }

    @Test
    fun `date with every service slot blocked is not bookable`() = runBlocking<Unit> {
        val svc = service(slots = setOf("10:00 AM"))
        val entries = listOf(UnavailableEntry("u1", monday, setOf("10:00 AM")))

        assertFalse(AvailabilityRules.isDateBookable(svc, monday, schedule, entries, now))
    }

    @Test
    fun `past dates and started slots today cannot be selected`() = runBlocking<Unit> {
        val today = now.toLocalDate()
        val yesterday = today.minusDays(1)
        val todaySlots = AvailabilityRules.availableSlots(service(), today, WorkingSchedule(DayOfWeek.entries.toSet()), emptyList(), now)

        assertFalse(AvailabilityRules.isDateBookable(service(), yesterday, WorkingSchedule(DayOfWeek.entries.toSet()), emptyList(), now))
        assertFalse("08:00 AM" in todaySlots)
        assertFalse("09:00 AM" in todaySlots)
        assertTrue("10:00 AM" in todaySlots)
    }

    @Test
    fun `day based models are bookable without slots`() = runBlocking<Unit> {
        val rental = service(model = BookingModel.RENTAL, slots = emptySet())

        assertTrue(AvailabilityRules.isDateBookable(rental, monday, schedule, emptyList(), now))
        assertFalse(AvailabilityRules.isDateBookable(rental, monday, schedule, listOf(UnavailableEntry("u", monday)), now))
    }

    @Test
    fun `inactive service is never bookable`() = runBlocking<Unit> {
        assertFalse(AvailabilityRules.isDateBookable(service(active = false), monday, schedule, emptyList(), now))
    }

    @Test
    fun `unavailable entries for the same date merge`() = runBlocking<Unit> {
        val repository = InMemoryPartnerSettingsRepository()
        repository.addUnavailable(monday, setOf("10:00 AM"))
        repository.addUnavailable(monday, setOf("11:00 AM"))

        assertEquals(1, repository.unavailable.value.size)
        assertEquals(setOf("10:00 AM", "11:00 AM"), repository.unavailable.value.single().slots)

        repository.addUnavailable(monday, emptySet())
        assertTrue(repository.unavailable.value.single().wholeDay)

        repository.addUnavailable(monday, setOf("01:00 PM"))
        assertTrue(repository.unavailable.value.single().wholeDay)

        repository.removeUnavailable(repository.unavailable.value.single().id)
        assertTrue(repository.unavailable.value.isEmpty())
    }

    @Test
    fun `unavailable dates are kept in date order`() = runBlocking<Unit> {
        val repository = InMemoryPartnerSettingsRepository()
        repository.addUnavailable(sunday, emptySet())
        repository.addUnavailable(monday, emptySet())

        assertEquals(listOf(monday, sunday), repository.unavailable.value.map { it.date })
    }

    @Test
    fun `email validation and normalisation`() = runBlocking<Unit> {
        assertTrue(EmailRules.isValid("  Person@Example.com "))
        assertEquals("person@example.com", EmailRules.normalize("  Person@Example.com "))
        assertFalse(EmailRules.isValid(""))
        assertFalse(EmailRules.isValid("no-at-sign"))
        assertFalse(EmailRules.isValid("a@b"))
        assertFalse(EmailRules.isValid("a b@example.com"))
    }

    @Test
    fun `blocking an email is case insensitive and rejects invalid or duplicate values`() = runBlocking<Unit> {
        val repository = InMemoryPartnerSettingsRepository()

        assertEquals(BlockResult.BLOCKED, repository.blockEmail(" Bad@Example.com "))
        assertEquals(BlockResult.ALREADY_BLOCKED, repository.blockEmail("bad@example.com"))
        assertEquals(BlockResult.INVALID, repository.blockEmail("nope"))
        assertEquals(setOf("bad@example.com"), repository.settings.value.blockedEmails)

        repository.unblockEmail("BAD@example.com")
        assertTrue(repository.settings.value.blockedEmails.isEmpty())
    }

    @Test
    fun `blocked customers cannot book but others and signed out lookups can`() = runBlocking<Unit> {
        val settings = PartnerSettings(blockedEmails = setOf("bad@example.com"))

        assertTrue(CustomerAccessPolicy.isBlocked("BAD@example.com", settings))
        assertFalse(CustomerAccessPolicy.canBook("bad@example.com ", settings))
        assertTrue(CustomerAccessPolicy.canBook("good@example.com", settings))
        assertTrue(CustomerAccessPolicy.canBook(null, settings))
        assertTrue(CustomerAccessPolicy.canBook("", settings))
    }

    @Test
    fun `service radius is a single global value clamped to its range`() = runBlocking<Unit> {
        val repository = InMemoryPartnerSettingsRepository()

        assertEquals(ServiceRadius.DEFAULT, repository.settings.value.serviceRadiusKm)

        repository.setServiceArea("  Indiranagar ", 25)
        assertEquals(25, repository.settings.value.serviceRadiusKm)
        assertEquals("Indiranagar", repository.settings.value.serviceAreaLabel)

        repository.setServiceArea("Indiranagar", 500)
        assertEquals(ServiceRadius.MAX, repository.settings.value.serviceRadiusKm)

        repository.setServiceArea("Indiranagar", 0)
        assertEquals(ServiceRadius.MIN, repository.settings.value.serviceRadiusKm)
    }

    @Test
    fun `time slot groups cover every slot`() = runBlocking<Unit> {
        assertEquals(TimeSlots.all, TimeSlots.groups.flatMap { it.second })
        assertEquals(13, TimeSlots.hour24("01:00 PM"))
        assertEquals(12, TimeSlots.hour24("12:00 PM"))
        assertEquals(8, TimeSlots.hour24("08:00 AM"))
    }
}
