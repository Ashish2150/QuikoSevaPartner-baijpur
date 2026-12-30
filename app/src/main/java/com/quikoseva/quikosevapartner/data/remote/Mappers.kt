package com.quikoseva.quikosevapartner.data.remote

import com.quikoseva.quikosevapartner.core.network.ApiOrigin
import com.quikoseva.quikosevapartner.data.remote.dto.*
import com.quikoseva.quikosevapartner.domain.BookingKind
import com.quikoseva.quikosevapartner.domain.BookingModel
import com.quikoseva.quikosevapartner.domain.BookingStatus
import com.quikoseva.quikosevapartner.domain.PartnerBooking
import com.quikoseva.quikosevapartner.domain.PartnerService
import com.quikoseva.quikosevapartner.domain.PartnerSettings
import com.quikoseva.quikosevapartner.domain.ServiceCategory
import com.quikoseva.quikosevapartner.domain.ServicePackage
import com.quikoseva.quikosevapartner.domain.StatusEvent
import com.quikoseva.quikosevapartner.domain.TimeSlots
import com.quikoseva.quikosevapartner.domain.UnavailableEntry
import com.quikoseva.quikosevapartner.domain.WorkingSchedule
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private fun parseInstant(value: String, zone: ZoneId): LocalDateTime =
    runCatching { LocalDateTime.ofInstant(Instant.parse(value), zone) }.getOrElse { LocalDateTime.now(zone) }

private fun parseStatus(value: String): BookingStatus =
    BookingStatus.entries.firstOrNull { it.name == value.uppercase() } ?: BookingStatus.AWAITING_CONFIRMATION

/**
 * The server only returns bookings that were offered or assigned to the signed-in partner (everything else is a
 * 404), so every booking in a response may be shown to [partnerId]; the client-side access policy is then a second
 * layer, not the only one.
 */
fun PartnerBookingDto.toDomain(partnerId: String, zone: ZoneId = ZoneId.systemDefault()) = PartnerBooking(
    id = id,
    assignedPartnerId = partnerId,
    customerName = customerName,
    customerEmail = customerEmail,
    serviceName = serviceName,
    status = parseStatus(status),
    visitDate = runCatching { LocalDate.parse(visitDate) }.getOrElse { LocalDate.now(zone) },
    timeWindow = timeWindow,
    address = address,
    latitude = latitude,
    longitude = longitude,
    pinCode = pinCode,
    visitNote = visitNote,
    reference = reference.ifBlank { id },
    kind = BookingKind.entries.firstOrNull { it.name == kind.uppercase() } ?: BookingKind.FREE_VISIT,
    customerPhone = customerPhone,
    categoryName = categoryName,
    amount = amount?.toLong(),
    startOtp = null,
    attachments = attachments,
    history = history.map { StatusEvent(parseStatus(it.status), parseInstant(it.at, zone), it.note) },
    createdAt = parseInstant(createdAt, zone),
)

fun PartnerCategoryDto.toDomain() = ServiceCategory(
    id = id, name = name, shortName = shortName, iconKey = iconKey,
    imageUri = ApiOrigin.resolve(imageUri), description = description,
    status = status.lowercase(),
    canManage = canManage ?: status.equals("pending", ignoreCase = true),
)

fun ServiceCategory.toRequest(imageUrl: String = imageUri) = CategoryRequest(
    name = name.trim(), shortName = shortName.trim(), iconKey = iconKey, imageUri = imageUrl, description = description.trim(),
)

fun PartnerServiceDto.toDomain() = PartnerService(
    id = id,
    categoryId = categoryId,
    name = name,
    shortDescription = shortDescription,
    description = description,
    images = images.map { ApiOrigin.resolve(it) },
    bookingModel = BookingModel.entries.firstOrNull { it.name == bookingModel.uppercase() } ?: BookingModel.FIXED,
    startingPrice = startingPrice.toLong(),
    priceUnit = priceUnit,
    visitingCharge = visitingCharge.toLong(),
    travelCharge = travelCharge.toLong(),
    materialCharge = materialCharge.toLong(),
    durationLabel = durationLabel,
    experienceYears = experienceYears,
    packages = packages.map { ServicePackage(it.id, it.name, it.price.toLong(), it.description) },
    inclusions = inclusions,
    exclusions = exclusions,
    cancellationPolicy = cancellationPolicy,
    urgentAvailable = urgentAvailable,
    // A service the admin disabled is not bookable even if the partner left it switched on.
    active = active && !adminDisabled,
    timeSlots = timeSlots.filter { it in TimeSlots.all }.toSet(),
)

fun PartnerService.toRequest(imageUrls: List<String> = images) = ServiceRequest(
    categoryId = categoryId,
    name = name.trim(),
    shortDescription = shortDescription.trim(),
    description = description.trim(),
    images = imageUrls,
    bookingModel = bookingModel.name,
    startingPrice = startingPrice,
    priceUnit = priceUnit.trim(),
    visitingCharge = visitingCharge,
    travelCharge = travelCharge,
    materialCharge = materialCharge,
    durationLabel = durationLabel.trim(),
    experienceYears = experienceYears,
    packages = packages.map { PackageDto(it.id, it.name.trim(), it.price.toDouble(), it.description.trim()) },
    inclusions = inclusions,
    exclusions = exclusions,
    cancellationPolicy = cancellationPolicy.trim(),
    urgentAvailable = urgentAvailable,
    active = active,
    timeSlots = TimeSlots.all.filter { it in timeSlots },
)

fun ScheduleDto.toDomain() = WorkingSchedule(
    workingDays = workingDays.filter { it in 1..7 }.map { DayOfWeek.of(it) }.toSet(),
    slots = slots.filter { it in TimeSlots.all }.toSet(),
)

fun WorkingSchedule.toDto() = ScheduleDto(
    workingDays = workingDays.map { it.value }.sorted(),
    slots = TimeSlots.all.filter { it in slots },
)

fun UnavailableDto.toDomain() = UnavailableEntry(
    id = id,
    date = LocalDate.parse(date),
    slots = slots.toSet(),
)

fun SettingsDto.toDomain() = PartnerSettings(
    serviceAreaLabel = serviceAreaLabel,
    serviceRadiusKm = serviceRadiusKm,
    blockedEmails = blockedEmails.map { it.trim().lowercase() }.toSet(),
)
