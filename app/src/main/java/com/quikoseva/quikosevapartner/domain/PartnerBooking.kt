package com.quikoseva.quikosevapartner.domain

import java.time.LocalDate
import java.time.LocalDateTime

enum class PartnerRole {
    PARTNER,
    CUSTOMER,
}

/** The authenticated identity that every booking lookup is authorised against. */
data class PartnerPrincipal(
    val id: String,
    val role: PartnerRole,
)

/**
 * Where a booking came from in the customer app. Free visits are inspection requests with no charge; quotation
 * jobs are created when a customer accepts a quote the partner sent; service bookings are direct bookings.
 */
enum class BookingKind(val label: String) {
    FREE_VISIT("Free visit"),
    SERVICE("Service booking"),
    QUOTATION("Quotation job"),
}

/** One entry of a booking's status history. */
data class StatusEvent(
    val status: BookingStatus,
    val at: LocalDateTime,
    val note: String = "",
)

data class PartnerBooking(
    val id: String,
    val assignedPartnerId: String,
    val customerName: String,
    val customerEmail: String,
    val serviceName: String,
    val status: BookingStatus,
    val visitDate: LocalDate,
    val timeWindow: String,
    val address: String,
    val visitNote: String,
    /** Customer-facing booking number. */
    val reference: String = id,
    val kind: BookingKind = BookingKind.SERVICE,
    /** Only shown to the partner once the booking is accepted. */
    val customerPhone: String = "",
    val categoryName: String = "",
    /** Agreed or listed amount, for information only. Null for free visits. */
    val amount: Long? = null,
    /** Code the customer reads out to start the work. Null when the booking does not use one. */
    val startOtp: String? = null,
    val attachments: List<String> = emptyList(),
    val history: List<StatusEvent> = emptyList(),
    val createdAt: LocalDateTime = LocalDateTime.now(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val pinCode: String = "",
) {
    /** Start time of the booked slot (for example "10:00 AM"), or blank for day- or agreement-based bookings. */
    val slot: String
        get() = timeWindow.substringBefore(" - ").trim().takeIf { it in TimeSlots.all }.orEmpty()

    /** Phone numbers are released only while the booking is being carried out. */
    val canContactCustomer: Boolean get() = status.isActive && customerPhone.isNotBlank()

    /** Reason given when the partner rejected or cancelled, if any. */
    val closingNote: String
        get() = history.lastOrNull { it.status == BookingStatus.REJECTED || it.status == BookingStatus.CANCELLED }
            ?.note.orEmpty()
}

/** Mirrors the booking status graph of the customer app. */
enum class BookingStatus(val label: String) {
    REQUESTED("Requested"),
    AWAITING_CONFIRMATION("Awaiting Confirmation"),
    CONFIRMED("Confirmed"),
    ON_THE_WAY("On the Way"),
    ARRIVED("Arrived"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled"),
    REJECTED("Rejected");

    val isClosed: Boolean get() = this == COMPLETED || this == CANCELLED || this == REJECTED

    /** Waiting for the partner to respond. */
    val isNew: Boolean get() = this == REQUESTED || this == AWAITING_CONFIRMATION

    /** Accepted and not finished yet. */
    val isActive: Boolean
        get() = this == CONFIRMED || this == ON_THE_WAY || this == ARRIVED || this == IN_PROGRESS
}

enum class StatusUpdateResult {
    UPDATED,
    NOT_AVAILABLE,
    INVALID_TRANSITION,
    INVALID_OTP,

    /** The booking is already in the requested status, typically a repeated tap. */
    ALREADY_APPLIED,

    /** The server could not be reached or refused the change; nothing changed and the reason was shown to the partner. */
    FAILED,
}

/** A status change the partner can make from the current status. */
data class BookingAction(
    val target: BookingStatus,
    val label: String,
    val destructive: Boolean = false,
    /** The partner must choose a reason (reject and cancel). */
    val needsReason: Boolean = false,
    val confirmTitle: String,
    val confirmMessage: String,
    val successMessage: String,
)

object BookingStatusRules {
    private val transitions = mapOf(
        BookingStatus.REQUESTED to setOf(
            BookingStatus.AWAITING_CONFIRMATION,
            BookingStatus.CANCELLED,
        ),
        BookingStatus.AWAITING_CONFIRMATION to setOf(
            BookingStatus.CONFIRMED,
            BookingStatus.REJECTED,
            BookingStatus.CANCELLED,
        ),
        BookingStatus.CONFIRMED to setOf(
            BookingStatus.ON_THE_WAY,
            BookingStatus.CANCELLED,
        ),
        BookingStatus.ON_THE_WAY to setOf(
            BookingStatus.ARRIVED,
            BookingStatus.CANCELLED,
        ),
        BookingStatus.ARRIVED to setOf(BookingStatus.IN_PROGRESS),
        BookingStatus.IN_PROGRESS to setOf(BookingStatus.COMPLETED),
    )

    fun allowedNextStatuses(status: BookingStatus): Set<BookingStatus> =
        transitions[status].orEmpty()

    fun canTransition(from: BookingStatus, to: BookingStatus): Boolean =
        to in allowedNextStatuses(from)

    /**
     * The buttons the partner sees for a booking in [status]: the forward step first, then the way out. While a
     * request awaits confirmation the partner rejects instead of cancelling, so only one of the two is offered.
     */
    fun partnerActions(status: BookingStatus): List<BookingAction> = when (status) {
        BookingStatus.REQUESTED -> listOf(
            forward(BookingStatus.AWAITING_CONFIRMATION, "Start review", "Start reviewing this request?",
                "The customer will see that you are looking at their request.", "Request is now under review."),
            exit(BookingStatus.CANCELLED, "Cancel booking"),
        )
        BookingStatus.AWAITING_CONFIRMATION -> listOf(
            forward(BookingStatus.CONFIRMED, "Accept request", "Accept this request?",
                "The customer will be told that you have confirmed the visit.", "Request accepted."),
            exit(BookingStatus.REJECTED, "Reject request"),
        )
        BookingStatus.CONFIRMED -> listOf(
            forward(BookingStatus.ON_THE_WAY, "Start travelling", "Start travelling?",
                "The customer will see that you are on the way.", "Marked as on the way."),
            exit(BookingStatus.CANCELLED, "Cancel booking"),
        )
        BookingStatus.ON_THE_WAY -> listOf(
            forward(BookingStatus.ARRIVED, "I have arrived", "Mark as arrived?",
                "The customer will see that you have reached the address.", "Marked as arrived."),
            exit(BookingStatus.CANCELLED, "Cancel booking"),
        )
        BookingStatus.ARRIVED -> listOf(
            forward(BookingStatus.IN_PROGRESS, "Start service", "Start the service?",
                "The customer will see that the work has started.", "Service started."),
        )
        BookingStatus.IN_PROGRESS -> listOf(
            forward(BookingStatus.COMPLETED, "Mark as completed", "Mark as completed?",
                "This closes the booking. It cannot be changed afterwards.", "Booking completed."),
        )
        BookingStatus.COMPLETED, BookingStatus.CANCELLED, BookingStatus.REJECTED -> emptyList()
    }

    private fun forward(
        target: BookingStatus,
        label: String,
        title: String,
        message: String,
        success: String,
    ) = BookingAction(target, label, confirmTitle = title, confirmMessage = message, successMessage = success)

    private fun exit(target: BookingStatus, label: String) = BookingAction(
        target = target,
        label = label,
        destructive = true,
        needsReason = true,
        confirmTitle = if (target == BookingStatus.REJECTED) "Reject this request?" else "Cancel this booking?",
        confirmMessage = "The customer will be told. Choose a reason so they know what happened.",
        successMessage = if (target == BookingStatus.REJECTED) "Request rejected." else "Booking cancelled.",
    )

    /** Reasons offered when the partner rejects or cancels. */
    val closeReasons: List<String> = listOf(
        "Not available at that time",
        "Outside my service area",
        "Cannot handle this kind of work",
        "Could not reach the customer",
        "Other",
    )
}

enum class PartnerThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

object PartnerBookingAccessPolicy {
    fun visibleBookings(principal: PartnerPrincipal?, bookings: List<PartnerBooking>): List<PartnerBooking> {
        if (principal?.role != PartnerRole.PARTNER) return emptyList()
        return bookings.filter { it.assignedPartnerId == principal.id }
    }

    fun canView(principal: PartnerPrincipal?, booking: PartnerBooking): Boolean =
        principal?.role == PartnerRole.PARTNER && booking.assignedPartnerId == principal.id
}
