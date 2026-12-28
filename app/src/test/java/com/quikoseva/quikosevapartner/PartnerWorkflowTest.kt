package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.data.InMemoryPartnerBookingRepository
import kotlinx.coroutines.runBlocking
import com.quikoseva.quikosevapartner.data.InMemoryPartnerEnquiryRepository
import com.quikoseva.quikosevapartner.data.mock.PartnerMockData
import com.quikoseva.quikosevapartner.domain.BookingKind
import com.quikoseva.quikosevapartner.domain.BookingListFilter
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.BookingStatusRules
import com.quikoseva.quikosevapartner.domain.BookingTab
import com.quikoseva.quikosevapartner.domain.EnquiryActionResult
import com.quikoseva.quikosevapartner.domain.EnquiryListFilter
import com.quikoseva.quikosevapartner.domain.EnquiryStatus
import com.quikoseva.quikosevapartner.domain.EnquiryTab
import com.quikoseva.quikosevapartner.domain.FormKeys
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerEnquiryAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.PartnerRole
import com.quikoseva.quikosevapartner.domain.QuoteDraft
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartnerWorkflowTest {
    private val partner = PartnerPrincipal(PartnerMockData.PARTNER_ID, PartnerRole.PARTNER)
    private val today = LocalDate.now()

    private fun bookingRepo() = InMemoryPartnerBookingRepository(PartnerMockData.bookings())
    private fun enquiryRepo() = InMemoryPartnerEnquiryRepository(PartnerMockData.enquiries())

    private fun firstWith(status: BookingStatus): PartnerBooking =
        bookingRepo().assignedBookings(partner).first { it.status == status }

    // --- Mock data ----------------------------------------------------------------------------

    @Test
    fun `mock data covers every status and booking kind for the signed in partner`() = runBlocking<Unit> {
        val visible = bookingRepo().assignedBookings(partner)
        BookingStatus.entries.forEach { status ->
            assertTrue("no mock booking is $status", visible.any { it.status == status })
        }
        BookingKind.entries.forEach { kind ->
            assertTrue("no mock booking of kind $kind", visible.any { it.kind == kind })
        }
        assertEquals("ids must be unique", visible.size, visible.map { it.id }.toSet().size)
    }

    @Test
    fun `other partners data is never visible`() = runBlocking<Unit> {
        assertNull(bookingRepo().assignedBooking(partner, "bk-9999"))
        assertNull(enquiryRepo().enquiry(partner, "enq-9999"))
        assertTrue(PartnerEnquiryAccessPolicy.visibleEnquiries(null, PartnerMockData.enquiries()).isEmpty())
        assertTrue(
            PartnerEnquiryAccessPolicy
                .visibleEnquiries(PartnerPrincipal(partner.id, PartnerRole.CUSTOMER), PartnerMockData.enquiries())
                .isEmpty(),
        )
    }

    @Test
    fun `mock data never throws for slot parsing`() = runBlocking<Unit> {
        PartnerMockData.bookings().forEach { it.slot }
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
        EnquiryTab.entries.forEach { assertTrue(EnquiryListFilter.apply(emptyList(), it).isEmpty()) }
    }

    @Test
    fun `every enquiry belongs to exactly one tab`() = runBlocking<Unit> {
        val enquiries = enquiryRepo().allEnquiries.value.filter { it.partnerId == partner.id }
        assertEquals(enquiries.size, EnquiryTab.entries.sumOf { EnquiryListFilter.count(enquiries, it) })
    }

    // --- Enquiries and quotes -----------------------------------------------------------------

    private fun validDraft() = QuoteDraft(
        price = "4500",
        durationLabel = "2 days",
        validUntil = today.plusDays(7),
        included = "Labour\nMaterials",
        excluded = "Painting",
    )

    @Test
    fun `quote validation reports every problem`() = runBlocking<Unit> {
        val errors = QuoteDraft().validate(today)
        assertTrue(errors.containsKey(FormKeys.PRICE))
        assertTrue(errors.containsKey(FormKeys.DURATION))
        assertTrue(errors.containsKey(FormKeys.INCLUDED))
        assertTrue(errors.containsKey(FormKeys.VALID_UNTIL))
        assertTrue(validDraft().validate(today).isEmpty())
    }

    @Test
    fun `quote validation rejects bad price and dates`() = runBlocking<Unit> {
        assertTrue(validDraft().copy(price = "0").validate(today).containsKey(FormKeys.PRICE))
        assertTrue(validDraft().copy(price = "-5").validate(today).containsKey(FormKeys.PRICE))
        assertTrue(validDraft().copy(price = "abc").validate(today).containsKey(FormKeys.PRICE))
        assertTrue(validDraft().copy(price = "99999999999999999999").validate(today).containsKey(FormKeys.PRICE))
        assertTrue(validDraft().copy(validUntil = today.minusDays(1)).validate(today).containsKey(FormKeys.VALID_UNTIL))
        assertTrue(validDraft().copy(validUntil = today.plusDays(365)).validate(today).containsKey(FormKeys.VALID_UNTIL))
        assertTrue(validDraft().copy(included = "  \n ").validate(today).containsKey(FormKeys.INCLUDED))
    }

    @Test
    fun `sending a quote moves a new enquiry to quote sent and can be revised`() = runBlocking<Unit> {
        val repo = enquiryRepo()
        val enquiry = repo.allEnquiries.value.first { it.partnerId == partner.id && it.status == EnquiryStatus.NEW }

        assertEquals(EnquiryActionResult.DONE, repo.sendQuote(partner, enquiry.id, validDraft().toQuote(today)))
        val sent = repo.enquiry(partner, enquiry.id)!!
        assertEquals(EnquiryStatus.QUOTE_SENT, sent.status)
        assertEquals(4500L, sent.quote?.price)

        val revised = validDraft().copy(price = "5000").toQuote(today)
        assertEquals(EnquiryActionResult.DONE, repo.sendQuote(partner, enquiry.id, revised))
        assertEquals(5000L, repo.enquiry(partner, enquiry.id)!!.quote?.price)
    }

    @Test
    fun `withdrawing returns the enquiry to new and a second withdraw is rejected`() = runBlocking<Unit> {
        val repo = enquiryRepo()
        val sent = repo.allEnquiries.value.first { it.partnerId == partner.id && it.status == EnquiryStatus.QUOTE_SENT }

        assertEquals(EnquiryActionResult.DONE, repo.withdrawQuote(partner, sent.id))
        assertEquals(EnquiryStatus.NEW, repo.enquiry(partner, sent.id)!!.status)
        assertNull(repo.enquiry(partner, sent.id)!!.quote)
        assertEquals(EnquiryActionResult.INVALID_STATE, repo.withdrawQuote(partner, sent.id))
    }

    @Test
    fun `declined and accepted enquiries cannot be quoted again`() = runBlocking<Unit> {
        val repo = enquiryRepo()
        val enquiry = repo.allEnquiries.value.first { it.partnerId == partner.id && it.status == EnquiryStatus.NEW }

        assertEquals(EnquiryActionResult.DONE, repo.decline(partner, enquiry.id))
        assertEquals(EnquiryActionResult.INVALID_STATE, repo.decline(partner, enquiry.id))
        assertEquals(EnquiryActionResult.INVALID_STATE, repo.sendQuote(partner, enquiry.id, validDraft().toQuote(today)))

        val accepted = repo.allEnquiries.value.first { it.partnerId == partner.id && it.status == EnquiryStatus.ACCEPTED }
        assertEquals(EnquiryActionResult.INVALID_STATE, repo.withdrawQuote(partner, accepted.id))
        assertNotNull(accepted.bookingId)
    }

    @Test
    fun `enquiry actions are refused for signed out users and other partners`() = runBlocking<Unit> {
        val repo = enquiryRepo()
        val quote = validDraft().toQuote(today)
        assertEquals(EnquiryActionResult.NOT_AVAILABLE, repo.sendQuote(null, "enq-2001", quote))
        assertEquals(EnquiryActionResult.NOT_AVAILABLE, repo.decline(partner, "enq-9999"))
        assertEquals(EnquiryActionResult.NOT_AVAILABLE, repo.decline(partner, "missing"))
    }
}
