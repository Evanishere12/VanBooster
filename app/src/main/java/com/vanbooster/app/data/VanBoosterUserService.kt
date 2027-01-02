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
            "display_reset_all" -> {
                val results = listOf(
                    runShellCommand(listOf("cmd", "display", "clear-user-preferred-display-mode", "0")),
                    runShellCommand(listOf("wm", "size", "reset")),
                    runShellCommand(listOf("wm", "density", "reset"))
                )
                return results.joinToString("\n")
            }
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

    override fun probeTelemetry(packageName: String): String {
        val validPackage = packageName.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))
        val results = mutableListOf<String>()

        var frameSupported = false
        var frameReason = "SurfaceFlinger frame-latency data is not readable for the active game layer."
        if (validPackage) {
            val layerResult = runShellCommand(listOf("dumpsys", "SurfaceFlinger", "--list"))
            val layers = layerResult.lineSequence().filter { it.contains(packageName, ignoreCase = true) }.toList()
            for (layer in layers.take(8)) {
                val latency = runShellCommand(listOf("dumpsys", "SurfaceFlinger", "--latency", layer))
                val numericRows = latency.lineSequence().map { line ->
                    line.trim().split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
                }.count { it.size >= 3 && it.any { value -> value > 0L } }
                if (numericRows >= 2) {
                    frameSupported = true
                    frameReason = "SurfaceFlinger returned frame timestamps for an active game layer; sampling still needs device validation."
                    break
                }
            }
        }
        results += "frame_time|$frameSupported|$frameReason"
        results += "fps|$frameSupported|" + if (frameSupported) "Frame timestamps are available for sampling." else "No readable active-game frame timestamps were found."

        val gpuUtilPaths = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
            "/sys/class/misc/mali0/device/utilization",
            "/sys/devices/platform/11800000.mali/utilization"
        )
        val gpuUtil = gpuUtilPaths.firstOrNull { path ->
            try {
                val value = java.io.File(path).readText().trim()
                value.isNotEmpty() && value.any { it.isDigit() }
            } catch (_: Exception) { false }
        }
        results += "gpu_utilization|${gpuUtil != null}|" + (gpuUtil?.let { "Readable vendor GPU utilization source: $it" } ?: "No readable supported GPU utilization node was found.")

        val thermalZones = java.io.File("/sys/class/thermal").listFiles().orEmpty().filter { it.name.startsWith("thermal_zone") }
        val gpuZone = thermalZones.firstOrNull { zone ->
            try {
                val type = java.io.File(zone, "type").readText().trim()
                val temp = java.io.File(zone, "temp").readText().trim().toIntOrNull()
                type.contains("gpu", ignoreCase = true) && temp != null && temp > 0
            } catch (_: Exception) { false }
        }
        results += "gpu_temperature|${gpuZone != null}|" + (gpuZone?.let { "Readable GPU thermal zone: ${it.name}" } ?: "No readable thermal zone explicitly identified as GPU was found.")

        val cpuInfo = runShellCommand(listOf("dumpsys", "cpuinfo"))
        val cpuRow = if (validPackage) cpuInfo.lineSequence().firstOrNull {
            it.contains(packageName, ignoreCase = true) && Regex("[0-9]+(?:\\.[0-9]+)?%").containsMatchIn(it)
        } else null
        val cpuSupported = cpuRow != null
        results += "per_game_cpu|$cpuSupported|" + if (cpuSupported) "Android cpuinfo currently reports: ${cpuRow!!.trim()}" else "Android did not expose a CPU usage row for the selected game. Open the game and probe again."

        results += "per_game_gpu|false|Android exposes no generic per-process GPU utilization API; global GPU nodes cannot identify one game reliably."
        val sizeInfo = runShellCommand(listOf("wm", "size"))
        val sizeSupported = sizeInfo.contains("Physical size", ignoreCase = true)
        results += "resolution_control|$sizeSupported|" + if (sizeSupported) "Android wm size query succeeded." else "Android wm size query is unavailable or blocked."

        val densityInfo = runShellCommand(listOf("wm", "density"))
        val densitySupported = densityInfo.contains("Physical density", ignoreCase = true)
        results += "density_control|$densitySupported|" + if (densitySupported) "Android wm density query succeeded." else "Android wm density query is unavailable or blocked."

        val displayHelp = runShellCommand(listOf("cmd", "display", "help"))
        val refreshSupported = displayHelp.contains("set-user-preferred-display-mode", ignoreCase = true) && displayHelp.contains("clear-user-preferred-display-mode", ignoreCase = true)
        results += "refresh_control|$refreshSupported|" + if (refreshSupported) "Android display shell reports preferred-mode commands." else "Preferred display-mode shell commands were not reported by Android."
        return results.joinToString("\n")
    }

    override fun sampleTelemetry(packageName: String): String {
        if (!packageName.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) return "error|Invalid game package name."
        val output = mutableListOf<String>()
        val cpuInfo = runShellCommand(listOf("dumpsys", "cpuinfo"))
        val cpuLine = cpuInfo.lineSequence().firstOrNull {
            it.contains(packageName, ignoreCase = true) && Regex("[0-9]+(?:\\.[0-9]+)?%").containsMatchIn(it)
        }
        val cpu = cpuLine?.let { Regex("([0-9]+(?:\\.[0-9]+)?)%").find(it)?.groupValues?.get(1) }
        output += "cpu_percent|${cpu ?: "unavailable"}"
        val gpuPaths = listOf(
            "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
            "/sys/class/misc/mali0/device/utilization",
            "/sys/devices/platform/11800000.mali/utilization"
        )
        val gpu = gpuPaths.firstNotNullOfOrNull { path ->
            try {
                val raw = java.io.File(path).readText().trim().removeSuffix("%")
                raw.toFloatOrNull()?.takeIf { it in 0f..100f }
            } catch (_: Exception) { null }
        }
        output += "gpu_percent|${gpu?.toString() ?: "unavailable"}"
        val zones = java.io.File("/sys/class/thermal").listFiles().orEmpty().filter { it.name.startsWith("thermal_zone") }
        val gpuTemp = zones.firstNotNullOfOrNull { zone ->
            try {
                val type = java.io.File(zone, "type").readText().trim()
                val raw = java.io.File(zone, "temp").readText().trim().toFloatOrNull()
                if (type.contains("gpu", ignoreCase = true) && raw != null && raw > 0f) {
                    if (raw > 1000f) raw / 1000f else raw
                } else null
            } catch (_: Exception) { null }
        }
        output += "gpu_temp_c|${gpuTemp?.toString() ?: "unavailable"}"
        val layers = runShellCommand(listOf("dumpsys", "SurfaceFlinger", "--list"))
            .lineSequence().filter { it.contains(packageName, ignoreCase = true) }.take(8).toList()
        val timestamps: List<Long> = layers.flatMap { layer ->
            runShellCommand(listOf("dumpsys", "SurfaceFlinger", "--latency", layer))
                .lineSequence().mapNotNull { line ->
                    val values = line.trim().split(Regex("\\s+")).mapNotNull { it.toLongOrNull() }
                    values.getOrNull(2)?.takeIf { it > 0L }
                }.toList()
        }.distinct().sorted().takeLast(120)
        if (timestamps.size >= 3) {
            val deltas: List<Long> = timestamps.zipWithNext { a, b -> b - a }.filter { it in 1_000_000L..1_000_000_000L }
            val average: Double? = if (deltas.isNotEmpty()) deltas.average() else null
            val fps = average?.let { 1_000_000_000.0 / it }
            output += "fps|${fps?.let { "%.1f".format(java.util.Locale.US, it) } ?: "unavailable"}"
            output += "frame_ms|${average?.let { "%.2f".format(java.util.Locale.US, it / 1_000_000.0) } ?: "unavailable"}"
        } else {
            output += "fps|unavailable"
            output += "frame_ms|unavailable"
        }
        output += "per_game_gpu|unavailable"
        return output.joinToString("\n")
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
