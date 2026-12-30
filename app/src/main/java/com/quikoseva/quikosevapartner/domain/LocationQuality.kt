package com.quikoseva.quikosevapartner.domain

internal object LocationQuality {
    fun usable(lat: Double, lng: Double, ageMillis: Long, accuracyMeters: Float): Boolean =
        lat in -90.0..90.0 && lng in -180.0..180.0 &&
            ageMillis in 0L..60_000L && accuracyMeters > 0f && accuracyMeters <= 100f
}
