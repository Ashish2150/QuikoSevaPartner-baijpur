package com.quikoseva.quikosevapartner

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quikoseva.quikosevapartner.data.GoogleSignInService
import com.quikoseva.quikosevapartner.data.PartnerBookingRepository
import com.quikoseva.quikosevapartner.data.PartnerCatalogRepository
import com.quikoseva.quikosevapartner.data.PartnerEnquiryRepository
import com.quikoseva.quikosevapartner.data.PartnerPreferencesRepository
import com.quikoseva.quikosevapartner.data.PartnerSettingsRepository
import com.quikoseva.quikosevapartner.domain.BlockResult
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.CategoryDeleteResult
import com.quikoseva.quikosevapartner.domain.CategoryDraft
import com.quikoseva.quikosevapartner.domain.EnquiryActionResult
import com.quikoseva.quikosevapartner.domain.FormKeys
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerBookingAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerEnquiry
import com.quikoseva.quikosevapartner.domain.PartnerEnquiryAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.PartnerThemeMode
import com.quikoseva.quikosevapartner.domain.QuoteDraft
import com.quikoseva.quikosevapartner.domain.QuoteResult
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import com.quikoseva.quikosevapartner.domain.ServiceDraft
import com.quikoseva.quikosevapartner.domain.SessionState
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PartnerUiState(
    val session: SessionState = SessionState.Loading,
    val signingIn: Boolean = false,
    val signInError: String? = null,
    val themeMode: PartnerThemeMode = PartnerThemeMode.SYSTEM,
    /** True until the first data snapshot has been delivered. */
    val loading: Boolean = true,
    val bookings: List<PartnerBooking> = emptyList(),
    val enquiries: List<PartnerEnquiry> = emptyList(),
    val categories: List<ServiceCategory> = emptyList(),
    val services: List<PartnerService> = emptyList(),
    val schedule: WorkingSchedule = WorkingSchedule(),
    val unavailable: List<UnavailableEntry> = emptyList(),
    val settings: PartnerSettings = PartnerSettings(),
) {
    fun category(id: String): ServiceCategory? = categories.firstOrNull { it.id == id }
    fun service(id: String): PartnerService? = services.firstOrNull { it.id == id }
    fun servicesIn(categoryId: String): List<PartnerService> = services.filter { it.categoryId == categoryId }
    fun booking(id: String): PartnerBooking? = bookings.firstOrNull { it.id == id }
    fun enquiry(id: String): PartnerEnquiry? = enquiries.firstOrNull { it.id == id }
}

private data class SignInProgress(val inProgress: Boolean = false, val error: String? = null)

private data class CatalogAndAvailability(
    val categories: List<ServiceCategory>,
    val services: List<PartnerService>,
    val schedule: WorkingSchedule,
    val unavailable: List<UnavailableEntry>,
    val settings: PartnerSettings,
)

