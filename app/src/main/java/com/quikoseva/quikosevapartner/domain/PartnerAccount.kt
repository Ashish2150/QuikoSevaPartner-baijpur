package com.quikoseva.quikosevapartner.domain

/** The signed-in partner, as returned by the sign-in provider. */
data class PartnerAccount(
    val id: String,
    val name: String,
    val email: String,
) {
    val principal: PartnerPrincipal get() = PartnerPrincipal(id, PartnerRole.PARTNER)

    val initials: String
        get() = name.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "P" }
}

/** Authentication state of the app. [Loading] is only seen while the stored session is being read. */
sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class SignedIn(val account: PartnerAccount) : SessionState
}
