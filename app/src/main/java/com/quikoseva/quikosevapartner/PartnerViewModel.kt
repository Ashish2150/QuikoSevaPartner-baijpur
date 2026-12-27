package com.quikoseva.quikosevapartner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quikoseva.quikosevapartner.data.DemoPartnerFixtures
import com.quikoseva.quikosevapartner.data.PartnerBookingRepository
import com.quikoseva.quikosevapartner.data.PartnerPreferencesRepository
import com.quikoseva.quikosevapartner.domain.DemoPrincipal
import com.quikoseva.quikosevapartner.domain.DemoBookingStatus
import com.quikoseva.quikosevapartner.domain.DemoStatusUpdateResult
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerBookingAccessPolicy
import com.quikoseva.quikosevapartner.domain.PartnerThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PartnerUiState(
    val demoPrincipal: DemoPrincipal? = null,
    val bookings: List<PartnerBooking> = emptyList(),
    val themeMode: PartnerThemeMode = PartnerThemeMode.SYSTEM,
)

@HiltViewModel
class PartnerViewModel @Inject constructor(
    private val bookings: PartnerBookingRepository,
    private val preferences: PartnerPreferencesRepository,
) : ViewModel() {
    private val _demoPrincipal = MutableStateFlow<DemoPrincipal?>(null)
    val demoPrincipal: StateFlow<DemoPrincipal?> = _demoPrincipal.asStateFlow()

    val uiState: StateFlow<PartnerUiState> =
        combine(_demoPrincipal, preferences.themeMode, bookings.allBookings) { principal, themeMode, allBookings ->
        PartnerUiState(
            demoPrincipal = principal,
            bookings = PartnerBookingAccessPolicy.visibleBookings(principal, allBookings),
            themeMode = themeMode,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PartnerUiState())

    fun openDemoWorkspace() {
        _demoPrincipal.value = DemoPartnerFixtures.principal
    }

    fun signOutOfDemo() {
        _demoPrincipal.value = null
    }

    fun assignedBooking(bookingId: String): PartnerBooking? =
        bookings.assignedBooking(_demoPrincipal.value, bookingId)

    fun changeBookingStatus(bookingId: String, status: DemoBookingStatus): DemoStatusUpdateResult =
        bookings.changeStatus(_demoPrincipal.value, bookingId, status)

    fun setThemeMode(mode: PartnerThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }
}
