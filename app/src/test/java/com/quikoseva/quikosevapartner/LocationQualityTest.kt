package com.quikoseva.quikosevapartner

import com.quikoseva.quikosevapartner.domain.LocationQuality
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationQualityTest {
    @Test fun currentPreciseFixIsUsable() {
        assertTrue(LocationQuality.usable(25.338, 82.156, 300L, 12f))
        assertTrue(LocationQuality.usable(-90.0, 180.0, 60_000L, 100f))
    }

    @Test fun invalidFixDoesNotReplaceSavedBase() {
        assertFalse(LocationQuality.usable(Double.NaN, 82.0, 0, 10f))
        assertFalse(LocationQuality.usable(91.0, 82.0, 0, 10f))
        assertFalse(LocationQuality.usable(25.0, -181.0, 0, 10f))
        assertFalse(LocationQuality.usable(25.0, 82.0, 60_001L, 10f))
        assertFalse(LocationQuality.usable(25.0, 82.0, -1L, 10f))
        assertFalse(LocationQuality.usable(25.0, 82.0, 0, 0f))
        assertFalse(LocationQuality.usable(25.0, 82.0, 0, 101f))
    }
}
