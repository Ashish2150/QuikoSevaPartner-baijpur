package com.quikoseva.quikosevapartner.core.common

import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Qualifier

/**
 * JSON used on the wire. Null properties are omitted (the backend's validators treat `null` as an invalid value for
 * optional fields) and unknown keys / enum values are tolerated so a newer server never crashes an older app.
 */
val ApiJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = false
    explicitNulls = false
    coerceInputValues = true
}

/** Typed application errors. The UI shows [message] directly, so every message is written for the partner. */
sealed class AppException(message: String) : Exception(message) {
    class NoInternet : AppException("No internet connection. Please check your network and try again.")
    class SessionExpired : AppException("Your session has expired. Please sign in again.")
    class Validation(message: String) : AppException(message)
    class NotFound(message: String = "We could not find what you were looking for.") : AppException(message)

    /** [code] is the backend's machine readable error code, for example `BOOKING_ALREADY_TAKEN`. */
    class Conflict(message: String, val code: String = "") : AppException(message)
    class Forbidden(message: String, val code: String = "") : AppException(message)
    class Server(message: String = "Something went wrong. Please try again.") : AppException(message)
}

fun Throwable.userMessage(): String = when (this) {
    is AppException -> message ?: "Something went wrong."
    is IOException -> AppException.NoInternet().message!!
    else -> "Something went wrong. Please try again."
}

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ApplicationScope
