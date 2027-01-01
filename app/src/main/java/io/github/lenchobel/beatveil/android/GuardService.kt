package io.github.lenchobel.beatveil.android

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import io.github.lenchobel.beatveil.R
import io.github.lenchobel.beatveil.core.DebugLog
import io.github.lenchobel.beatveil.core.Observable
import io.github.lenchobel.beatveil.ui.MainActivity

/**
 * Keeps BeatVeil's process alive while it watches for ads.
 * Without it, Android (and Samsung's battery manager) can kill the app once it leaves the screen,
 * and then ads slip through unmuted.
 */
class GuardService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notices.ensureChannel(this)
        Notices.cancel(this, Notices.BOOT_ID)
        goForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        return START_STICKY
    }

    override fun onDestroy() {
        running.set(false)
        super.onDestroy()
    }

    private fun goForeground() {
        val open: PendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, Notices.CHANNEL)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Watching for ads in the background")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(Notices.GUARD_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(Notices.GUARD_ID, notification)
            }
            running.set(true)
        } catch (t: Throwable) {
            DebugLog.add("service", "Could not start foreground guard: ${t.message}")
            running.set(false)
            stopSelf()
        }
    }

    companion object {
        /** True while the foreground guard is alive. */
        val running = Observable(false)

        /** Starts the guard when the app is allowed to do so. Returns false when Android blocks the start. */
        fun ensureRunning(context: Context): Boolean {
            if (!Permissions.hasListenerAccess(context) || !BeatVeil.settings.masterEnabled.value) return false
            return try {
                val intent = Intent(context, GuardService::class.java)
                context.startForegroundService(intent)
                true
            } catch (t: Throwable) {
                DebugLog.add("service", "Guard start deferred: ${t.message}")
                false
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, GuardService::class.java)
                context.stopService(intent)
            } catch (_: Throwable) {
            }
        }
    }
}

/** Starts the guard after a phone restart, or leaves a reminder if Android blocks it. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (ShizukuSkipController.isShizukuInstalled(context) && !BeatVeil.shizuku.isAvailable()) {
            BeatVeil.settings.setShizukuNeedsReconnect(true)
            BeatVeil.skipStats.setSkipModeEnabled(false)
            Notices.postShizukuRebootReminder(context, reason = "The phone restarted")
        }
        if (!Permissions.hasListenerAccess(context) || !BeatVeil.settings.masterEnabled.value) return
        if (!GuardService.ensureRunning(context)) {
            Notices.postBootReminder(context)
        }
    }
}

/** Handles the Play button on the "Music is paused" notice. */
class PlayActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Notices.ACTION_PLAY) return
        val pkg = intent.getStringExtra(Notices.EXTRA_PKG) ?: return
        Notices.cancelPaused(context)
        BeatVeil.requestResume(pkg, force = true)
    }
}
