package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.data.mock.PartnerMockData
import com.quikoseva.quikosevapartner.domain.BlockResult
import com.quikoseva.quikosevapartner.domain.EmailRules
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.ServiceRadius
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.util.UUID
import javax.inject.Singleton

/** Availability, service area and customer blocking. These apply across all of the partner's services. */
interface PartnerSettingsRepository {
    val settings: StateFlow<PartnerSettings>
    val schedule: StateFlow<WorkingSchedule>
    val unavailable: StateFlow<List<UnavailableEntry>>

    fun setServiceArea(label: String, radiusKm: Int)
    fun blockEmail(email: String): BlockResult
    fun unblockEmail(email: String)

    fun setSchedule(schedule: WorkingSchedule)

    /** Blocks [slots] on [date]; an empty set blocks the whole day. Merges with an existing entry for the date. */
    fun addUnavailable(date: LocalDate, slots: Set<String>)
    fun removeUnavailable(id: String)
}

class InMemoryPartnerSettingsRepository(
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

    override fun setServiceArea(label: String, radiusKm: Int) {
        mutableSettings.update {
            it.copy(serviceAreaLabel = label.trim(), serviceRadiusKm = ServiceRadius.coerce(radiusKm))
        }
    }

    override fun blockEmail(email: String): BlockResult {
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

    override fun unblockEmail(email: String) {
        val normalized = EmailRules.normalize(email)
        mutableSettings.update { it.copy(blockedEmails = it.blockedEmails - normalized) }
    }

    override fun setSchedule(schedule: WorkingSchedule) {
        mutableSchedule.value = schedule
    }

    override fun addUnavailable(date: LocalDate, slots: Set<String>) {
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

    override fun removeUnavailable(id: String) {
        mutableUnavailable.update { list -> list.filterNot { it.id == id } }
    }
}

/** Bindings for the seeded in-memory stores. Replace these with API-backed implementations later. */
@Module
@InstallIn(SingletonComponent::class)
object PartnerStoreModule {
    @Provides
    @Singleton
    fun provideCatalog(): PartnerCatalogRepository =
        InMemoryPartnerCatalogRepository(PartnerMockData.categories(), PartnerMockData.services())

    @Provides
    @Singleton
    fun provideSettings(): PartnerSettingsRepository = InMemoryPartnerSettingsRepository(
        initialSettings = PartnerMockData.settings(),
        initialUnavailable = PartnerMockData.unavailable(),
    )
}
