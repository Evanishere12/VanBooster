package com.vanbooster.app.data

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

object DoNotDisturbAccess {
    fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun hasAccess(context: Context): Boolean = manager(context).isNotificationPolicyAccessGranted

    fun openSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun isEnabled(context: Context): Boolean =
        manager(context).currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        if (!hasAccess(context)) return false
        manager(context).setInterruptionFilter(
            if (enabled) NotificationManager.INTERRUPTION_FILTER_NONE
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return true
    }
}
