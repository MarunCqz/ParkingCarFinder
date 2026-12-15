package com.parkingcarfinder.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParkingRulesTest {
    @Test
    fun expiry_isSevenDaysAfterCreationByDefault() {
        val created = 1_000_000L
        assertEquals(created + 7 * ParkingRules.DAY_MILLIS, ParkingRules.expiryFrom(created))
    }

    @Test
    fun retention_usesSupportedDayOptions() {
        val created = 1_000_000L
        assertEquals(created + 3 * ParkingRules.DAY_MILLIS, ParkingRules.expiryFrom(created, 3))
        assertEquals(created + 30 * ParkingRules.DAY_MILLIS, ParkingRules.expiryFrom(created, 30))
    }

    @Test
    fun extension_startsFromCurrentTime() {
        val now = 8_000_000L
        assertEquals(now + 7 * ParkingRules.DAY_MILLIS, ParkingRules.extensionFrom(now, 7))
    }

    @Test
    fun recordRequiresPhotoOrLocationText() {
        assertFalse(RecordDraft().isValid)
        assertTrue(RecordDraft(floor = "B2").isValid)
        assertTrue(RecordDraft(photoPaths = listOf("/tmp/photo.jpg")).isValid)
    }
}