@HiltViewModel
class PartnerViewModel @Inject constructor(
    private val bookings: PartnerBookingRepository,
    private val enquiries: PartnerEnquiryRepository,
    private val catalog: PartnerCatalogRepository,
    private val availability: PartnerSettingsRepository,
    private val preferences: PartnerPreferencesRepository,
    private val googleSignIn: GoogleSignInService,
) : ViewModel() {
    private val signInProgress = MutableStateFlow(SignInProgress())

    private val session: StateFlow<SessionState> = preferences.account
        .map { account -> if (account == null) SessionState.SignedOut else SessionState.SignedIn(account) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SessionState.Loading)

    private val partnerData = combine(
        catalog.categories,
        catalog.services,
        availability.schedule,
        availability.unavailable,
        availability.settings,
    ) { categories, services, schedule, unavailable, settings ->
        CatalogAndAvailability(categories, services, schedule, unavailable, settings)
    }

    private val work = combine(bookings.allBookings, enquiries.allEnquiries) { b, e -> b to e }

    val uiState: StateFlow<PartnerUiState> = combine(
        session,
        signInProgress,
        preferences.themeMode,
        work,
        partnerData,
    ) { session, progress, themeMode, (allBookings, allEnquiries), data ->
        val principal = principalOf(session)
        PartnerUiState(
            session = session,
            signingIn = progress.inProgress,
            signInError = progress.error,
            themeMode = themeMode,
            loading = false,
            bookings = PartnerBookingAccessPolicy.visibleBookings(principal, allBookings),
            enquiries = PartnerEnquiryAccessPolicy.visibleEnquiries(principal, allEnquiries),
            categories = data.categories,
            services = data.services,
            schedule = data.schedule,
            unavailable = data.unavailable,
            settings = data.settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PartnerUiState())

    private fun principalOf(state: SessionState) = (state as? SessionState.SignedIn)?.account?.principal

    private val principal get() = principalOf(session.value)

    // --- Session -------------------------------------------------------------------------------

    fun signInWithGoogle() {
        if (signInProgress.value.inProgress) return
        signInProgress.value = SignInProgress(inProgress = true)
        viewModelScope.launch {
            val outcome = try {
                googleSignIn.signIn().mapCatching { account ->
                    preferences.setAccount(account)
                    account
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            outcome
                .onSuccess { signInProgress.value = SignInProgress() }
                .onFailure { error ->
                    Log.e(TAG, "Google sign-in failed", error)
                    signInProgress.value = SignInProgress(error = "Google sign-in did not complete. Please try again.")
                }
        }
    }

    fun dismissSignInError() {
        if (signInProgress.value.error != null) signInProgress.value = SignInProgress()
    }

    fun signOut() {
        viewModelScope.launch {
            try {
                googleSignIn.signOut()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The local session must still end, otherwise the partner cannot leave the account.
                Log.e(TAG, "Provider sign-out failed; clearing the local session anyway", e)
            }
            try {
                preferences.setAccount(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not clear the stored session", e)
            }
        }
    }

    fun setThemeMode(mode: PartnerThemeMode) {
        viewModelScope.launch {
            try {
                preferences.setThemeMode(mode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not save the theme preference", e)
            }
        }
    }

    // --- Bookings ------------------------------------------------------------------------------

    fun changeBookingStatus(
        bookingId: String,
        status: BookingStatus,
        note: String = "",
        otp: String? = null,
    ): StatusUpdateResult = bookings.changeStatus(principal, bookingId, status, note, otp)

    // --- Enquiries -----------------------------------------------------------------------------

    fun sendQuote(enquiryId: String, draft: QuoteDraft): QuoteResult {
        val errors = draft.validate()
        if (errors.isNotEmpty()) return QuoteResult.Invalid(errors)
        return when (enquiries.sendQuote(principal, enquiryId, draft.toQuote())) {
            EnquiryActionResult.DONE -> QuoteResult.Sent
            EnquiryActionResult.NOT_AVAILABLE -> QuoteResult.Unavailable
            EnquiryActionResult.INVALID_STATE -> QuoteResult.NotOpen
        }
    }

    fun withdrawQuote(enquiryId: String): EnquiryActionResult = enquiries.withdrawQuote(principal, enquiryId)

    fun declineEnquiry(enquiryId: String): EnquiryActionResult = enquiries.decline(principal, enquiryId)

    // --- Categories ----------------------------------------------------------------------------

    /** Saves the category and returns validation errors; an empty map means it was saved. */
    fun saveCategory(categoryId: String?, draft: CategoryDraft): Map<String, String> {
        val errors = draft.validate()
        if (errors.isNotEmpty()) return errors
        if (categoryId != null && catalog.category(categoryId) == null) {
            return mapOf(FormKeys.NAME to "This category no longer exists.")
        }
        catalog.saveCategory(draft.toCategory(categoryId ?: catalog.newId()))
        return emptyMap()
    }

    fun deleteCategory(categoryId: String): CategoryDeleteResult = catalog.deleteCategory(categoryId)

    // --- Services ------------------------------------------------------------------------------

    /** Saves the service and returns validation errors; an empty map means it was saved. */
    fun saveService(serviceId: String?, draft: ServiceDraft): Map<String, String> {
        val errors = draft.validate().toMutableMap()
        if (draft.categoryId.isNotBlank() && catalog.category(draft.categoryId) == null) {
            errors[FormKeys.CATEGORY] = "Choose a category."
        }
        if (serviceId != null && catalog.service(serviceId) == null) {
            errors[FormKeys.NAME] = "This service no longer exists."
        }
        if (errors.isNotEmpty()) return errors
        catalog.saveService(draft.toService(serviceId ?: catalog.newId()))
        return emptyMap()
    }

    fun deleteService(serviceId: String): Boolean = catalog.deleteService(serviceId)

    fun setServiceActive(serviceId: String, active: Boolean) = catalog.setServiceActive(serviceId, active)

    // --- Availability --------------------------------------------------------------------------

    /** Toggles a working day. The last remaining working day cannot be removed. */
    fun toggleWorkingDay(day: DayOfWeek) {
        val current = availability.schedule.value
        val days = if (day in current.workingDays) current.workingDays - day else current.workingDays + day
        if (days.isEmpty()) return
        availability.setSchedule(current.copy(workingDays = days))
    }

    /** Toggles a working slot. The last remaining slot cannot be removed. */
    fun toggleWorkingSlot(slot: String) {
        val current = availability.schedule.value
        val slots = if (slot in current.slots) current.slots - slot else current.slots + slot
        if (slots.isEmpty()) return
        availability.setSchedule(current.copy(slots = slots))
    }

    fun addUnavailable(date: LocalDate, slots: Set<String>) {
        if (date.isBefore(LocalDate.now())) return
        availability.addUnavailable(date, slots)
    }

    fun removeUnavailable(entryId: String) = availability.removeUnavailable(entryId)

    // --- Service area & customer blocking ------------------------------------------------------

    fun saveServiceArea(label: String, radiusKm: Int) = availability.setServiceArea(label, radiusKm)

    fun blockEmail(email: String): BlockResult = availability.blockEmail(email)

    fun unblockEmail(email: String) = availability.unblockEmail(email)

    private companion object {
        const val TAG = "PartnerViewModel"
    }
}
