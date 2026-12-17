package com.parkingcarfinder.app.data

import com.parkingcarfinder.app.location.Wgs84ToGcj02
import com.parkingcarfinder.app.location.FrequentPlaceRules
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

    @Test
    fun guidedCapture_firstStageIsMandatory_andLaterStagesCanBeSkipped() {
        assertTrue(GuidedCaptureRules.isRequired(0))
        assertFalse(GuidedCaptureRules.canSkip(0, capacity = 3))
        assertTrue(GuidedCaptureRules.canSkip(1, capacity = 3))
        assertTrue(GuidedCaptureRules.canSkip(2, capacity = 3))
    }

    @Test
    fun guidedCapture_stopsAtPhotoCapacity() {
        assertEquals(1, GuidedCaptureRules.capacity(0))
        assertEquals(2, GuidedCaptureRules.capacity(2))
        assertEquals(3, GuidedCaptureRules.capacity(10))
        assertEquals(1, GuidedCaptureRules.nextStage(0, capacity = 3))
        assertEquals(2, GuidedCaptureRules.nextStage(1, capacity = 3))
        assertEquals(null, GuidedCaptureRules.nextStage(2, capacity = 3))
        assertEquals(null, GuidedCaptureRules.nextStage(0, capacity = 1))
    }

    @Test
    fun guidedCapture_offersSupplementPromptAfterFirstPhoto() {
        assertTrue(GuidedCaptureRules.shouldAskForOptionalSupplement(0, capacity = 3))
        assertFalse(GuidedCaptureRules.shouldAskForOptionalSupplement(0, capacity = 1))
        assertFalse(GuidedCaptureRules.shouldAskForOptionalSupplement(1, capacity = 3))
    }

    @Test
    fun guidedCapture_exitSavesAfterFirstPhotoButCancelsBeforeIt() {
        assertFalse(GuidedCaptureRules.shouldSaveOnExit(false, false))
        assertTrue(GuidedCaptureRules.shouldSaveOnExit(false, true))
        assertTrue(GuidedCaptureRules.shouldSaveOnExit(true, false))
    }

    @Test
    fun parkingText_prefersExplicitAlphanumericSpotLabel() {
        val candidates = ParkingTextParser.candidates("B2层 C区\nC-128\n3号电梯厅 →")
        assertEquals("C-128", candidates.first().text)
    }

    @Test
    fun parkingText_normalizesFullWidthCharacters() {
        val candidates = ParkingTextParser.candidates("Ｃ－１２８")
        assertEquals("C-128", candidates.first().text)
    }

    @Test
    fun parkingText_keepsChineseZoneAndNumberTogether() {
        val candidates = ParkingTextParser.candidates("东区 ２３６")
        assertEquals("东区236", candidates.first().text)
    }

    @Test
    fun parkingText_acceptsAlternatingPaintedBayCodes() {
        assertEquals("B5J002", ParkingTextParser.candidates("#B5J002#").first().text)
        assertEquals("B6J029", ParkingTextParser.candidates("B6J029").first().text)
    }

    @Test
    fun mapCoordinates_convertWgs84ToGcj02OnlyInsideChina() {
        val (lat, lon) = Wgs84ToGcj02.convert(39.908823, 116.397470)
        assertTrue(lat in 39.909..39.913)
        assertTrue(lon in 116.402..116.406)
        val outside = Wgs84ToGcj02.convert(35.6762, 139.6503)
        assertEquals(35.6762, outside.first, 0.0)
        assertEquals(139.6503, outside.second, 0.0)
    }

    @Test
    fun frequentPlaces_suppressWithinOneKilometreOnly() {
        val home = SavedPlace(39.900000, 116.400000)
        val nearHome = ParkingLocation(39.905000, 116.400000, 20f, 1L)
        val farAway = ParkingLocation(39.920000, 116.400000, 20f, 1L)
        assertEquals(FrequentPlaceKind.HOME, FrequentPlaceRules.matchingPlace(nearHome, home, null))
        assertEquals(null, FrequentPlaceRules.matchingPlace(farAway, home, null))
        assertTrue(FrequentPlaceRules.distanceMeters(39.9, 116.4, 39.905, 116.4) in 500.0..600.0)
    }

}
