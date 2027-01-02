package com.vanbooster.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.Manifest
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.vanbooster.app.data.DeviceMonitor
import com.vanbooster.app.data.DeviceSnapshot
import com.vanbooster.app.data.GameRepository
import com.vanbooster.app.data.GameUsageAccess
import com.vanbooster.app.data.DoNotDisturbAccess
import com.vanbooster.app.data.LaunchableApp
import com.vanbooster.app.data.ShizukuAccess
import com.vanbooster.app.data.ShizukuRuntime
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Tab { HOME, GAMES, MONITOR, SETTINGS }

@Composable
fun VanBoosterApp() {
    val context = LocalContext.current
    val monitor = remember { DeviceMonitor(context) }
    val repository = remember { GameRepository(context) }
    var device by remember { mutableStateOf(monitor.read()) }
    var tab by remember { mutableStateOf(Tab.HOME) }
    var autoRefresh by remember { mutableStateOf(true) }
    val sessionPrefs = remember { context.getSharedPreferences("vanbooster_session", android.content.Context.MODE_PRIVATE) }
    var seconds by remember { mutableLongStateOf(sessionPrefs.getLong("elapsed_seconds", 0L)) }
    var sessionHistory by remember { mutableStateOf(repository.recentSessions()) }
    var timerRunning by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("Standard Android monitoring is active.") }
    var apps by remember { mutableStateOf(emptyList<LaunchableApp>()) }
    var shizukuStatus by remember { mutableStateOf(ShizukuAccess.status()) }
    var shizukuRuntimeInfo by remember { mutableStateOf("Not tested in this session.") }
    var foregroundGame by remember { mutableStateOf<String?>(null) }
    var foregroundPackageName by remember { mutableStateOf<String?>(null) }
    val profilePrefs = remember { context.getSharedPreferences("vanbooster_settings", android.content.Context.MODE_PRIVATE) }
    var autoApplyProfiles by remember { mutableStateOf(profilePrefs.getBoolean("auto_apply_profiles", false)) }
    var usageAccess by remember { mutableStateOf(GameUsageAccess.hasAccess(context)) }
    var dndAccess by remember { mutableStateOf(DoNotDisturbAccess.hasAccess(context)) }
    var dndEnabled by remember { mutableStateOf(DoNotDisturbAccess.isEnabled(context)) }
    var telemetryStatus by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }

    DisposableEffect(Unit) {
        val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == ShizukuAccess.REQUEST_CODE) {
                shizukuStatus = ShizukuAccess.status()
                notice = if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    "Shizuku permission granted. No system tuning is enabled yet."
                } else {
                    "Shizuku permission was not granted."
                }
            }
        }
        Shizuku.addRequestPermissionResultListener(permissionListener)
        onDispose {
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        }
    }

    LaunchedEffect(autoRefresh) {
        while (autoRefresh) { device = monitor.read(); delay(5000) }
    }
    LaunchedEffect(timerRunning) {
        while (timerRunning) {
            delay(1000)
            seconds++
            sessionPrefs.edit().putLong("elapsed_seconds", seconds).apply()
        }
    }
    LaunchedEffect(tab) {
        if (tab == Tab.GAMES) apps = repository.launchableApps()
    }
    LaunchedEffect(tab) {
        while (tab == Tab.HOME || tab == Tab.GAMES || tab == Tab.MONITOR) {
            usageAccess = GameUsageAccess.hasAccess(context)
            val packageName = GameUsageAccess.foregroundPackage(context)
            foregroundPackageName = packageName?.takeIf { repository.selected(it) }
            foregroundGame = foregroundPackageName?.let { selectedPackage ->
                repository.games().firstOrNull { it.packageName == selectedPackage }?.label
            }
            delay(3000)
        }
    }
    val gameModeAvailable = com.vanbooster.app.data.DeviceCapabilities.gameMode(context).state ==
        com.vanbooster.app.data.CapabilityState.AVAILABLE

    LaunchedEffect(foregroundPackageName, autoApplyProfiles, gameModeAvailable) {
        val packageName = foregroundPackageName
        if (autoApplyProfiles && gameModeAvailable && packageName != null) {
            val profile = repository.profile(packageName)
            val mode = when (profile) {
                "Performance" -> "performance"
                "Battery saver" -> "battery"
                else -> "standard"
            }
            ShizukuRuntime.applyGameMode(context, packageName, mode) { result ->
                notice = "Automatic profile: " + result
            }
        }
    }
    LaunchedEffect(tab) {
        while (tab == Tab.SETTINGS) {
            dndAccess = DoNotDisturbAccess.hasAccess(context)
            dndEnabled = DoNotDisturbAccess.isEnabled(context)
            shizukuStatus = ShizukuAccess.status()
            delay(2000)
        }
    }
    LaunchedEffect(tab, shizukuStatus, foregroundPackageName) {
        if (tab == Tab.SETTINGS || tab == Tab.MONITOR) {
            val packageName = foregroundPackageName ?: repository.games().firstOrNull()?.packageName.orEmpty()
            if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                telemetryStatus = listOf("fps", "frame_time", "gpu_utilization", "gpu_temperature", "per_game_cpu", "per_game_gpu").associateWith { false to "Start Shizuku and grant VanBooster permission to probe this source." }
            } else {
                ShizukuRuntime.probeTelemetry(context, packageName) { raw ->
                    telemetryStatus = raw.lineSequence().mapNotNull { line ->
                        val fields = line.split("|", limit = 3)
                        if (fields.size == 3) fields[0] to ((fields[1] == "true") to fields[2]) else null
                    }.toMap()
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
        MaterialTheme.colorScheme.background, androidx.compose.ui.graphics.Color(0xFF101D31),
        MaterialTheme.colorScheme.background
    )))) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VANBOOSTER", color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text(when (tab) {
                        Tab.HOME -> "Gaming space"; Tab.GAMES -> "Game library"
                        Tab.MONITOR -> "Device monitor"; Tab.SETTINGS -> "Settings"
                    }, style = MaterialTheme.typography.headlineMedium)
                }
                Icon(Icons.Rounded.SportsEsports, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(16.dp))
            when (tab) {
                Tab.HOME -> HomeScreen(device, repository, seconds, timerRunning,
                    { timerRunning = !timerRunning }, { timerRunning = false; repository.recordSession(foregroundGame ?: "Gaming session", seconds); sessionHistory = repository.recentSessions(); seconds = 0L; sessionPrefs.edit().putLong("elapsed_seconds", 0L).apply() }, { tab = Tab.GAMES },
                    { tab = Tab.MONITOR }, notice, foregroundGame, sessionHistory, { repository.clearSessionHistory(); sessionHistory = emptyList() }) { name, ok ->
                    notice = if (ok) "Launching " + name else "Unable to launch " + name
                }
                Tab.GAMES -> GamesScreen(apps, repository, context, gameModeAvailable) { notice = it }
                Tab.MONITOR -> MonitorScreen(
                    device, autoRefresh, usageAccess, telemetryStatus,
                    foregroundPackageName ?: repository.games().firstOrNull()?.packageName.orEmpty(),
                    { autoRefresh = it },
                    { GameUsageAccess.openAccessSettings(context) }
                )
                Tab.SETTINGS -> SettingsScreen(
                    device, notice, shizukuStatus, shizukuRuntimeInfo, usageAccess, dndAccess, dndEnabled,
                    telemetryStatus, gameModeAvailable, autoApplyProfiles,
                    { enabled ->
                        autoApplyProfiles = enabled
                        profilePrefs.edit().putBoolean("auto_apply_profiles", enabled).apply()
                        notice = if (enabled) "Automatic game profiles enabled. Shizuku is required." else "Automatic game profiles disabled."
                    },
                    { GameUsageAccess.openAccessSettings(context) },
                    { DoNotDisturbAccess.openSettings(context) },
                    { enabled ->
                        if (!DoNotDisturbAccess.setEnabled(context, enabled)) {
                            notice = "Grant notification policy access to control Do Not Disturb."
                            DoNotDisturbAccess.openSettings(context)
                        } else {
                            dndEnabled = enabled
                            notice = if (enabled) "Do Not Disturb enabled." else "Do Not Disturb disabled."
                        }
                    },
                    {
                        notice = ShizukuAccess.requestPermission()
                        shizukuStatus = ShizukuAccess.status()
                    },
                    {
                        ShizukuRuntime.inspect(context) { result ->
                            shizukuRuntimeInfo = result
                            notice = result
                        }
                    }
                )
            }
        }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), tonalElevation = 0.dp) {
            NavigationBarItem(tab == Tab.HOME, { tab = Tab.HOME }, icon = { Icon(Icons.Rounded.Home, null) }, label = { Text("Home") })
            NavigationBarItem(tab == Tab.GAMES, { tab = Tab.GAMES }, icon = { Icon(Icons.Rounded.SportsEsports, null) }, label = { Text("Games") })
            NavigationBarItem(tab == Tab.MONITOR, { tab = Tab.MONITOR }, icon = { Icon(Icons.Rounded.MonitorHeart, null) }, label = { Text("Monitor") })
            NavigationBarItem(tab == Tab.SETTINGS, { tab = Tab.SETTINGS }, icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("Settings") })
        }
    }
}

