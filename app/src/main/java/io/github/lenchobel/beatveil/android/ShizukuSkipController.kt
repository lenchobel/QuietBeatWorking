package io.github.lenchobel.beatveil.android

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import io.github.lenchobel.beatveil.core.DebugLog
import io.github.lenchobel.beatveil.core.Observable
import io.github.lenchobel.beatveil.core.SkipController
import io.github.lenchobel.beatveil.core.SkipRelaunchPlan
import rikka.shizuku.Shizuku
import java.io.IOException
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional Shizuku-based [SkipController] using shell commands over local Shizuku IPC
 * (`Shizuku.newProcess`), avoiding hidden `IActivityManager` Binder wrappers.
 *
 * All binder checks and listener wiring are lazy and non-blocking so `Application.onCreate()`
 * is never stalled. Binder death immediately notifies [onBinderLost] so callers fall back to Mute Mode.
 */
class ShizukuSkipController(
    private val context: Context,
    private val onBinderLost: () -> Unit,
    private val onResumeRequested: (String) -> Unit = {},
) : SkipController {
    val binderAlive = Observable(false)
    val permissionGranted = Observable(false)
    val shizukuInstalled = Observable(false)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val initialized = AtomicBoolean(false)
    private val safePackageRegex = Regex("^[a-zA-Z0-9._]+$")

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        mainHandler.post {
            refreshStatusInternal()
            DebugLog.add("shizuku", "Shizuku binder connected")
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        mainHandler.post {
            val wasAliveOrSkipOn = binderAlive.value || BeatVeil.skipStats.skipModeEnabled.value
            binderAlive.set(false)
            permissionGranted.set(false)
            if (wasAliveOrSkipOn && isShizukuInstalled(context)) {
                BeatVeil.settings.setShizukuNeedsReconnect(true)
                BeatVeil.skipStats.setSkipModeEnabled(false)
                Notices.postShizukuRebootReminder(context, reason = "Shizuku stopped")
            }
            DebugLog.add("shizuku", "Shizuku binder died; Skip ads disabled and falling back to Mute Mode")
            onBinderLost()
        }
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE_SHIZUKU) {
            mainHandler.post {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                permissionGranted.set(granted)
                DebugLog.add("shizuku", if (granted) "Shizuku permission granted" else "Shizuku permission denied")
            }
        }
    }

    /** Safe lazy initialization; call from a background thread or post to main handler after app start. */
    fun ensureInitialized() {
        if (!initialized.compareAndSet(false, true)) return
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        } catch (t: Throwable) {
            DebugLog.add("shizuku", "Could not register Shizuku listeners: ${t.message}")
        }
        refreshStatus()
    }

    fun refreshStatus() {
        mainHandler.post { refreshStatusInternal() }
    }

    private fun refreshStatusInternal() {
        val installed = isShizukuInstalled(context)
        shizukuInstalled.set(installed)
        val wasAlive = binderAlive.value
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        binderAlive.set(alive)
        val granted = if (alive) checkPermissionSafe() else false
        permissionGranted.set(granted)
        if (installed && !alive && (wasAlive || BeatVeil.skipStats.skipModeEnabled.value)) {
            BeatVeil.settings.setShizukuNeedsReconnect(true)
            if (BeatVeil.skipStats.skipModeEnabled.value) {
                BeatVeil.skipStats.setSkipModeEnabled(false)
            }
            Notices.postShizukuRebootReminder(context, reason = "Shizuku stopped")
        } else if (BeatVeil.settings.shizukuNeedsReconnect.value && (!installed || (alive && granted))) {
            BeatVeil.settings.setShizukuNeedsReconnect(false)
            Notices.cancelShizukuRebootReminder(context)
        }
    }

    override fun isAvailable(): Boolean {
        ensureInitialized()
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (binderAlive.value != alive) mainHandler.post { binderAlive.set(alive) }
        return alive
    }

    override fun hasPermission(): Boolean {
        if (!isAvailable()) return false
        val granted = checkPermissionSafe()
        if (permissionGranted.value != granted) mainHandler.post { permissionGranted.set(granted) }
        return granted
    }

    private fun checkPermissionSafe(): Boolean = try {
        !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun requestPermission(): Boolean {
        ensureInitialized()
        if (!isAvailable()) {
            DebugLog.add("shizuku", "Cannot request permission: Shizuku is not running")
            return false
        }
        if (checkPermissionSafe()) {
            permissionGranted.set(true)
            return true
        }
        return try {
            if (Shizuku.isPreV11()) {
                DebugLog.add("shizuku", "Shizuku version is too old (pre-v11)")
                false
            } else {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
                true
            }
        } catch (t: Throwable) {
            DebugLog.add("shizuku", "Shizuku permission request failed: ${t.message}")
            false
        }
    }

    /**
     * Runs `am force-stop <pkg>`, relaunches the app behind the current task via the shell helper
     * (so the user stays in their current app), and asks the session monitor to resume playback.
     * Falls back to the legacy foreground `am start` only if no background launch works.
     * Call from a background thread.
     */
    override fun forceStopAndResume(pkg: String): Result<Unit> {
        if (!safePackageRegex.matches(pkg)) {
            return Result.failure(IllegalArgumentException("Invalid package name: $pkg"))
        }
        if (!isAvailable()) return Result.failure(IllegalStateException("Shizuku is not running"))
        if (!hasPermission()) return Result.failure(SecurityException("Shizuku permission not granted"))

        return try {
            // 1. Force-stop target app to clear the active ad.
            val stop = runShell(arrayOf("am", "force-stop", pkg), timeoutSec = 4L)
            if (stop.exitCode != 0) {
                return Result.failure(IOException("force-stop failed (${stop.exitCode}): ${stop.stderr.ifBlank { stop.stdout }}"))
            }

            // 2. Small settle pause before relaunching so ActivityManager finishes tearing down the process.
            Thread.sleep(300L)

            // 3. Relaunch behind the current app so its process and media session come back without
            // pulling the user out of whatever app they are using.
            val component = resolveLaunchComponent(pkg)
            val launcherClass = component?.substringAfter('/', missingDelimiterValue = "")?.takeIf { it.isNotBlank() }
            var backgroundLaunched = false
            for (target in SkipRelaunchPlan.helperTargets(pkg, launcherClass)) {
                val helper = runShell(
                    SkipRelaunchPlan.helperCommand(context.applicationInfo.sourceDir, target),
                    timeoutSec = 5L,
                )
                if (helper.exitCode == 0) {
                    backgroundLaunched = true
                    DebugLog.add("shizuku", "Launched $target behind the current app")
                    break
                }
                DebugLog.add(
                    "shizuku",
                    "Background launch failed for $target (${helper.exitCode}): ${helper.stderr.ifBlank { helper.stdout }}",
                )
            }

            // Legacy foreground fallback only when no background target works, so Skip still functions.
            if (!backgroundLaunched) {
                val launchCmd = if (component != null) {
                    arrayOf("am", "start", "-n", component, "--activity-single-top")
                } else {
                    arrayOf("monkey", "-p", pkg, "-c", "android.intent.category.LAUNCHER", "1")
                }
                val start = runShell(launchCmd, timeoutSec = 5L)
                if (start.exitCode != 0) {
                    return Result.failure(IOException("relaunch failed (${start.exitCode}): ${start.stderr.ifBlank { start.stdout }}"))
                }
            }

            // 4. Resume playback as soon as the relaunched app publishes a playable media session.
            // A fixed delay is not enough: the session may not exist yet right after launch.
            onResumeRequested(pkg)
            DebugLog.add(
                "shizuku",
                if (backgroundLaunched) {
                    "Force-stopped and relaunched $pkg in background; waiting to resume playback"
                } else {
                    "Force-stopped and relaunched $pkg in foreground; waiting to resume playback"
                },
            )
            Result.success(Unit)
        } catch (t: Throwable) {
            DebugLog.add("shizuku", "Skip command error for $pkg: ${t.message}")
            Result.failure(t)
        }
    }

    /** Sends explicit KEYCODE_MEDIA_PLAY (126, never Play/Pause toggle) over Shizuku as a resume fallback. */
    fun sendMediaPlay(): Boolean {
        if (!isAvailable() || !hasPermission()) return false
        return try {
            val res = runShell(arrayOf("input", "keyevent", "126"), timeoutSec = 3L)
            res.exitCode == 0
        } catch (t: Throwable) {
            DebugLog.add("shizuku", "Media play keyevent fallback failed: ${t.message}")
            false
        }
    }

    private fun resolveLaunchComponent(pkg: String): String? = try {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return null
        val cn = intent.component ?: return null
        "${cn.packageName}/${cn.className}"
    } catch (_: Throwable) {
        null
    }

    private data class ShellResult(val exitCode: Int, val stdout: String, val stderr: String)

    private fun runShell(cmd: Array<String>, timeoutSec: Long): ShellResult {
        val method = newProcessLookup.method
            ?: throw UnsupportedOperationException(
                "Shizuku.newProcess unavailable (${newProcessLookup.error ?: "method not found"})",
            )
        val process = (method.invoke(null, cmd, null, null) as? Process)
            ?: throw IllegalStateException("Shizuku.newProcess returned null")
        // Shizuku's ShizukuRemoteProcess.exitValue() throws IllegalArgumentException("process hasn't
        // exited") while the process is running, so Process.waitFor(timeout, unit) can never work.
        // Drain both streams on helper threads and poll exitValue() instead.
        val outBuf = StringBuffer()
        val errBuf = StringBuffer()
        val outReader = Thread { drain(process.inputStream, outBuf) }.apply { isDaemon = true; start() }
        val errReader = Thread { drain(process.errorStream, errBuf) }.apply { isDaemon = true; start() }
        return try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec)
            var exitCode: Int? = null
            while (exitCode == null) {
                exitCode = try {
                    process.exitValue()
                } catch (_: IllegalThreadStateException) {
                    null
                } catch (e: IllegalArgumentException) {
                    if (e.message?.contains("hasn't exited") == true) null else throw e
                }
                if (exitCode == null) {
                    if (System.nanoTime() >= deadline) {
                        process.destroyForcibly()
                        return ShellResult(-1, "", "Command timed out after ${timeoutSec}s")
                    }
                    Thread.sleep(25L)
                }
            }
            outReader.join(500L)
            errReader.join(500L)
            ShellResult(exitCode, outBuf.toString().trim(), errBuf.toString().trim())
        } finally {
            try {
                process.destroy()
            } catch (_: Throwable) {
                // ignore cleanup errors
            }
        }
    }

    private fun drain(stream: java.io.InputStream, sink: StringBuffer) {
        try {
            stream.bufferedReader().use { reader ->
                val chunk = CharArray(1024)
                while (true) {
                    val n = reader.read(chunk)
                    if (n < 0) break
                    sink.append(chunk, 0, n)
                }
            }
        } catch (_: Throwable) {
            // stream closed on process destroy; nothing to do
        }
    }

    fun release() {
        if (!initialized.get()) return
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        } catch (_: Throwable) {
            // ignore
        }
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE_SHIZUKU = 4207

        private data class ReflectionLookup(val method: Method?, val error: String?)

        private val newProcessLookup: ReflectionLookup by lazy {
            try {
                val m = Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java,
                ).apply { isAccessible = true }
                ReflectionLookup(m, null)
            } catch (t: Throwable) {
                val detail = "${t::class.java.simpleName}: ${t.message ?: "no detail"}"
                DebugLog.add("shizuku", "Reflection lookup failed: $detail")
                ReflectionLookup(null, detail)
            }
        }

        fun isShizukuInstalled(context: Context): Boolean = try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

        fun launchIntent(context: Context): Intent? =
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
    }
}
