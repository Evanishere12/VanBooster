package com.vanbooster.app.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs

data class DeviceSnapshot(
    val usedRamMb: Long, val totalRamMb: Long,
    val storageUsedGb: Double, val storageTotalGb: Double,
    val batteryPercent: Int, val charging: Boolean, val batteryTemperatureC: Double?,
    val thermal: String, val device: String, val android: String,
    val networkType: String, val internetValidated: Boolean
)

class DeviceMonitor(private val context: Context) {
    fun read(): DeviceSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memory)
        val total = memory.totalMem / 1_048_576
        val used = (total - memory.availMem / 1_048_576).coerceAtLeast(0)

        val stat = StatFs(Environment.getDataDirectory().absolutePath)
        val totalStorage = stat.totalBytes / 1_073_741_824.0
        val usedStorage = (stat.totalBytes - stat.availableBytes) / 1_073_741_824.0

        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val battery = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val temperatureTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val batteryTemperature = if (temperatureTenths >= 0) temperatureTenths / 10.0 else null

        val thermal = if (Build.VERSION.SDK_INT >= 29) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            when (pm.currentThermalStatus) {
                0 -> "Normal"
                1 -> "Light"
                2 -> "Moderate"
                3 -> "Severe"
                4 -> "Critical"
                5 -> "Emergency"
                6 -> "Shutdown"
                else -> "Unknown"
            }
        } else "Not supported"

        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities = connectivity.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        val networkType = when {
            capabilities == null -> "Offline"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "Bluetooth"
            else -> "Connected"
        }
        val internetValidated = capabilities?.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_VALIDATED
        ) == true

        return DeviceSnapshot(
            used, total, usedStorage, totalStorage, battery, bm.isCharging,
            batteryTemperature, thermal, Build.MANUFACTURER + " " + Build.MODEL,
            Build.VERSION.RELEASE ?: "Unknown", networkType, internetValidated
        )
    }
}
