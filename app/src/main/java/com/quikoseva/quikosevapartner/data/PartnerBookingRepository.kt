package com.quikoseva.quikosevapartner.data

import android.util.Log
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.BookingStatusRules
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerBookingAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.PartnerRole
import com.quikoseva.quikosevapartner.domain.StatusEvent
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime

interface PartnerBookingRepository {
    val allBookings: StateFlow<List<PartnerBooking>>
    fun assignedBookings(principal: PartnerPrincipal?): List<PartnerBooking>
    fun assignedBooking(principal: PartnerPrincipal?, bookingId: String): PartnerBooking?

    /**
     * Moves a booking to [nextStatus] if the status graph allows it. [note] is recorded in the history (the reason
     * for a rejection or cancellation). [otp] must match the booking's start code when the work is started.
     */
    suspend fun changeStatus(
        principal: PartnerPrincipal?,
        bookingId: String,
        nextStatus: BookingStatus,
        note: String = "",
        otp: String? = null,
    ): StatusUpdateResult

    /** Reloads the bookings for [principal] from their source of truth. Failures are thrown as `AppException`. */
    suspend fun refresh(principal: PartnerPrincipal?) {}

    /** Forgets everything held for the signed-in partner (sign-out). */
    fun clear() {}
}

/** Holds bookings in memory. Used by unit tests; the app is bound to `RemotePartnerBookingRepository`. */
class InMemoryPartnerBookingRepository(
    initialBookings: List<PartnerBooking> = emptyList(),
    private val clock: () -> LocalDateTime = { LocalDateTime.now() },
) : PartnerBookingRepository {
    private val mutableBookings = MutableStateFlow(initialBookings)
    override val allBookings: StateFlow<List<PartnerBooking>> = mutableBookings.asStateFlow()

    override fun assignedBookings(principal: PartnerPrincipal?): List<PartnerBooking> =
        PartnerBookingAccessPolicy.visibleBookings(principal, mutableBookings.value)

    override fun assignedBooking(principal: PartnerPrincipal?, bookingId: String): PartnerBooking? =
        mutableBookings.value.firstOrNull {
            it.id == bookingId && PartnerBookingAccessPolicy.canView(principal, it)
        }

    override suspend fun changeStatus(
        principal: PartnerPrincipal?,
        bookingId: String,
        nextStatus: BookingStatus,
        note: String,
        otp: String?,
    ): StatusUpdateResult {
        if (principal?.role != PartnerRole.PARTNER) return StatusUpdateResult.NOT_AVAILABLE
        val current = assignedBooking(principal, bookingId) ?: return StatusUpdateResult.NOT_AVAILABLE
        if (current.status == nextStatus) return StatusUpdateResult.ALREADY_APPLIED
        if (!BookingStatusRules.canTransition(current.status, nextStatus)) {
            Log.w(TAG, "Rejected transition ${current.status} -> $nextStatus for booking $bookingId")
            return StatusUpdateResult.INVALID_TRANSITION
        }
        val expectedOtp = current.startOtp
        if (nextStatus == BookingStatus.IN_PROGRESS && expectedOtp != null && otp?.trim() != expectedOtp) {
            return StatusUpdateResult.INVALID_OTP
        }
        val event = StatusEvent(nextStatus, clock(), note.trim())
        mutableBookings.value = mutableBookings.value.map { booking ->
            if (booking.id == bookingId) booking.copy(status = nextStatus, history = booking.history + event) else booking
        }
        return StatusUpdateResult.UPDATED
    }

    private companion object {
        const val TAG = "PartnerBookings"
    }
}
