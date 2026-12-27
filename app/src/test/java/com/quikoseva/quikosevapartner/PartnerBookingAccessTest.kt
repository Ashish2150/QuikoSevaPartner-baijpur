package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.data.DemoPartnerFixtures
import com.quikoseva.quikosevapartner.data.FixturePartnerBookingRepository
import com.quikoseva.quikosevapartner.domain.DemoBookingStatus
import com.quikoseva.quikosevapartner.domain.DemoBookingStatusRules
import com.quikoseva.quikosevapartner.domain.DemoPrincipal
import com.quikoseva.quikosevapartner.domain.DemoRole
import com.quikoseva.quikosevapartner.domain.DemoStatusUpdateResult
import com.quikoseva.quikosevapartner.domain.PartnerBookingAccessPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartnerBookingAccessTest {
    private val repository = FixturePartnerBookingRepository()

    @Test
    fun `only partner role sees bookings assigned to its own account`() {
        val visible = repository.assignedBookings(DemoPartnerFixtures.principal)

        assertEquals(DemoBookingStatus.entries.size, visible.size)
        assertTrue(visible.all { it.assignedPartnerId == DemoPartnerFixtures.PARTNER_ID })
        assertFalse(visible.any { it.id == "demo-visit-other-partner" })
        assertEquals(DemoBookingStatus.entries.toSet(), visible.map { it.status }.toSet())
    }

    @Test
    fun `signed out and non-partner principals see no bookings`() {
        assertTrue(repository.assignedBookings(null).isEmpty())
        assertTrue(
            repository.assignedBookings(
                DemoPrincipal(DemoPartnerFixtures.PARTNER_ID, DemoRole.CUSTOMER),
            ).isEmpty(),
        )
    }

    @Test
    fun `booking detail lookup enforces assignment`() {
        val principal = DemoPartnerFixtures.principal
        val assigned = repository.assignedBookings(principal).first()

        assertTrue(PartnerBookingAccessPolicy.canView(principal, assigned))
        assertEquals(assigned, repository.assignedBooking(principal, assigned.id))
        assertNull(repository.assignedBooking(principal, "demo-visit-other-partner"))
        assertNull(repository.assignedBooking(null, assigned.id))
    }

    @Test
    fun `only transitions from the customer app status graph are allowed`() {
        assertTrue(DemoBookingStatusRules.canTransition(DemoBookingStatus.REQUESTED, DemoBookingStatus.AWAITING_CONFIRMATION))
        assertTrue(DemoBookingStatusRules.canTransition(DemoBookingStatus.AWAITING_CONFIRMATION, DemoBookingStatus.REJECTED))
        assertTrue(DemoBookingStatusRules.canTransition(DemoBookingStatus.CONFIRMED, DemoBookingStatus.ON_THE_WAY))
        assertTrue(DemoBookingStatusRules.canTransition(DemoBookingStatus.ARRIVED, DemoBookingStatus.IN_PROGRESS))
        assertTrue(DemoBookingStatusRules.canTransition(DemoBookingStatus.IN_PROGRESS, DemoBookingStatus.COMPLETED))
        assertFalse(DemoBookingStatusRules.canTransition(DemoBookingStatus.REQUESTED, DemoBookingStatus.COMPLETED))
        assertFalse(DemoBookingStatusRules.canTransition(DemoBookingStatus.ARRIVED, DemoBookingStatus.CANCELLED))
        assertFalse(DemoBookingStatusRules.canTransition(DemoBookingStatus.COMPLETED, DemoBookingStatus.CANCELLED))
        assertTrue(DemoBookingStatusRules.allowedNextStatuses(DemoBookingStatus.CANCELLED).isEmpty())
        assertTrue(DemoBookingStatusRules.allowedNextStatuses(DemoBookingStatus.REJECTED).isEmpty())
    }

    @Test
    fun `demo status changes update only assigned fixtures and reject invalid transitions`() {
        val principal = DemoPartnerFixtures.principal
        val bookingId = "demo-visit-1004"

        assertEquals(
            DemoStatusUpdateResult.UPDATED,
            repository.changeStatus(principal, bookingId, DemoBookingStatus.AWAITING_CONFIRMATION),
        )
        assertEquals(
            DemoBookingStatus.AWAITING_CONFIRMATION,
            repository.assignedBooking(principal, bookingId)?.status,
        )
        assertEquals(
            DemoStatusUpdateResult.INVALID_TRANSITION,
            repository.changeStatus(principal, bookingId, DemoBookingStatus.COMPLETED),
        )
        assertEquals(
            DemoStatusUpdateResult.NOT_AVAILABLE,
            repository.changeStatus(null, bookingId, DemoBookingStatus.CANCELLED),
        )
        assertEquals(
            DemoStatusUpdateResult.NOT_AVAILABLE,
            repository.changeStatus(principal, "demo-visit-other-partner", DemoBookingStatus.CANCELLED),
        )
    }
}
