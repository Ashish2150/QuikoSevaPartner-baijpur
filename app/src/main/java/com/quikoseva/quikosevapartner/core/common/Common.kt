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
    // A failed request alone cannot establish whether the device is offline.
    class NoInternet(message: String = "Could not connect to QuikoSeva. Please try again.") : AppException(message)
    class SessionExpired : AppException("Your session has expired. Please sign in again.")
    class Validation(message: String) : AppException(message)
    class NotFound(message: String = "We could not find what you were looking for.") : AppException(message)

    /** [code] is the backend's machine readable error code, for example `BOOKING_ALREADY_TAKEN`. */
    class Conflict(message: String, val code: String = "") : AppException(message)
    class Forbidden(message: String, val code: String = "") : AppException(message)
    class Server(message: String = "Something went wrong. Please try again.") : AppException(message)
}

fun IOException.connectionFailure(): AppException.NoInternet = when (this) {
    is java.net.SocketTimeoutException -> AppException.NoInternet("The request timed out. Please try again.")
    is javax.net.ssl.SSLException -> AppException.NoInternet("Could not establish a secure connection. Please try again later.")
    else -> AppException.NoInternet()
}

fun Throwable.userMessage(): String = when (this) {
    is AppException -> message ?: "Something went wrong."
    is IOException -> connectionFailure().message!!
    else -> "Something went wrong. Please try again."
}

@Qualifier @Retention(AnnotationRetention.BINARY) annotation class ApplicationScope
