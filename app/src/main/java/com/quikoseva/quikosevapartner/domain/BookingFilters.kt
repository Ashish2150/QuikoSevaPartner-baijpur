package com.quikoseva.quikosevapartner.domain

/** The three groups the Bookings tab splits work into. */
enum class BookingTab(val label: String) {
    REQUESTS("Requests"),
    ACTIVE("Active"),
    HISTORY("History");

    fun matches(status: BookingStatus): Boolean = when (this) {
        REQUESTS -> status.isNew
        ACTIVE -> status.isActive
        HISTORY -> status.isClosed
    }

    /** Newest requests first, work in visit order (soonest first), history with the most recent visit first. */
    fun sort(bookings: List<PartnerBooking>): List<PartnerBooking> = when (this) {
        REQUESTS -> bookings.sortedByDescending { it.createdAt }
        ACTIVE -> bookings.sortedWith(compareBy<PartnerBooking> { it.visitDate }.thenBy { TimeSlots.hour24(it.slot) })
        HISTORY -> bookings.sortedByDescending { it.visitDate }
    }
}

/** Optional narrowing by where the booking came from. A null kind means "all". */
object BookingListFilter {
    fun apply(bookings: List<PartnerBooking>, tab: BookingTab, kind: BookingKind?): List<PartnerBooking> =
        tab.sort(bookings.filter { tab.matches(it.status) && (kind == null || it.kind == kind) })

    fun count(bookings: List<PartnerBooking>, tab: BookingTab): Int = bookings.count { tab.matches(it.status) }
}

/** Groups enquiries for the Enquiries tab. */
enum class EnquiryTab(val label: String) {
    NEW("New"),
    QUOTED("Quoted"),
    CLOSED("Closed");

    fun matches(status: EnquiryStatus): Boolean = when (this) {
        NEW -> status == EnquiryStatus.NEW
        QUOTED -> status == EnquiryStatus.QUOTE_SENT
        CLOSED -> status == EnquiryStatus.ACCEPTED || status == EnquiryStatus.DECLINED || status == EnquiryStatus.CLOSED
    }

    fun sort(enquiries: List<PartnerEnquiry>): List<PartnerEnquiry> = enquiries.sortedByDescending { it.createdAt }
}

object EnquiryListFilter {
    fun apply(enquiries: List<PartnerEnquiry>, tab: EnquiryTab): List<PartnerEnquiry> =
        tab.sort(enquiries.filter { tab.matches(it.status) })

    fun count(enquiries: List<PartnerEnquiry>, tab: EnquiryTab): Int = enquiries.count { tab.matches(it.status) }
}
