package com.parkingcarfinder.app.location

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.parkingcarfinder.app.data.ParkingLocation
import java.util.Locale

/**
 * Opens the official AMap web marker URI. With callnative=1 AMap's own links
 * open the installed AMap app when available and otherwise continue on the web.
 * Marker links are public URI calls and do not need an open-platform SDK key.
 */
object AmapNavigator {
    fun open(
        context: Context,
        location: ParkingLocation,
        label: String,
    ): Result<Unit> {
        val lat = String.format(Locale.US, "%.6f", location.latitude)
        val lon = String.format(Locale.US, "%.6f", location.longitude)
        val uri = Uri.parse(
            "https://uri.amap.com/marker?position=$lon,$lat" +
                "&name=${Uri.encode(label)}&coordinate=wgs84&callnative=1&src=boji",
        )
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("未找到可打开高德地图链接的应用"))
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }
}
