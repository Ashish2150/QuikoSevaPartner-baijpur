package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.DemoPrincipal
import com.quikoseva.quikosevapartner.domain.DemoRole
import com.quikoseva.quikosevapartner.domain.DemoBookingStatus
import com.quikoseva.quikosevapartner.domain.DemoBookingStatusRules
import com.quikoseva.quikosevapartner.domain.DemoStatusUpdateResult
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerBookingAccessPolicy
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

interface PartnerBookingRepository {
    val allBookings: StateFlow<List<PartnerBooking>>
    fun assignedBookings(principal: DemoPrincipal?): List<PartnerBooking>
    fun assignedBooking(principal: DemoPrincipal?, bookingId: String): PartnerBooking?
    fun changeStatus(
        principal: DemoPrincipal?,
        bookingId: String,
        nextStatus: DemoBookingStatus,
    ): DemoStatusUpdateResult
}

@Singleton
class FixturePartnerBookingRepository @Inject constructor() : PartnerBookingRepository {
    private val mutableBookings = MutableStateFlow(createFixtures())
    override val allBookings: StateFlow<List<PartnerBooking>> = mutableBookings.asStateFlow()

    override fun assignedBookings(principal: DemoPrincipal?): List<PartnerBooking> =
        PartnerBookingAccessPolicy.visibleBookings(principal, mutableBookings.value)

    override fun assignedBooking(principal: DemoPrincipal?, bookingId: String): PartnerBooking? =
        mutableBookings.value.firstOrNull {
            it.id == bookingId && PartnerBookingAccessPolicy.canView(principal, it)
        }

    @Synchronized
    override fun changeStatus(
        principal: DemoPrincipal?,
        bookingId: String,
        nextStatus: DemoBookingStatus,
    ): DemoStatusUpdateResult {
        if (principal?.role != DemoRole.PARTNER) return DemoStatusUpdateResult.NOT_AVAILABLE
        val current = assignedBooking(principal, bookingId) ?: return DemoStatusUpdateResult.NOT_AVAILABLE
        if (!DemoBookingStatusRules.canTransition(current.status, nextStatus)) {
            return DemoStatusUpdateResult.INVALID_TRANSITION
        }
        mutableBookings.value = mutableBookings.value.map { booking ->
            if (booking.id == bookingId) booking.copy(status = nextStatus) else booking
        }
        return DemoStatusUpdateResult.UPDATED
    }

    private fun createFixtures(): List<PartnerBooking> = listOf(
        fixture("demo-visit-1001", "Electrician", DemoBookingStatus.AWAITING_CONFIRMATION, 1, "10:00 AM – 12:00 PM"),
        fixture("demo-visit-1002", "Plumbing", DemoBookingStatus.CONFIRMED, 2, "02:00 PM – 04:00 PM"),
        fixture("demo-visit-1003", "Air conditioning", DemoBookingStatus.IN_PROGRESS, 0, "04:00 PM – 06:00 PM"),
        fixture("demo-visit-1004", "Home repair", DemoBookingStatus.REQUESTED, 4, "09:00 AM – 11:00 AM"),
        fixture("demo-visit-1005", "Appliance repair", DemoBookingStatus.ON_THE_WAY, 0, "08:00 AM – 10:00 AM"),
        fixture("demo-visit-1006", "Electrical inspection", DemoBookingStatus.ARRIVED, 0, "11:00 AM – 01:00 PM"),
        fixture("demo-visit-1007", "Water purifier", DemoBookingStatus.IN_PROGRESS, 0, "01:00 PM – 03:00 PM"),
        fixture("demo-visit-1008", "Carpentry", DemoBookingStatus.COMPLETED, -1, "03:00 PM – 05:00 PM"),
        fixture("demo-visit-1009", "Cleaning", DemoBookingStatus.CANCELLED, -2, "10:00 AM – 12:00 PM"),
        fixture("demo-visit-1010", "Painting", DemoBookingStatus.REJECTED, -3, "02:00 PM – 04:00 PM"),
        fixture(
            id = "demo-visit-other-partner",
            service = "Painting",
            status = DemoBookingStatus.REQUESTED,
            dayOffset = 3,
            time = "11:00 AM – 01:00 PM",
            assignedPartnerId = "partner-demo-other",
            customer = "Sample customer not assigned here",
            address = "Sample address · Demo only",
            note = "This fixture must not appear in another partner's inbox.",
        ),
    )

    private fun fixture(
        id: String,
        service: String,
        status: DemoBookingStatus,
        dayOffset: Long,
        time: String,
        assignedPartnerId: String = DemoPartnerFixtures.PARTNER_ID,
        customer: String = "Sample customer ${id.takeLast(1)}",
        address: String = "Sample address · Demo area",
        note: String = "Sample visit notes for demo purposes.",
    ) = PartnerBooking(
        id = id,
        assignedPartnerId = assignedPartnerId,
        customerName = customer,
        serviceName = "Free home visit · $service",
        status = status,
        visitDate = LocalDate.now().plusDays(dayOffset),
        timeWindow = time,
        address = address,
        visitNote = note,
    )
}

object DemoPartnerFixtures {
    const val PARTNER_ID = "partner-demo-001"
    val principal = DemoPrincipal(PARTNER_ID, DemoRole.PARTNER)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PartnerRepositoryModule {
    @Binds
    @Singleton
    abstract fun bindPartnerBookingRepository(
        repository: FixturePartnerBookingRepository,
    ): PartnerBookingRepository
}
