package com.vanbooster.app.data

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

object ShizukuAccess {
    const val REQUEST_CODE = 4201

    fun status(): String {
        return try {
            if (!Shizuku.pingBinder()) {
                "Shizuku service is not running"
            } else if (Shizuku.isPreV11()) {
                "Shizuku service version is too old"
            } else {
                val backend = when (Shizuku.getUid()) {
                    0 -> "root"
                    2000 -> "ADB shell"
                    else -> "UID " + Shizuku.getUid()
                }
                val permission = if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                    "permission granted"
                } else {
                    "permission not granted"
                }
                "Connected • $backend • $permission"
            }
        } catch (_: SecurityException) {
            "Connected • permission not granted"
        } catch (_: IllegalStateException) {
            "Shizuku binder is not ready"
        } catch (_: Exception) {
            "Shizuku status unavailable"
        }
    }

    fun requestPermission(): String {
        return try {
            if (!Shizuku.pingBinder()) {
                "Start Shizuku first, then check again."
            } else if (Shizuku.isPreV11()) {
                "Update Shizuku to a supported version."
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                "Permission is already granted."
            } else {
                Shizuku.requestPermission(REQUEST_CODE)
                "Permission request sent. Complete the Shizuku prompt."
            }
        } catch (_: Exception) {
            "Unable to request permission. Check whether Shizuku is running."
        }
    }
}
