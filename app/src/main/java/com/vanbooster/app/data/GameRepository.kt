package com.vanbooster.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

data class LaunchableApp(val label: String, val packageName: String)
data class GameSessionRecord(val gameName: String, val durationSeconds: Long, val endedAtMillis: Long)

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
    fun recordSession(gameName: String, durationSeconds: Long) {
        if (durationSeconds < 5L) return
        val existing = recentSessions().toMutableList()
        existing.add(0, GameSessionRecord(gameName, durationSeconds, System.currentTimeMillis()))
        val json = org.json.JSONArray()
        existing.take(30).forEach { item ->
            json.put(org.json.JSONObject()
                .put("game", item.gameName)
                .put("duration", item.durationSeconds)
                .put("ended", item.endedAtMillis))
        }
        prefs.edit().putString("session_history", json.toString()).apply()
    }

    fun recentSessions(): List<GameSessionRecord> {
        val raw = prefs.getString("session_history", null) ?: return emptyList()
        return try {
            val json = org.json.JSONArray(raw)
            (0 until json.length()).mapNotNull { index ->
                val item = json.optJSONObject(index) ?: return@mapNotNull null
                GameSessionRecord(item.optString("game", "Gaming session"),
                    item.optLong("duration", 0L), item.optLong("ended", 0L))
            }.filter { it.durationSeconds > 0L }
        } catch (_: Exception) { emptyList() }
    }

    fun clearSessionHistory() {
        prefs.edit().remove("session_history").apply()
    }

    fun launch(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) { false }
    }
}
