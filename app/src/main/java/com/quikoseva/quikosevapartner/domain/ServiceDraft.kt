package com.quikoseva.quikosevapartner.domain

/** Limits shared by the forms and their validation. */
object CatalogLimits {
    const val MAX_IMAGES = 6
    const val MAX_PACKAGES = 6
    const val NAME_MIN = 3
    const val NAME_MAX = 80
    const val SHORT_DESCRIPTION_MAX = 120
    const val DESCRIPTION_MIN = 20
    const val DESCRIPTION_MAX = 1000
    const val CATEGORY_NAME_MAX = 40
    const val CATEGORY_SHORT_NAME_MAX = 20
    const val CATEGORY_DESCRIPTION_MAX = 200
    const val MAX_PRICE = 10_000_000L
    const val MAX_EXPERIENCE_YEARS = 60
}

/** Keys used to attach a validation message to a form field. */
object FormKeys {
    const val NAME = "name"
    const val CATEGORY = "category"
    const val SHORT_DESCRIPTION = "shortDescription"
    const val DESCRIPTION = "description"
    const val IMAGES = "images"
    const val PRICE = "price"
    const val PRICE_UNIT = "priceUnit"
    const val VISITING_CHARGE = "visitingCharge"
    const val TRAVEL_CHARGE = "travelCharge"
    const val MATERIAL_CHARGE = "materialCharge"
    const val DURATION = "duration"
    const val EXPERIENCE = "experience"
    const val PACKAGES = "packages"
    const val SLOTS = "slots"
    const val SHORT_NAME = "shortName"
    const val VALID_UNTIL = "validUntil"
    const val INCLUDED = "included"

    /** A problem with the whole form (for example the server was unreachable); the reason is shown as a message. */
    const val FORM = "form"
}

data class CategoryDraft(
    val name: String = "",
    val shortName: String = "",
    val iconKey: String = CategoryIcons.DEFAULT,
    val imageUri: String = "",
    val description: String = "",
) : java.io.Serializable {
    fun validate(): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        val trimmedName = name.trim()
        when {
            trimmedName.length < 2 -> errors[FormKeys.NAME] = "Enter the category name."
            trimmedName.length > CatalogLimits.CATEGORY_NAME_MAX ->
                errors[FormKeys.NAME] = "Use at most ${CatalogLimits.CATEGORY_NAME_MAX} characters."
        }
        val trimmedShort = shortName.trim()
        when {
            trimmedShort.isEmpty() -> errors[FormKeys.SHORT_NAME] = "Enter a short label for the home grid."
            trimmedShort.length > CatalogLimits.CATEGORY_SHORT_NAME_MAX ->
                errors[FormKeys.SHORT_NAME] = "Use at most ${CatalogLimits.CATEGORY_SHORT_NAME_MAX} characters."
        }
        if (description.trim().length > CatalogLimits.CATEGORY_DESCRIPTION_MAX) {
            errors[FormKeys.DESCRIPTION] = "Use at most ${CatalogLimits.CATEGORY_DESCRIPTION_MAX} characters."
        }
        if (imageUri.isBlank()) errors[FormKeys.IMAGES] = "Add a category image."
        return errors
    }

    fun toCategory(id: String) = ServiceCategory(
        id = id,
        name = name.trim(),
        shortName = shortName.trim(),
        iconKey = iconKey,
        imageUri = imageUri,
        description = description.trim(),
    )

    companion object {
        fun from(category: ServiceCategory) = CategoryDraft(
            name = category.name,
            shortName = category.shortName,
            iconKey = category.iconKey,
            imageUri = category.imageUri,
            description = category.description,
        )
    }
}

data class PackageDraft(
    val id: String,
    val name: String = "",
    val price: String = "",
    val description: String = "",
) : java.io.Serializable {
    fun validate(): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        if (name.trim().length < 2) errors[FormKeys.NAME] = "Enter the package name."
        val amount = price.trim().toLongOrNull()
        if (amount == null || amount < 0 || amount > CatalogLimits.MAX_PRICE) {
            errors[FormKeys.PRICE] = "Enter a valid price of zero or more."
        }
        return errors
    }

    fun toPackage() = ServicePackage(id, name.trim(), price.trim().toLong(), description.trim())

    companion object {
        fun from(item: ServicePackage) = PackageDraft(item.id, item.name, item.price.toString(), item.description)
    }
}

