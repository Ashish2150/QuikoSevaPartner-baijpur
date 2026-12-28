package com.quikoseva.quikosevapartner.core.notifications

import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.core.security.SessionTokens
import com.quikoseva.quikosevapartner.data.remote.apiCall
import com.quikoseva.quikosevapartner.data.remote.dto.FcmTokenRequest
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps this device's FCM registration token on the server. The token is always sent over the authenticated API;
 * the server binds it to the signed-in partner and this app, so a token can never be attached to someone else.
 */
@Singleton
class DeviceRegistrar @Inject constructor(
    private val api: PartnerApi,
    private val tokens: SessionTokens,
) {
    /** The device's current FCM token, or null when Google Play services / Firebase is unavailable. */
    suspend fun currentToken(): String? = withTimeoutOrNull(10_000) {
        runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
    }

    /** Registers [token] (or the current token) for the signed-in partner. No-op when signed out. */
    suspend fun register(token: String? = null): Result<Unit> {
        if (tokens.load() == null) return Result.success(Unit)
        var resolved = token ?: currentToken()
        for (wait in listOf(2000L, 8000L, 30000L)) {
            if (resolved != null) break
            kotlinx.coroutines.delay(wait)
            if (tokens.load() == null) return Result.success(Unit)
            resolved = currentToken()
        }
        val value = resolved ?: return Result.failure(IllegalStateException("No FCM token available"))
        return apiCall(retries = 2) {
            api.registerFcmToken(FcmTokenRequest(token = value, deviceLabel = Build.MODEL?.take(100), platform = "android"))
        }
    }
}
