package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import kotlinx.coroutines.flow.StateFlow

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
