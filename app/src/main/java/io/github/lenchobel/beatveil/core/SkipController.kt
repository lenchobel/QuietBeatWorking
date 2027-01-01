package io.github.lenchobel.beatveil.core

/** State machine for optional Shizuku-based ad skipping. */
sealed interface SkipState {
    data object Idle : SkipState
    data class AdDetected(val pkg: String, val reason: String) : SkipState
    data class Skipping(val pkg: String, val startedAtMs: Long) : SkipState
    data class FallbackToMute(val pkg: String, val reason: String) : SkipState
}

/**
 * Skip Mode counters stored in DataStore.
 * `adsMuted` stays in the existing [io.github.lenchobel.beatveil.android.StatsStore] to avoid dual stats.
 */
data class SkipStats(
    val adsSkipped: Int = 0,
    val secondsSaved: Long = 0L,
    val fallbackMutes: Int = 0,
) {
    fun withSkip(savedSeconds: Long): SkipStats = copy(
        adsSkipped = adsSkipped + 1,
        secondsSaved = secondsSaved + savedSeconds.coerceAtLeast(0L),
    )

    fun withFallbackMute(): SkipStats = copy(
        fallbackMutes = fallbackMutes + 1,
    )

    fun totalHandled(adsMuted: Int): Int = adsSkipped + adsMuted.coerceAtLeast(0)
}

/** Thin reuse wrapper over [AdDetector.judge] so Skip Mode and Mute Mode share identical detection rules. */
object SkipAdClassifier {
    const val SPOTIFY_PACKAGE = "com.spotify.music"
    const val DEFAULT_AD_SECONDS_SAVED = 30L

    fun classify(snapshot: Snapshot, profile: AppProfile): AdDetector.Result =
        AdDetector.judge(snapshot, profile)

    fun isSkipEligible(pkg: String, result: AdDetector.Result, active: Boolean, remote: Boolean, remoteGuard: Boolean): Boolean =
        pkg == SPOTIFY_PACKAGE &&
            result.verdict == Verdict.AD &&
            active &&
            !(remote && remoteGuard)

    /** Estimates seconds saved by skipping an ad using metadata duration when available. */
    fun estimateSecondsSaved(durationMs: Long?): Long {
        if (durationMs == null || durationMs <= 0L) return DEFAULT_AD_SECONDS_SAVED
        val seconds = durationMs / 1_000L
        return seconds.coerceIn(5L, 180L)
    }
}

/** Abstraction over the privileged skip backend (Shizuku in production, fakes in unit tests). */
interface SkipController {
    fun isAvailable(): Boolean
    fun hasPermission(): Boolean
    fun forceStopAndResume(pkg: String): Result<Unit>
}

/**
 * Tries a privileged-free skip method first (the player's own next/seek controls) and only
 * falls back to the backup method (Shizuku force-stop) when the first one cannot move past the ad.
 * The combined controller stays available while either method works, so a stopped Shizuku never
 * disables Skip Mode.
 */
class TieredSkipController(
    private val first: SkipController,
    private val backup: SkipController,
) : SkipController {
    private fun usable(c: SkipController) = c.isAvailable() && c.hasPermission()

    override fun isAvailable(): Boolean = first.isAvailable() || backup.isAvailable()

    override fun hasPermission(): Boolean = usable(first) || usable(backup)

    override fun forceStopAndResume(pkg: String): Result<Unit> {
        var firstError: String? = null
        if (usable(first)) {
            val outcome = first.forceStopAndResume(pkg)
            if (outcome.isSuccess) return outcome
            firstError = outcome.exceptionOrNull()?.message
        }
        if (usable(backup)) {
            val outcome = backup.forceStopAndResume(pkg)
            if (outcome.isSuccess) return outcome
            return Result.failure(IllegalStateException(firstError ?: outcome.exceptionOrNull()?.message ?: "Skip failed"))
        }
        return Result.failure(
            IllegalStateException(firstError ?: "No skip method is available"),
        )
    }
}

interface SkipListener {
    fun onStateChanged(state: SkipState) {}
    fun onSkipSucceeded(pkg: String, secondsSaved: Long) {}
    fun onFallbackToMute(pkg: String, reason: String) {}
}

/**
 * Coordinates Skip Mode transitions and enforces automatic fallback to Mute Mode.
 * Pure Kotlin and deterministic when given a fake [Clock] and [SkipController].
 */
