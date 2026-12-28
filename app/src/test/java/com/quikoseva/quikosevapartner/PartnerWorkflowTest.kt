package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.data.InMemoryPartnerBookingRepository
import kotlinx.coroutines.runBlocking
import com.quikoseva.quikosevapartner.domain.BookingKind
import com.quikoseva.quikosevapartner.domain.BookingListFilter
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.BookingStatusRules
import com.quikoseva.quikosevapartner.domain.BookingTab
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.PartnerRole
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartnerWorkflowTest {
    private val partner = PartnerPrincipal("partner-a", PartnerRole.PARTNER)

    private fun bookingRepo(): InMemoryPartnerBookingRepository {
        val bookings = BookingStatus.entries.mapIndexed { index, status ->
            PartnerBooking(
                id = "booking-$index",
                assignedPartnerId = partner.id,
                customerName = "Customer",
                customerEmail = "customer@example.test",
                customerPhone = "1234567890",
                serviceName = "Visit",
                status = status,
                visitDate = LocalDate.of(2026, 1, 1),
                timeWindow = "10:00 AM - 11:00 AM",
                address = "Test area",
                visitNote = "",
                kind = BookingKind.entries[index % BookingKind.entries.size],
                startOtp = if (status == BookingStatus.ARRIVED) "1234" else null,
            )
        }
        val other = bookings.first().copy(id = "other", assignedPartnerId = "partner-b")
        return InMemoryPartnerBookingRepository(bookings + other)
    }

    private fun firstWith(status: BookingStatus): PartnerBooking =
        bookingRepo().assignedBookings(partner).first { it.status == status }

    @Test
    fun `other partners data is never visible`() {
        val repo = bookingRepo()
        assertNull(repo.assignedBooking(partner, "other"))
        assertTrue(repo.assignedBookings(partner).none { it.id == "other" })
    }

    @Test
    fun `booking slots parse the start of the visit window`() {
        assertEquals("10:00 AM", firstWith(BookingStatus.CONFIRMED).slot)
    }

    // --- Booking actions ----------------------------------------------------------------------

    @Test
    fun `every offered action is a legal transition and closed bookings offer none`() = runBlocking<Unit> {
        BookingStatus.entries.forEach { status ->
            BookingStatusRules.partnerActions(status).forEach { action ->
                assertTrue("$status -> ${action.target}", BookingStatusRules.canTransition(status, action.target))
                if (action.needsReason) assertTrue(action.destructive)
            }
            if (status.isClosed) assertTrue(BookingStatusRules.partnerActions(status).isEmpty())
        }
    }

    @Test
    fun `awaiting confirmation offers accept and reject only`() = runBlocking<Unit> {
        val targets = BookingStatusRules.partnerActions(BookingStatus.AWAITING_CONFIRMATION).map { it.target }
        assertEquals(listOf(BookingStatus.CONFIRMED, BookingStatus.REJECTED), targets)
    }

    @Test
    fun `accepting a request records history and a repeat tap is reported as already applied`() = runBlocking<Unit> {
        val repo = bookingRepo()
        val request = repo.assignedBookings(partner).first { it.status == BookingStatus.AWAITING_CONFIRMATION }
        val historySize = request.history.size

        assertEquals(StatusUpdateResult.UPDATED, repo.changeStatus(partner, request.id, BookingStatus.CONFIRMED))
        assertEquals(StatusUpdateResult.ALREADY_APPLIED, repo.changeStatus(partner, request.id, BookingStatus.CONFIRMED))

        val updated = repo.assignedBooking(partner, request.id)!!
        assertEquals(BookingStatus.CONFIRMED, updated.status)
        assertEquals(historySize + 1, updated.history.size)
    }

    @Test
    fun `rejection reason is kept as the closing note`() = runBlocking<Unit> {
        val repo = bookingRepo()
        val request = repo.assignedBookings(partner).first { it.status == BookingStatus.AWAITING_CONFIRMATION }

        repo.changeStatus(partner, request.id, BookingStatus.REJECTED, note = "  Outside my service area ")

        assertEquals("Outside my service area", repo.assignedBooking(partner, request.id)!!.closingNote)
    }

    @Test
    fun `starting work needs the matching code and a wrong code changes nothing`() = runBlocking<Unit> {
        val repo = bookingRepo()
        val arrived = repo.assignedBookings(partner).first { it.status == BookingStatus.ARRIVED && it.startOtp != null }
        val otp = arrived.startOtp!!

        assertEquals(StatusUpdateResult.INVALID_OTP, repo.changeStatus(partner, arrived.id, BookingStatus.IN_PROGRESS))
        assertEquals(StatusUpdateResult.INVALID_OTP, repo.changeStatus(partner, arrived.id, BookingStatus.IN_PROGRESS, otp = "0000x"))
        assertEquals(BookingStatus.ARRIVED, repo.assignedBooking(partner, arrived.id)!!.status)
        assertEquals(StatusUpdateResult.UPDATED, repo.changeStatus(partner, arrived.id, BookingStatus.IN_PROGRESS, otp = " $otp "))
    }

    @Test
    fun `completed bookings cannot be reopened or cancelled`() = runBlocking<Unit> {
        val repo = bookingRepo()
        val done = firstWith(BookingStatus.COMPLETED)
        assertEquals(StatusUpdateResult.INVALID_TRANSITION, repo.changeStatus(partner, done.id, BookingStatus.CANCELLED))
        assertEquals(StatusUpdateResult.INVALID_TRANSITION, repo.changeStatus(partner, done.id, BookingStatus.CONFIRMED))
    }

    @Test
    fun `customer phone is released only while the booking is active`() = runBlocking<Unit> {
        val bookings = bookingRepo().assignedBookings(partner)
        bookings.filter { it.status.isNew }.forEach { assertFalse(it.canContactCustomer) }
        bookings.filter { it.status.isClosed }.forEach { assertFalse(it.canContactCustomer) }
        assertTrue(bookings.any { it.status.isActive && it.canContactCustomer })
    }

    // --- Filters ------------------------------------------------------------------------------

    @Test
    fun `every booking belongs to exactly one tab`() = runBlocking<Unit> {
        val bookings = bookingRepo().assignedBookings(partner)
        val total = BookingTab.entries.sumOf { BookingListFilter.count(bookings, it) }
        assertEquals(bookings.size, total)
    }

    @Test
    fun `kind filter narrows a tab and null keeps everything`() = runBlocking<Unit> {
        val bookings = bookingRepo().assignedBookings(partner)
        BookingTab.entries.forEach { tab ->
            val all = BookingListFilter.apply(bookings, tab, null)
            BookingKind.entries.forEach { kind ->
                val narrowed = BookingListFilter.apply(bookings, tab, kind)
                assertTrue(narrowed.all { it.kind == kind })
                assertEquals(all.count { it.kind == kind }, narrowed.size)
            }
        }
    }

    @Test
    fun `filters cope with an empty list`() = runBlocking<Unit> {
        BookingTab.entries.forEach { assertTrue(BookingListFilter.apply(emptyList(), it, null).isEmpty()) }
    }
}
