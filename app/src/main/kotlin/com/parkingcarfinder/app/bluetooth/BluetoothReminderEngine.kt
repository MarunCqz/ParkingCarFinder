package com.parkingcarfinder.app.bluetooth

import android.content.Context
import com.parkingcarfinder.app.ReminderNotifications
import com.parkingcarfinder.app.data.FrequentPlaceKind
import com.parkingcarfinder.app.data.ParkingRepository
import com.parkingcarfinder.app.location.FrequentPlaceRules
import com.parkingcarfinder.app.location.ParkingLocationProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

data class ReminderDelivery(
    val sent: Boolean,
    val message: String,
)

/** Shared real/simulated disconnect policy; location is sampled only on this event. */
object BluetoothReminderEngine {
    private val eventLock = Mutex()
    private const val DUPLICATE_WINDOW_MS = 8_000L
    private const val RECONNECT_WINDOW_MS = 30_000L

    suspend fun handleAclEvent(
        context: Context,
        address: String,
        connected: Boolean,
    ) = eventLock.withLock {
        val repository = ParkingRepository(context.applicationContext)
        val preferences = repository.preferences.first()
        if (!address.equals(preferences.vehicleAddress, ignoreCase = true)) return@withLock
        val now = System.currentTimeMillis()
        if (connected) {
            val elapsed = now - preferences.lastDisconnectAt
            if (elapsed in 0..RECONNECT_WINDOW_MS) {
                ReminderNotifications.cancelReminder(context)
            }
            return@withLock
        }
        val duplicateElapsed = now - preferences.lastDisconnectAt
        if (duplicateElapsed in 0..DUPLICATE_WINDOW_MS) return@withLock
        repository.setLastDisconnectAt(now)

        if (shouldSuppressAtFrequentPlace(context, preferences) != null) return@withLock
        ReminderNotifications.showRealDisconnect(context, preferences.vehicleName.orEmpty())
    }

    suspend fun simulate(context: Context): ReminderDelivery = eventLock.withLock {
        if (!ReminderNotifications.canPost(context)) {
            return@withLock ReminderDelivery(false, "请先允许通知权限")
        }
        val preferences = ParkingRepository(context.applicationContext).preferences.first()
        val matched = shouldSuppressAtFrequentPlace(context, preferences)
        if (matched != null) {
            return@withLock ReminderDelivery(
                sent = false,
                message = "已识别在${matched.label}附近，本次自动提醒已跳过；仍可手动记录车位",
            )
        }
        val sent = ReminderNotifications.showSimulatedDisconnect(context)
        ReminderDelivery(
            sent = sent,
            message = if (sent) "已发送模拟提醒，点击通知会打开记录页" else "通知被系统关闭，请检查通知设置",
        )
    }

    private suspend fun shouldSuppressAtFrequentPlace(
        context: Context,
        preferences: com.parkingcarfinder.app.data.AppPreferences,
    ): FrequentPlaceKind? {
        if (preferences.home == null && preferences.company == null) return null
        if (!ParkingLocationProvider.hasPermission(context)) return null
        val location = withTimeoutOrNull(8_000L) {
            ParkingLocationProvider.currentLocation(context).getOrNull()
        } ?: return null
        return FrequentPlaceRules.matchingPlace(
            location = location,
            home = preferences.home,
            company = preferences.company,
        )
    }
}