class SkipCoordinator(
    private val controller: SkipController,
    private val clock: Clock,
    private val listener: SkipListener? = null,
    private val cooldownMs: Long = 12_000L,
    private val maxSkipsPerWindow: Int = 2,
    private val windowMs: Long = 90_000L,
    private val targetPackages: Set<String> = setOf(SkipAdClassifier.SPOTIFY_PACKAGE),
) {
    @Volatile
    var state: SkipState = SkipState.Idle
        private set

    private val lock = Any()
    private val lastSkipAt = HashMap<String, Long>()
    private val recentSkips = HashMap<String, ArrayDeque<Long>>()

    private fun setState(next: SkipState) {
        val changed = synchronized(lock) {
            if (state == next) false
            else {
                state = next
                true
            }
        }
        if (changed) listener?.onStateChanged(next)
    }

    /**
     * Handles a confirmed ad decision.
     *
     * @return `true` if Skip Mode handled the ad (caller must NOT mute),
     *         `false` if caller should fall back to [MuteEngine].
     */
    fun onSignal(
        pkg: String,
        result: AdDetector.Result,
        active: Boolean,
        remote: Boolean,
        remoteGuard: Boolean,
        skipModeEnabled: Boolean,
        durationMs: Long? = null,
    ): Boolean {
        if (!skipModeEnabled) {
            if (state !is SkipState.Idle) setState(SkipState.Idle)
            return false
        }

        if (result.verdict != Verdict.AD || !active) {
            if (result.verdict == Verdict.NOT_AD && active) {
                setState(SkipState.Idle)
            }
            return false
        }

        // Never skip a non-target app or remote/cast playback; let normal MuteEngine rules apply.
        if (pkg !in targetPackages) return false
        if (remote && remoteGuard) return false

        val now = clock.now()
        val cooldownLeft = synchronized(lock) {
            val previous = lastSkipAt[pkg]
            if (previous != null && now - previous < cooldownMs) {
                (cooldownMs - (now - previous)) / 1000L
            } else {
                null
            }
        }
        if (cooldownLeft != null) {
            // Avoid force-stop loops if an ad immediately re-triggers; fall back cleanly to Mute Mode.
            val reason = "Cooldown active (${cooldownLeft}s left)"
            setState(SkipState.FallbackToMute(pkg, reason))
            listener?.onFallbackToMute(pkg, reason)
            return false
        }

        val limitCount = synchronized(lock) {
            val history = recentSkips.getOrPut(pkg) { ArrayDeque() }
            while (history.isNotEmpty() && now - history.first() >= windowMs) {
                history.removeFirst()
            }
            if (history.size >= maxSkipsPerWindow) history.size else null
        }
        if (limitCount != null) {
            val reason = "Skip limit reached ($limitCount/$maxSkipsPerWindow in ${windowMs / 1000L}s)"
            setState(SkipState.FallbackToMute(pkg, reason))
            listener?.onFallbackToMute(pkg, reason)
            return false
        }

        setState(SkipState.AdDetected(pkg, result.reason))

        if (!controller.isAvailable()) {
            val reason = "Shizuku is not running"
            setState(SkipState.FallbackToMute(pkg, reason))
            listener?.onFallbackToMute(pkg, reason)
            return false
        }

        if (!controller.hasPermission()) {
            val reason = "Shizuku permission not granted"
            setState(SkipState.FallbackToMute(pkg, reason))
            listener?.onFallbackToMute(pkg, reason)
            return false
        }

        setState(SkipState.Skipping(pkg, now))
        val outcome = controller.forceStopAndResume(pkg)
        return if (outcome.isSuccess) {
            val finishedAt = clock.now()
            synchronized(lock) {
                lastSkipAt[pkg] = finishedAt
                recentSkips.getOrPut(pkg) { ArrayDeque() }.addLast(finishedAt)
            }
            val saved = SkipAdClassifier.estimateSecondsSaved(durationMs)
            listener?.onSkipSucceeded(pkg, saved)
            setState(SkipState.Idle)
            true
        } else {
            val reason = outcome.exceptionOrNull()?.message ?: "Shizuku command failed"
            setState(SkipState.FallbackToMute(pkg, reason))
            listener?.onFallbackToMute(pkg, reason)
            false
        }
    }

    /** Called when Shizuku binder dies unexpectedly. */
    fun onBinderLost(activePkg: String? = null) {
        val current = state
        val pkg = activePkg ?: when (current) {
            is SkipState.AdDetected -> current.pkg
            is SkipState.Skipping -> current.pkg
            is SkipState.FallbackToMute -> current.pkg
            SkipState.Idle -> null
        }
        if (pkg != null) {
            val reason = "Shizuku binder disconnected"
            setState(SkipState.FallbackToMute(pkg, reason))
            listener?.onFallbackToMute(pkg, reason)
        } else {
            setState(SkipState.Idle)
        }
    }

    /** Called when an ad session disappears or normal music resumes. */
    fun onAdEnded() {
        setState(SkipState.Idle)
    }

    /** Clears cooldowns and rolling window history, returning to [SkipState.Idle]. */
    fun reset() {
        synchronized(lock) {
            lastSkipAt.clear()
            recentSkips.clear()
        }
        setState(SkipState.Idle)
    }
}
