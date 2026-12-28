package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.BlockResult
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.BookingStatusRules
import com.quikoseva.quikosevapartner.domain.CategoryDeleteResult
import com.quikoseva.quikosevapartner.domain.EmailRules
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerBookingAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerPrincipal
import com.quikoseva.quikosevapartner.domain.PartnerRole
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import com.quikoseva.quikosevapartner.domain.ServiceRadius
import com.quikoseva.quikosevapartner.domain.StatusEvent
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class InMemoryPartnerBookingRepository(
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
}

internal class InMemoryPartnerCatalogRepository(
    initialCategories: List<ServiceCategory> = emptyList(),
    initialServices: List<PartnerService> = emptyList(),
) : PartnerCatalogRepository {
    private val mutableCategories = MutableStateFlow(initialCategories)
    private val mutableServices = MutableStateFlow(initialServices)

    override val categories: StateFlow<List<ServiceCategory>> = mutableCategories.asStateFlow()
    override val services: StateFlow<List<PartnerService>> = mutableServices.asStateFlow()

    override fun newId(): String = UUID.randomUUID().toString()

    override fun category(id: String): ServiceCategory? = mutableCategories.value.firstOrNull { it.id == id }

    override fun service(id: String): PartnerService? = mutableServices.value.firstOrNull { it.id == id }

    override suspend fun saveCategory(category: ServiceCategory) {
        mutableCategories.update { list ->
            if (list.any { it.id == category.id }) list.map { if (it.id == category.id) category else it }
            else list + category
        }
    }

    override suspend fun setCategoryActive(id: String, active: Boolean) {
        mutableCategories.update { list ->
            list.map {
                if (it.id != id || !it.canManage) it
                else it.copy(status = if (active) "pending" else "disabled")
            }
        }
    }

    override suspend fun pauseCategoryServices(id: String) {
        mutableServices.update { list -> list.map { if (it.categoryId == id) it.copy(active = false) else it } }
    }

    override suspend fun deleteCategory(id: String): CategoryDeleteResult {
        if (category(id) == null) return CategoryDeleteResult.NOT_FOUND
        if (mutableServices.value.any { it.categoryId == id }) return CategoryDeleteResult.HAS_SERVICES
        mutableCategories.update { list -> list.filterNot { it.id == id } }
        return CategoryDeleteResult.DELETED
    }

    override suspend fun saveService(service: PartnerService) {
        mutableServices.update { list ->
            if (list.any { it.id == service.id }) list.map { if (it.id == service.id) service else it }
            else list + service
        }
    }

    override suspend fun deleteService(id: String): Boolean {
        val existed = service(id) != null
        mutableServices.update { list -> list.filterNot { it.id == id } }
        return existed
    }

    override suspend fun setServiceActive(id: String, active: Boolean) {
        mutableServices.update { list -> list.map { if (it.id == id) it.copy(active = active) else it } }
    }
}

internal class InMemoryPartnerSettingsRepository(
    initialSettings: PartnerSettings = PartnerSettings(),
    initialSchedule: WorkingSchedule = WorkingSchedule(),
    initialUnavailable: List<UnavailableEntry> = emptyList(),
) : PartnerSettingsRepository {
    private val mutableSettings = MutableStateFlow(initialSettings)
    private val mutableSchedule = MutableStateFlow(initialSchedule)
    private val mutableUnavailable = MutableStateFlow(initialUnavailable)

    override val settings: StateFlow<PartnerSettings> = mutableSettings.asStateFlow()
    override val schedule: StateFlow<WorkingSchedule> = mutableSchedule.asStateFlow()
    override val unavailable: StateFlow<List<UnavailableEntry>> = mutableUnavailable.asStateFlow()

    override suspend fun setServiceArea(label: String, radiusKm: Int) {
        mutableSettings.update {
            it.copy(serviceAreaLabel = label.trim(), serviceRadiusKm = ServiceRadius.coerce(radiusKm))
        }
    }

    override suspend fun blockEmail(email: String): BlockResult {
        if (!EmailRules.isValid(email)) return BlockResult.INVALID
        val normalized = EmailRules.normalize(email)
        var result = BlockResult.BLOCKED
        mutableSettings.update {
            if (normalized in it.blockedEmails) {
                result = BlockResult.ALREADY_BLOCKED
                it
            } else {
                it.copy(blockedEmails = it.blockedEmails + normalized)
            }
        }
        return result
    }

    override suspend fun unblockEmail(email: String) {
        val normalized = EmailRules.normalize(email)
        mutableSettings.update { it.copy(blockedEmails = it.blockedEmails - normalized) }
    }

    override suspend fun setSchedule(schedule: WorkingSchedule) {
        mutableSchedule.value = schedule
    }

    override suspend fun addUnavailable(date: LocalDate, slots: Set<String>) {
        mutableUnavailable.update { list ->
            val existing = list.firstOrNull { it.date == date }
            val merged = when {
                existing == null -> UnavailableEntry(UUID.randomUUID().toString(), date, slots)
                existing.wholeDay || slots.isEmpty() -> existing.copy(slots = emptySet())
                else -> existing.copy(slots = existing.slots + slots)
            }
            (list.filterNot { it.date == date } + merged).sortedBy { it.date }
        }
    }

    override suspend fun removeUnavailable(id: String) {
        mutableUnavailable.update { list -> list.filterNot { it.id == id } }
    }
}
