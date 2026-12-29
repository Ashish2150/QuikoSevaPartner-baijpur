package com.quikoseva.quikosevapartner.data.remote

import android.content.Context
import android.os.Build
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.quikoseva.quikosevapartner.BuildConfig
import com.quikoseva.quikosevapartner.CurrentActivity
import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import com.quikoseva.quikosevapartner.core.network.SessionEvents
import com.quikoseva.quikosevapartner.core.notifications.DeviceRegistrar
import com.quikoseva.quikosevapartner.core.security.SessionTokens
import com.quikoseva.quikosevapartner.core.security.Tokens
import com.quikoseva.quikosevapartner.data.GoogleSignInService
import com.quikoseva.quikosevapartner.data.remote.dto.GoogleLoginRequest
import com.quikoseva.quikosevapartner.data.remote.dto.LogoutRequest
import com.quikoseva.quikosevapartner.domain.PartnerAccount
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Partner sign-in against the QuikoSeva backend.
 *
 * Credential Manager returns a Google ID token, Firebase Auth exchanges it for a *Firebase* ID token, and only that
 * token is sent to the backend, which verifies it with the Firebase Admin SDK and checks the e-mail against the
 * admin-managed partner allow-list. The user id and role come from the server's response, never from the client.
 */
@Singleton
class RemoteGoogleSignInService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: PartnerApi,
    private val tokens: SessionTokens,
    private val currentActivity: CurrentActivity,
    private val registrar: DeviceRegistrar,
) : GoogleSignInService {

    override suspend fun signIn(): Result<PartnerAccount> = try {
        val firebaseIdToken = obtainFirebaseIdToken()
        val auth = api.googleLogin(GoogleLoginRequest(firebaseIdToken, Build.MODEL?.take(100), "android"))
        if (auth.user.role != "partner") {
            throw AppException.Forbidden("This account cannot use the partner app.", "WRONG_ROLE")
        }
        tokens.save(Tokens(auth.accessToken, auth.refreshToken, System.currentTimeMillis() + auth.expiresInSeconds * 1000))
        Result.success(PartnerAccount(id = auth.user.id, name = auth.user.name, email = auth.user.email))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        // Never keep a Firebase session for an account the backend refused.
        runCatching { FirebaseAuth.getInstance().signOut() }
        Result.failure(mapFailure(e))
    }

    private fun mapFailure(e: Throwable): Throwable = when (e) {
        is GetCredentialCancellationException -> AppException.Validation("Sign-in closed before Google returned an account. Tap again to try another picker.")
        is NoCredentialException -> AppException.Validation("Google could not offer an account. Check Google Play services and your Google account, then try again.")
        is GetCredentialException -> AppException.Validation("Google sign-in is unavailable right now. Please try again.")
        is GoogleIdTokenParsingException -> AppException.Validation("Google sign-in returned an unexpected response.")
        is FirebaseNetworkException -> AppException.NoInternet()
        is FirebaseException -> AppException.Validation("Google sign-in could not be completed.")
        is AppException -> e
        is HttpException -> signInHttpFailure(e)
        else -> e.toAppException()
    }

    private fun signInHttpFailure(e: HttpException): Throwable {
        val error = e.toApiError()
        return when {
            error.code == PARTNER_NOT_ALLOWED -> AppException.Forbidden(NOT_AUTHORISED_MESSAGE, PARTNER_NOT_ALLOWED)
            // The server refused this account; show its reason (e.g. suspended account).
            e.code() == 401 || e.code() == 403 ->
                AppException.Validation(error.message.ifBlank { "Google sign-in could not be verified. Please try again." })
            else -> e.toAppException()
        }
    }

    private val tryAllAccountsNext = java.util.concurrent.atomic.AtomicBoolean(false)

    private suspend fun obtainFirebaseIdToken(): String {
        val activity = currentActivity.activity ?: throw AppException.Validation("Please try again.")
        val webClientId = webClientId()
        if (webClientId.isBlank()) throw AppException.Validation("Google sign-in is not configured for this build yet.")
        // The user tapped the Google button. Offer the full account picker, including Add account.
        val manager = CredentialManager.create(activity)
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
            .build()
        fun allAccountsRequest(): GetCredentialRequest {
            val option = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .build()
            return GetCredentialRequest.Builder().addCredentialOption(option).build()
        }

        // A cancellation must never reopen a prompt. Switch only on a new user tap.
        val alternate = tryAllAccountsNext.getAndSet(false)
        val credential = try {
            try {
                val first = if (alternate) allAccountsRequest() else request
                manager.getCredential(activity, first).credential
            } catch (_: NoCredentialException) {
                val other = if (alternate) request else allAccountsRequest()
                manager.getCredential(activity, other).credential
            }
        } catch (cancelled: GetCredentialCancellationException) {
            tryAllAccountsNext.set(!alternate)
            throw cancelled
        }
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw AppException.Validation("Google sign-in returned an unexpected response.")
        }
        val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        val firebaseUser = FirebaseAuth.getInstance()
            .signInWithCredential(GoogleAuthProvider.getCredential(googleIdToken, null)).await().user
            ?: throw AppException.Validation("Google sign-in could not be completed.")
        return firebaseUser.getIdToken(true).await().token ?: throw AppException.Validation("Google sign-in could not be completed.")
    }

    /** `QUIKOSEVA_WEB_CLIENT_ID`, or the `default_web_client_id` generated by google-services.json once Google sign-in is enabled. */
    private fun webClientId(): String {
        if (BuildConfig.WEB_CLIENT_ID.isNotBlank()) return BuildConfig.WEB_CLIENT_ID
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (id != 0) context.getString(id) else ""
    }

    override suspend fun signOut() {
        // Best effort: tell the server (ends the session and unregisters this device's push token), but never block sign-out.
        val fcm = withTimeoutOrNull(3_000) { registrar.currentToken() }
        withTimeoutOrNull(6_000) { apiCall { api.logout(LogoutRequest(fcm)) } }
        endLocalSession()
    }

    /** Clears everything local: tokens (and the Keystore key), the Firebase user, Credential Manager state. */
    suspend fun endLocalSession() {
        tokens.clear()
        runCatching { FirebaseAuth.getInstance().signOut() }
        runCatching {
            val activity = currentActivity.activity
            if (activity != null) CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
        }
    }

    companion object {
        const val PARTNER_NOT_ALLOWED = "PARTNER_NOT_ALLOWED"
        const val NOT_AUTHORISED_MESSAGE =
            "This Google account is not authorised to use QuikoSeva Partner. Ask QuikoSeva support to add your e-mail, then try again."
    }
}
