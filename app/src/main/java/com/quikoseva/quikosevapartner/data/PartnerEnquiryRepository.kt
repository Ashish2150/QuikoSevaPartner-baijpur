package com.quikoseva.quikosevapartner.data

import android.util.Log
import com.quikoseva.quikosevapartner.data.mock.PartnerMockData
import com.quikoseva.quikosevapartner.domain.EnquiryActionResult
import com.quikoseva.quikosevapartner.domain.EnquiryStatus
import com.quikoseva.quikosevapartner.domain.PartnerEnquiry
import com.quikoseva.quikosevapartner.domain.PartnerEnquiryAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.PartnerRole
import com.quikoseva.quikosevapartner.domain.SentQuote
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import javax.inject.Singleton

/** Customer quotation requests addressed to the signed-in partner, and the partner's replies to them. */
interface PartnerEnquiryRepository {
    val allEnquiries: StateFlow<List<PartnerEnquiry>>
    fun enquiry(principal: PartnerPrincipal?, id: String): PartnerEnquiry?

    /** Sends a quote, or replaces the one already sent while the customer has not responded. */
    fun sendQuote(principal: PartnerPrincipal?, id: String, quote: SentQuote): EnquiryActionResult

    /** Takes back a quote the customer has not accepted yet; the enquiry becomes new again. */
    fun withdrawQuote(principal: PartnerPrincipal?, id: String): EnquiryActionResult

    fun decline(principal: PartnerPrincipal?, id: String): EnquiryActionResult
}

class InMemoryPartnerEnquiryRepository(
    initial: List<PartnerEnquiry> = emptyList(),
    private val today: () -> LocalDate = { LocalDate.now() },
) : PartnerEnquiryRepository {
    private val mutable = MutableStateFlow(initial)
    override val allEnquiries: StateFlow<List<PartnerEnquiry>> = mutable.asStateFlow()

    override fun enquiry(principal: PartnerPrincipal?, id: String): PartnerEnquiry? =
        mutable.value.firstOrNull { it.id == id && PartnerEnquiryAccessPolicy.canView(principal, it) }

    @Synchronized
    override fun sendQuote(principal: PartnerPrincipal?, id: String, quote: SentQuote): EnquiryActionResult =
        change(principal, id, { it.canQuote }) {
            it.copy(status = EnquiryStatus.QUOTE_SENT, quote = quote.copy(sentOn = today()))
        }

    @Synchronized
    override fun withdrawQuote(principal: PartnerPrincipal?, id: String): EnquiryActionResult =
        change(principal, id, { it.canWithdraw }) { it.copy(status = EnquiryStatus.NEW, quote = null) }

    @Synchronized
    override fun decline(principal: PartnerPrincipal?, id: String): EnquiryActionResult =
        change(principal, id, { it.canDecline }) { it.copy(status = EnquiryStatus.DECLINED) }

    private fun change(
        principal: PartnerPrincipal?,
        id: String,
        allowed: (PartnerEnquiry) -> Boolean,
        transform: (PartnerEnquiry) -> PartnerEnquiry,
    ): EnquiryActionResult {
        if (principal?.role != PartnerRole.PARTNER) return EnquiryActionResult.NOT_AVAILABLE
        val current = enquiry(principal, id) ?: return EnquiryActionResult.NOT_AVAILABLE
        if (!allowed(current)) {
            Log.w(TAG, "Enquiry $id cannot change from ${current.status}")
            return EnquiryActionResult.INVALID_STATE
        }
        mutable.value = mutable.value.map { if (it.id == id) transform(it) else it }
        return EnquiryActionResult.DONE
    }

    private companion object {
        const val TAG = "PartnerEnquiries"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object PartnerEnquiryModule {
    @Provides
    @Singleton
    fun providePartnerEnquiryRepository(): PartnerEnquiryRepository =
        InMemoryPartnerEnquiryRepository(PartnerMockData.enquiries())
}
