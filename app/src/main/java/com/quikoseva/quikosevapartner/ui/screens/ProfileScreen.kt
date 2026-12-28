package com.quikoseva.quikosevapartner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.BlockResult
import com.quikoseva.quikosevapartner.domain.PartnerAccount
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.PartnerThemeMode
import com.quikoseva.quikosevapartner.domain.ServiceRadius
import com.quikoseva.quikosevapartner.ui.components.AppButton
import com.quikoseva.quikosevapartner.ui.components.AppCard
import com.quikoseva.quikosevapartner.ui.components.AppChoiceChips
import com.quikoseva.quikosevapartner.ui.components.AppConfirmationDialog
import com.quikoseva.quikosevapartner.ui.components.AppFilterChip
import com.quikoseva.quikosevapartner.ui.components.AppIconButton
import com.quikoseva.quikosevapartner.ui.components.AppOutlinedButton
import com.quikoseva.quikosevapartner.ui.components.AppScreen
import com.quikoseva.quikosevapartner.ui.components.AppTextField
import com.quikoseva.quikosevapartner.ui.components.AppTopBar
import com.quikoseva.quikosevapartner.ui.components.FormSection
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import com.quikoseva.quikosevapartner.ui.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Profile tab: account, global service area, customer blocking, appearance and sign-out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    account: PartnerAccount,
    settings: PartnerSettings,
    themeMode: PartnerThemeMode,
    onThemeModeChange: (PartnerThemeMode) -> Unit,
    onSaveServiceArea: suspend (label: String, radiusKm: Int) -> Boolean,
    onBlockEmail: suspend (String) -> BlockResult,
    onUnblockEmail: suspend (String) -> Boolean,
    onOpenNotifications: () -> Unit,
    onSignOut: () -> Unit,
) {
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var confirmSignOut by remember { mutableStateOf(false) }

    AppScreen(topBar = { AppTopBar(title = "Profile") }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.section),
        ) {
            AccountCard(account)

            ServiceAreaSection(
                settings = settings,
                onSave = { label, radius ->
                    scope.launch {
                        if (onSaveServiceArea(label, radius)) snackbar.show("Service area updated for all services.")
                    }
                },
            )

            BlockedEmailsSection(
                blocked = settings.blockedEmails.sorted(),
                onBlock = { email ->
                    val result = onBlockEmail(email)
                    when (result) {
                        BlockResult.BLOCKED -> snackbar.show("${email.trim().lowercase()} can no longer book your services.")
                        BlockResult.ALREADY_BLOCKED -> snackbar.show("This email is already blocked.")
                        BlockResult.INVALID, BlockResult.FAILED -> Unit // the reason (if any) was already shown
                    }
                    result
                },
                onUnblock = { email ->
                    scope.launch {
                        if (onUnblockEmail(email)) snackbar.show("$email can book your services again.")
                    }
                },
            )

            FormSection(title = "Appearance", hint = "Choose how the app looks on this device.") {
                AppChoiceChips(
                    options = PartnerThemeMode.entries,
                    selected = themeMode,
                    label = { it.label },
                    onSelect = onThemeModeChange,
                )
            }

            AppOutlinedButton(
                text = "Notifications",
                onClick = onOpenNotifications,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Notifications,
            )

            AppOutlinedButton(
                text = "Sign out",
                onClick = { confirmSignOut = true },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.AutoMirrored.Rounded.Logout,
                destructive = true,
            )
        }
    }

    if (confirmSignOut) {
        AppConfirmationDialog(
            title = "Sign out?",
            message = "You will need to sign in again to manage your services and bookings.",
            confirmLabel = "Sign out",
            destructive = true,
            onConfirm = {
                confirmSignOut = false
                onSignOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

@Composable
private fun AccountCard(account: PartnerAccount) {
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(56.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        account.initials,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    account.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServiceAreaSection(settings: PartnerSettings, onSave: (String, Int) -> Unit) {
    var label by remember(settings.serviceAreaLabel) { mutableStateOf(settings.serviceAreaLabel) }
    var radius by remember(settings.serviceRadiusKm) { mutableFloatStateOf(settings.serviceRadiusKm.toFloat()) }
    val radiusKm = ServiceRadius.coerce(radius.roundToInt())
    val changed = label.trim() != settings.serviceAreaLabel || radiusKm != settings.serviceRadiusKm

    FormSection(
        title = "Service area",
        hint = "One radius applies to every service you offer. Customers outside it cannot book you.",
    ) {
        AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Base location: " + label.ifBlank { "Not set" })
                CurrentLocationButton { lat, lng -> label = "$lat,$lng" }
                Text("Service radius: $radiusKm km", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = radius,
                    onValueChange = { radius = it },
                    valueRange = ServiceRadius.MIN.toFloat()..ServiceRadius.MAX.toFloat(),
                    colors = SliderDefaults.colors(
                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
                        inactiveTickColor = MaterialTheme.colorScheme.outline,
                    ),
                )
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ServiceRadius.presets.forEach { km ->
                        AppFilterChip("$km km", radiusKm == km, onClick = { radius = km.toFloat() })
                    }
                }
                AppButton(
                    text = "Save service area",
                    onClick = { onSave(label.trim(), radiusKm) },
                    enabled = changed && label.split(",").let { it.size == 2 && it.all { part -> part.toDoubleOrNull() != null } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun BlockedEmailsSection(
    blocked: List<String>,
    onBlock: suspend (String) -> BlockResult,
    onUnblock: (String) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (submitting) return
        if (email.isBlank()) {
            error = "Enter an email address to block."
            return
        }
        submitting = true
        scope.launch {
            when (onBlock(email)) {
                BlockResult.BLOCKED, BlockResult.ALREADY_BLOCKED -> {
                    email = ""
                    error = null
                }
                BlockResult.INVALID -> error = "Enter a valid email address."
                BlockResult.FAILED -> Unit // keep the text so the partner can retry
            }
            submitting = false
        }
    }

    FormSection(
        title = "Blocked customers",
        hint = "Blocked email addresses cannot view or book your services.",
    ) {
        AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        error = null
                    },
                    label = "Email address",
                    placeholder = "customer@example.com",
                    error = error,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                    onImeAction = ::submit,
                    leadingIcon = Icons.Rounded.Block,
                    maxLength = 254,
                )
                AppButton("Block email", ::submit, Modifier.fillMaxWidth())
                if (blocked.isEmpty()) {
                    Text(
                        "No blocked emails.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    blocked.forEach { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                item,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            AppOutlinedButton("Unblock", { onUnblock(item) }, small = true)
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun CurrentLocationButton(onFix: (Double, Double) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val message = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val pending = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val cancellation = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.core.os.CancellationSignal?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { cancellation.value?.cancel() } }
    val permissions = arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)
    @android.annotation.SuppressLint("MissingPermission")
    fun locate() {
        val manager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
        val fine = androidx.core.content.ContextCompat.checkSelfPermission(context, permissions[1]) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val provider = listOf("fused", "network", "gps").firstOrNull {
            (fine || it != "gps") && manager.isProviderEnabled(it)
        }
        if (provider == null) {
            message.value = "Turn on location and allow precise access, then try again."
            return
        }
        val signal = androidx.core.os.CancellationSignal()
        cancellation.value = signal
        pending.value = true
        message.value = "Finding your location…"
        try {
            androidx.core.location.LocationManagerCompat.getCurrentLocation(manager, provider, signal,
                androidx.core.content.ContextCompat.getMainExecutor(context)) { fix ->
                if (!signal.isCanceled) {
                    pending.value = false
                    message.value = if (fix == null) "Location unavailable. Try again." else "Location captured"
                    if (fix != null) onFix(fix.latitude, fix.longitude)
                }
            }
        } catch (_: RuntimeException) {
            pending.value = false
            message.value = "Check location permissions and try again."
        }
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) locate() else message.value = "Allow location in Settings to use this feature."
    }
    androidx.compose.material3.OutlinedButton(onClick = { launcher.launch(permissions) }, enabled = !pending.value) {
        androidx.compose.material3.Text("Use current location")
    }
    if (message.value.isNotBlank()) androidx.compose.material3.Text(message.value)
}
