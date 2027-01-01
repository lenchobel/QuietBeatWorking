package io.github.lenchobel.beatveil.android

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.lenchobel.beatveil.R
import io.github.lenchobel.beatveil.ui.MainActivity

/** Small, silent notices BeatVeil shows in the shade: background guard, reboot reminder, Play button. */
object Notices {
    const val CHANNEL = "beatveil_status"
    const val GUARD_ID = 1001
    const val BOOT_ID = 1002
    const val PAUSED_ID = 1003
    const val SHIZUKU_REBOOT_ID = 1004
    const val ACTION_PLAY = "io.github.lenchobel.beatveil.action.PLAY"
    const val EXTRA_PKG = "pkg"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val channel = NotificationChannel(CHANNEL, "BeatVeil status", NotificationManager.IMPORTANCE_LOW)
        channel.description = "Shows while BeatVeil protects you, and when music needs a tap."
        channel.setShowBadge(false)
        nm.createNotificationChannel(channel)
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun cancel(context: Context, id: Int) {
        try {
            context.getSystemService(NotificationManager::class.java)?.cancel(id)
        } catch (_: Throwable) {
        }
    }

    /** Reminder after a phone restart, until BeatVeil starts its guard again. */
    fun postBootReminder(context: Context) {
        if (!Permissions.hasNotificationPermission(context)) return
        ensureChannel(context)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("BeatVeil is off after the restart")
            .setContentText("Tap to turn protection back on.")
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(BOOT_ID, n)
        } catch (_: Throwable) {
        }
    }

    /** Shown when the relaunched player stays paused, so the user does not have to find the app. */
    fun postPaused(context: Context, pkg: String) {
        if (!Permissions.hasNotificationPermission(context)) return
        ensureChannel(context)
        val play = PendingIntent.getBroadcast(
            context,
            PAUSED_ID,
            Intent(context, PlayActionReceiver::class.java)
                .setAction(ACTION_PLAY)
                .putExtra(EXTRA_PKG, pkg),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Music is paused")
            .setContentText("Tap Play to start the song.")
            .setContentIntent(openApp(context))
            .addAction(0, "Play", play)
            .setAutoCancel(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(PAUSED_ID, n)
        } catch (_: Throwable) {
        }
    }

    fun cancelPaused(context: Context) = cancel(context, PAUSED_ID)

    /** Reminder after a phone restart or when Shizuku stops unexpectedly. */
    fun postShizukuRebootReminder(context: Context, reason: String = "The phone restarted") {
        if (!Permissions.hasNotificationPermission(context)) return
        ensureChannel(context)
        val launch = ShizukuSkipController.launchIntent(context) ?: Intent(context, MainActivity::class.java)
        val open = PendingIntent.getActivity(
            context,
            SHIZUKU_REBOOT_ID,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle("Skip ads was turned off")
            .setContentText("$reason, so Skip ads is disabled. Reconnect Shizuku and re-enable it. BeatVeil still mutes ads.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$reason, so Skip ads is disabled. Open Shizuku and re-enable it to skip ads again. BeatVeil still mutes ads in the meantime.",
                ),
            )
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(SHIZUKU_REBOOT_ID, n)
        } catch (_: Throwable) {
        }
    }

    fun cancelShizukuRebootReminder(context: Context) = cancel(context, SHIZUKU_REBOOT_ID)
}
