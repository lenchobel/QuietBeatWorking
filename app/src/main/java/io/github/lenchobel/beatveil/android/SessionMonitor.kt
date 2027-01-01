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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Watches active Android media sessions through [MediaSessionManager] once notification listener
 * access is granted, without waiting solely on NotificationListenerService binder timing.
 */
class SessionMonitor {
    private val handler = Handler(Looper.getMainLooper())
    private val holders = HashMap<MediaSession.Token, Holder>()
    private val holdTrackers = HashMap<String, HoldPolicy.Tracker>()
    private val pendingGone = HashMap<String, Runnable>()
    private val unsubscribe = mutableListOf<() -> Unit>()
    private var manager: MediaSessionManager? = null
    private var listenerComponent: ComponentName? = null
    private var attached = false
    private var resumePkg: String? = null
    private var resumeUntilMs = 0L
    private var resumeForce = false
    private var resumePlayAttempts = 0
    private var resumeKeyFallbackSent = false
    private val resumeTicker = object : Runnable {
        override fun run() = attemptResume()
    }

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
        pendingGone.values.forEach { handler.removeCallbacks(it) }
        pendingGone.clear()
        holdTrackers.clear()
        resumePkg = null
        resumeForce = false
        resumePlayAttempts = 0
        resumeKeyFallbackSent = false
        handler.removeCallbacks(resumeTicker)
        Notices.cancelPaused(BeatVeil.appContext)
        BeatVeil.serviceConnected.set(false)
        BeatVeil.nowWatching.set(null)
    }

    /**
     * After a skip relaunch, start playback as soon as the app publishes a playable session.
     * Retries until the session is playing, an ad ends, or the timeout ends. [force] comes from the
     * user tapping the Play notice, so it starts playback even if Spotify restored an ad.
     */
    fun requestResume(pkg: String, force: Boolean = false) {
        handler.post {
            resumePkg = pkg
            resumeForce = force
            resumePlayAttempts = 0
            resumeKeyFallbackSent = false
            resumeUntilMs = SystemClock.elapsedRealtime() + RESUME_TIMEOUT_MS
            handler.removeCallbacks(resumeTicker)
            Notices.cancelPaused(BeatVeil.appContext)
            attemptResume()
        }
    }

    private fun attemptResume() {
        val pkg = resumePkg ?: return
        val now = SystemClock.elapsedRealtime()
        if (now > resumeUntilMs) {
            resumePkg = null
            resumeForce = false
            resumePlayAttempts = 0
            resumeKeyFallbackSent = false
            DebugLog.add("shizuku", "Could not resume playback in $pkg; showing Play notice")
            Notices.postPaused(BeatVeil.appContext, pkg)
            return
        }
        val controller = holders.values.firstOrNull { it.pkg == pkg }?.controller
            ?: activeController(pkg)
        if (controller == null) {
            handler.postDelayed(resumeTicker, RESUME_RETRY_MS)
            return
        }
        val snapshot = SnapshotReader.read(controller)
        val profile = BeatVeil.profiles.active(pkg)
        val verdict = profile?.let { AdDetector.judge(snapshot, it).verdict } ?: Verdict.NOT_AD
        if (verdict == Verdict.AD && !resumeForce) {
            // Do not start an ad. If it is playing anyway, wait for it to end; if it stays paused,
            // the timeout shows a Play notice instead.
            if (snapshot.active) {
                resumeUntilMs = maxOf(resumeUntilMs, now + RESUME_AD_GRACE_MS)
            }
            handler.postDelayed(resumeTicker, RESUME_RETRY_MS)
            return
        }
        if (verdict == Verdict.UNSURE) {
            handler.postDelayed(resumeTicker, RESUME_RETRY_MS)
            return
        }
        // Only treat actual STATE_PLAYING as resumed; BUFFERING/CONNECTING during cold start can drop back to PAUSED.
        if (snapshot.active && !snapshot.transitioning) {
            resumePkg = null
            resumeForce = false
            resumePlayAttempts = 0
            resumeKeyFallbackSent = false
            Notices.cancelPaused(BeatVeil.appContext)
            DebugLog.add("shizuku", "Playback resumed in $pkg")
            return
        }
        if (snapshot.transitioning) {
            handler.postDelayed(resumeTicker, RESUME_RETRY_MS)
            return
        }
        try {
            controller.transportControls.play()
            resumePlayAttempts += 1
        } catch (t: Throwable) {
            DebugLog.add("shizuku", "Resume command failed for $pkg: ${t.message}")
            resumePlayAttempts += 1
        }
        if (resumePlayAttempts >= 3 && !resumeKeyFallbackSent) {
            resumeKeyFallbackSent = true
            DebugLog.add("shizuku", "Sending KEYCODE_MEDIA_PLAY fallback for $pkg")
            BeatVeil.dispatchMediaPlay()
        }
        handler.postDelayed(resumeTicker, RESUME_PLAY_RETRY_MS)
    }

    /**
     * Privileged-free skip: asks the player to move past the ad with its own transport controls
     * (next, or seek to the end of the ad). Blocks the caller (use a background thread) until the
     * ad is gone or [timeoutMs] passes. Returns true only when the ad actually stopped.
     *
     * @return true when the player moved past the ad, false when it has no usable control or ignored it.
     */
    fun mediaSkipBlocking(pkg: String, timeoutMs: Long = MEDIA_SKIP_TIMEOUT_MS): Boolean {
        val done = CountDownLatch(1)
        val moved = AtomicBoolean(false)
        handler.post {
            try {
                val controller = holders.values.firstOrNull { it.pkg == pkg }?.controller
                    ?: activeController(pkg)
                if (controller == null) {
                    done.countDown()
                    return@post
                }
                val actions = controller.playbackState?.actions ?: 0L
                val duration = SnapshotReader.read(controller).durationMs ?: 0L
                val controls = controller.transportControls
                val issued = when {
                    (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L -> {
                        DebugLog.add("skip", "Quick skip: asking $pkg to skip to the next item")
                        controls.skipToNext()
                        true
                    }
                    (actions and PlaybackState.ACTION_SEEK_TO) != 0L && duration > 0L -> {
                        DebugLog.add("skip", "Quick skip: asking $pkg to seek past the ad")
                        controls.seekTo((duration - 400L).coerceAtLeast(0L))
                        true
                    }
                    else -> false
                }
                if (!issued) {
                    DebugLog.add("skip", "Quick skip: $pkg offers no next or seek control during the ad")
                    done.countDown()
                    return@post
                }
                val deadline = SystemClock.elapsedRealtime() + timeoutMs
                val check = object : Runnable {
                    override fun run() {
                        if (!isAdActive(pkg)) {
                            moved.set(true)
                            done.countDown()
                            return
                        }
                        if (SystemClock.elapsedRealtime() >= deadline) {
                            done.countDown()
                            return
                        }
                        handler.postDelayed(this, MEDIA_SKIP_POLL_MS)
                    }
                }
                handler.postDelayed(check, MEDIA_SKIP_POLL_MS)
            } catch (t: Throwable) {
                DebugLog.add("skip", "Quick skip failed for $pkg: ${t.message}")
                done.countDown()
            }
        }
        return try {
            done.await(timeoutMs + 900L, TimeUnit.MILLISECONDS)
            moved.get()
        } catch (_: InterruptedException) {
            false
        }
    }

    /** True while [pkg] still publishes an active ad. A gone session counts as "not an ad". */
    private fun isAdActive(pkg: String): Boolean {
        val profile = BeatVeil.profiles.active(pkg) ?: return false
        val controllers = try {
            val mgr = manager ?: return false
            val component = listenerComponent ?: return false
            mgr.getActiveSessions(component).filter { it.packageName == pkg }
        } catch (_: Throwable) {
            return false
        }
        return controllers.any { c ->
            val s = SnapshotReader.read(c)
            s.active && AdDetector.judge(s, profile).verdict == Verdict.AD
        }
    }

    private fun activeController(pkg: String): MediaController? {
        val mgr = manager ?: return null
        val component = listenerComponent ?: return null
        return try {
            mgr.getActiveSessions(component).firstOrNull { it.packageName == pkg }
        } catch (_: Throwable) {
            null
        }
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
                // A session for this app is back; cancel any pending "session gone" cleanup.
                pendingGone.remove(pkg)?.let { handler.removeCallbacks(it) }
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
        val pkg = holder.pkg
        val replacement = holders.values.firstOrNull { it.pkg == pkg }
        if (replacement != null) {
            replacement.push()
            return
        }
        // Hold the zero-leak mute briefly across a session swap (old session gone before the new
        // one appears). This stops the first seconds of an ad from leaking through the gap.
        if (pendingGone.containsKey(pkg)) return
        val gone = Runnable {
            pendingGone.remove(pkg)
            if (holders.values.any { it.pkg == pkg }) return@Runnable
            holdTrackers.remove(pkg)?.reset()
            BeatVeil.engine.onSessionGone(pkg, keepHold = BeatVeil.awaitingMusic(pkg))
            if (BeatVeil.nowWatching.value?.label == BeatVeil.labelFor(pkg)) BeatVeil.nowWatching.set(null)
        }
        pendingGone[pkg] = gone
        handler.postDelayed(gone, SESSION_GONE_GRACE_MS)
    }

    private inner class Holder(val controller: MediaController) : MediaController.Callback() {
        val pkg: String = controller.packageName
        private var lastKey: String? = null
        private var edgeTimer: Runnable? = null

        fun attach() = controller.registerCallback(this, handler)

        private fun cancelEdgeTimer() {
            edgeTimer?.let { handler.removeCallbacks(it) }
            edgeTimer = null
        }

        fun detach() {
            cancelEdgeTimer()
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
            BeatVeil.onAdSignal(
                pkg = pkg,
                result = result,
                active = snapshot.active,
                remote = snapshot.remote,
                unmuteDelayMs = BeatVeil.settings.unmuteDelayMs.value.toLong(),
                durationMs = snapshot.durationMs,
            )

            // Zero-leak mode: be quiet just before a song ends and while the player transitions,
            // bridging brief inactive gaps and metadata lag so the first instant of an ad cannot leak.
            // The tracker is per app, not per session, so a new session continues an active hold.
            val holdTracker = holdTrackers.getOrPut(pkg) { HoldPolicy.Tracker() }
            val decision = holdTracker.evaluate(
                snapshot,
                result.verdict,
                BeatVeil.settings.zeroLeak.value,
                BeatVeil.settings.edgeLeadMs.value.toLong(),
                SystemClock.elapsedRealtime(),
            )
            BeatVeil.engine.onHold(pkg, decision.holdNow || BeatVeil.awaitingMusic(pkg))
            decision.recheckInMs?.let { wait ->
                val timer = Runnable { push() }
                edgeTimer = timer
                handler.postDelayed(timer, wait.coerceAtLeast(1L))
            }
        }
    }

    private companion object {
        const val SESSION_GONE_GRACE_MS = 1_500L
        const val RESUME_TIMEOUT_MS = 12_000L
        const val RESUME_AD_GRACE_MS = 5_000L
        const val RESUME_RETRY_MS = 300L
        const val RESUME_PLAY_RETRY_MS = 750L
        const val MEDIA_SKIP_TIMEOUT_MS = 1_400L
        const val MEDIA_SKIP_POLL_MS = 120L
    }
}
