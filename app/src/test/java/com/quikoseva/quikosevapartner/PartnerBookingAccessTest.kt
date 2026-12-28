package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.data.InMemoryPartnerBookingRepository
import kotlinx.coroutines.runBlocking
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.BookingStatusRules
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

class PartnerBookingAccessTest {
    private val partner = PartnerPrincipal("partner-1", PartnerRole.PARTNER)

    private fun booking(id: String, partnerId: String = partner.id, status: BookingStatus = BookingStatus.REQUESTED) =
        PartnerBooking(
            id = id,
            assignedPartnerId = partnerId,
            customerName = "Customer $id",
            customerEmail = "$id@example.com",
            serviceName = "Service",
            status = status,
            visitDate = LocalDate.of(2030, 1, 1),
            timeWindow = "10:00 AM",
            address = "12 Main Road",
            visitNote = "",
        )

    private val repository = InMemoryPartnerBookingRepository(
        listOf(
            booking("b1"),
            booking("b2", status = BookingStatus.CONFIRMED),
            booking("other", partnerId = "partner-2"),
        ),
    )

    @Test
    fun `repository starts empty by default`() = runBlocking<Unit> {
        assertTrue(InMemoryPartnerBookingRepository().assignedBookings(partner).isEmpty())
    }

    @Test
    fun `partner only sees bookings assigned to its own account`() = runBlocking<Unit> {
        val visible = repository.assignedBookings(partner)

        assertEquals(listOf("b1", "b2"), visible.map { it.id })
        assertFalse(visible.any { it.id == "other" })
    }

    @Test
    fun `customer role and signed out users see nothing`() = runBlocking<Unit> {
        assertTrue(repository.assignedBookings(PartnerPrincipal(partner.id, PartnerRole.CUSTOMER)).isEmpty())
        assertTrue(repository.assignedBookings(null).isEmpty())
        assertNull(repository.assignedBooking(null, "b1"))
    }

    @Test
    fun `bookings assigned to another partner cannot be opened`() = runBlocking<Unit> {
        assertNull(repository.assignedBooking(partner, "other"))
        assertEquals("b1", repository.assignedBooking(partner, "b1")?.id)
    }

    @Test
    fun `status graph matches the customer app`() = runBlocking<Unit> {
        assertTrue(BookingStatusRules.canTransition(BookingStatus.REQUESTED, BookingStatus.AWAITING_CONFIRMATION))
        assertTrue(BookingStatusRules.canTransition(BookingStatus.AWAITING_CONFIRMATION, BookingStatus.REJECTED))
        assertTrue(BookingStatusRules.canTransition(BookingStatus.CONFIRMED, BookingStatus.ON_THE_WAY))
        assertTrue(BookingStatusRules.canTransition(BookingStatus.ARRIVED, BookingStatus.IN_PROGRESS))
        assertTrue(BookingStatusRules.canTransition(BookingStatus.IN_PROGRESS, BookingStatus.COMPLETED))
        assertFalse(BookingStatusRules.canTransition(BookingStatus.REQUESTED, BookingStatus.COMPLETED))
        assertFalse(BookingStatusRules.canTransition(BookingStatus.ARRIVED, BookingStatus.CANCELLED))
        assertFalse(BookingStatusRules.canTransition(BookingStatus.COMPLETED, BookingStatus.CANCELLED))
        assertTrue(BookingStatusRules.allowedNextStatuses(BookingStatus.CANCELLED).isEmpty())
        assertTrue(BookingStatusRules.allowedNextStatuses(BookingStatus.REJECTED).isEmpty())
    }

    @Test
    fun `status changes update only assigned bookings and reject invalid transitions`() = runBlocking<Unit> {
        assertEquals(
            StatusUpdateResult.UPDATED,
            repository.changeStatus(partner, "b1", BookingStatus.AWAITING_CONFIRMATION),
        )
        assertEquals(BookingStatus.AWAITING_CONFIRMATION, repository.assignedBooking(partner, "b1")?.status)
        assertEquals(
            StatusUpdateResult.INVALID_TRANSITION,
            repository.changeStatus(partner, "b1", BookingStatus.COMPLETED),
        )
        assertEquals(StatusUpdateResult.NOT_AVAILABLE, repository.changeStatus(null, "b1", BookingStatus.CANCELLED))
        assertEquals(StatusUpdateResult.NOT_AVAILABLE, repository.changeStatus(partner, "other", BookingStatus.CANCELLED))
        assertEquals(
            StatusUpdateResult.NOT_AVAILABLE,
            repository.changeStatus(PartnerPrincipal(partner.id, PartnerRole.CUSTOMER), "b1", BookingStatus.CANCELLED),
        )
    }
}
