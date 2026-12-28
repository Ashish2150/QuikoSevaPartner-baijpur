package com.quikoseva.quikosevapartner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.quikoseva.quikosevapartner.core.common.userMessage
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.data.remote.apiCall
import com.quikoseva.quikosevapartner.data.remote.dto.NotificationDto
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppEmptyState
import com.quikoseva.quikosevapartner.ui.components.AppLoading
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppTextButton
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class NotificationsUiState(
    val items: List<NotificationDto> = emptyList(),
    val unread: Int = 0,
    val loading: Boolean = true,
    val error: String? = null,
)

/** Notification history (read/unread) from the server; the list is always what the backend stored. */
@HiltViewModel
class NotificationsViewModel @Inject constructor(private val api: PartnerApi) : ViewModel() {
    private val mutableState = MutableStateFlow(NotificationsUiState())
    val state: StateFlow<NotificationsUiState> = mutableState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            mutableState.update { it.copy(loading = it.items.isEmpty(), error = null) }
            apiCall(retries = 1) { api.notifications(page = 0, pageSize = 50) }
                .onSuccess { page -> mutableState.value = NotificationsUiState(page.items, page.unread, loading = false) }
                .onFailure { e -> mutableState.update { it.copy(loading = false, error = e.userMessage()) } }
        }
    }

    fun markRead(id: String) {
        val item = mutableState.value.items.firstOrNull { it.id == id } ?: return
        if (item.read) return
        viewModelScope.launch {
            // Local state only changes after the server confirms.
            apiCall { api.markRead(id) }.onSuccess {
                mutableState.update { s ->
                    s.copy(items = s.items.map { if (it.id == id) it.copy(read = true) else it }, unread = (s.unread - 1).coerceAtLeast(0))
                }
            }.onFailure { e -> mutableState.update { it.copy(error = e.userMessage()) } }
        }
    }

    fun markAllRead() {
        viewModelScope.launch {
            apiCall { api.markAllRead() }.onSuccess {
                mutableState.update { s -> s.copy(items = s.items.map { it.copy(read = true) }, unread = 0, error = null) }
            }.onFailure { e -> mutableState.update { it.copy(error = e.userMessage()) } }
        }
    }
}

private val TimeFormat = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH)
private fun formatTime(iso: String): String =
    runCatching { TimeFormat.format(Instant.parse(iso).atZone(ZoneId.systemDefault())) }.getOrDefault("")

/** Reached from the Profile tab. Tapping a booking notification opens that booking. */
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenTarget: (String) -> Unit,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }

    AppScreen(
        topBar = {
            AppTopBar(
                title = "Notifications",
                onBack = onBack,
                subtitle = if (state.unread > 0) "${state.unread} unread" else null,
                actions = { if (state.unread > 0) AppTextButton("Mark all read", viewModel::markAllRead) },
            )
        },
    ) { padding ->
        when {
            state.loading -> AppLoading(Modifier.padding(padding), label = "Loading notifications")
            state.items.isEmpty() -> Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Center) {
                AppEmptyState(
                    title = if (state.error != null) "Could not load notifications" else "No notifications yet",
                    message = state.error ?: "New booking requests and updates will appear here.",
                    icon = Icons.Rounded.Notifications,
                    actionLabel = if (state.error != null) "Try again" else null,
                    onAction = if (state.error != null) viewModel::load else null,
                )
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = Spacing.screenH, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) } }
                items(state.items, key = { it.id }) { n ->
                    AppCard(
                        Modifier.fillMaxWidth(),
                        onClick = {
                            viewModel.markRead(n.id)
                            if (n.target.isNotBlank()) onOpenTarget(n.target)
                        },
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Text(
                                n.title,
                                style = if (n.read) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (!n.read) Text("NEW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(n.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatTime(n.time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