@Composable
private fun HomeScreen(
    device: DeviceSnapshot, repository: GameRepository, seconds: Long, running: Boolean,
    onTimer: () -> Unit, onResetTimer: () -> Unit, onGames: () -> Unit, onMonitor: () -> Unit,
    notice: String, foregroundGame: String?, history: List<com.vanbooster.app.data.GameSessionRecord>, onClearHistory: () -> Unit, onLaunch: (String, Boolean) -> Unit
) {
    val gameList = remember { mutableStateOf(repository.games()) }
    LaunchedEffect(Unit) { gameList.value = repository.games() }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item {
            GlassPanel {
                Text("Your gaming dashboard", style = MaterialTheme.typography.titleLarge)
                Text("Games and device insights in one place.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bolt, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("No unsupported system changes are performed.")
                }
                Text("Detected game: " + (foregroundGame ?: "No selected game detected"), color = MaterialTheme.colorScheme.primary)
                OutlinedButton(onClick = onMonitor, modifier = Modifier.fillMaxWidth()) { Text("View device status") }
            }
        }
        if (device.batteryPercent <= 20 && !device.charging) {
            item {
                GlassPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.BatteryAlert, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text("Battery is low", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Battery is at ${device.batteryPercent}%. Consider ending the session or connecting a charger.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (device.thermal in listOf("Severe", "Critical", "Emergency", "Shutdown")) {
            item {
                GlassPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Thermostat, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text("Device thermal warning", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Android reports ${device.thermal.lowercase()} thermal status. Stop intensive activity and allow the device to cool.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("DEVICE OVERVIEW", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Metric(Modifier.weight(1f), Icons.Rounded.Memory, "RAM",
                    device.usedRamMb.toString() + " MB", "of " + device.totalRamMb + " MB")
                Metric(Modifier.weight(1f), Icons.Rounded.BatteryChargingFull, "Battery",
                    device.batteryPercent.toString() + "%",
                    if (device.charging) "Charging" else "Not charging")
            }
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Metric(Modifier.weight(1f), Icons.Rounded.Thermostat, "Thermal",
                    device.thermal, "Android status")
                Metric(Modifier.weight(1f), Icons.Rounded.Storage, "Storage",
                    String.format(Locale.US, "%.1f GB", device.storageUsedGb),
                    String.format(Locale.US, "of %.1f GB", device.storageTotalGb))
            }
        }
        item {
            GlassPanel {
                Text("Gaming session", style = MaterialTheme.typography.titleMedium)
                Text(String.format(Locale.US, "%02d:%02d:%02d",
                    seconds / 3600, (seconds / 60) % 60, seconds % 60),
                    style = MaterialTheme.typography.headlineMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onTimer, modifier = Modifier.weight(1f)) {
                        Text(if (running) "Pause timer" else "Start timer")
                    }
                    OutlinedButton(onClick = onResetTimer) { Text("Reset") }
                }
            }
        }
        item {
            GlassPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent sessions", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(history.size.toString() + " saved", color = MaterialTheme.colorScheme.primary)
                }
                if (history.isEmpty()) {
                    Text("Completed sessions appear here after you press Reset on the session timer.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    history.take(5).forEach { record ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(record.gameName, fontWeight = FontWeight.SemiBold)
                                Text(java.text.SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                    .format(java.util.Date(record.endedAtMillis)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            val h = record.durationSeconds / 3600
                            val m = (record.durationSeconds / 60) % 60
                            val s = record.durationSeconds % 60
                            Text(String.format(Locale.US, "%02d:%02d:%02d", h, m, s),
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    TextButton(onClick = onClearHistory) {
                        Text("Clear history")
                    }
                }
            }
        }
        item {
            GlassPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Your games", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(gameList.value.size.toString() + " saved", color = MaterialTheme.colorScheme.primary)
                }
                if (gameList.value.isEmpty()) Text("Select apps in Game Library to add them here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                gameList.value.take(5).forEach { app ->
                    Row(Modifier.fillMaxWidth().clickable {
                        onLaunch(app.label, repository.launch(app.packageName))
                    }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(app.label, Modifier.weight(1f))
                        Text("Launch", color = MaterialTheme.colorScheme.primary)
                    }
                }
                OutlinedButton(onClick = onGames, modifier = Modifier.fillMaxWidth()) { Text("Manage game library") }
            }
        }
        item { Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun GamesScreen(apps: List<LaunchableApp>, repository: GameRepository, context: android.content.Context, gameModeAvailable: Boolean, onNotice: (String) -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val selected = apps.count { repository.selected(it.packageName) }
    val filteredApps = remember(apps, searchQuery, refresh) {
        apps.filter { app ->
            app.label.contains(searchQuery.trim(), ignoreCase = true) ||
                app.packageName.contains(searchQuery.trim(), ignoreCase = true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        Text("Select launchable apps to add them to your library. Android does not reliably label every app as a game.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(selected.toString() + " selected • " + apps.size + " launchable apps", color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search apps") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (filteredApps.isEmpty()) {
                item {
                    GlassPanel {
                        Text(if (apps.isEmpty()) "No launchable apps were found." else "No apps match your search.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(filteredApps, key = { it.packageName }) { app ->
                var checked by remember(app.packageName, refresh) { mutableStateOf(repository.selected(app.packageName)) }
                GlassPanel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(app.label, fontWeight = FontWeight.SemiBold)
                            Text(app.packageName, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked, {
                            checked = it
                            repository.select(app.packageName, it)
                            refresh++
                            onNotice(if (it) "Added " + app.label else "Removed " + app.label)
                        })
                    }
                    if (checked) {
                        OutlinedButton(onClick = {
                            val ok = repository.launch(app.packageName)
                            onNotice(if (ok) "Launching " + app.label else "Could not launch " + app.label)
                        }) { Text("Launch") }
                        OutlinedButton(onClick = {
                            onNotice("Requesting Android to close " + app.label + "…")
                            ShizukuRuntime.performDeviceAction(context, "force_stop", app.packageName, onNotice)
                        }, enabled = Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                            Text("Stop app")
                        }
                        var profile by remember(app.packageName, refresh) {
                            mutableStateOf(repository.profile(app.packageName))
                        }
                        var expanded by remember(app.packageName) { mutableStateOf(false) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Game profile", Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Box {
                                OutlinedButton(onClick = { expanded = true }, enabled = gameModeAvailable) { Text(profile) }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    listOf("Balanced", "Performance", "Battery saver").forEach { option ->
                                        DropdownMenuItem(text = { Text(option) }, onClick = {
                                            profile = option
                                            repository.setProfile(app.packageName, option)
                                            expanded = false
                                            val androidMode = when (option) {
                                                "Performance" -> "performance"
                                                "Battery saver" -> "battery"
                                                else -> "standard"
                                            }
                                            onNotice("$option selected for ${app.label}. Requesting Android Game Mode through Shizuku…")
                                            ShizukuRuntime.applyGameMode(context, app.packageName, androidMode, onNotice)
                                        })
                                    }
                                }
                            }
                        }
                        if (!gameModeAvailable) {
                            Text(
                                if (android.os.Build.VERSION.SDK_INT < 31) "Android Game Mode requires Android 12 or newer."
                                else "Connect Shizuku and grant VanBooster permission to enable Android Game Mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonitorScreen(
    device: DeviceSnapshot,
    enabled: Boolean,
    usageAccess: Boolean,
    telemetryStatus: Map<String, Pair<Boolean, String>>,
    selectedGamePackage: String,
    onEnabled: (Boolean) -> Unit,
    onRequestUsageAccess: () -> Unit
) {
    var latencyMs by remember { mutableStateOf<Long?>(null) }
    var latencyStatus by remember { mutableStateOf("Measuring…") }
    var liveTelemetry by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val context = LocalContext.current
    LaunchedEffect(selectedGamePackage, usageAccess) {
        if (selectedGamePackage.isNotBlank() && usageAccess) {
            while (true) {
                ShizukuRuntime.sampleTelemetry(context, selectedGamePackage) { raw ->
                    liveTelemetry = raw.lineSequence().mapNotNull { line ->
                        val parts = line.split("|", limit = 2)
                        if (parts.size == 2) parts[0] to parts[1] else null
                    }.toMap()
                }
                kotlinx.coroutines.delay(3000)
            }
        } else {
            liveTelemetry = emptyMap()
        }
    }
    var recording by remember { mutableStateOf(com.vanbooster.app.data.RecordingRepository.isRecording(context)) }
    var recordingMessage by remember { mutableStateOf("Screen recording requires your approval each time.") }
    var savedRecordings by remember { mutableStateOf(com.vanbooster.app.data.RecordingRepository.list(context)) }
    var selectedRecording by remember { mutableStateOf<String?>(null) }
    fun refreshRecordings() { savedRecordings = com.vanbooster.app.data.RecordingRepository.list(context) }
    LaunchedEffect(Unit) {
        while (true) {
            recording = com.vanbooster.app.data.RecordingRepository.isRecording(context)
            val serviceMessage = com.vanbooster.app.data.RecordingRepository.statusMessage(context)
            if (serviceMessage.isNotBlank()) recordingMessage = serviceMessage
            refreshRecordings()
            delay(1000)
        }
    }
    val projectionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            val serviceIntent = android.content.Intent(context, com.vanbooster.app.data.ScreenRecordingService::class.java).apply {
                action = com.vanbooster.app.data.ScreenRecordingService.ACTION_START
                putExtra(com.vanbooster.app.data.ScreenRecordingService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(com.vanbooster.app.data.ScreenRecordingService.EXTRA_RESULT_DATA, result.data)
            }
            try {
                androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
                recordingMessage = "Recording request sent. Waiting for the recorder to confirm startup."
            } catch (error: Exception) {
                recordingMessage = "Could not start recording: ${error.message ?: "service error"}"
            }
        } else {
            recordingMessage = "Screen recording permission was not granted."
        }
    }
    LaunchedEffect(enabled) {
        while (enabled) {
            val result = withContext(Dispatchers.IO) {
                try {
                    val started = android.os.SystemClock.elapsedRealtime()
                    java.net.Socket().use { socket ->
                        socket.connect(java.net.InetSocketAddress("1.1.1.1", 443), 1800)
                    }
                    android.os.SystemClock.elapsedRealtime() - started
                } catch (_: Exception) { null }
            }
            latencyMs = result
            latencyStatus = if (result == null) "Unavailable" else "TCP connect"
            delay(15000)
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            GlassPanel {
                Text("Live device information", style = MaterialTheme.typography.titleLarge)
                Text("Refreshes every five seconds when enabled.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto refresh", Modifier.weight(1f)); Switch(enabled, onEnabled)
                }
            }
        }
        item { Detail("CPU usage", device.cpuUsagePercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "Unavailable", "Best-effort system CPU activity sample; not per-game CPU usage.") }
        item { Detail("Memory", device.usedRamMb.toString() + " MB used", device.totalRamMb.toString() + " MB total") }
        item { Detail("Storage", String.format(Locale.US, "%.2f GB used", device.storageUsedGb),
            String.format(Locale.US, "%.2f GB total", device.storageTotalGb)) }
        item { Detail("Battery", device.batteryPercent.toString() + "%",
            if (device.charging) "Charging" else "Not charging") }
        item { Detail("Battery temperature", device.batteryTemperatureC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "Unavailable",
            "Battery sensor reading only; this is not CPU or GPU temperature.") }
        item { Detail("Network", device.networkType,
            if (device.internetValidated) "Android confirms internet connectivity" else "Internet access is not validated") }
        item { Detail("Network latency estimate", latencyMs?.let { "$it ms" } ?: latencyStatus,
            "TCP connection time to Cloudflare 1.1.1.1:443; this is not ICMP ping and can vary by routing, radio and server conditions.") }
        item { Detail("Thermal status", device.thermal, "Android thermal status, not a numeric CPU/GPU temperature") }
        item { Detail("System battery saver", if (device.powerSaveMode) "Enabled" else "Disabled", "Android system power-saving mode status. VanBooster does not change this setting.") }
        item { Detail("Display refresh rate", device.displayRefreshRateHz?.let { String.format(Locale.US, "%.0f Hz", it) } ?: "Unavailable", "Current default display refresh rate reported by Android. The value may change with adaptive refresh-rate behavior.") }
        item { Detail("Supported display refresh rates", if (device.supportedRefreshRatesHz.isEmpty()) "Unavailable" else device.supportedRefreshRatesHz.joinToString(" / ") { String.format(Locale.US, "%.0f Hz", it) }, "Display modes reported by Android. This is detection only; VanBooster does not force a refresh rate.") }
        item { Detail("Supported display modes", if (device.displayModes.isEmpty()) "Unavailable" else device.displayModes.joinToString(" • "), "Resolution and refresh-rate combinations exposed by the active display. No display settings are changed.") }
        item { Detail("Device", device.device, "Android " + device.android) }
        item {
            GlassPanel {
                Text("Automatic game detection", fontWeight = FontWeight.SemiBold)
                Text(if (usageAccess) "Usage access is enabled. VanBooster can identify the current foreground app and match it against your selected games." else "Usage access is off. Enable it to let VanBooster detect when one of your selected games is open.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRequestUsageAccess, modifier = Modifier.fillMaxWidth()) { Text(if (usageAccess) "Open usage access settings" else "Enable usage access") }
            }
        }
        item {
            GlassPanel {
                Text("Screen recording", style = MaterialTheme.typography.titleLarge)
                Text("Records the device display without microphone audio. Android shows its own capture-consent prompt. Recordings are saved in the app-specific Movies folder.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(recordingMessage, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (recording) {
                    Button(onClick = {
                        try {
                            androidx.core.content.ContextCompat.startForegroundService(context,
                                android.content.Intent(context, com.vanbooster.app.data.ScreenRecordingService::class.java).apply {
                                    action = com.vanbooster.app.data.ScreenRecordingService.ACTION_STOP
                                })
                            recordingMessage = "Stop requested. Waiting for the recorder to finalize the MP4."
                        } catch (error: Exception) {
                            recordingMessage = "Could not stop recording: " + (error.message ?: "service error")
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Stop recording") }
                } else {
                    Button(onClick = {
                        val manager = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
                        projectionLauncher.launch(manager.createScreenCaptureIntent())
                    }, modifier = Modifier.fillMaxWidth()) { Text("Start screen recording") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saved recordings", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { refreshRecordings() }) { Text("Refresh") }
                }
                selectedRecording?.let { selectedName ->
                    val selectedFile = runCatching { com.vanbooster.app.data.RecordingRepository.file(context, selectedName) }.getOrNull()
                    if (selectedFile != null) {
                        Text("Now playing: " + selectedName, fontWeight = FontWeight.SemiBold)
                        AndroidView(
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            factory = { viewContext ->
                                android.widget.VideoView(viewContext).apply {
                                    val controller = android.widget.MediaController(viewContext)
                                    controller.setAnchorView(this)
                                    setMediaController(controller)
                                    setVideoURI(androidx.core.content.FileProvider.getUriForFile(
                                        viewContext, viewContext.packageName + ".files", selectedFile
                                    ))
                                    setOnPreparedListener { player -> player.isLooping = false; start() }
                                }
                            },
                            update = { view -> if (!view.isPlaying) view.start() }
                        )
                        TextButton(onClick = { selectedRecording = null }) { Text("Close player") }
                    } else {
                        selectedRecording = null
                    }
                }
                if (savedRecordings.isEmpty()) {
                    Text("No MP4 recordings found yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    savedRecordings.forEach { clip ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(clip.name, fontWeight = FontWeight.SemiBold)
                                Text(clip.sizeLabel, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                try {
                                    com.vanbooster.app.data.RecordingRepository.file(context, clip.name)
                                    selectedRecording = clip.name
                                } catch (error: Exception) {
                                    recordingMessage = "No compatible video player found: " + (error.message ?: "unable to open file")
                                }
                            }) { Text("Play") }
                            TextButton(onClick = {
                                try {
                                    val file = com.vanbooster.app.data.RecordingRepository.file(context, clip.name)
                                    val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
                                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(android.content.Intent.createChooser(intent, "Share recording"))
                                } catch (error: Exception) {
                                    recordingMessage = "Could not share recording: " + (error.message ?: "unable to open share sheet")
                                }
                            }) { Text("Share / export") }
                            TextButton(onClick = {
                                if (com.vanbooster.app.data.RecordingRepository.delete(context, clip.name)) {
                                    refreshRecordings()
                                    recordingMessage = "Deleted " + clip.name
                                } else {
                                    recordingMessage = "Could not delete " + clip.name
                                }
                            }) { Text("Delete") }
                        }
                    }
                }
                Text("Files are stored in VanBooster's app-specific Movies folder. Android removes them when the app is uninstalled.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { BenchmarkPanel() }
        item { Text("AUTOMATIC TELEMETRY DETECTION", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item {
            val items = listOf(
                Triple("fps", "Live in-game FPS", "Requires readable active-game SurfaceFlinger frame timestamps."),
                Triple("frame_time", "Frame-time monitoring", "Requires readable active-game SurfaceFlinger frame timestamps."),
                Triple("gpu_utilization", "System GPU utilization", "System-wide GPU utilization only; this is not attributed to the selected game."),
                Triple("gpu_temperature", "GPU temperature", "Requires a thermal zone explicitly identified as GPU."),
                Triple("per_game_cpu", "Per-game CPU usage", "Requires Android cpuinfo to expose the selected game process."),
                Triple("per_game_gpu", "Per-game GPU usage", "Requires a vendor interface that attributes GPU load to one process.")
            )
            items.forEach { (key, name, fallback) ->
                val result = telemetryStatus[key]
                val available = result?.first == true
                val sampleKey = when (key) {
                    "fps" -> "fps"
                    "frame_time" -> "frame_ms"
                    "gpu_utilization" -> "gpu_percent"
                    "gpu_temperature" -> "gpu_temp_c"
                    "per_game_cpu" -> "cpu_percent"
                    else -> "per_game_gpu"
                }
                val sample = liveTelemetry[sampleKey]
                val unit = when (key) {
                    "fps" -> " FPS"
                    "frame_time" -> " ms"
                    "gpu_utilization", "per_game_cpu" -> "%"
                    "gpu_temperature" -> " °C"
                    else -> ""
                }
                val value = if (sample != null && sample != "unavailable") sample + unit else if (available) "Waiting for readable sample" else "Unsupported / not exposed"
                FeatureDetail(name, value, result?.second ?: fallback, available && sample != null && sample != "unavailable")
            }
            Text("Samples refresh about every 3 seconds while Monitor is open. FPS and frame interval are derived from presented SurfaceFlinger timestamps, not a game-engine counter. GPU utilization is system-wide, not per-game. Readings are disabled when the source is not exposed or readable. Per-game GPU usage has no generic Android source.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BenchmarkPanel() {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    GlassPanel {
        Text("CPU benchmark", style = MaterialTheme.typography.titleLarge)
        Text("Runs a short CPU-only workload. This is a local estimate, not a standardized score or a prediction of game FPS.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (running) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text("Running a short test…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        result?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                job?.cancel()
                running = true
                result = null
                progress = 0f
                job = scope.launch {
                    try {
                        val benchmark = com.vanbooster.app.data.CpuBenchmark.run { value -> progress = value }
                        result = "Completed: ${String.format(Locale.US, "%,d", benchmark.operationsPerSecond)} ops/sec"
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        result = "Benchmark cancelled."
                        throw error
                    } catch (error: Exception) {
                        result = "Benchmark failed: ${error.message ?: "unknown error"}"
                    } finally {
                        running = false
                        progress = 1f
                    }
                }
            }, enabled = !running) { Text("Run benchmark") }
            OutlinedButton(onClick = { job?.cancel() }, enabled = running) { Text("Cancel") }
        }
        Text("Keep the phone ventilated and stop if it becomes uncomfortably warm.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable
private fun SettingsScreen(
    device: DeviceSnapshot, notice: String, shizukuStatus: String, shizukuRuntimeInfo: String, usageAccess: Boolean, dndAccess: Boolean, dndEnabled: Boolean,
    telemetryStatus: Map<String, Pair<Boolean, String>>,
    gameModeAvailable: Boolean, autoApplyProfiles: Boolean, onAutoApplyProfiles: (Boolean) -> Unit,
    onRequestUsageAccess: () -> Unit, onRequestDndAccess: () -> Unit, onDndChange: (Boolean) -> Unit, onRequestShizuku: () -> Unit, onTestShizuku: () -> Unit
) {
    val context = LocalContext.current
    val notificationPermissionGranted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        android.widget.Toast.makeText(
            context,
            if (granted) "Notification permission granted." else "Notifications are disabled. Recording foreground service can still run, but its notification may be hidden.",
            android.widget.Toast.LENGTH_LONG
        ).show()
    }
    fun onDisplayActionResult(result: String) {
        android.widget.Toast.makeText(context, result, android.widget.Toast.LENGTH_LONG).show()
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            GlassPanel {
                Text("Permission center", style = MaterialTheme.typography.titleLarge)
                Text("Grant only the access needed for features you use. Android will show its own confirmation or settings screen; VanBooster cannot silently grant privileged access.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                PermissionRow("Usage Access", if (usageAccess) "Granted" else "Required for game detection", usageAccess,
                    "Allows VanBooster to identify which selected game is in the foreground.",
                    onRequestUsageAccess)
                PermissionRow("Do Not Disturb access", if (dndAccess) "Granted" else "Optional", dndAccess,
                    "Allows the DND switch to change your notification interruption mode.",
                    onRequestDndAccess)
                PermissionRow("Notifications", if (notificationPermissionGranted) "Granted / not required" else "Not granted", notificationPermissionGranted,
                    "Used for visible alerts. Android 13 and newer ask for this separately; foreground recording still uses its required service notification.",
                    {
                        if (Build.VERSION.SDK_INT >= 33 && !notificationPermissionGranted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    enabled = Build.VERSION.SDK_INT >= 33 && !notificationPermissionGranted)
                PermissionRow("Shizuku", shizukuStatus, shizukuStatus.contains("permission granted", true) || shizukuStatus.contains("authorized", true),
                    "Optional bridge for supported advanced controls. Start Shizuku first, then grant VanBooster access.",
                    onRequestShizuku)
                PermissionRow("Screen capture", "Requested when recording starts", true,
                    "Android requires a fresh screen-capture approval for each recording session. It cannot be pre-granted from Settings.")
            }
        }
        item {
            GlassPanel {
                Text("Platform capabilities", style = MaterialTheme.typography.titleLarge)
                Text("VanBooster uses Android APIs and optional Shizuku shell access for explicitly requested Game Mode changes. Unsupported tuning is not simulated.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Detail("Device", device.device, "Android " + device.android) }
        item {
            GlassPanel {
                Text("Automatic game profiles", fontWeight = FontWeight.SemiBold)
                Text("When enabled, VanBooster applies the saved Android Game Mode after Usage Access detects a selected game. Requires Shizuku and Android 12+; OEM support varies.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Apply on game launch", Modifier.weight(1f))
                    Switch(checked = autoApplyProfiles, onCheckedChange = onAutoApplyProfiles, enabled = gameModeAvailable && usageAccess)
                }
                Text(
                    when {
                        android.os.Build.VERSION.SDK_INT < 31 -> "Unavailable: Android 12 or newer is required."
                        !usageAccess -> "Unavailable: enable Usage Access first."
                        !gameModeAvailable -> "Unavailable: start Shizuku and grant VanBooster permission."
                        else -> "Ready: selected games can receive their saved Android Game Mode."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            GlassPanel {
                Text("Do Not Disturb", fontWeight = FontWeight.SemiBold)
                Text(if (dndAccess) "Notification policy access is granted." else "Grant notification policy access to let VanBooster enable or disable DND when you choose.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enable DND", Modifier.weight(1f))
                    Switch(checked = dndEnabled, onCheckedChange = onDndChange, enabled = dndAccess)
                }
                OutlinedButton(onClick = onRequestDndAccess, modifier = Modifier.fillMaxWidth()) { Text(if (dndAccess) "Notification policy settings" else "Grant DND access") }
            }
        }
        item { Detail("Shizuku connection", shizukuStatus,
            "Optional Shizuku bridge for supported Android Game Mode requests. Other privileged tuning is not exposed.") }
        item {
            GlassPanel {
                Text("Shizuku access", fontWeight = FontWeight.SemiBold)
                Text("Start Shizuku separately, then request VanBooster permission. ADB and root sessions have different capabilities.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onRequestShizuku, modifier = Modifier.fillMaxWidth()) {
                    Text("Request Shizuku permission")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onTestShizuku, modifier = Modifier.fillMaxWidth()) {
                    Text("Test read-only UserService")
                }
                Text(shizukuRuntimeInfo, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Text("ADVANCED FEATURES", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { FeatureDetail("Android Game Mode", if (gameModeAvailable) "Available" else "Unavailable", if (android.os.Build.VERSION.SDK_INT < 31) "Requires Android 12 or newer." else if (!gameModeAvailable) "Requires a running Shizuku service and granted VanBooster permission. OEM support can still vary." else "Shizuku permission is ready. Individual game support is checked by Android.", gameModeAvailable) }
        item { FeatureDetail("Screen recording", "Available", "Start from the Monitor tab. Requires Android capture approval for every recording session.", true) }
        item {
            GlassPanel {
                Text("Display controls", style = MaterialTheme.typography.titleLarge)
                Text("Optional Shizuku shell controls. Only choose modes Android reports as supported. Reset buttons restore Android defaults. If the device rejects a command, no change is applied.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val shellReady = Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                val refreshControlReady = telemetryStatus["refresh_control"]?.first == true
                val resolutionControlReady = telemetryStatus["resolution_control"]?.first == true && device.displayModes.isNotEmpty()
                val densityControlReady = telemetryStatus["density_control"]?.first == true
                Text(if (shellReady) "Shizuku shell access ready. Controls are enabled only after a successful capability probe." else "Connect Shizuku and grant VanBooster permission to enable controls.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Supported display modes", fontWeight = FontWeight.SemiBold)
                device.displayModes.forEach { modeLabel ->
                    val match = Regex("([0-9]{3,5})×([0-9]{3,5}) @ ([0-9]{2,3}) Hz").matchEntire(modeLabel)
                    if (match != null) {
                        val width = match.groupValues[1]
                        val height = match.groupValues[2]
                        val rate = match.groupValues[3]
                        OutlinedButton(
                            onClick = {
                                ShizukuRuntime.performDeviceAction(context, "refresh_set", "${width}x${height}@${rate}") { result ->
                                    onDisplayActionResult(result)
                                }
                            },
                            enabled = shellReady && refreshControlReady,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Use ${width}×${height} at ${rate} Hz") }
                    }
                }
                val highestMode = device.displayModes.mapNotNull { label ->
                    Regex("([0-9]{3,5})×([0-9]{3,5}) @ ([0-9]{2,3}(?:\\.[0-9]+)?) Hz").matchEntire(label)?.let {
                        Triple(it.groupValues[1], it.groupValues[2], it.groupValues[3].toFloatOrNull() ?: 0f)
                    }
                }.maxByOrNull { it.third }
                OutlinedButton(
                    onClick = {
                        highestMode?.let { mode ->
                            ShizukuRuntime.performDeviceAction(context, "refresh_set", mode.first + "x" + mode.second + "@" + mode.third) { onDisplayActionResult(it) }
                        }
                    },
                    enabled = shellReady && refreshControlReady && highestMode != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Automatically select highest supported refresh rate") }
                OutlinedButton(
                    onClick = { ShizukuRuntime.performDeviceAction(context, "refresh_reset", "") { onDisplayActionResult(it) } },
                    enabled = shellReady && refreshControlReady, modifier = Modifier.fillMaxWidth()
                ) { Text("Reset preferred refresh/display mode") }
                Text("Resolution override", fontWeight = FontWeight.SemiBold)
                device.displayModes.mapNotNull { label ->
                    Regex("([0-9]{3,5})×([0-9]{3,5}) @").find(label)?.let { it.groupValues[1] to it.groupValues[2] }
                }.distinct().forEach { (width, height) ->
                    OutlinedButton(
                        onClick = { ShizukuRuntime.performDeviceAction(context, "resolution_set", "${width}x${height}") { onDisplayActionResult(it) } },
                        enabled = shellReady && resolutionControlReady, modifier = Modifier.fillMaxWidth()
                    ) { Text("Set resolution ${width}×${height}") }
                }
                OutlinedButton(
                    onClick = { ShizukuRuntime.performDeviceAction(context, "resolution_reset", "") { onDisplayActionResult(it) } },
                    enabled = shellReady && resolutionControlReady, modifier = Modifier.fillMaxWidth()
                ) { Text("Reset resolution to device default") }
                Text("Display density (DPI)", fontWeight = FontWeight.SemiBold)
                val currentDpi = context.resources.displayMetrics.densityDpi
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { ShizukuRuntime.performDeviceAction(context, "density_set", (currentDpi * 0.9f).toInt().toString()) { onDisplayActionResult(it) } },
                        enabled = shellReady && densityControlReady, modifier = Modifier.weight(1f)
                    ) { Text("Smaller UI") }
                    OutlinedButton(
                        onClick = { ShizukuRuntime.performDeviceAction(context, "density_set", (currentDpi * 1.1f).toInt().toString()) { onDisplayActionResult(it) } },
                        enabled = shellReady && densityControlReady, modifier = Modifier.weight(1f)
                    ) { Text("Larger UI") }
                }
                OutlinedButton(
                    onClick = { ShizukuRuntime.performDeviceAction(context, "density_reset", "") { onDisplayActionResult(it) } },
                    enabled = shellReady && densityControlReady, modifier = Modifier.fillMaxWidth()
                ) { Text("Reset DPI to device default") }
                OutlinedButton(
                    onClick = {
                        ShizukuRuntime.performDeviceAction(context, "display_reset_all", "") { onDisplayActionResult(it) }
                    },
                    enabled = shellReady && (refreshControlReady || resolutionControlReady || densityControlReady),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Restore supported display defaults") }
                Text("Changing resolution or DPI can alter layout and readability. Use reset controls if the result is uncomfortable. OEM restrictions may reject these commands.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { FeatureDetail("Refresh-rate control", if (telemetryStatus["refresh_control"]?.first == true) "Command detected" else "Unsupported / not exposed", telemetryStatus["refresh_control"]?.second ?: "Waiting for a Shizuku capability probe.", telemetryStatus["refresh_control"]?.first == true) }
        item { FeatureDetail("Resolution control", if (telemetryStatus["resolution_control"]?.first == true && device.displayModes.isNotEmpty()) "Command detected" else "Unsupported / not exposed", telemetryStatus["resolution_control"]?.second ?: "Waiting for a Shizuku capability probe.", telemetryStatus["resolution_control"]?.first == true && device.displayModes.isNotEmpty()) }
        item { FeatureDetail("DPI control", if (telemetryStatus["density_control"]?.first == true) "Command detected" else "Unsupported / not exposed", telemetryStatus["density_control"]?.second ?: "Waiting for a Shizuku capability probe.", telemetryStatus["density_control"]?.first == true) }
        item { FeatureDetail("CPU benchmarking", "Available", "A short local CPU digest workload is implemented. Its operations-per-second result is device-specific and is not a standardized gaming score.", true) }
        item { FeatureDetail("Process management", "Per-app stop action available", "The Games tab now provides an explicit Stop app action for selected apps through Shizuku. This closes the chosen app; it is not a RAM cleaner.", true) }
        item { FeatureDetail("Per-game CPU/GPU tuning", "Android Game Mode only", "Saved game profiles request Android Game Mode where supported. Direct CPU/GPU frequency and voltage controls remain unavailable because no stable public OEM interface exists.", false) }
        item { Detail("Current status", "Standard monitoring", notice) }
        item {
            GlassPanel {
                Text("About VanBooster", fontWeight = FontWeight.SemiBold)
                Text("Version 0.3.5 • Development build", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String, status: String, granted: Boolean, explanation: String,
    onRequest: (() -> Unit)? = null, enabled: Boolean = true
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(status, color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium)
        }
        Text(explanation, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
        if (onRequest != null) {
            OutlinedButton(onClick = onRequest, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(if (granted) "Open settings" else "Request / open access")
            }
        }
    }
}

@Composable
private fun FeatureDetail(title: String, value: String, detail: String, available: Boolean) {
    val contentAlpha = if (available) 1f else 0.48f
    GlassPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha))
            Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                style = MaterialTheme.typography.labelLarge)
        }
        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha))
    }
}

@Composable
private fun Detail(title: String, value: String, detail: String) {
    GlassPanel {
        Text(title, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Metric(modifier: Modifier, icon: ImageVector, title: String, value: String, detail: String) {
    Card(modifier, shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xD91A2A40)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.outline.copy(alpha = 0.30f),
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
        )))) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GlassPanel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xD9142235)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.62f),
            androidx.compose.ui.graphics.Color(0x665A7B9E),
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.38f)
        )))) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(
            androidx.compose.ui.graphics.Color(0x332C6384),
            androidx.compose.ui.graphics.Color.Transparent,
            androidx.compose.ui.graphics.Color(0x1A7763B8)
        ))).padding(16.dp), content = content)
    }
}
