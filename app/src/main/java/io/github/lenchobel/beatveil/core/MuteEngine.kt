package io.github.lenchobel.beatveil.core

/** Everything the engine needs from the phone. Fakes are used in tests. */
interface VolumeController {
    /** True when the music stream is muted (by us or by the user). */
    fun isMuted(): Boolean

    /** Current music volume step. */
    fun index(): Int

    fun mute()

    /** Unmute and bring the volume back to [targetIndex], fading up over [fadeMs] when above 0. */
    fun restore(targetIndex: Int, fadeMs: Long)

    fun cancelFade()
}

interface Scheduler {
    /** Runs [block] after [delayMs]. Posting a tag that is already pending replaces it. */
    fun postDelayed(tag: String, delayMs: Long, block: () -> Unit)

    fun cancel(tag: String)
}

interface Clock {
    fun now(): Long
}

/** Remembers that we muted, so a crash or reboot can never leave the phone silent. */
interface MuteMarker {
    fun save(savedIndex: Int)

    fun clear()

    fun savedIndex(): Int?
}

interface EngineListener {
    /** Only called for real ads, never for the short holds between songs. */
    fun onMuteChanged(muted: Boolean, pkg: String?) {}

    fun onAdFinished(pkg: String, silencedMs: Long) {}
}

data class EngineConfig(
    val remoteGuard: Boolean = true,
    val watchdogMs: Long = 180_000L,
    val fadeMs: Long = 400L,
    /** A hold (silence between songs) never lasts longer than this unless an ad shows up. */
    val holdMaxMs: Long = 5_000L,
    /** After a hold ends, how long to wait before the sound returns. */
    val holdReleaseMs: Long = 120L,
    /** Fade-in length after a hold, so song starts do not click. */
    val holdFadeMs: Long = 150L,
)

/**
 * The brain: mutes while any watched app plays an ad, restores afterwards.
 * Single threaded: call it from one thread (the main thread on Android).
 *
 * Two kinds of mute:
 * - AD: an app says it is playing an ad.
 * - HOLD: zero-leak mode. A short silence just before a song ends or while the player loads the
 *   next item, so the first instant of an ad can never be heard. Becomes an AD mute the moment an
 *   ad is confirmed, or lets go quickly when the next item turns out to be music.
 *
 * Safety rules:
 * - An ad mute restores after [EngineConfig.watchdogMs], whatever happens. A hold gives up after
 *   [EngineConfig.holdMaxMs].
 * - Restores at once when the session disappears or the listener disconnects.
 * - Never fights the user: if they change the volume, their choice stays.
 * - Never mutes while casting (when the cast guard is on).
 * - Never mutes a phone that is already silent.
 * - Remembers the mute on disk, so [recoverStale] can undo it after a crash.
 */
