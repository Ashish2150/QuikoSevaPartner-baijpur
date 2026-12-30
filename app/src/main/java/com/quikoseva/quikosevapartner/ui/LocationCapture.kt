package com.quikoseva.quikosevapartner.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.quikoseva.quikosevapartner.core.location.hasPreciseLocation
import com.quikoseva.quikosevapartner.core.location.locationEnabled
import com.quikoseva.quikosevapartner.core.location.partnerLocation

private enum class Step { START, REQUESTING, PERMISSION, DISABLED, LOCATING, UNAVAILABLE, SAVING, FAILED }

/** Used on explicit Google login and when the partner chooses to change their base in Profile. */
@Composable
internal fun LocationCapture(
    onDismiss: () -> Unit,
    onFix: suspend (Double, Double) -> Boolean,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val save by rememberUpdatedState(onFix)
    var step by rememberSaveable { mutableStateOf(Step.START) }
    var attempt by rememberSaveable { mutableStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (context.hasPreciseLocation()) {
            step = Step.START
            attempt++
        } else step = Step.PERMISSION
    }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        attempt++
    }

    LaunchedEffect(owner, attempt) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            when {
                !context.hasPreciseLocation() && step == Step.START -> {
                    step = Step.REQUESTING
                    permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                !context.hasPreciseLocation() -> step = Step.PERMISSION
                !context.locationEnabled() -> step = Step.DISABLED
                else -> {
                    step = Step.LOCATING
                    val fix = context.partnerLocation()
                    when {
                        !context.hasPreciseLocation() -> step = Step.PERMISSION
                        !context.locationEnabled() -> step = Step.DISABLED
                        fix == null -> step = Step.UNAVAILABLE
                        else -> {
                            step = Step.SAVING
                            if (!save(fix.latitude, fix.longitude)) step = Step.FAILED
                        }
                    }
                }
            }
        }
    }

    val message = when (step) {
        Step.START, Step.REQUESTING -> return
        Step.PERMISSION -> "Allow precise location in app settings to update where you receive visit requests."
        Step.DISABLED -> "Turn on device location to update your base for visit requests."
        Step.LOCATING -> "Finding your current location for nearby visit requests…"
        Step.UNAVAILABLE -> "No recent, accurate location was found. Move to an open area and try again."
        Step.SAVING -> "Updating your base location…"
        Step.FAILED -> "Could not confirm the location update. Check your connection and retry."
    }
    AlertDialog(
        onDismissRequest = { if (step != Step.SAVING) onDismiss() },
        title = { Text("Base location") },
        text = { Text(message) },
        confirmButton = {
            when (step) {
                Step.PERMISSION, Step.DISABLED -> TextButton(onClick = {
                    val intent = if (step == Step.DISABLED) Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    try {
                        settings.launch(intent)
                    } catch (_: android.content.ActivityNotFoundException) {
                        step = Step.UNAVAILABLE
                    }
                }) { Text("Open settings") }
                Step.UNAVAILABLE, Step.FAILED -> TextButton(onClick = { attempt++ }) { Text("Retry") }
                else -> Unit
            }
        },
        dismissButton = {
            if (step != Step.SAVING) TextButton(onClick = onDismiss) { Text("Skip") }
        },
    )
}
