package com.quikoseva.quikosevapartner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.quikoseva.quikosevapartner.core.notifications.NotificationHelper
import com.quikoseva.quikosevapartner.domain.SessionState
import com.quikoseva.quikosevapartner.ui.PartnerApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: PartnerViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* delivery simply stays off if refused */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleTarget(intent)
        setContent {
            PartnerApp(viewModel)
        }
        // Ask for notification permission (Android 13+) once the partner is signed in, so the request has context.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Wait for the location flow to finish so Android sees one permission request at a time.
                viewModel.uiState.map {
                    it.session is SessionState.SignedIn && !it.signingIn && it.locationLoginId == null
                }.distinctUntilChanged().collect { signedIn ->
                    if (signedIn) requestNotificationPermissionIfNeeded()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleTarget(intent)
    }

    /** A tapped notification carries its `target` (for example `booking:<id>`) as an intent extra. */
    private fun handleTarget(intent: Intent?) {
        viewModel.onNotificationTarget(intent?.getStringExtra(NotificationHelper.EXTRA_TARGET))
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
