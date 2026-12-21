package io.github.lenchobel.beatveil.android

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.lenchobel.beatveil.core.Clock
import io.github.lenchobel.beatveil.core.DebugLog
import io.github.lenchobel.beatveil.core.EngineConfig
import io.github.lenchobel.beatveil.core.EngineListener
import io.github.lenchobel.beatveil.core.MuteEngine
import io.github.lenchobel.beatveil.core.Observable
import io.github.lenchobel.beatveil.core.Verdict
import java.util.concurrent.ConcurrentHashMap

class BeatVeilApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BeatVeil.init(this)
    }
}

/** The app's shared state. Lives as long as the process. Always used from the main thread. */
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
    lateinit var profiles: ProfileRepository
        private set
    lateinit var engine: MuteEngine
        private set
    lateinit var lab: LabPlayer
        private set

    val serviceConnected = Observable(false)
    val permissionError = Observable(false)
    val muteUi = Observable(MuteUi())
    val nowWatching = Observable<NowWatching?>(null)
    val seenApps = Observable<Set<String>>(emptySet())
    val lastAd = Observable<LastAd?>(null)
    val selfTestRunning = Observable(false)

    @Volatile
    var listenerBound = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val labelCache = ConcurrentHashMap<String, String>()
    private val sessionMonitor by lazy { SessionMonitor() }
    private var started = false

    fun init(app: Application) {
        if (started) return
        started = true
        appContext = app.applicationContext
        settings = SettingsStore(appContext)
        stats = StatsStore(appContext)
        profiles = ProfileRepository(settings, appContext.packageName)
        lab = LabPlayer(appContext)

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
                    if (pkg == SELF_TEST) return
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
                engine.reset("BeatVeil was paused")
                nowWatching.set(null)
            }
        }
        syncAccess(appContext)
        DebugLog.add("app", "BeatVeil started")
    }

    /**
     * Ensures media-session monitoring matches current notification-listener permission.
     * Attaches directly via [MediaSessionManager] when permitted so ad blocking and UI state do not
     * stall if Android delays binding [SessionWatcherService].
     */
    fun syncAccess(context: Context = appContext) {
        if (!started) return
        if (!Permissions.hasListenerAccess(context)) {
            sessionMonitor.stop()
            permissionError.set(false)
            engine.onDisconnected()
            return
        }
        if (!listenerBound) {
            Permissions.requestRebind(context)
        }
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
}
