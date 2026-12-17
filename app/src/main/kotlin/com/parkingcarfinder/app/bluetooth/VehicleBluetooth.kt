package com.parkingcarfinder.app.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PairedVehicle(
    val name: String,
    val address: String,
)

object VehicleBluetooth {
    fun hasConnectPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun adapter(context: Context): BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    @SuppressLint("MissingPermission")
    fun isEnabled(context: Context): Boolean =
        hasConnectPermission(context) && runCatching { adapter(context)?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun pairedDevices(context: Context): List<PairedVehicle> {
        if (!hasConnectPermission(context)) return emptyList()
        return runCatching {
            adapter(context)?.bondedDevices.orEmpty().map { device ->
                PairedVehicle(
                    name = device.name?.takeIf { it.isNotBlank() } ?: "未命名蓝牙设备",
                    address = device.address,
                )
            }.sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun openSystemBluetoothSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
