package com.vanbooster.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

data class LaunchableApp(val label: String, val packageName: String)

class GameRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("vanbooster_games", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    fun launchableApps(): List<LaunchableApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val results = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else context.packageManager.queryIntentActivities(intent, 0)
        return results.mapNotNull { item ->
            val info = item.activityInfo ?: return@mapNotNull null
            if (info.packageName == context.packageName) return@mapNotNull null
            LaunchableApp(item.loadLabel(context.packageManager).toString(), info.packageName)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    fun selected(packageName: String) = prefs.getBoolean(packageName, false)
    fun select(packageName: String, value: Boolean) {
        prefs.edit().putBoolean(packageName, value).apply()
    }
    fun games() = launchableApps().filter { selected(it.packageName) }

    private val profiles = setOf("Balanced", "Performance", "Battery saver")
    fun profile(packageName: String): String = prefs.getString("profile:$packageName", "Balanced") ?: "Balanced"
    fun setProfile(packageName: String, value: String) {
        if (value in profiles) prefs.edit().putString("profile:$packageName", value).apply()
    }
    fun launch(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) { false }
    }
}
