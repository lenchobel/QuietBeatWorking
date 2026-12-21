package io.github.lenchobel.beatveil.android

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import io.github.lenchobel.beatveil.core.DebugLog

/**
 * BeatVeil's ear. Android only lets an app read other apps' media sessions when it is enabled as a
 * notification listener, so this service exists for that single purpose. It never reads, stores or
 * sends the content of any notification: onNotificationPosted is deliberately not implemented.
 */
class SessionWatcherService : NotificationListenerService() {
    private val component: ComponentName get() = ComponentName(this, SessionWatcherService::class.java)

    override fun onListenerConnected() {
        super.onListenerConnected()
        BeatVeil.listenerBound = true
        DebugLog.add("service", "Notification listener connected")
        BeatVeil.syncAccess(this)
    }

    override fun onListenerDisconnected() {
        BeatVeil.listenerBound = false
        DebugLog.add("service", "Notification listener disconnected, asking Android to reconnect")
        try {
            requestRebind(component)
        } catch (e: Exception) {
            DebugLog.add("service", "Could not request a rebind: ${e.message}")
        }
        BeatVeil.syncAccess(this)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        BeatVeil.listenerBound = false
        if (!Permissions.hasListenerAccess(this)) {
            BeatVeil.syncAccess(this)
        }
        super.onDestroy()
    }
}
