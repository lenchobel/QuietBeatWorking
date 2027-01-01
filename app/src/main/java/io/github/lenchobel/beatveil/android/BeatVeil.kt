package io.github.lenchobel.beatveil.android

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.lenchobel.beatveil.core.AdDetector
import io.github.lenchobel.beatveil.core.Clock
import io.github.lenchobel.beatveil.core.DebugLog
import io.github.lenchobel.beatveil.core.EngineConfig
import io.github.lenchobel.beatveil.core.EngineListener
import io.github.lenchobel.beatveil.core.MuteEngine
import io.github.lenchobel.beatveil.core.Observable
import io.github.lenchobel.beatveil.core.SkipAdClassifier
import io.github.lenchobel.beatveil.core.SkipCoordinator
import io.github.lenchobel.beatveil.core.SkipController
import io.github.lenchobel.beatveil.core.SkipListener
import io.github.lenchobel.beatveil.core.SkipState
import io.github.lenchobel.beatveil.core.TieredSkipController
import io.github.lenchobel.beatveil.core.Verdict
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class BeatVeilApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BeatVeil.init(this)
    }
}

/** The app's shared state. Lives as long as the process. Always used from the main thread unless noted. */
object BeatVeil {
    const val SELF_TEST = "beatveil.selftest"

    data class MuteUi(val muted: Boolean = false, val by: String? = null)
    data class NowWatching(val label: String, val state: String)
    data class LastAd(val label: String, val atMs: Long, val silencedMs: Long)

    lateinit var appContext: Context
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var stats: StatsStore
        private set
    lateinit var skipStats: SkipStatsStore
        private set
    @SuppressLint("StaticFieldLeak") // application-scoped, lives for the process
    lateinit var shizuku: ShizukuSkipController
        private set
    lateinit var skipController: SkipController
        private set
    lateinit var skipCoordinator: SkipCoordinator
        private set
    lateinit var profiles: ProfileRepository
        private set
    lateinit var engine: MuteEngine
        private set
    @SuppressLint("StaticFieldLeak") // application-scoped, lives for the process
    lateinit var lab: LabPlayer
        private set

    val serviceConnected = Observable(false)
    val permissionError = Observable(false)
    val muteUi = Observable(MuteUi())
    val nowWatching = Observable<NowWatching?>(null)
    val seenApps = Observable<Set<String>>(emptySet())
    val lastAd = Observable<LastAd?>(null)
    val selfTestRunning = Observable(false)
    val skipState = Observable<SkipState>(SkipState.Idle)
    val skipTestRunning = Observable(false)

