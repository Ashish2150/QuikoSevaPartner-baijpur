package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.PartnerAccount
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Boundary to the Google sign-in provider. The current binding is [DummyGoogleSignInService]; replace it with an
 * implementation backed by Credential Manager / Google Identity Services and nothing else in the app changes.
 */
interface GoogleSignInService {
    suspend fun signIn(): Result<PartnerAccount>
    suspend fun signOut()
}

/** Stand-in for Google sign-in: always succeeds with a fixed account after a short delay. */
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

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthModule {
    @Binds
    @Singleton
    abstract fun bindGoogleSignInService(service: DummyGoogleSignInService): GoogleSignInService
}
