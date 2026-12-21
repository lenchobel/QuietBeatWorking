package io.github.lenchobel.beatveil.android

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.lenchobel.beatveil.core.AdDetector
import io.github.lenchobel.beatveil.core.DebugLog
import io.github.lenchobel.beatveil.core.HoldPolicy
import io.github.lenchobel.beatveil.core.Verdict

/**
 * Watches active Android media sessions through [MediaSessionManager] once notification listener
 * access is granted, without waiting solely on NotificationListenerService binder timing.
 */
class SessionMonitor {
    private val handler = Handler(Looper.getMainLooper())
    private val holders = HashMap<MediaSession.Token, Holder>()
    private val unsubscribe = mutableListOf<() -> Unit>()
    private var manager: MediaSessionManager? = null
    private var listenerComponent: ComponentName? = null
    private var attached = false

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        handleSessions(controllers.orEmpty())
    }

    fun start(context: Context): Boolean {
        val component = Permissions.listenerComponent(context)
        val mgr = manager ?: context.getSystemService(MediaSessionManager::class.java).also { manager = it }
        if (mgr == null) {
            stop()
            BeatVeil.permissionError.set(true)
            DebugLog.add("service", "MediaSessionManager unavailable")
            return false
        }
        listenerComponent = component

        if (!attached) {
            try {
                mgr.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
            } catch (e: SecurityException) {
                stop()
                BeatVeil.permissionError.set(true)
                DebugLog.add("service", "Android refused media session access: ${e.message}")
                return false
            }
            attached = true
            val s = BeatVeil.settings
            unsubscribe += s.masterEnabled.observe { resync() }
            unsubscribe += s.enabledPackages.observe { resync() }
            unsubscribe += s.customProfiles.observe { resync() }
            unsubscribe += s.observeAll.observe { resync() }
            unsubscribe += s.zeroLeak.observe { resync() }
            unsubscribe += s.edgeLeadMs.observe { resync() }
            DebugLog.add("service", "Media session watcher active")
        }

        return resync()
    }

    fun stop() {
        attached = false
        listenerComponent = null
        unsubscribe.forEach { it() }
        unsubscribe.clear()
        try {
            manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
            // already gone
        }
        holders.values.forEach { it.detach() }
        holders.clear()
        BeatVeil.serviceConnected.set(false)
        BeatVeil.nowWatching.set(null)
    }

    fun resync(): Boolean {
        val mgr = manager ?: return false
        val component = listenerComponent ?: return false
        return try {
            handleSessions(mgr.getActiveSessions(component))
            BeatVeil.permissionError.set(false)
            BeatVeil.serviceConnected.set(true)
            true
        } catch (e: SecurityException) {
            stop()
            BeatVeil.permissionError.set(true)
            DebugLog.add("service", "Could not read media sessions: ${e.message}")
            false
        }
    }

    private fun handleSessions(controllers: List<MediaController>) {
        val master = BeatVeil.settings.masterEnabled.value
        val observeAll = BeatVeil.settings.observeAll.value
        val seen = HashSet<MediaSession.Token>()

        for (c in controllers) {
            val pkg = c.packageName
            BeatVeil.noteSeen(pkg)
            val token = c.sessionToken
            seen.add(token)
            val wanted = master && (BeatVeil.profiles.active(pkg) != null || observeAll)
            val existing = holders[token]
            if (!wanted) {
                if (existing != null) removeHolder(token)
                continue
            }
            if (existing == null) {
                val holder = Holder(c)
                holders[token] = holder
                holder.attach()
                holder.push()
            } else {
                existing.push()
            }
        }

        for (token in holders.keys.toList()) {
            if (token !in seen) removeHolder(token)
        }
    }

    private fun removeHolder(token: MediaSession.Token) {
        val holder = holders.remove(token) ?: return
        holder.detach()
        val replacement = holders.values.firstOrNull { it.pkg == holder.pkg }
        if (replacement != null) {
            replacement.push()
            return
        }
        BeatVeil.engine.onSessionGone(holder.pkg)
        if (BeatVeil.nowWatching.value?.label == BeatVeil.labelFor(holder.pkg)) BeatVeil.nowWatching.set(null)
    }

    private inner class Holder(val controller: MediaController) : MediaController.Callback() {
        val pkg: String = controller.packageName
        private var lastKey: String? = null
        private var edgeTimer: Runnable? = null
        private val holdTracker = HoldPolicy.Tracker()

        fun attach() = controller.registerCallback(this, handler)

        private fun cancelEdgeTimer() {
            edgeTimer?.let { handler.removeCallbacks(it) }
            edgeTimer = null
        }

        fun detach() {
            cancelEdgeTimer()
            holdTracker.reset()
            try {
                controller.unregisterCallback(this)
            } catch (_: Exception) {
                // already unregistered
            }
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) = push()

        override fun onPlaybackStateChanged(state: PlaybackState?) = push()

        override fun onAudioInfoChanged(info: MediaController.PlaybackInfo) = push()

        override fun onSessionDestroyed() {
            removeHolder(controller.sessionToken)
        }

        fun push() {
            cancelEdgeTimer()
            val snapshot = SnapshotReader.read(controller)
            val profile = BeatVeil.profiles.active(pkg)
            val result = if (profile != null) AdDetector.judge(snapshot, profile) else null

            if (BeatVeil.settings.devMode.value || DebugLog.entries.hasObservers()) {
                val key = "$snapshot|${result?.verdict}"
                if (key != lastKey) {
                    lastKey = key
                    DebugLog.add(
                        "session",
                        SnapshotReader.describe(controller, snapshot, result, BeatVeil.settings.logSongNames.value),
                    )
                }
            } else {
                lastKey = null
            }
            if (profile == null || result == null) return

            val state = when {
                result.verdict == Verdict.AD && snapshot.active -> "Playing an ad"
                snapshot.active -> "Playing music"
                else -> "Paused"
            }
            BeatVeil.nowWatching.set(BeatVeil.NowWatching(profile.label, state))
            BeatVeil.engine.onSignal(
                pkg = pkg,
                verdict = result.verdict,
                active = snapshot.active,
                remote = snapshot.remote,
                unmuteDelayMs = BeatVeil.settings.unmuteDelayMs.value.toLong(),
            )

            // Zero-leak mode: be quiet just before a song ends and while the player transitions,
            // bridging brief inactive gaps and metadata lag so the first instant of an ad cannot leak.
            val decision = holdTracker.evaluate(
                snapshot,
                result.verdict,
                BeatVeil.settings.zeroLeak.value,
                BeatVeil.settings.edgeLeadMs.value.toLong(),
                SystemClock.elapsedRealtime(),
            )
            BeatVeil.engine.onHold(pkg, decision.holdNow)
            decision.recheckInMs?.let { wait ->
                val timer = Runnable { push() }
                edgeTimer = timer
                handler.postDelayed(timer, wait.coerceAtLeast(1L))
            }
        }
    }
}
