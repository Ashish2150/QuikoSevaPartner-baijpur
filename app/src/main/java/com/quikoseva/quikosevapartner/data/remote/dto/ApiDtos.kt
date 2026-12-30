package com.quikoseva.quikosevapartner.data.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// Wire models of the QuikoSeva REST API (see the OpenAPI spec served at /api/docs).

@Serializable data class ErrorEnvelope(val error: ErrorBody? = null)
@Serializable data class ErrorBody(
    val code: String = "",
    val message: String = "",
    val details: JsonElement? = null,
    val requestId: String = "",
)
// ---- app control (maintenance mode / forced update) -------------------------------------------
@Serializable data class AppConfigDto(val maintenance: MaintenanceDto = MaintenanceDto(), val update: UpdateDto = UpdateDto())
@Serializable data class MaintenanceDto(val active: Boolean = false, val message: String = "")
@Serializable data class UpdateDto(val required: Boolean = false, val message: String = "", val storeUrl: String = "")



// ---- auth -------------------------------------------------------------------------------------
@Serializable data class GoogleLoginRequest(val idToken: String, val deviceName: String? = null, val platform: String? = null)
@Serializable data class RefreshRequest(val refreshToken: String)
@Serializable data class LogoutRequest(val fcmToken: String? = null)
@Serializable data class TokenResponse(val accessToken: String, val refreshToken: String, val expiresInSeconds: Long)
@Serializable data class AuthResponse(val accessToken: String, val refreshToken: String, val expiresInSeconds: Long, val user: UserDto)
@Serializable data class UserDto(
    val id: String,
    val role: String = "",
    val name: String = "",
    val email: String = "",
    val mobile: String = "",
    val avatarUrl: String = "",
)
@Serializable data class FcmTokenRequest(val token: String, val deviceLabel: String? = null, val platform: String? = null)

@Serializable data class PageDto<T>(
    val items: List<T> = emptyList(),
    val page: Int = 0,
    val pageSize: Int = 0,
    val total: Int = 0,
    val hasMore: Boolean = false,
)

@Serializable data class UploadResponse(val url: String)

// ---- bookings ---------------------------------------------------------------------------------
@Serializable data class StatusEventDto(val status: String = "", val at: String = "", val note: String = "")

@Serializable data class PartnerBookingDto(
    val id: String,
    val reference: String = "",
    val kind: String = "FREE_VISIT",
    val assignedPartnerId: String = "",
    val customerName: String = "",
    val customerEmail: String = "",
    val customerPhone: String = "",
    val serviceName: String = "",
    val categoryName: String = "",
    val status: String = "",
    val visitDate: String = "",
    val timeWindow: String = "",
    val address: String = "",
    val visitNote: String = "",
    val amount: Double? = null,
    val attachments: List<String> = emptyList(),
    val history: List<StatusEventDto> = emptyList(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val pinCode: String = "",
    val createdAt: String = "",
)

@Serializable data class RejectRequest(val reason: String)
@Serializable data class StatusRequest(val status: String, val note: String = "")

// ---- catalogue --------------------------------------------------------------------------------
@Serializable data class PartnerCategoryDto(
    val id: String,
    val name: String = "",
    val shortName: String = "",
    val iconKey: String = "other",
    val imageUri: String = "",
    val description: String = "",
    val status: String = "",
    val canManage: Boolean? = null,
)
@Serializable data class CategoryRequest(
    val name: String,
    val shortName: String,
    val iconKey: String,
    val imageUri: String,
    val description: String,
)

@Serializable data class PackageDto(val id: String, val name: String = "", val price: Double = 0.0, val description: String = "")
@Serializable data class PartnerServiceDto(
    val id: String,
    val categoryId: String = "",
    val name: String = "",
    val shortDescription: String = "",
    val description: String = "",
    val images: List<String> = emptyList(),
    val bookingModel: String = "FIXED",
    val startingPrice: Double = 0.0,
    val priceUnit: String = "job",
    val visitingCharge: Double = 0.0,
    val travelCharge: Double = 0.0,
    val materialCharge: Double = 0.0,
    val durationLabel: String = "",
    val experienceYears: Int = 0,
    val packages: List<PackageDto> = emptyList(),
    val inclusions: List<String> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val cancellationPolicy: String = "",
    val urgentAvailable: Boolean = false,
    val active: Boolean = true,
    val adminDisabled: Boolean = false,
    val timeSlots: List<String> = emptyList(),
)
@Serializable data class ServiceRequest(
    val categoryId: String,
    val name: String,
    val shortDescription: String,
    val description: String,
    val images: List<String>,
    val bookingModel: String,
    val startingPrice: Long,
    val priceUnit: String,
    val visitingCharge: Long,
    val travelCharge: Long,
    val materialCharge: Long,
    val durationLabel: String,
    val experienceYears: Int,
    val packages: List<PackageDto>,
    val inclusions: List<String>,
    val exclusions: List<String>,
    val cancellationPolicy: String,
    val urgentAvailable: Boolean,
    val active: Boolean,
    val timeSlots: List<String>,
)
@Serializable data class ActiveRequest(val active: Boolean)

// ---- availability and settings ----------------------------------------------------------------
/** `workingDays` use ISO numbering: 1 = Monday ... 7 = Sunday. */
@Serializable data class ScheduleDto(val workingDays: List<Int> = emptyList(), val slots: List<String> = emptyList())
@Serializable data class UnavailableDto(val id: String, val date: String, val slots: List<String> = emptyList())
@Serializable data class UnavailableRequest(val date: String, val slots: List<String>)
@Serializable data class SettingsDto(
    val serviceAreaLabel: String = "",
    val serviceRadiusKm: Int = 10,
    val blockedEmails: List<String> = emptyList(),
)
@Serializable data class AreaRequest(val label: String, val radiusKm: Int, val latitude: Double? = null, val longitude: Double? = null)
@Serializable data class BlockRequest(val email: String)

// ---- notifications ----------------------------------------------------------------------------
@Serializable data class NotificationDto(
    val id: String,
    val category: String = "",
    val title: String = "",
    val body: String = "",
    val time: String = "",
    val read: Boolean = false,
    val target: String = "",
)
@Serializable data class NotificationPageDto(
    val items: List<NotificationDto> = emptyList(),
    val page: Int = 0,
    val pageSize: Int = 0,
    val total: Int = 0,
    val hasMore: Boolean = false,
    val unread: Int = 0,
)
