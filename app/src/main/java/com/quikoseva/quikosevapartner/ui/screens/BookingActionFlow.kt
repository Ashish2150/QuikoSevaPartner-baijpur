package com.quikoseva.quikosevapartner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.quikoseva.quikosevapartner.domain.BookingAction
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.BookingStatusRules
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.StatusUpdateResult
import com.quikoseva.quikosevapartner.ui.components.AppConfirmationDialog
import com.quikoseva.quikosevapartner.ui.components.AppTextField
import com.quikoseva.quikosevapartner.ui.components.LocalSnackbar
import java.io.Serializable
import kotlinx.coroutines.launch

/** A status change waiting for the partner's confirmation. Survives rotation and process death. */
internal data class PendingBookingAction(val bookingId: String, val target: BookingStatus) : Serializable

/**
 * Confirmation flow for one status change: a plain confirmation, a reason picker for reject / cancel, or the
 * customer's start code before work begins. The flow closes itself if the booking moves on in the meantime (for
 * example the customer cancelled), so a stale dialog can never apply an invalid change.
 */
@Composable
internal fun BookingActionFlow(
    booking: PartnerBooking?,
    target: BookingStatus?,
    onDismiss: () -> Unit,
    onSubmit: suspend (note: String, otp: String?) -> StatusUpdateResult,
) {
    // Kept above the early returns so the scope outlives the dialog until the server's answer has been handled.
    val scope = rememberCoroutineScope()
    if (target == null) return
    val action = booking?.let { current ->
        BookingStatusRules.partnerActions(current.status).firstOrNull { it.target == target }
    }
    if (booking == null || action == null) {
        LaunchedEffect(target) { onDismiss() }
        return
    }

    val snackbar = LocalSnackbar.current
    var submitted by remember(target) { mutableStateOf(false) }
    var otpError by remember(target) { mutableStateOf<String?>(null) }

    fun handleResult(result: StatusUpdateResult) {
        when (result) {
            StatusUpdateResult.UPDATED -> {
                snackbar.show(action.successMessage)
                onDismiss()
            }
            StatusUpdateResult.ALREADY_APPLIED -> {
                snackbar.show("This booking is already ${action.target.label.lowercase()}.")
                onDismiss()
            }
            StatusUpdateResult.INVALID_OTP -> {
                otpError = "That code does not match. Ask the customer to check it."
                submitted = false
            }
            StatusUpdateResult.INVALID_TRANSITION -> {
                snackbar.show("That update is not allowed right now.")
                onDismiss()
            }
            StatusUpdateResult.NOT_AVAILABLE -> {
                snackbar.show("This booking is no longer available.")
                onDismiss()
            }
            // Nothing changed and the reason was already shown: keep the dialog so the partner can try again.
            StatusUpdateResult.FAILED -> submitted = false
        }
    }

    // The dialog stays open until the server has answered; the answer, not the tap, decides what happens next.
    fun submit(note: String, otp: String?) {
        if (submitted) return
        submitted = true
        scope.launch { handleResult(onSubmit(note, otp)) }
    }

    when {
        action.needsReason -> ReasonDialog(action, onDismiss) { reason -> submit(reason, null) }
        action.target == BookingStatus.IN_PROGRESS && booking.startOtp != null ->
            StartCodeDialog(otpError, onClearError = { otpError = null }, onDismiss = onDismiss) { code -> submit("", code) }
        else -> AppConfirmationDialog(
            title = action.confirmTitle,
            message = action.confirmMessage,
            confirmLabel = action.label,
            onConfirm = { submit("", null) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun ReasonDialog(action: BookingAction, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(action.confirmTitle, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    action.confirmMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BookingStatusRules.closeReasons.forEach { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = reason == option, role = Role.RadioButton, onClick = { reason = option }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = reason == option, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(option, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { reason?.let(onConfirm) }, enabled = reason != null) {
                Text(
                    action.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (reason != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep booking", style = MaterialTheme.typography.titleSmall) } },
    )
}

@Composable
private fun StartCodeDialog(
    error: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var code by rememberSaveable { mutableStateOf("") }
    val ready = code.length == START_CODE_LENGTH
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Enter start code", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Ask the customer for the $START_CODE_LENGTH-digit code in their booking before you start the work.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AppTextField(
                    value = code,
                    onValueChange = {
                        code = it.filter(Char::isDigit)
                        onClearError()
                    },
                    label = "Start code",
                    error = error,
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                    onImeAction = { if (ready) onConfirm(code) },
                    maxLength = START_CODE_LENGTH,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(code) }, enabled = ready) {
                Text("Start service", style = MaterialTheme.typography.titleSmall)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", style = MaterialTheme.typography.titleSmall) } },
    )
}

private const val START_CODE_LENGTH = 4
