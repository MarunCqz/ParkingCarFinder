package com.parkingcarfinder.app.location

import com.parkingcarfinder.app.data.FrequentPlaceKind
import com.parkingcarfinder.app.data.ParkingLocation
import com.parkingcarfinder.app.data.SavedPlace
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object FrequentPlaceRules {
    const val DEFAULT_RADIUS_METERS = 1_000.0

    fun matchingPlace(
        location: ParkingLocation,
        home: SavedPlace?,
        company: SavedPlace?,
        radiusMeters: Double = DEFAULT_RADIUS_METERS,
    ): FrequentPlaceKind? {
        val homeDistance = home?.let { distanceMeters(location.latitude, location.longitude, it.latitude, it.longitude) }
        val companyDistance = company?.let { distanceMeters(location.latitude, location.longitude, it.latitude, it.longitude) }
        return when {
            homeDistance != null && homeDistance <= radiusMeters -> FrequentPlaceKind.HOME
            companyDistance != null && companyDistance <= radiusMeters -> FrequentPlaceKind.COMPANY
            else -> null
        }
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return earthRadius * 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
