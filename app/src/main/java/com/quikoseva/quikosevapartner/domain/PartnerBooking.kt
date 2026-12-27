package com.quikoseva.quikosevapartner.domain

import java.time.LocalDate

enum class DemoRole {
    PARTNER,
    CUSTOMER,
}

data class DemoPrincipal(
    val id: String,
    val role: DemoRole,
)

data class PartnerBooking(
    val id: String,
    val assignedPartnerId: String,
    val customerName: String,
    val serviceName: String,
    val status: DemoBookingStatus,
    val visitDate: LocalDate,
    val timeWindow: String,
    val address: String,
    val visitNote: String,
)

enum class DemoBookingStatus(val label: String) {
    REQUESTED("Requested"),
    AWAITING_CONFIRMATION("Awaiting Confirmation"),
    CONFIRMED("Confirmed"),
    ON_THE_WAY("On the Way"),
    ARRIVED("Arrived"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    REJECTED("Rejected"),
}

enum class DemoStatusUpdateResult {
    UPDATED,
    NOT_AVAILABLE,
    INVALID_TRANSITION,
}

object DemoBookingStatusRules {
    private val transitions = mapOf(
        DemoBookingStatus.REQUESTED to setOf(
            DemoBookingStatus.AWAITING_CONFIRMATION,
            DemoBookingStatus.CANCELLED,
        ),
        DemoBookingStatus.AWAITING_CONFIRMATION to setOf(
            DemoBookingStatus.CONFIRMED,
            DemoBookingStatus.REJECTED,
            DemoBookingStatus.CANCELLED,
        ),
        DemoBookingStatus.CONFIRMED to setOf(
            DemoBookingStatus.ON_THE_WAY,
            DemoBookingStatus.CANCELLED,
        ),
        DemoBookingStatus.ON_THE_WAY to setOf(
            DemoBookingStatus.ARRIVED,
            DemoBookingStatus.CANCELLED,
        ),
        DemoBookingStatus.ARRIVED to setOf(DemoBookingStatus.IN_PROGRESS),
        DemoBookingStatus.IN_PROGRESS to setOf(
            DemoBookingStatus.COMPLETED,
        ),
    )

    fun allowedNextStatuses(status: DemoBookingStatus): Set<DemoBookingStatus> =
        transitions[status].orEmpty()

    fun canTransition(from: DemoBookingStatus, to: DemoBookingStatus): Boolean =
        to in allowedNextStatuses(from)
}

enum class PartnerThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

object PartnerBookingAccessPolicy {
    fun visibleBookings(principal: DemoPrincipal?, bookings: List<PartnerBooking>): List<PartnerBooking> {
        if (principal?.role != DemoRole.PARTNER) return emptyList()
        return bookings.filter { it.assignedPartnerId == principal.id }
    }

    fun canView(principal: DemoPrincipal?, booking: PartnerBooking): Boolean =
        principal?.role == DemoRole.PARTNER && booking.assignedPartnerId == principal.id
}
