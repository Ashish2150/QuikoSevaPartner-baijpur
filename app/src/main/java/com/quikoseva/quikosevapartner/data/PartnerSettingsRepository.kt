package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.BlockResult
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** Availability, service area and customer blocking. These apply across all of the partner's services. */
interface PartnerSettingsRepository {
    val settings: StateFlow<PartnerSettings>
    val schedule: StateFlow<WorkingSchedule>
    val unavailable: StateFlow<List<UnavailableEntry>>

    suspend fun setServiceArea(label: String, radiusKm: Int)
    suspend fun updateLoginLocation(lat: Double, lng: Double) {
        setServiceArea("$lat,$lng", settings.value.serviceRadiusKm)
    }

    suspend fun blockEmail(email: String): BlockResult
    suspend fun unblockEmail(email: String)

    suspend fun setSchedule(schedule: WorkingSchedule)

    /** Blocks [slots] on [date]; an empty set blocks the whole day. Merges with an existing entry for the date. */
    suspend fun addUnavailable(date: LocalDate, slots: Set<String>)
    suspend fun removeUnavailable(id: String)

    /** Reloads schedule, unavailable dates and settings from their source of truth. Failures are thrown as `AppException`. */
    suspend fun refresh() {}

    /** Forgets everything held for the signed-in partner (sign-out). */
    fun clear() {}
}
