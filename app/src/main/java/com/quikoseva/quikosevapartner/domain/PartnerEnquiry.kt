package com.quikoseva.quikosevapartner.domain

import java.time.LocalDate

/**
 * Status of a customer's quotation request from this partner's point of view. Mirrors the customer app's request
 * lifecycle (open, quotes received, accepted, closed) for the one partner.
 */
enum class EnquiryStatus(val label: String) {
    NEW("New"),
    QUOTE_SENT("Quote sent"),
    ACCEPTED("Accepted"),
    DECLINED("Declined"),
    CLOSED("Closed"),
}

/** The partner's price offer for an enquiry, as the customer sees it. */
data class SentQuote(
    val price: Long,
    val included: List<String>,
    val excluded: List<String>,
    val durationLabel: String,
    val validUntil: LocalDate,
    val sentOn: LocalDate,
)

/**
 * A customer's request for a custom quotation. Customers share only a coarse [area] until they accept a quote, so
 * there is deliberately no street address or phone number here.
 */
data class PartnerEnquiry(
    val id: String,
    val partnerId: String,
    val customerName: String,
    val customerEmail: String,
    val title: String,
    val categoryName: String,
    val serviceName: String,
    val description: String,
    val minBudget: Long,
    val maxBudget: Long,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val area: String,
    val quantity: Int,
    val attachments: List<String> = emptyList(),
    val status: EnquiryStatus,
    val createdAt: LocalDate,
    val quote: SentQuote? = null,
    /** Set once the customer accepts the quote and a booking is created. */
    val bookingId: String? = null,
    val eventName: String? = null,
) {
    val canQuote: Boolean get() = status == EnquiryStatus.NEW || status == EnquiryStatus.QUOTE_SENT
    val canDecline: Boolean get() = status == EnquiryStatus.NEW || status == EnquiryStatus.QUOTE_SENT
    val canWithdraw: Boolean get() = status == EnquiryStatus.QUOTE_SENT

    fun isQuoteExpired(today: LocalDate = LocalDate.now()): Boolean =
        status == EnquiryStatus.QUOTE_SENT && quote?.validUntil?.isBefore(today) == true
}

enum class EnquiryActionResult {
    DONE,
    NOT_AVAILABLE,
    INVALID_STATE,
}

/** Outcome of sending a quote from the form. */
sealed interface QuoteResult {
    data object Sent : QuoteResult
    data class Invalid(val errors: Map<String, String>) : QuoteResult

    /** The enquiry no longer exists or is not addressed to this partner. */
    data object Unavailable : QuoteResult

    /** The customer already responded, so the quote can no longer be changed. */
    data object NotOpen : QuoteResult
}

object PartnerEnquiryAccessPolicy {
    fun visibleEnquiries(principal: PartnerPrincipal?, enquiries: List<PartnerEnquiry>): List<PartnerEnquiry> {
        if (principal?.role != PartnerRole.PARTNER) return emptyList()
        return enquiries.filter { it.partnerId == principal.id }
    }

    fun canView(principal: PartnerPrincipal?, enquiry: PartnerEnquiry): Boolean =
        principal?.role == PartnerRole.PARTNER && enquiry.partnerId == principal.id
}

object QuoteLimits {
    const val DURATION_MAX = 30
    const val LIST_MAX = 600
    const val MAX_VALIDITY_DAYS = 90L
    const val DEFAULT_VALIDITY_DAYS = 7L
}

/** Form state for sending or editing a quote. */
data class QuoteDraft(
    val price: String = "",
    val durationLabel: String = "",
    val validUntil: LocalDate? = null,
    /** One item per line. */
    val included: String = "",
    /** One item per line. */
    val excluded: String = "",
) : java.io.Serializable {
    fun validate(today: LocalDate = LocalDate.now()): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        val amount = price.trim().toLongOrNull()
        if (amount == null || amount <= 0 || amount > CatalogLimits.MAX_PRICE) {
            errors[FormKeys.PRICE] = "Enter a price greater than zero."
        }
        val duration = durationLabel.trim()
        when {
            duration.isEmpty() -> errors[FormKeys.DURATION] = "Enter how long the work will take."
            duration.length > QuoteLimits.DURATION_MAX ->
                errors[FormKeys.DURATION] = "Use at most ${QuoteLimits.DURATION_MAX} characters."
        }
        val until = validUntil
        when {
            until == null -> errors[FormKeys.VALID_UNTIL] = "Choose how long this quote stays valid."
            until.isBefore(today) -> errors[FormKeys.VALID_UNTIL] = "The quote cannot already be expired."
            until.isAfter(today.plusDays(QuoteLimits.MAX_VALIDITY_DAYS)) ->
                errors[FormKeys.VALID_UNTIL] = "Choose a date within ${QuoteLimits.MAX_VALIDITY_DAYS} days."
        }
        if (ServiceDraft.lines(included).isEmpty()) errors[FormKeys.INCLUDED] = "List at least one thing the price includes."
        return errors
    }

    /** Call only after [validate] returned no errors. */
    fun toQuote(today: LocalDate = LocalDate.now()) = SentQuote(
        price = price.trim().toLong(),
        included = ServiceDraft.lines(included),
        excluded = ServiceDraft.lines(excluded),
        durationLabel = durationLabel.trim(),
        validUntil = requireNotNull(validUntil) { "validUntil is checked by validate()" },
        sentOn = today,
    )

    companion object {
        fun from(quote: SentQuote) = QuoteDraft(
            price = quote.price.toString(),
            durationLabel = quote.durationLabel,
            validUntil = quote.validUntil,
            included = quote.included.joinToString("\n"),
            excluded = quote.excluded.joinToString("\n"),
        )

        fun suggested(today: LocalDate = LocalDate.now()) =
            QuoteDraft(validUntil = today.plusDays(QuoteLimits.DEFAULT_VALIDITY_DAYS))
    }
}
