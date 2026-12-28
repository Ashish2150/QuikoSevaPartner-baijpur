package com.quikoseva.quikosevapartner.domain

/** Partner-wide settings. The radius applies to every service; it is not configured per service. */
data class PartnerSettings(
    val serviceAreaLabel: String = "",
    val serviceRadiusKm: Int = ServiceRadius.DEFAULT,
    /** Normalised (trimmed, lower-case) e-mail addresses that may not book. */
    val blockedEmails: Set<String> = emptySet(),
)

object ServiceRadius {
    const val MIN = 1
    const val MAX = 100
    const val DEFAULT = 10
    val presets = listOf(5, 10, 25, 50, 100)

    fun coerce(km: Int): Int = km.coerceIn(MIN, MAX)
}

/** [FAILED]: the server could not be reached or refused; nothing changed and the reason was shown to the partner. */
enum class BlockResult { BLOCKED, INVALID, ALREADY_BLOCKED, FAILED }

object EmailRules {
    private val pattern = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$")

    fun normalize(email: String): String = email.trim().lowercase()

    fun isValid(email: String): Boolean {
        val value = normalize(email)
        return value.length <= 254 && pattern.matches(value)
    }
}

/** Decides whether a customer may access or book this partner's services. */
object CustomerAccessPolicy {
    fun isBlocked(email: String?, settings: PartnerSettings): Boolean =
        !email.isNullOrBlank() && EmailRules.normalize(email) in settings.blockedEmails

    fun canBook(email: String?, settings: PartnerSettings): Boolean = !isBlocked(email, settings)
}
