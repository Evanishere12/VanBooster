package com.vanbooster.app.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import rikka.shizuku.Shizuku

enum class CapabilityState { AVAILABLE, PERMISSION_REQUIRED, UNSUPPORTED, NOT_IMPLEMENTED }

data class CapabilityStatus(
    val name: String,
    val state: CapabilityState,
    val explanation: String
)

object DeviceCapabilities {
    fun gameMode(context: Context): CapabilityStatus {
        if (Build.VERSION.SDK_INT < 31) {
            return CapabilityStatus("Android Game Mode", CapabilityState.UNSUPPORTED,
                "Android 12 (API 31) or newer is required.")
        }
        if (!Shizuku.pingBinder()) {
            return CapabilityStatus("Android Game Mode", CapabilityState.PERMISSION_REQUIRED,
                "Start Shizuku, then grant VanBooster permission.")
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return CapabilityStatus("Android Game Mode", CapabilityState.PERMISSION_REQUIRED,
                "Grant VanBooster permission in the Shizuku prompt.")
        }
        return CapabilityStatus("Android Game Mode", CapabilityState.AVAILABLE,
            "Shizuku access is ready. The device/OEM may still reject individual game-mode commands.")
    }

    fun usageAccess(context: Context): CapabilityStatus =
        if (GameUsageAccess.hasAccess(context)) {
            CapabilityStatus("Automatic game detection", CapabilityState.AVAILABLE,
                "Usage Access is granted; foreground detection remains best-effort.")
        } else {
            CapabilityStatus("Automatic game detection", CapabilityState.PERMISSION_REQUIRED,
                "Enable Usage Access in Android settings.")
        }

    fun doNotDisturb(context: Context): CapabilityStatus =
        if (DoNotDisturbAccess.hasAccess(context)) {
            CapabilityStatus("Do Not Disturb", CapabilityState.AVAILABLE,
                "Notification-policy access is granted.")
        } else {
            CapabilityStatus("Do Not Disturb", CapabilityState.PERMISSION_REQUIRED,
                "Grant notification-policy access in Android settings.")
        }

    fun advancedNotImplemented(name: String, reason: String) =
        CapabilityStatus(name, CapabilityState.NOT_IMPLEMENTED, reason)
}
