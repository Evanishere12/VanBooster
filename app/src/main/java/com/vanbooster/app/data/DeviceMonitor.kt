package com.vanbooster.app.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs

data class DeviceSnapshot(
    val usedRamMb: Long, val totalRamMb: Long, val cpuUsagePercent: Double?,
    val storageUsedGb: Double, val storageTotalGb: Double,
    val batteryPercent: Int, val charging: Boolean, val batteryTemperatureC: Double?,
    val thermal: String, val device: String, val android: String,
    val networkType: String, val internetValidated: Boolean, val powerSaveMode: Boolean,
    val displayRefreshRateHz: Float?, val supportedRefreshRatesHz: List<Float>,
    val displayModes: List<String>
)

class DeviceMonitor(private val context: Context) {
    private var previousCpu: Pair<Long, Long>? = null

    private fun readCpuUsage(): Double? {
        return try {
            val fields = java.io.File("/proc/stat").bufferedReader().use { it.readLine() }
                .trim().split(Regex("\\s+"))
            if (fields.firstOrNull() != "cpu" || fields.size < 5) return null
            val values = fields.drop(1).map { it.toLong() }
            val idle = values[3] + (values.getOrNull(4) ?: 0L)
            val total = values.sum()
            val previous = previousCpu
            previousCpu = total to idle
            if (previous == null) null else {
                val totalDelta = total - previous.first
                val idleDelta = idle - previous.second
                if (totalDelta <= 0) null else
                    (((totalDelta - idleDelta).toDouble() / totalDelta) * 100.0).coerceIn(0.0, 100.0)
            }
        } catch (_: Exception) { null }
    }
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

        val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY)
        val supportedModes = display?.supportedModes?.toList().orEmpty()
        val supportedRates = supportedModes.map { it.refreshRate }.distinct().sorted()
        val modeLabels = supportedModes.map { "${it.physicalWidth}×${it.physicalHeight} @ ${it.refreshRate.toInt()} Hz" }.distinct()
        return DeviceSnapshot(
            used, total, readCpuUsage(), usedStorage, totalStorage, battery, bm.isCharging,
            batteryTemperature, thermal, Build.MANUFACTURER + " " + Build.MODEL,
            Build.VERSION.RELEASE ?: "Unknown", networkType, internetValidated,
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode,
            display?.refreshRate, supportedRates, modeLabels
        )
    }
}
