package com.quikoseva.quikosevapartner

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.common.userMessage
import com.quikoseva.quikosevapartner.core.network.SessionEvents
import com.quikoseva.quikosevapartner.core.notifications.DeviceRegistrar
import com.quikoseva.quikosevapartner.core.security.SessionTokens
import com.quikoseva.quikosevapartner.data.GoogleSignInService
import com.quikoseva.quikosevapartner.data.remote.SyncEvents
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val tokens: SessionTokens,
    private val sessionEvents: SessionEvents,
    private val syncEvents: SyncEvents,
    private val registrar: DeviceRegistrar,
) : ViewModel() {
    private val signInProgress = MutableStateFlow(SignInProgress())

    /** True until the first server snapshot (or its failure) after sign-in; drives the loading placeholders. */
    private val dataLoading = MutableStateFlow(true)

    private val mutableMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** One-off messages for the snackbar: server refusals and connection problems. */
    val messages: SharedFlow<String> = mutableMessages.asSharedFlow()

    private val mutableTarget = MutableStateFlow<String?>(null)

    /** A notification target (`booking:<id>`) waiting to be opened once the partner is signed in. */
    val pendingTarget: StateFlow<String?> = mutableTarget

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

    private val loadingFlag = combine(session, dataLoading) { session, loading ->
        session is SessionState.Loading || (session is SessionState.SignedIn && loading)
    }

    val uiState: StateFlow<PartnerUiState> = combine(
        session,
        signInProgress,
        preferences.themeMode,
        work,
        partnerData,
        loadingFlag,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val session = values[0] as SessionState
        val progress = values[1] as SignInProgress
        val themeMode = values[2] as PartnerThemeMode
        val (allBookings, allEnquiries) = values[3] as Pair<List<PartnerBooking>, List<PartnerEnquiry>>
        val data = values[4] as CatalogAndAvailability
        val loading = values[5] as Boolean
        val principal = principalOf(session)
        PartnerUiState(
            session = session,
            signingIn = progress.inProgress,
            signInError = progress.error,
            themeMode = themeMode,
            loading = loading,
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

    init {
        // The refresh token was rejected by the server: end the local session and ask for a new sign-in.
        viewModelScope.launch { sessionEvents.expired.collect { onSessionExpired() } }
        // A push about a booking arrived: re-read the bookings from the server.
        viewModelScope.launch { syncEvents.bookings.collect { refreshInBackground() } }
        viewModelScope.launch {
            session.map { (it as? SessionState.SignedIn)?.account?.id }.distinctUntilChanged().collect { accountId ->
                when {
                    accountId == null -> clearData()
                    // A remembered account without tokens (cleared Keystore, revoked session) is not a session.
                    tokens.load() == null -> preferences.setAccount(null)
                    else -> {
                        refreshAll()
                        registrar.register()
                    }
                }
            }
        }
    }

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
                    Log.w(TAG, "Google sign-in failed: ${error.javaClass.simpleName}")
                    signInProgress.value = SignInProgress(error = error.userMessage())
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
            clearData()
        }
    }

    private suspend fun onSessionExpired() {
        runCatching { preferences.setAccount(null) }
        clearData()
        signInProgress.value = SignInProgress(error = AppException.SessionExpired().message)
    }

    private fun clearData() {
        bookings.clear()
        catalog.clear()
        availability.clear()
        dataLoading.value = true
        mutableTarget.value = null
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

    // --- Server data ---------------------------------------------------------------------------

    private var refreshJob: Job? = null

    /** Re-reads bookings, catalogue and availability from the server (app start, resume, push, pull). */
    fun refresh() {
        if (principal == null) return
        refreshInBackground()
    }

    private fun refreshInBackground() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch { refreshAll() }
    }

    private suspend fun refreshAll() {
        val current = principal ?: return
        val failures = try {
            coroutineScope {
                listOf(
                    async { runCatching { bookings.refresh(current) } },
                    async { runCatching { catalog.refresh() } },
                    async { runCatching { availability.refresh() } },
                ).map { it.await().exceptionOrNull() }
            }
        } catch (e: CancellationException) {
            throw e
        }
        failures.firstOrNull { it != null }?.let { reportFailure(it) }
        dataLoading.value = false
    }

    /** Runs [block]; a failure is shown to the partner (snackbar) and [fallback] is returned. */
    private suspend fun <T> guarded(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        reportFailure(e)
        fallback
    }

    private fun reportFailure(error: Throwable) {
        // An expired session is announced through SessionEvents (the login screen explains it).
        if (error is AppException.SessionExpired) return
        mutableMessages.tryEmit(error.userMessage())
    }

    /** Called when the user taps a notification: opens the booking once the session is known. */
    fun onNotificationTarget(target: String?) {
        if (target != null && target.startsWith("booking:") && target.length > "booking:".length) {
            mutableTarget.value = target
            refresh()
        }
    }

    fun targetHandled() {
        mutableTarget.value = null
    }

    // --- Bookings ------------------------------------------------------------------------------

    /** The server decides: the result reflects its answer, never the partner's tap. */
    suspend fun changeBookingStatus(
        bookingId: String,
        status: BookingStatus,
        note: String = "",
        otp: String? = null,
    ): StatusUpdateResult = guarded(StatusUpdateResult.FAILED) { bookings.changeStatus(principal, bookingId, status, note, otp) }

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

    /** Saves the category and returns validation errors; an empty map means the server stored it. */
    suspend fun saveCategory(categoryId: String?, draft: CategoryDraft): Map<String, String> {
        val errors = draft.validate()
        if (errors.isNotEmpty()) return errors
        if (categoryId != null && catalog.category(categoryId) == null) {
            return mapOf(FormKeys.NAME to "This category no longer exists.")
        }
        return saveGuarded { catalog.saveCategory(draft.toCategory(categoryId ?: catalog.newId())) }
    }

    suspend fun deleteCategory(categoryId: String): CategoryDeleteResult =
        guarded(CategoryDeleteResult.FAILED) { catalog.deleteCategory(categoryId) }

    // --- Services ------------------------------------------------------------------------------

    /** Saves the service and returns validation errors; an empty map means the server stored it. */
    suspend fun saveService(serviceId: String?, draft: ServiceDraft): Map<String, String> {
        val errors = draft.validate().toMutableMap()
        if (draft.categoryId.isNotBlank() && catalog.category(draft.categoryId) == null) {
            errors[FormKeys.CATEGORY] = "Choose a category."
        }
        if (serviceId != null && catalog.service(serviceId) == null) {
            errors[FormKeys.NAME] = "This service no longer exists."
        }
        if (errors.isNotEmpty()) return errors
        return saveGuarded { catalog.saveService(draft.toService(serviceId ?: catalog.newId())) }
    }

    /** Runs a save; on failure the reason is shown and a non-empty map keeps the form open. */
    private suspend fun saveGuarded(block: suspend () -> Unit): Map<String, String> = try {
        block()
        emptyMap()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        reportFailure(e)
        mapOf(FormKeys.FORM to e.userMessage())
    }

    /** True when the server confirmed the deletion. */
    suspend fun deleteService(serviceId: String): Boolean = guarded(false) { catalog.deleteService(serviceId) }

    /** True when the server confirmed the change. */
    suspend fun setServiceActive(serviceId: String, active: Boolean): Boolean =
        guarded(false) { catalog.setServiceActive(serviceId, active); true }

    // --- Availability --------------------------------------------------------------------------

    private val scheduleLock = Mutex()

    /** Toggles a working day. The last remaining working day cannot be removed. */
    fun toggleWorkingDay(day: DayOfWeek) {
        viewModelScope.launch {
            scheduleLock.withLock {
                val current = availability.schedule.value
                val days = if (day in current.workingDays) current.workingDays - day else current.workingDays + day
                if (days.isEmpty()) return@withLock
                guarded(Unit) { availability.setSchedule(current.copy(workingDays = days)) }
            }
        }
    }

    /** Toggles a working slot. The last remaining slot cannot be removed. */
    fun toggleWorkingSlot(slot: String) {
        viewModelScope.launch {
            scheduleLock.withLock {
                val current = availability.schedule.value
                val slots = if (slot in current.slots) current.slots - slot else current.slots + slot
                if (slots.isEmpty()) return@withLock
                guarded(Unit) { availability.setSchedule(current.copy(slots = slots)) }
            }
        }
    }

    /** True when the server confirmed the change. */
    suspend fun addUnavailable(date: LocalDate, slots: Set<String>): Boolean {
        if (date.isBefore(LocalDate.now())) return false
        return guarded(false) { availability.addUnavailable(date, slots); true }
    }

    suspend fun removeUnavailable(entryId: String): Boolean =
        guarded(false) { availability.removeUnavailable(entryId); true }

    // --- Service area & customer blocking ------------------------------------------------------

    suspend fun saveServiceArea(label: String, radiusKm: Int): Boolean =
        guarded(false) { availability.setServiceArea(label, radiusKm); true }

    suspend fun blockEmail(email: String): BlockResult = guarded(BlockResult.FAILED) { availability.blockEmail(email) }

    suspend fun unblockEmail(email: String): Boolean = guarded(false) { availability.unblockEmail(email); true }

    private companion object {
        const val TAG = "PartnerViewModel"
    }
}
