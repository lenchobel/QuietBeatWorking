package io.github.lenchobel.beatveil.android

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.net.toUri

object Permissions {
    data class State(val listenerAccess: Boolean, val batteryExempt: Boolean, val notifications: Boolean) {
        val ready: Boolean get() = listenerAccess
    }

    fun listenerComponent(context: Context): ComponentName =
        ComponentName(context, SessionWatcherService::class.java)

    fun read(context: Context) = State(hasListenerAccess(context), isBatteryExempt(context), hasNotificationPermission(context))

    fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun hasListenerAccess(context: Context): Boolean {
        val component = listenerComponent(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        val grantedByNm = if (nm != null) {
            try {
                nm.isNotificationListenerAccessGranted(component)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
        if (grantedByNm) return true
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(":")
            .mapNotNull { ComponentName.unflattenFromString(it) }
            .any { it == component }
    }

    fun requestRebind(context: Context) {
        try {
            NotificationListenerService.requestRebind(listenerComponent(context))
        } catch (_: Exception) {
            // System ignores or refuses rebind when listener access is not granted.
        }
    }

    fun isBatteryExempt(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: false

    /** Opens BeatVeil's own page in the notification access list when the phone supports it. */
    fun accessIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= 30) {
            val component = ComponentName(context, SessionWatcherService::class.java)
            return Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        }
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    fun generalAccessIntent() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    /** The App info page, where Android 13+ hides "Allow restricted settings" in the top-right menu. */
    fun appInfoIntent(context: Context) = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        "package:${context.packageName}".toUri(),
    )

    /** Opens BeatVeil's notification settings page (useful when POST_NOTIFICATIONS is permanently denied). */
    fun appNotificationSettingsIntent(context: Context): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    /** Android's Developer options page, where Wireless debugging lives. */
    fun developerOptionsIntent() = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

    /** The battery optimization list. We do not ask for the exemption permission on purpose. */
    fun batteryIntent() = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun linkIntent(url: String) = Intent(Intent.ACTION_VIEW, url.toUri())
}
