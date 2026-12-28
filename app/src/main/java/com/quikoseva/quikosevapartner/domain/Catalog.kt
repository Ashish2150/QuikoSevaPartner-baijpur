package com.quikoseva.quikosevapartner.domain

/** How a service is priced and booked. Matches the customer app's booking models. */
enum class BookingModel(val label: String, val hint: String, val defaultUnit: String) {
    FIXED("Fixed price", "One price for the whole service", "job"),
    VISITING("Visiting charge", "Customer pays a visit charge; work is quoted after inspection", "visit"),
    HOURLY("Hourly", "Customer pays for the hours they need", "hour"),
    DAILY("Daily", "Customer pays per day, per worker", "day"),
    PACKAGE("Package", "Customer chooses one of your packages", "package"),
    QUOTATION("Custom quotation", "You send a quote for each request", "project"),
    RENTAL("Rental", "Customer rents for the duration they need", "day"),
    MULTI_DAY("Multi-day", "Booked across several days", "day"),
    RECURRING("Recurring", "Repeats on a schedule", "visit"),
    URGENT("Urgent", "Fast response for urgent needs", "call");

    /** Day-based models are booked by date only; the customer does not pick a time slot. */
    val needsTimeSlot: Boolean get() = this != MULTI_DAY && this != RENTAL && this != DAILY
}

data class ServiceCategory(
    val id: String,
    val name: String,
    /** Short label shown on the customer home grid (for example "Electrician"). */
    val shortName: String,
    /** Key resolved to an icon; see [CategoryIcons]. */
    val iconKey: String,
    val imageUri: String,
    val description: String,
    val canManage: Boolean = false,
    val status: String = "pending",
)

data class ServicePackage(
    val id: String,
    val name: String,
    val price: Long,
    val description: String,
) : java.io.Serializable

data class PartnerService(
    val id: String,
    val categoryId: String,
    val name: String,
    val shortDescription: String,
    val description: String,
    val images: List<String>,
    val bookingModel: BookingModel,
    val startingPrice: Long,
    val priceUnit: String,
    val visitingCharge: Long,
    val travelCharge: Long,
    val materialCharge: Long,
    val durationLabel: String,
    val experienceYears: Int,
    val packages: List<ServicePackage>,
    val inclusions: List<String>,
    val exclusions: List<String>,
    val cancellationPolicy: String,
    val urgentAvailable: Boolean,
    /** Inactive services are hidden from customers. */
    val active: Boolean,
    /** Start times (see [TimeSlots]) customers can book for this service. */
    val timeSlots: Set<String>,
) {
    val thumbnail: String get() = images.firstOrNull().orEmpty()
}

/** [FAILED]: the server could not be reached or refused; nothing changed and the reason was shown to the partner. */
enum class CategoryDeleteResult { DELETED, NOT_FOUND, HAS_SERVICES, FAILED }

/** Icon keys understood by the customer app's category grid. */
object CategoryIcons {
    val all: List<Pair<String, String>> = listOf(
        "electrical" to "Electrical",
        "plumbing" to "Plumbing",
        "decoration" to "Decoration",
        "tent" to "Tent house",
        "dj" to "DJ & sound",
        "photography" to "Photography",
        "catering" to "Catering",
        "carpenter" to "Carpenter",
        "painting" to "Painting",
        "construction" to "Construction",
        "cleaning" to "Cleaning",
        "appliance" to "Appliance",
        "ac" to "AC",
        "beauty" to "Beauty",
        "agriculture" to "Agriculture",
        "vehicle" to "Vehicle",
        "transport" to "Transport",
        "equipment" to "Equipment",
        "it" to "IT",
        "education" to "Education",
        "other" to "Other",
    )
    const val DEFAULT = "other"
}
