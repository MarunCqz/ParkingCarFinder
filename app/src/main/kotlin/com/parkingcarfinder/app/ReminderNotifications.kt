package com.parkingcarfinder.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object ReminderNotifications {
    const val EXTRA_OPEN_NEW_RECORD = "open_new_record"
    private const val CHANNEL_ID = "parking_reminder_v2"
    private const val REMINDER_ID = 2108

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "停车提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "绑定的车载蓝牙断开后提醒记录车位"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun canPost(context: Context): Boolean {
        val runtimeAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return runtimeAllowed && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showSimulatedDisconnect(context: Context): Boolean {
        return showDisconnect(context, "点一下，拍下车位号和附近标识", simulated = true)
    }

    fun showRealDisconnect(context: Context, vehicleName: String): Boolean {
        val detail = if (vehicleName.isBlank()) "点一下，拍下车位号和附近标识" else "已断开 $vehicleName，点一下记录车位"
        return showDisconnect(context, detail, simulated = false)
    }

    private fun showDisconnect(
        context: Context,
        contentText: String,
        simulated: Boolean,
    ): Boolean {
        if (!canPost(context)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            action = if (simulated) {
                "com.parkingcarfinder.app.SIMULATED_REMINDER"
            } else {
                "com.parkingcarfinder.app.BLUETOOTH_REMINDER"
            }
            putExtra(EXTRA_OPEN_NEW_RECORD, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2108,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_parking_notification)
            .setContentTitle("可能刚刚停车？")
            .setContentText(contentText)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(REMINDER_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancelReminder(context: Context) {
        NotificationManagerCompat.from(context).cancel(REMINDER_ID)
    }
}
