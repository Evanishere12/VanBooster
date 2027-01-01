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
