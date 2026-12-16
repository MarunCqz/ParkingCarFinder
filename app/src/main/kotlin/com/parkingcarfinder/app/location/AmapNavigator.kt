package com.parkingcarfinder.app.location

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.parkingcarfinder.app.data.ParkingLocation
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Prefer AMap's native marker page and explicitly target the installed app.
 * Linking to the HTTPS URI first lets Android/browsers intercept it, which is
 * why some devices stayed in a browser even with AMap installed.
 */
object AmapNavigator {
    private const val AMAP_PACKAGE = "com.autonavi.minimap"

    fun open(
        context: Context,
        location: ParkingLocation,
        label: String,
    ): Result<Unit> {
        val gcj = Wgs84ToGcj02.convert(location.latitude, location.longitude)
        val gcjLat = String.format(Locale.US, "%.6f", gcj.first)
        val gcjLon = String.format(Locale.US, "%.6f", gcj.second)
        val rawLat = String.format(Locale.US, "%.6f", location.latitude)
        val rawLon = String.format(Locale.US, "%.6f", location.longitude)
        val encodedName = Uri.encode(label)
        val encodedSource = Uri.encode("泊记")

        val nativeUris = listOf(
            "androidamap://viewMap?sourceApplication=$encodedSource&poiname=$encodedName&lat=$gcjLat&lon=$gcjLon&dev=0",
            "amapuri://viewMap?sourceApplication=$encodedSource&poiname=$encodedName&lat=$gcjLat&lon=$gcjLon&dev=0",
        )
        for (nativeUri in nativeUris) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(nativeUri)).apply {
                setPackage(AMAP_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return Result.success(Unit)
            }
        }

        // Official public marker link. First target AMap explicitly; only if the
        // installed app cannot handle its own HTTPS link do we hand it to a browser.
        val webUri = Uri.parse(
            "https://uri.amap.com/marker?position=$rawLon,$rawLat" +
                "&name=$encodedName&coordinate=wgs84&callnative=1&src=boji",
        )
        val amapWebIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
            setPackage(AMAP_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(amapWebIntent) }.isSuccess) {
            return Result.success(Unit)
        }
        val browserIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(browserIntent) }
            .fold(
                onSuccess = { Result.success(Unit) },
                onFailure = { Result.failure(IllegalStateException("未找到高德地图或可用的浏览器")) },
            )
    }
}

/** Offline conversion from Android GPS WGS-84 to AMap's GCJ-02 in mainland China. */
object Wgs84ToGcj02 {
    private const val A = 6_378_245.0
    private const val EE = 0.00669342162296594323

    fun convert(latitude: Double, longitude: Double): Pair<Double, Double> {
        if (outOfChina(latitude, longitude)) return latitude to longitude
        var dLat = transformLat(longitude - 105.0, latitude - 35.0)
        var dLon = transformLon(longitude - 105.0, latitude - 35.0)
        val radLat = latitude / 180.0 * Math.PI
        var magic = sin(radLat)
        magic = 1 - EE * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = dLat * 180.0 / ((A * (1 - EE)) / (magic * sqrtMagic) * Math.PI)
        dLon = dLon * 180.0 / (A / sqrtMagic * cos(radLat) * Math.PI)
        return (latitude + dLat) to (longitude + dLon)
    }

    private fun outOfChina(latitude: Double, longitude: Double): Boolean =
        longitude < 72.004 || longitude > 137.8347 || latitude < 0.8293 || latitude > 55.8271

    private fun transformLat(x: Double, y: Double): Double {
        var value = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y +
            0.1 * x * y + 0.2 * sqrt(kotlin.math.abs(x))
        value += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        value += (20.0 * sin(y * Math.PI) + 40.0 * sin(y / 3.0 * Math.PI)) * 2.0 / 3.0
        value += (160.0 * sin(y / 12.0 * Math.PI) + 320.0 * sin(y * Math.PI / 30.0)) * 2.0 / 3.0
        return value
    }

    private fun transformLon(x: Double, y: Double): Double {
        var value = 300.0 + x + 2.0 * y + 0.1 * x * x +
            0.1 * x * y + 0.1 * sqrt(kotlin.math.abs(x))
        value += (20.0 * sin(6.0 * x * Math.PI) + 20.0 * sin(2.0 * x * Math.PI)) * 2.0 / 3.0
        value += (20.0 * sin(x * Math.PI) + 40.0 * sin(x / 3.0 * Math.PI)) * 2.0 / 3.0
        value += (150.0 * sin(x / 12.0 * Math.PI) + 300.0 * sin(x / 30.0 * Math.PI)) * 2.0 / 3.0
        return value
    }
}