class MuteEngine(
    private val volume: VolumeController,
    private val scheduler: Scheduler,
    private val clock: Clock,
    private val marker: MuteMarker,
    private val log: (String) -> Unit,
    private val listener: EngineListener? = null,
    private val config: () -> EngineConfig = { EngineConfig() },
) {
    private data class Signal(val verdict: Verdict, val active: Boolean, val remote: Boolean)

    private enum class Kind { AD, HOLD }

    private val signals = LinkedHashMap<String, Signal>()
    private val holds = LinkedHashSet<String>()
    private var unmuteDelayMs = 500L
    private var savedIndex = 0
    private var adStartedAt = 0L
    private var mutedBy: String? = null
    private var kind = Kind.AD
    private var sawAd = false
    private var userOverrode = false
    private var suppressed = false
    private var holdSuppressed = false
    private var unmutePending = false
    private var skipLogged = false

    var isMuted: Boolean = false
        private set

    fun onSignal(pkg: String, verdict: Verdict, active: Boolean, remote: Boolean, unmuteDelayMs: Long) {
        this.unmuteDelayMs = unmuteDelayMs
        if (verdict == Verdict.UNSURE) {
            // Metadata is not ready yet. Keep what we knew, but follow play / pause / cast changes.
            val old = signals[pkg]
            signals[pkg] = old?.copy(active = active, remote = remote) ?: Signal(Verdict.UNSURE, active, remote)
        } else {
            signals[pkg] = Signal(verdict, active, remote)
        }
        evaluate()
    }

    /** Zero-leak mode: [hold] true means "be quiet for a moment, an ad may be about to start". */
    fun onHold(pkg: String, hold: Boolean) {
        val changed = if (hold) holds.add(pkg) else holds.remove(pkg)
        if (!changed) return
        if (holds.isEmpty()) holdSuppressed = false
        evaluate()
    }

    /** [keepHold] keeps an intentional hold (for example "wait until music is back") across a session swap. */
    fun onSessionGone(pkg: String, keepHold: Boolean = false) {
        signals.remove(pkg)
        if (!keepHold) {
            holds.remove(pkg)
            if (holds.isEmpty()) holdSuppressed = false
        }
        if (isMuted && adPackage() == null && holdPackage() == null) restore("$pkg stopped") else evaluate()
    }

    fun onDisconnected() = reset("listener disconnected")

    /** Forget everything and put the volume back if we muted it. */
    fun reset(reason: String) {
        signals.clear()
        holds.clear()
        suppressed = false
        holdSuppressed = false
        skipLogged = false
        if (isMuted) restore(reason)
    }

    /** Call once at app start. Undoes a mute left behind by a crashed process. */
    fun recoverStale() {
        val saved = marker.savedIndex() ?: return
        if (isMuted) return
        if (volume.isMuted()) {
            volume.restore(saved, 0L)
            log("Recovered: the volume was still muted from an earlier session. Restored to $saved.")
        }
        marker.clear()
    }

    private fun adPackage(): String? {
        val guard = config().remoteGuard
        for ((pkg, s) in signals) {
            if (s.verdict == Verdict.AD && s.active && !(s.remote && guard)) return pkg
        }
        return null
    }

    private fun holdPackage(): String? {
        val guard = config().remoteGuard
        for (pkg in holds) {
            val s = signals[pkg]
            if (s != null && s.remote && guard) continue
            return pkg
        }
        return null
    }

    private fun evaluate() {
        val adPkg = adPackage()
        val holdPkg = if (adPkg == null) holdPackage() else null

        if (adPkg != null) {
            cancelUnmute()
            if (suppressed) return
            if (!isMuted) startMute(adPkg, Kind.AD)
            else if (!sawAd) markAd(adPkg)
            else checkOverride()
            return
        }
        if (holdPkg != null) {
            cancelUnmute()
            if (holdSuppressed) return
            if (!isMuted) startMute(holdPkg, Kind.HOLD) else checkOverride()
            return
        }

        suppressed = false
        skipLogged = false
        if (isMuted && !unmutePending) {
            unmutePending = true
            val wait = if (sawAd) unmuteDelayMs else config().holdReleaseMs
            scheduler.postDelayed(T_UNMUTE, wait) {
                unmutePending = false
                if (adPackage() == null && holdPackage() == null) restore(if (sawAd) "ad ended" else "between songs")
            }
        }
    }

    private fun startMute(pkg: String, newKind: Kind) {
        val currentIndex = volume.index()
        if (currentIndex <= 0 || volume.isMuted()) {
            if (newKind == Kind.AD && !skipLogged) {
                skipLogged = true
                log("Ad from $pkg, but your volume is already off. Nothing to do.")
            }
            return
        }
        savedIndex = currentIndex
        // Mute audio before flushing the disk crash-marker so storage fsync latency cannot leak ad sound.
        volume.mute()
        marker.save(savedIndex)
        isMuted = true
        userOverrode = false
        mutedBy = pkg
        sawAd = false
        kind = newKind
        if (newKind == Kind.AD) {
            markAd(pkg)
        } else {
            scheduler.postDelayed(T_WATCHDOG, config().holdMaxMs) { holdExpired() }
        }
    }

    /** A mute (new or already running as a hold) is now confirmed to be for an ad. */
    private fun markAd(pkg: String) {
        sawAd = true
        kind = Kind.AD
        mutedBy = pkg
        adStartedAt = clock.now()
        scheduler.cancel(T_WATCHDOG)
        scheduler.postDelayed(T_WATCHDOG, config().watchdogMs) { watchdog() }
        log("Muted: $pkg is playing an ad (volume was $savedIndex).")
        listener?.onMuteChanged(true, pkg)
    }

    private fun checkOverride() {
        if (!volume.isMuted() && !userOverrode) {
            userOverrode = true
            if (sawAd) log("You changed the volume during the ad. Leaving it alone.")
        }
    }

    private fun cancelUnmute() {
        scheduler.cancel(T_UNMUTE)
        unmutePending = false
    }

    private fun watchdog() {
        if (!isMuted) return
        log("Safety timeout reached. Restoring the volume.")
        suppressed = adPackage() != null
        restore("safety timeout")
    }

    private fun holdExpired() {
        if (!isMuted || kind != Kind.HOLD) return
        log("Held the sound for a few seconds without hearing an ad, so letting it through.")
        holdSuppressed = true
        restore("hold expired")
    }

    private fun restore(reason: String) {
        if (!isMuted) return
        cancelUnmute()
        scheduler.cancel(T_WATCHDOG)
        isMuted = false
        val by = mutedBy ?: "unknown"
        mutedBy = null
        val wasAd = sawAd
        sawAd = false
        kind = Kind.AD
        val silenced = clock.now() - adStartedAt
        if (volume.isMuted()) {
            val cfg = config()
            volume.restore(savedIndex, if (wasAd) cfg.fadeMs else minOf(cfg.fadeMs, cfg.holdFadeMs))
            if (wasAd) log("Restored the volume to $savedIndex ($reason).")
        } else if (wasAd) {
            log("Left your volume as you set it ($reason).")
        }
        marker.clear()
        if (wasAd) {
            listener?.onMuteChanged(false, by)
            listener?.onAdFinished(by, silenced)
        }
    }

    private companion object {
        const val T_UNMUTE = "unmute"
        const val T_WATCHDOG = "watchdog"
    }
}
