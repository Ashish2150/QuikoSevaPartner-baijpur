package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.data.PartnerSettingsRepository
import com.quikoseva.quikosevapartner.data.remote.dto.AreaRequest
import com.quikoseva.quikosevapartner.data.remote.dto.BlockRequest
import com.quikoseva.quikosevapartner.data.remote.dto.UnavailableRequest
import com.quikoseva.quikosevapartner.domain.BlockResult
import com.quikoseva.quikosevapartner.domain.EmailRules
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.ServiceRadius
import com.quikoseva.quikosevapartner.domain.TimeSlots
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Availability, service area and blocked customers stored on the backend; the customer app reads the same data. */
@Singleton
class RemotePartnerSettingsRepository @Inject constructor(
    private val api: PartnerApi,
) : PartnerSettingsRepository {
    private val mutableSettings = MutableStateFlow(PartnerSettings())
    private val mutableSchedule = MutableStateFlow(WorkingSchedule())
    private val mutableUnavailable = MutableStateFlow<List<UnavailableEntry>>(emptyList())
    override val settings: StateFlow<PartnerSettings> = mutableSettings.asStateFlow()
    override val schedule: StateFlow<WorkingSchedule> = mutableSchedule.asStateFlow()
    override val unavailable: StateFlow<List<UnavailableEntry>> = mutableUnavailable.asStateFlow()

    private val refreshLock = Mutex()
    @Volatile private var generation = 0

    override suspend fun refresh() {
        refreshLock.withLock {
            val gen = generation
            val schedule = request(retries = 1) { api.schedule() }.toDomain()
            val unavailable = request(retries = 1) { api.unavailability() }.map { it.toDomain() }.sortedBy { it.date }
            val settings = request(retries = 1) { api.settings() }.toDomain()
            if (gen == generation) {
                mutableSchedule.value = schedule
                mutableUnavailable.value = unavailable
                mutableSettings.value = settings
            }
        }
    }

    override fun clear() {
        generation++
        mutableSettings.value = PartnerSettings()
        mutableSchedule.value = WorkingSchedule()
        mutableUnavailable.value = emptyList()
    }

    override suspend fun setServiceArea(label: String, radiusKm: Int) {
        mutableSettings.value = request { api.setServiceArea(AreaRequest(label.trim(), ServiceRadius.coerce(radiusKm), label.substringBefore(",").toDouble(), label.substringAfter(",").toDouble())) }.toDomain()
    }

    override suspend fun blockEmail(email: String): BlockResult {
        if (!EmailRules.isValid(email)) return BlockResult.INVALID
        val normalized = EmailRules.normalize(email)
        if (normalized in mutableSettings.value.blockedEmails) return BlockResult.ALREADY_BLOCKED
        try {
            mutableSettings.value = request { api.blockCustomer(BlockRequest(normalized)) }.toDomain()
        } catch (e: AppException.Conflict) {
            if (e.code == "ALREADY_BLOCKED") return BlockResult.ALREADY_BLOCKED
            throw e
        }
        return BlockResult.BLOCKED
    }

    override suspend fun unblockEmail(email: String) {
        mutableSettings.value = request { api.unblockCustomer(EmailRules.normalize(email)) }.toDomain()
    }

    override suspend fun setSchedule(schedule: WorkingSchedule) {
        mutableSchedule.value = request { api.setSchedule(schedule.toDto()) }.toDomain()
    }

    override suspend fun addUnavailable(date: LocalDate, slots: Set<String>) {
        val saved = request { api.addUnavailable(UnavailableRequest(date.toString(), TimeSlots.all.filter { it in slots })) }.toDomain()
        mutableUnavailable.update { list -> (list + saved).sortedBy { it.date } }
    }

    override suspend fun removeUnavailable(id: String) {
        try {
            request { api.removeUnavailable(id) }
        } catch (e: AppException.NotFound) {
            // Already removed on the server: make the app agree.
        }
        mutableUnavailable.update { list -> list.filterNot { it.id == id } }
    }
}
