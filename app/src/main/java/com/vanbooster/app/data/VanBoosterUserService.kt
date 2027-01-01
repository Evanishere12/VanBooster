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

    override fun destroy() {
        System.exit(0)
    }
}
