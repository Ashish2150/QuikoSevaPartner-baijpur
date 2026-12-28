package com.quikoseva.quikosevapartner.data

import com.quikoseva.quikosevapartner.domain.PartnerAccount

/** Authentication through Google and the QuikoSeva backend. */
interface GoogleSignInService {
    suspend fun signIn(): Result<PartnerAccount>
    suspend fun signOut()
}
