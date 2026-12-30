package com.quikoseva.quikosevapartner.core.appcontrol

import com.quikoseva.quikosevapartner.core.common.ApiJson
import com.quikoseva.quikosevapartner.data.remote.dto.AppConfigDto
import com.quikoseva.quikosevapartner.data.remote.dto.ErrorEnvelope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the partner app may be used right now, as decided by the admin panel's App controls (partner app only). */
sealed interface AppGate {
    data object Open : AppGate
    data class Maintenance(val message: String) : AppGate
    data class UpdateRequired(val message: String, val storeUrl: String) : AppGate
}

@Singleton
class AppControl @Inject constructor() {
    private val _gate = MutableStateFlow<AppGate>(AppGate.Open)
    val gate: StateFlow<AppGate> = _gate.asStateFlow()

    /** Applies the answer of `GET /app-config`. Maintenance wins over a forced update, as on the server. */
    fun apply(config: AppConfigDto) {
        _gate.value = when {
            config.maintenance.active -> AppGate.Maintenance(config.maintenance.message)
            config.update.required -> AppGate.UpdateRequired(config.update.message, config.update.storeUrl)
            else -> AppGate.Open
        }
    }

    /** Called with the body of a 503/426 answer; ignores errors that are not an app-control block. */
    fun reportBlocked(body: String?) {
        val error = runCatching { body?.let { ApiJson.decodeFromString(ErrorEnvelope.serializer(), it).error } }.getOrNull() ?: return
        when (error.code) {
            "MAINTENANCE_MODE" -> _gate.value = AppGate.Maintenance(error.message)
            "UPDATE_REQUIRED" -> {
                val storeUrl = ((error.details as? JsonObject)?.get("storeUrl") as? JsonPrimitive)?.content.orEmpty()
                _gate.value = AppGate.UpdateRequired(error.message, storeUrl)
            }
        }
    }
}
