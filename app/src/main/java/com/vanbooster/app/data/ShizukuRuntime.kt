package com.vanbooster.app.data

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import rikka.shizuku.Shizuku

object ShizukuRuntime {
    private var activeArgs: Shizuku.UserServiceArgs? = null
    private var activeConnection: ServiceConnection? = null

    fun inspect(context: Context, onResult: (String) -> Unit) {
        if (!Shizuku.pingBinder()) {
            onResult("Shizuku service is not running.")
            return
        }
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            onResult("Grant Shizuku permission before testing the UserService.")
            return
        }

        disconnect()
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, VanBoosterUserService::class.java.name)
        ).daemon(false)
            .tag("vanbooster-readonly-diagnostics")
            .version(1)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) {
                    onResult("Shizuku connected without a UserService binder.")
                    return
                }
                try {
                    val remote = IVanBoosterUserService.Stub.asInterface(service)
                    onResult(remote.getRuntimeInfo())
                } catch (e: Exception) {
                    onResult("UserService call failed: " + (e.message ?: e.javaClass.simpleName))
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                onResult("Shizuku UserService disconnected.")
            }
        }

        activeArgs = args
        activeConnection = connection
        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Exception) {
            activeArgs = null
            activeConnection = null
            onResult("Unable to start Shizuku UserService: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    fun applyGameMode(context: Context, packageName: String, mode: String, onResult: (String) -> Unit) {
        if (!Shizuku.pingBinder()) {
            onResult("Start Shizuku before applying Android Game Mode.")
            return
        }
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            onResult("Grant VanBooster Shizuku permission first.")
            return
        }
        if (mode !in setOf("standard", "performance", "battery")) {
            onResult("Unsupported Android Game Mode.")
            return
        }
        disconnect()
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, VanBoosterUserService::class.java.name)
        ).daemon(false).tag("vanbooster-game-mode").version(2)
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) {
                    onResult("Shizuku UserService did not provide a binder.")
                    return
                }
                try {
                    val remote = IVanBoosterUserService.Stub.asInterface(service)
                    onResult(remote.setGameMode(packageName, mode))
                } catch (e: Exception) {
                    onResult("Game Mode request failed: " + (e.message ?: e.javaClass.simpleName))
                } finally {
                    disconnect()
                }
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                onResult("Shizuku UserService disconnected.")
            }
        }
        activeArgs = args
        activeConnection = connection
        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Exception) {
            activeArgs = null
            activeConnection = null
            onResult("Unable to bind Shizuku UserService: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    fun performDeviceAction(context: Context, action: String, value: String = "", onResult: (String) -> Unit) {
        if (!Shizuku.pingBinder()) {
            onResult("Start Shizuku before using this device control.")
            return
        }
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            onResult("Grant VanBooster Shizuku permission first.")
            return
        }
        disconnect()
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, VanBoosterUserService::class.java.name)
        ).daemon(false).tag("vanbooster-device-control").version(3)
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) {
                    onResult("Shizuku UserService did not provide a binder.")
                    return
                }
                try {
                    val remote = IVanBoosterUserService.Stub.asInterface(service)
                    onResult(remote.performDeviceAction(action, value))
                } catch (error: Exception) {
                    onResult("Device control failed: " + (error.message ?: error.javaClass.simpleName))
                } finally {
                    disconnect()
                }
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                onResult("Shizuku UserService disconnected.")
            }
        }
        activeArgs = args
        activeConnection = connection
        try {
            Shizuku.bindUserService(args, connection)
        } catch (error: Exception) {
            activeArgs = null
            activeConnection = null
            onResult("Unable to bind Shizuku UserService: " + (error.message ?: error.javaClass.simpleName))
        }
    }

    fun probeTelemetry(context: Context, packageName: String, onResult: (String) -> Unit) {
        if (!Shizuku.pingBinder()) { onResult("Shizuku service is not running."); return }
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            onResult("Grant VanBooster Shizuku permission to check privileged telemetry sources."); return
        }
        disconnect()
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, VanBoosterUserService::class.java.name)
        ).daemon(false).tag("vanbooster-telemetry-probe").version(4)
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) { onResult("Telemetry probe service returned no binder."); return }
                try { onResult(IVanBoosterUserService.Stub.asInterface(service).probeTelemetry(packageName)) }
                catch (error: Exception) { onResult("Telemetry probe failed: " + (error.message ?: error.javaClass.simpleName)) }
                finally { disconnect() }
            }
            override fun onServiceDisconnected(name: ComponentName?) { onResult("Telemetry probe service disconnected.") }
        }
        activeArgs = args
        activeConnection = connection
        try { Shizuku.bindUserService(args, connection) }
        catch (error: Exception) { activeArgs = null; activeConnection = null; onResult("Unable to bind telemetry probe: " + (error.message ?: error.javaClass.simpleName)) }
    }
    fun sampleTelemetry(context: Context, packageName: String, onResult: (String) -> Unit) {
        if (!Shizuku.pingBinder()) { onResult("error|Shizuku service is not running."); return }
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            onResult("error|Grant VanBooster Shizuku permission to sample telemetry."); return
        }
        disconnect()
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, VanBoosterUserService::class.java.name)
        ).daemon(false).tag("vanbooster-telemetry-sample").version(5)
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) { onResult("error|Telemetry service returned no binder."); return }
                try { onResult(IVanBoosterUserService.Stub.asInterface(service).sampleTelemetry(packageName)) }
                catch (error: Exception) { onResult("error|" + (error.message ?: error.javaClass.simpleName)) }
                finally { disconnect() }
            }
            override fun onServiceDisconnected(name: ComponentName?) { onResult("error|Telemetry service disconnected.") }
        }
        activeArgs = args
        activeConnection = connection
        try { Shizuku.bindUserService(args, connection) }
        catch (error: Exception) { activeArgs = null; activeConnection = null; onResult("error|" + (error.message ?: error.javaClass.simpleName)) }
    }

    fun disconnect() {
        val args = activeArgs
        val connection = activeConnection
        if (args != null && connection != null) {
            try {
                Shizuku.unbindUserService(args, connection, true)
            } catch (_: Exception) {
            }
        }
        activeArgs = null
        activeConnection = null
    }
}
