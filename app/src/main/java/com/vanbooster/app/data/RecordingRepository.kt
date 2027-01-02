package com.vanbooster.app.data

import android.content.Context
import java.io.File
import java.util.Locale

data class SavedRecording(
    val name: String,
    val sizeBytes: Long
) {
    val sizeLabel: String
        get() = String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
}

object RecordingRepository {
    private const val PREFS = "vanbooster_recording_state"
    private const val KEY_RECORDING = "recording"
    private const val KEY_MESSAGE = "message"

    private fun directory(context: Context): File =
        context.getExternalFilesDir("Movies") ?: File(context.filesDir, "Movies")

    fun file(context: Context, name: String): File {
        require(name.isNotBlank() && name == File(name).name && name.endsWith(".mp4", ignoreCase = true))
        val folder = directory(context).canonicalFile
        val target = File(folder, name).canonicalFile
        require(target.parentFile == folder && target.isFile)
        return target
    }

    fun setState(context: Context, recording: Boolean, message: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_RECORDING, recording).putString(KEY_MESSAGE, message).apply()
    }

    fun isRecording(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RECORDING, false)

    fun statusMessage(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_MESSAGE, "").orEmpty()

    fun list(context: Context): List<SavedRecording> {
        val folder = directory(context)
        if (!folder.exists()) return emptyList()
        return folder.listFiles()
            ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { SavedRecording(it.name, it.length()) }
            ?: emptyList()
    }

    fun delete(context: Context, name: String): Boolean {
        // Accept only a plain file name to prevent path traversal outside the recording folder.
        if (name.isBlank() || name != File(name).name || !name.endsWith(".mp4", ignoreCase = true)) {
            return false
        }
        val folder = directory(context).canonicalFile
        val target = File(folder, name).canonicalFile
        if (target.parentFile != folder || !target.isFile) return false
        return target.delete()
    }
}
