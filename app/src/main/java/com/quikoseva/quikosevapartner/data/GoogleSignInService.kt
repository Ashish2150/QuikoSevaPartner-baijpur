package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.PartnerAccount
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Boundary to the sign-in provider. The app is bound to `RemoteGoogleSignInService` (Google, then the QuikoSeva
 * backend); [DummyGoogleSignInService] is a stand-in kept for tests and previews only.
 */
interface GoogleSignInService {
    suspend fun signIn(): Result<PartnerAccount>
    suspend fun signOut()
}

/** Stand-in for Google sign-in (tests only; never bound in the app): always succeeds with a fixed account. */
@Singleton
class DummyGoogleSignInService @Inject constructor() : GoogleSignInService {
    override suspend fun signIn(): Result<PartnerAccount> {
        delay(SIMULATED_LATENCY_MS)
        return Result.success(
            PartnerAccount(
                id = DUMMY_ACCOUNT_ID,
                name = "Quiko Partner",
                email = "partner@quikoseva.in",
            ),
        )
    }

    override suspend fun signOut() = Unit

    companion object {
        const val DUMMY_ACCOUNT_ID = "partner-google-dummy"
        private const val SIMULATED_LATENCY_MS = 900L
    }
}