data class ServiceDraft(
    val name: String = "",
    val categoryId: String = "",
    val shortDescription: String = "",
    val description: String = "",
    val images: List<String> = emptyList(),
    val bookingModel: BookingModel = BookingModel.FIXED,
    val startingPrice: String = "",
    val priceUnit: String = BookingModel.FIXED.defaultUnit,
    val visitingCharge: String = "",
    val travelCharge: String = "",
    val materialCharge: String = "",
    val durationLabel: String = "",
    val experienceYears: String = "",
    val packages: List<ServicePackage> = emptyList(),
    /** One inclusion per line. */
    val inclusions: String = "",
    /** One exclusion per line. */
    val exclusions: String = "",
    val cancellationPolicy: String = DEFAULT_CANCELLATION_POLICY,
    val urgentAvailable: Boolean = false,
    val active: Boolean = true,
    val timeSlots: Set<String> = TimeSlots.all.toSet(),
) : java.io.Serializable {
    fun validate(): Map<String, String> {
        val errors = linkedMapOf<String, String>()
        val trimmedName = name.trim()
        when {
            trimmedName.length < CatalogLimits.NAME_MIN -> errors[FormKeys.NAME] = "Enter the service name."
            trimmedName.length > CatalogLimits.NAME_MAX ->
                errors[FormKeys.NAME] = "Use at most ${CatalogLimits.NAME_MAX} characters."
        }
        if (categoryId.isBlank()) errors[FormKeys.CATEGORY] = "Choose a category."
        val short = shortDescription.trim()
        when {
            short.isEmpty() -> errors[FormKeys.SHORT_DESCRIPTION] = "Enter a short description."
            short.length > CatalogLimits.SHORT_DESCRIPTION_MAX ->
                errors[FormKeys.SHORT_DESCRIPTION] = "Use at most ${CatalogLimits.SHORT_DESCRIPTION_MAX} characters."
        }
        val long = description.trim()
        when {
            long.length < CatalogLimits.DESCRIPTION_MIN ->
                errors[FormKeys.DESCRIPTION] = "Describe the service in at least ${CatalogLimits.DESCRIPTION_MIN} characters."
            long.length > CatalogLimits.DESCRIPTION_MAX ->
                errors[FormKeys.DESCRIPTION] = "Use at most ${CatalogLimits.DESCRIPTION_MAX} characters."
        }
        if (images.isEmpty()) errors[FormKeys.IMAGES] = "Add at least one service image."
        val price = startingPrice.trim().toLongOrNull()
        if (price == null || price < 0 || price > CatalogLimits.MAX_PRICE) {
            errors[FormKeys.PRICE] = "Enter a valid price of zero or more."
        }
        if (priceUnit.trim().isEmpty()) errors[FormKeys.PRICE_UNIT] = "Enter what the price is for, such as visit or hour."
        validateCharge(visitingCharge, FormKeys.VISITING_CHARGE, errors)
        validateCharge(travelCharge, FormKeys.TRAVEL_CHARGE, errors)
        validateCharge(materialCharge, FormKeys.MATERIAL_CHARGE, errors)
        if (experienceYears.isNotBlank()) {
            val years = experienceYears.trim().toIntOrNull()
            if (years == null || years !in 0..CatalogLimits.MAX_EXPERIENCE_YEARS) {
                errors[FormKeys.EXPERIENCE] = "Enter years between 0 and ${CatalogLimits.MAX_EXPERIENCE_YEARS}."
            }
        }
        if (bookingModel == BookingModel.PACKAGE && packages.isEmpty()) {
            errors[FormKeys.PACKAGES] = "Add at least one package."
        }
        if (bookingModel.needsTimeSlot && timeSlots.isEmpty()) {
            errors[FormKeys.SLOTS] = "Choose at least one time slot."
        }
        return errors
    }

    private fun validateCharge(value: String, key: String, errors: MutableMap<String, String>) {
        if (value.isBlank()) return
        val amount = value.trim().toLongOrNull()
        if (amount == null || amount < 0 || amount > CatalogLimits.MAX_PRICE) {
            errors[key] = "Enter an amount of zero or more."
        }
    }

    fun toService(id: String) = PartnerService(
        id = id,
        categoryId = categoryId,
        name = name.trim(),
        shortDescription = shortDescription.trim(),
        description = description.trim(),
        images = images,
        bookingModel = bookingModel,
        startingPrice = startingPrice.trim().toLong(),
        priceUnit = priceUnit.trim(),
        visitingCharge = visitingCharge.trim().toLongOrNull() ?: 0,
        travelCharge = travelCharge.trim().toLongOrNull() ?: 0,
        materialCharge = materialCharge.trim().toLongOrNull() ?: 0,
        durationLabel = durationLabel.trim(),
        experienceYears = experienceYears.trim().toIntOrNull() ?: 0,
        packages = if (bookingModel == BookingModel.PACKAGE) packages else emptyList(),
        inclusions = lines(inclusions),
        exclusions = lines(exclusions),
        cancellationPolicy = cancellationPolicy.trim(),
        urgentAvailable = urgentAvailable,
        active = active,
        timeSlots = if (bookingModel.needsTimeSlot) timeSlots else emptySet(),
    )

    companion object {
        const val DEFAULT_CANCELLATION_POLICY =
            "Free cancellation up to 4 hours before the start time. After that a fee of up to 20% may apply."

        fun lines(text: String): List<String> =
            text.lines().map { it.trim() }.filter { it.isNotEmpty() }

        fun from(service: PartnerService) = ServiceDraft(
            name = service.name,
            categoryId = service.categoryId,
            shortDescription = service.shortDescription,
            description = service.description,
            images = service.images,
            bookingModel = service.bookingModel,
            startingPrice = service.startingPrice.toString(),
            priceUnit = service.priceUnit,
            visitingCharge = service.visitingCharge.takeIf { it > 0 }?.toString().orEmpty(),
            travelCharge = service.travelCharge.takeIf { it > 0 }?.toString().orEmpty(),
            materialCharge = service.materialCharge.takeIf { it > 0 }?.toString().orEmpty(),
            durationLabel = service.durationLabel,
            experienceYears = service.experienceYears.takeIf { it > 0 }?.toString().orEmpty(),
            packages = service.packages,
            inclusions = service.inclusions.joinToString("\n"),
            exclusions = service.exclusions.joinToString("\n"),
            cancellationPolicy = service.cancellationPolicy,
            urgentAvailable = service.urgentAvailable,
            active = service.active,
            timeSlots = service.timeSlots.ifEmpty { TimeSlots.all.toSet() },
        )
    }
}