    @Volatile
    var listenerBound = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val skipExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "beatveil-skip").apply { isDaemon = true }
    }
    private val skipInFlight = AtomicBoolean(false)
    private val suppressMuteStatPackages = ConcurrentHashMap.newKeySet<String>()
    private val labelCache = ConcurrentHashMap<String, String>()
    private val sessionMonitor by lazy { SessionMonitor() }
    private var started = false
    private var awaitingMusicPkg: String? = null
    private val pendingSimTasks = mutableListOf<Runnable>()
    private val awaitingMusicTimeout = Runnable {
        val pkg = awaitingMusicPkg ?: return@Runnable
        awaitingMusicPkg = null
        engine.onHold(pkg, false)
        engine.onSessionGone(pkg)
        Notices.postPaused(appContext, pkg)
    }

    fun init(app: Application) {
        if (started) return
        started = true
        DebugLog.publishOnMain = { block -> mainHandler.post(block) }
        appContext = app.applicationContext
        settings = SettingsStore(appContext)
        stats = StatsStore(appContext)
        skipStats = SkipStatsStore(appContext)
        profiles = ProfileRepository(settings, appContext.packageName)
        lab = LabPlayer(appContext)

        shizuku = ShizukuSkipController(
            context = appContext,
            onBinderLost = {
                // Shizuku stopping no longer disables Skip: the quick media-control skip still works.
                // Only report the loss when notification access is also gone.
                if (!Permissions.hasListenerAccess(appContext)) skipCoordinator.onBinderLost()
            },
            onResumeRequested = { pkg ->
                sessionMonitor.requestResume(pkg)
            },
        )
        // Quick skip needs only notification access. Shizuku is the backup for ads the player ignores.
        skipController = TieredSkipController(
            first = MediaSkipController(
                available = { !permissionError.value && Permissions.hasListenerAccess(appContext) },
                skip = { pkg -> sessionMonitor.mediaSkipBlocking(pkg) },
            ),
            backup = shizuku,
        )
        skipCoordinator = SkipCoordinator(
            controller = skipController,
            clock = object : Clock { override fun now() = SystemClock.elapsedRealtime() },
            listener = object : SkipListener {
                override fun onStateChanged(state: SkipState) {
                    mainHandler.post { skipState.set(state) }
                }

                override fun onSkipSucceeded(pkg: String, secondsSaved: Long) {
                    skipStats.recordSkip(secondsSaved)
                    DebugLog.add("skip", "Skipped ad in $pkg (~${secondsSaved}s saved)")
                }

                override fun onFallbackToMute(pkg: String, reason: String) {
                    skipStats.recordFallbackMute()
                    DebugLog.add("skip", "Fallback to Mute for $pkg: $reason")
                }
            },
        )

        engine = MuteEngine(
            volume = AndroidVolumeController(appContext),
            scheduler = HandlerScheduler(mainHandler),
            clock = object : Clock { override fun now() = SystemClock.elapsedRealtime() },
            marker = PrefsMuteMarker(appContext),
            log = { DebugLog.add("engine", it) },
            listener = object : EngineListener {
                override fun onMuteChanged(muted: Boolean, pkg: String?) {
                    muteUi.set(MuteUi(muted, pkg?.let { labelFor(it) }))
                }

                override fun onAdFinished(pkg: String, silencedMs: Long) {
                    if (pkg == SELF_TEST || suppressMuteStatPackages.remove(pkg)) return
                    stats.record(silencedMs)
                    lastAd.set(LastAd(labelFor(pkg), System.currentTimeMillis(), silencedMs))
                }
            },
            config = {
                EngineConfig(
                    remoteGuard = settings.remoteGuard.value,
                    watchdogMs = settings.watchdogMin.value * 60_000L,
                    fadeMs = settings.fadeMs.value.toLong(),
                )
            },
        )
        engine.recoverStale()

        settings.masterEnabled.observe { on ->
            if (!on) {
                awaitingMusicPkg?.let { engine.onHold(it, false) }
                awaitingMusicPkg = null
                mainHandler.removeCallbacks(awaitingMusicTimeout)
                Notices.cancelPaused(appContext)
                engine.reset("BeatVeil was paused")
                skipCoordinator.reset()
                nowWatching.set(null)
                GuardService.stop(appContext)
            } else {
                GuardService.ensureRunning(appContext)
            }
        }
        syncAccess(appContext)
        // Initialize Shizuku listeners asynchronously so Application.onCreate() is never blocked.
        skipExecutor.execute {
            try {
                shizuku.ensureInitialized()
            } catch (t: Throwable) {
                DebugLog.add("shizuku", "Deferred init failed: ${t.message}")
            }
        }
        DebugLog.add("app", "BeatVeil started")
    }

    /**
     * Routes an [AdDetector] result through Skip Mode when enabled and eligible for Spotify.
     * Any unavailable/unpermitted/failed Shizuku state automatically falls back to [MuteEngine].
     */
    fun onAdSignal(
        pkg: String,
        result: AdDetector.Result,
        active: Boolean,
        remote: Boolean,
        unmuteDelayMs: Long,
        durationMs: Long? = null,
    ) {
        // Music is back after a skip: let the held silence go and bring the volume back.
        if (result.verdict == Verdict.NOT_AD && active && awaitingMusicPkg == pkg) {
            awaitingMusicPkg = null
            mainHandler.removeCallbacks(awaitingMusicTimeout)
            engine.onHold(pkg, false)
        }

        val skipOn = skipStats.skipModeEnabled.value &&
            !(settings.shizukuNeedsReconnect.value && !shizuku.binderAlive.value)
        val guard = settings.remoteGuard.value
        val eligible = skipOn && SkipAdClassifier.isSkipEligible(pkg, result, active, remote, guard)

        if (!eligible) {
            if (result.verdict == Verdict.NOT_AD && active) {
                skipCoordinator.onAdEnded()
            }
            engine.onSignal(pkg, result.verdict, active, remote, unmuteDelayMs)
            return
        }

        // Fast main-thread fallback when no skip method is usable at all (no listener access and no Shizuku).
        val quickReady = !permissionError.value && Permissions.hasListenerAccess(appContext)
        if (!quickReady && (!shizuku.binderAlive.value || !shizuku.permissionGranted.value)) {
            skipCoordinator.onSignal(
                pkg = pkg,
                result = result,
                active = active,
                remote = remote,
                remoteGuard = guard,
                skipModeEnabled = true,
                durationMs = durationMs,
            )
            engine.onSignal(pkg, result.verdict, active, remote, unmuteDelayMs)
            return
        }

        if (!skipInFlight.compareAndSet(false, true)) {
            return
        }

        // Suppress mute-stat double counting before muting during the skip attempt; clear if skip falls back.
        suppressMuteStatPackages.add(pkg)
        // Briefly mute while the skip runs so no ad burst leaks during the attempt or a restart.
        engine.onSignal(pkg, Verdict.AD, active = true, remote = remote, unmuteDelayMs = unmuteDelayMs)
        skipExecutor.execute {
            val skipped = try {
                skipCoordinator.onSignal(
                    pkg = pkg,
                    result = result,
                    active = active,
                    remote = remote,
                    remoteGuard = guard,
                    skipModeEnabled = true,
                    durationMs = durationMs,
                )
            } finally {
                skipInFlight.set(false)
            }
            mainHandler.post {
                if (skipped) {
                    // Keep the silence closed until Spotify confirms music is playing again (or the
                    // wait times out). No double-counting as an adsMuted event.
                    beginAwaitingMusic(pkg)
                } else {
                    suppressMuteStatPackages.remove(pkg)
                    // Stay in Mute Mode with the original savedIndex until the ad ends (prevents audio leak flash).
                    engine.onSignal(pkg, result.verdict, active, remote, unmuteDelayMs)
                }
            }
        }
    }

    /** True while a skip is waiting for the relaunched player to confirm playing music. */
    fun awaitingMusic(pkg: String): Boolean = awaitingMusicPkg == pkg

    /** Asks the session monitor to start playback after a relaunch. */
    fun requestResume(pkg: String, force: Boolean = false) {
        sessionMonitor.requestResume(pkg, force)
    }

    /** Dispatches an explicit KEYCODE_MEDIA_PLAY fallback off the main thread when Shizuku is available. */
    fun dispatchMediaPlay() {
        if (!shizuku.binderAlive.value || !shizuku.permissionGranted.value) return
        skipExecutor.execute { shizuku.sendMediaPlay() }
    }

    private fun beginAwaitingMusic(pkg: String) {
        awaitingMusicPkg = pkg
        mainHandler.removeCallbacks(awaitingMusicTimeout)
        engine.onHold(pkg, true)
        mainHandler.postDelayed(awaitingMusicTimeout, AWAITING_MUSIC_MS)
    }

    /** Lab helper: exercises the real Shizuku force-stop + relaunch + resume path against Spotify. */
    fun testSkipSpotify() {
        if (skipTestRunning.value || !skipInFlight.compareAndSet(false, true)) return
        skipTestRunning.set(true)
        skipExecutor.execute {
            try {
                skipCoordinator.reset()
                val result = AdDetector.Result(Verdict.AD, "Lab manual Spotify skip test")
                val skipped = skipCoordinator.onSignal(
                    pkg = SkipAdClassifier.SPOTIFY_PACKAGE,
                    result = result,
                    active = true,
                    remote = false,
                    remoteGuard = false,
                    skipModeEnabled = true,
                    durationMs = 30_000L,
                )
                DebugLog.add("lab", if (skipped) "Lab skip test succeeded" else "Lab skip test fell back to Mute")
            } finally {
                skipInFlight.set(false)
                mainHandler.post { skipTestRunning.set(false) }
            }
        }
    }

    private fun cancelSimTasks() {
        pendingSimTasks.forEach { mainHandler.removeCallbacks(it) }
        pendingSimTasks.clear()
    }

    private fun postSim(delayMs: Long, block: () -> Unit) {
        lateinit var task: Runnable
        task = Runnable {
            pendingSimTasks.remove(task)
            block()
        }
        pendingSimTasks.add(task)
        mainHandler.postDelayed(task, delayMs)
    }

    /** Lab helper: simulates a successful ad skip in state + DataStore stats without touching Spotify. */
    fun simulateSkipSuccess() {
        cancelSimTasks()
        skipState.set(SkipState.AdDetected(SkipAdClassifier.SPOTIFY_PACKAGE, "Simulated ad flag"))
        postSim(250L) {
            skipState.set(SkipState.Skipping(SkipAdClassifier.SPOTIFY_PACKAGE, SystemClock.elapsedRealtime()))
        }
        postSim(700L) {
            skipStats.recordSkip(30L)
            skipState.set(SkipState.Idle)
            DebugLog.add("lab", "Simulated skip success (+1 adsSkipped, +30s saved)")
        }
    }

    /** Lab helper: simulates Shizuku failure falling back to Mute Mode and increments fallbackMutes. */
    fun simulateSkipFallback() {
        cancelSimTasks()
        val pkg = SkipAdClassifier.SPOTIFY_PACKAGE
        skipStats.recordFallbackMute()
        skipState.set(SkipState.FallbackToMute(pkg, "Simulated skip failure"))
        DebugLog.add("lab", "Simulated fallback to Mute (+1 fallbackMutes)")
        engine.onSignal(pkg, Verdict.AD, active = true, remote = false, unmuteDelayMs = 0L)
        postSim(2_500L) {
            engine.onSessionGone(pkg)
            skipState.set(SkipState.Idle)
        }
    }

    /**
     * Ensures media-session monitoring matches current notification-listener permission.
     * Attaches directly via [MediaSessionManager] when permitted so ad blocking and UI state do not
     * stall if Android delays binding [SessionWatcherService].
     */
    fun syncAccess(context: Context = appContext) {
        if (!started) return
        if (!Permissions.hasListenerAccess(context)) {
            GuardService.stop(context)
            sessionMonitor.stop()
            permissionError.set(false)
            engine.onDisconnected()
            return
        }
        if (!listenerBound) {
            Permissions.requestRebind(context)
        }
        // Keep the process alive off-screen so ads are still caught when BeatVeil is not open.
        GuardService.ensureRunning(context)
        sessionMonitor.start(context)
    }

    fun noteSeen(pkg: String) {
        if (pkg !in seenApps.value) seenApps.update { it + pkg }
    }

    /** Mutes for [durationMs] without any other app, to check that muting and restoring work. */
    fun selfTest(durationMs: Long = 5_000L) {
        if (selfTestRunning.value) return
        selfTestRunning.set(true)
        DebugLog.add("selftest", "Self-test started: muting for ${durationMs / 1000} seconds")
        engine.onSignal(SELF_TEST, Verdict.AD, active = true, remote = false, unmuteDelayMs = 0L)
        mainHandler.postDelayed({
            engine.onSessionGone(SELF_TEST)
            selfTestRunning.set(false)
            DebugLog.add("selftest", "Self-test finished")
        }, durationMs)
    }

    fun labelFor(pkg: String): String {
        if (pkg == SELF_TEST) return "Self-test"
        profiles.knownLabel(pkg)?.let { return it }
        labelCache[pkg]?.let { return it }
        val resolved = try {
            val pm = appContext.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            pkg
        }
        labelCache[pkg] = resolved
        return resolved
    }

    private const val AWAITING_MUSIC_MS = 13_000L
}
