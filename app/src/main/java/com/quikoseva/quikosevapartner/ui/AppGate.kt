package com.quikoseva.quikosevapartner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quikoseva.quikosevapartner.core.appcontrol.AppControl
import com.quikoseva.quikosevapartner.core.appcontrol.AppGate
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.ui.components.AppEmptyState
import com.quikoseva.quikosevapartner.ui.components.ExternalActions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Keeps the maintenance / forced-update decision (admin panel, partner app only) up to date. */
@HiltViewModel
class AppGateViewModel @Inject constructor(
    private val appControl: AppControl,
    private val api: PartnerApi,
) : ViewModel() {
    val gate: StateFlow<AppGate> = appControl.gate
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** Asks the server. A network failure leaves the current state alone, so a flaky connection never locks anyone out. */
    fun refresh() {
        viewModelScope.launch {
            _checking.value = true
            try {
                appControl.apply(api.appConfig())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // keep the current gate
            } finally {
                _checking.value = false
            }
        }
    }
}

/** Blocks the whole app while maintenance mode is on or this build is older than the required version. */
@Composable
fun AppGateScreen(gate: AppGate, checking: Boolean, onRetry: () -> Unit) {
    if (gate is AppGate.Open) return
    BackHandler { /* nothing behind this screen may be reached */ }
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            when (gate) {
                is AppGate.Maintenance -> AppEmptyState(
                    title = "Under maintenance",
                    message = gate.message,
                    icon = Icons.Rounded.Build,
                    actionLabel = if (checking) "Checking…" else "Try again",
                    onAction = { if (!checking) onRetry() },
                    modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                )
                is AppGate.UpdateRequired -> AppEmptyState(
                    title = "Update required",
                    message = gate.message,
                    icon = Icons.Rounded.Refresh,
                    actionLabel = "Update now",
                    onAction = { ExternalActions.openUrl(context, gate.storeUrl) },
                    modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                )
                AppGate.Open -> Unit
            }
        }
    }
}
