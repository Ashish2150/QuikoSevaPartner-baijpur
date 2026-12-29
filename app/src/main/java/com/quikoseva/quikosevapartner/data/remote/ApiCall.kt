package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.common.connectionFailure
import com.quikoseva.quikosevapartner.data.remote.dto.ErrorEnvelope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Server error body, parsed once. [code] is the backend's machine readable code (e.g. `PARTNER_NOT_ALLOWED`). */
data class ApiError(val status: Int, val code: String, val message: String, val fields: Map<String, String> = emptyMap())

fun HttpException.toApiError(): ApiError {
    val envelope = runCatching {
        response()?.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let { ApiJson.decodeFromString(ErrorEnvelope.serializer(), it) }
    }.getOrNull()
    val body = envelope?.error
    // Validation errors carry the offending field messages in `details` as [{field, message}].
    val details = (body?.details as? JsonArray).orEmpty().mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val field = (obj["field"] as? JsonPrimitive)?.content ?: return@mapNotNull null
        val message = (obj["message"] as? JsonPrimitive)?.content ?: return@mapNotNull null
        field to message
    }.toMap()
    val first = details.values.firstOrNull()
    val message = when {
        body?.code == "VALIDATION_ERROR" && !first.isNullOrBlank() -> first.replaceFirstChar { it.uppercase() }
        !body?.message.isNullOrBlank() -> body!!.message
        else -> ""
    }
    return ApiError(code(), body?.code.orEmpty(), message, details)
}

/** Maps transport and HTTP failures to the app's typed [AppException]s. Never leaks raw server internals. */
fun Throwable.toAppException(): Throwable = when (this) {
    is CancellationException -> this
    is AppException -> this
    is HttpException -> {
        val e = toApiError()
        when {
            e.status == 401 -> AppException.SessionExpired()
            e.status == 403 -> AppException.Forbidden(e.message.ifBlank { "You do not have access to this." }, e.code)
            e.status == 404 -> AppException.NotFound(e.message.ifBlank { "We could not find what you were looking for." })
            e.status == 409 -> AppException.Conflict(e.message.ifBlank { "This action conflicts with the current state. Please refresh and try again." }, e.code)
            e.status == 429 -> AppException.Server("Too many attempts. Please wait a moment and try again.")
            e.status in 400..499 -> AppException.Validation(e.message.ifBlank { "Please check the details and try again." })
            else -> AppException.Server()
        }
    }
    is IOException -> connectionFailure()
    else -> AppException.Server()
}

/**
 * Runs a network call and returns a [Result] with a typed failure. Reads can pass [retries] to transparently retry
 * transport errors and 5xx responses with a short back-off. Writes must NOT retry here.
 */
suspend fun <T> apiCall(retries: Int = 0, block: suspend () -> T): Result<T> {
    var attempt = 0
    while (true) {
        try {
            return Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val retryable = when (e) {
                is javax.net.ssl.SSLException, is java.net.ProtocolException -> false
                is IOException -> true
                is HttpException -> e.code() >= 500
                else -> false
            }
            if (retryable && attempt < retries) {
                attempt++
                delay(300L * attempt)
                continue
            }
            return Result.failure(e.toAppException())
        }
    }
}

/** Convenience for repositories: unwraps [apiCall], rethrowing the typed exception for the caller to handle. */
suspend fun <T> request(retries: Int = 0, block: suspend () -> T): T = apiCall(retries, block).getOrThrow()

/** "Something changed on the server" signals (a push arrived) that make the repositories refresh. */
@Singleton
class SyncEvents @Inject constructor() {
    private val _bookings = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val bookings: SharedFlow<Unit> = _bookings.asSharedFlow()
    fun bookingsChanged() { _bookings.tryEmit(Unit) }
}
