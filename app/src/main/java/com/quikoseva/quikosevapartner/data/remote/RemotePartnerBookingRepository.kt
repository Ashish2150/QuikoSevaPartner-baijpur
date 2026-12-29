package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.data.PartnerBookingRepository
import com.quikoseva.quikosevapartner.data.remote.dto.PartnerBookingDto
import com.quikoseva.quikosevapartner.data.remote.dto.RejectRequest
import com.quikoseva.quikosevapartner.data.remote.dto.StatusRequest
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerBookingAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.PartnerRole
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bookings served by the QuikoSeva backend. The server is the only authority: it decides which requests are
 * offered to this partner, who wins a contested request, which status changes are valid, and when the customer's
 * phone number and full address are released. This class never changes a booking locally; it stores the booking
 * the server returned.
 */
@Singleton
class RemotePartnerBookingRepository @Inject constructor(
    private val api: PartnerApi,
) : PartnerBookingRepository {
    private val state = MutableStateFlow<List<PartnerBooking>>(emptyList())
    override val allBookings: StateFlow<List<PartnerBooking>> = state.asStateFlow()

    private val refreshLock = Mutex()
    @Volatile private var generation = 0
    private val zone: ZoneId get() = ZoneId.systemDefault()

    override fun assignedBookings(principal: PartnerPrincipal?): List<PartnerBooking> =
        PartnerBookingAccessPolicy.visibleBookings(principal, state.value)

    override fun assignedBooking(principal: PartnerPrincipal?, bookingId: String): PartnerBooking? =
        state.value.firstOrNull { it.id == bookingId && PartnerBookingAccessPolicy.canView(principal, it) }

    override suspend fun refresh(principal: PartnerPrincipal?) {
        if (principal?.role != PartnerRole.PARTNER) {
            clear()
            return
        }
        refreshLock.withLock {
            val gen = generation
            val all = mutableListOf<PartnerBookingDto>()
            var page = 0
            do {
                val result = request(retries = 1) { api.bookings(page = page, pageSize = PAGE_SIZE) }
                all += result.items
                page++
            } while (result.hasMore && page < MAX_PAGES)
            // The partner signed out (or another one signed in) while this was loading: drop the result.
            if (gen == generation) state.value = all.map { it.toDomain(principal.id, zone) }
        }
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
        val updated = try {
            when (nextStatus) {
                BookingStatus.CONFIRMED -> api.accept(bookingId)
                BookingStatus.REJECTED -> api.reject(bookingId, RejectRequest(note.trim()))
                else -> api.changeStatus(bookingId, StatusRequest(nextStatus.name, note.trim()))
            }
        } catch (e: HttpException) {
            val error = e.toApiError()
            when {
                // Somebody else took the request, it was cancelled, or it is no longer yours.
                error.status == 404 || error.code == "BOOKING_ALREADY_TAKEN" -> {
                    reloadQuietly(principal)
                    return StatusUpdateResult.NOT_AVAILABLE
                }
                error.code == "INVALID_TRANSITION" -> {
                    reloadQuietly(principal)
                    return StatusUpdateResult.INVALID_TRANSITION
                }
            }
            throw e.toAppException()
        } catch (e: java.io.IOException) {
            throw AppException.NoInternet("Could not confirm the booking update. Refresh bookings before trying again.")
        }
        replace(updated.toDomain(principal.id, zone))
        return StatusUpdateResult.UPDATED
    }

    override fun clear() {
        generation++
        state.value = emptyList()
    }

    private fun replace(booking: PartnerBooking) {
        state.value = if (state.value.any { it.id == booking.id }) {
            state.value.map { if (it.id == booking.id) booking else it }
        } else {
            state.value + booking
        }
    }

    private suspend fun reloadQuietly(principal: PartnerPrincipal) {
        runCatching { refresh(principal) }
    }

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 10
    }
}
