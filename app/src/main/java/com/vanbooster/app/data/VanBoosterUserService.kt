package com.vanbooster.app.data

import android.system.Os
import androidx.annotation.Keep

@Keep
class VanBoosterUserService : IVanBoosterUserService.Stub() {
    override fun getRuntimeInfo(): String {
        val uid = Os.getuid()
        val pid = Os.getpid()
        val backend = when (uid) {
            0 -> "root"
            2000 -> "ADB shell"
            else -> "UID $uid"
        }
        return "UserService connected • $backend • UID $uid • PID $pid"
    }

    override fun setGameMode(packageName: String, mode: String): String {
        if (android.os.Build.VERSION.SDK_INT < 31) return "Android Game Mode requires Android 12 or newer."
        if (!packageName.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) return "Invalid application package name."
        if (mode !in setOf("standard", "performance", "battery")) return "Unsupported game mode."
        return try {
            val process = ProcessBuilder("cmd", "game", "mode", mode, packageName)
                .redirectErrorStream(true).start()
            val outputBuffer = StringBuilder()
            val outputReader = Thread {
                try {
                    process.inputStream.bufferedReader().use { reader ->
                        val buffer = CharArray(1024)
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            synchronized(outputBuffer) { outputBuffer.append(buffer, 0, count) }
                        }
                    }
                } catch (_: Exception) { }
            }.apply {
                name = "VanBooster-GameMode-output"
                isDaemon = true
                start()
            }
            val finished = process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                outputReader.join(500)
                "Android Game Mode command timed out."
            } else {
                outputReader.join(500)
                val output = synchronized(outputBuffer) { outputBuffer.toString().trim() }
                if (process.exitValue() == 0) {
                    "Android Game Mode request accepted ($mode) for $packageName." +
                        if (output.isBlank()) "" else " $output"
                } else {
                    "Android rejected Game Mode ($mode): " +
                        if (output.isBlank()) "exit ${process.exitValue()}" else output
                }
            }
        } catch (e: Exception) {
            "Unable to apply Android Game Mode: " + (e.message ?: e.javaClass.simpleName)
        }
    }

    override fun destroy() {
        System.exit(0)
    }
}
