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

    override fun performDeviceAction(action: String, value: String): String {
        val command: List<String> = when (action) {
            "resolution_set" -> {
                val match = Regex("([0-9]{3,5})x([0-9]{3,5})").matchEntire(value)
                    ?: return "Invalid resolution format."
                val width = match.groupValues[1].toInt()
                val height = match.groupValues[2].toInt()
                if (width !in 320..10000 || height !in 320..10000) return "Resolution is outside the allowed safety range."
                listOf("wm", "size", "${width}x${height}")
            }
            "resolution_reset" -> listOf("wm", "size", "reset")
            "density_set" -> {
                val dpi = value.toIntOrNull() ?: return "Invalid density value."
                if (dpi !in 80..1000) return "DPI must be between 80 and 1000."
                listOf("wm", "density", dpi.toString())
            }
            "density_reset" -> listOf("wm", "density", "reset")
            "refresh_set" -> {
                val match = Regex("([0-9]{3,5})x([0-9]{3,5})@([0-9]{2,3}(?:\\.[0-9]+)?)").matchEntire(value)
                    ?: return "Invalid display mode format."
                val width = match.groupValues[1].toInt()
                val height = match.groupValues[2].toInt()
                val rate = match.groupValues[3].toFloatOrNull() ?: return "Invalid refresh rate."
                if (width !in 320..10000 || height !in 320..10000 || rate !in 24f..240f) return "Display mode is outside the allowed range."
                listOf("cmd", "display", "set-user-preferred-display-mode", width.toString(), height.toString(), rate.toString(), "0")
            }
            "refresh_reset" -> listOf("cmd", "display", "clear-user-preferred-display-mode", "0")
            "force_stop" -> {
                if (!value.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) return "Invalid application package name."
                listOf("am", "force-stop", value)
            }
            else -> return "Unsupported device action."
        }
        return runShellCommand(command)
    }

    private fun runShellCommand(command: List<String>): String {
        return try {
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            val output = StringBuilder()
            val reader = Thread {
                try {
                    process.inputStream.bufferedReader().use { input ->
                        val buffer = CharArray(512)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            synchronized(output) { output.append(buffer, 0, count) }
                        }
                    }
                } catch (_: Exception) { }
            }.apply { isDaemon = true; start() }
            val finished = process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                reader.join(300)
                "Command timed out: " + command.first()
            } else {
                reader.join(500)
                val text = synchronized(output) { output.toString().trim() }
                if (process.exitValue() == 0) {
                    "Command accepted: " + command.first() + if (text.isBlank()) "" else " — " + text
                } else {
                    "Android rejected command: " + if (text.isBlank()) "exit ${process.exitValue()}" else text
                }
            }
        } catch (error: Exception) {
            "Command failed: " + (error.message ?: error.javaClass.simpleName)
        }
    }

    override fun destroy() {
        System.exit(0)
    }
}
