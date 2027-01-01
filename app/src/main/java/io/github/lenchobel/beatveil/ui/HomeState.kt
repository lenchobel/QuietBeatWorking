package io.github.lenchobel.beatveil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.core.SkipPolicy
import io.github.lenchobel.beatveil.core.SkipState
import io.github.lenchobel.beatveil.ui.components.OrbMode
import io.github.lenchobel.beatveil.ui.theme.QB
import kotlinx.coroutines.delay

/** Concise status summary for the optional Skip Mode toggle row on Home. */
data class SkipStatusUi(
    val enabled: Boolean,
    val ready: Boolean,
    val badge: String,
    val detail: String,
)

@Composable
fun rememberSkipStatus(): State<SkipStatusUi> {
    val enabled = BeatVeil.skipStats.skipModeEnabled.observeAsState()
    val binderAlive = BeatVeil.shizuku.binderAlive.observeAsState()
    val permissionGranted = BeatVeil.shizuku.permissionGranted.observeAsState()
    val shizukuNeedsReconnect = BeatVeil.settings.shizukuNeedsReconnect.observeAsState()
    val skipState = BeatVeil.skipState.observeAsState()
    val perms = rememberPermState()
    val connected = BeatVeil.serviceConnected.observeAsState()
    val permissionError = BeatVeil.permissionError.observeAsState()
    return remember {
        derivedStateOf {
            val isEnabled = enabled.value
            // Skip is available only after every required setup step is done.
            val quickReady = SkipPolicy.setupComplete(
                listenerAccess = perms.value.listenerAccess,
                listenerConnected = connected.value,
                permissionError = permissionError.value,
                batteryExempt = perms.value.batteryExempt,
                notificationsGranted = perms.value.notifications,
            )
            val shizukuReady = binderAlive.value && permissionGranted.value
            val needsReconnect = shizukuNeedsReconnect.value && !shizukuReady
            val ready = quickReady && !needsReconnect
            when {
                needsReconnect -> SkipStatusUi(
                    false,
                    false,
                    "DISABLED",
                    "Reconnect Shizuku in Setup to re-enable. Muting still works.",
                )
                !isEnabled && !ready -> SkipStatusUi(false, false, "OFF", "Finish setup first. Muting still works.")
                !isEnabled -> SkipStatusUi(false, true, "OFF", "Turn on to skip Spotify ads.")
                skipState.value is SkipState.Skipping -> SkipStatusUi(true, ready, "SKIPPING", "Skipping the ad. Your music comes back soon.")
                skipState.value is SkipState.AdDetected -> SkipStatusUi(true, ready, "AD", "Ad found. Skipping it now...")
                skipState.value is SkipState.FallbackToMute -> SkipStatusUi(
                    true,
                    ready,
                    "MUTED",
                    "Ad muted. Skip will try again on the next ad.",
                )
                quickReady && shizukuReady -> SkipStatusUi(true, true, "READY", "Quick skip is on. Shizuku adds a backup.")
                quickReady -> SkipStatusUi(true, true, "READY", "Quick skip is on. No extra app needed.")
                else -> SkipStatusUi(true, false, "MUTE", "Finish setup to use skip. Mute still works.")
            }
        }
    }
}

/**
 * True when Android reports listener access as granted, yet [io.github.lenchobel.beatveil.android.SessionWatcherService]
 * has not connected after a short grace window (for example due to Restricted Settings after an update).
 */
@Composable
fun rememberListenerStalled(listenerAccess: Boolean, connected: Boolean, master: Boolean): State<Boolean> {
    val stalled = remember { mutableStateOf(false) }
    LaunchedEffect(listenerAccess, connected, master) {
        if (!listenerAccess || connected || !master) {
            stalled.value = false
        } else {
            stalled.value = false
            BeatVeil.syncAccess()
            delay(1_500L)
            if (!BeatVeil.serviceConnected.value) BeatVeil.syncAccess()
            delay(2_500L)
            stalled.value = !BeatVeil.serviceConnected.value
        }
    }
    return stalled
}

/** What the app is doing right now, in one word. Drives the orb, the headline and the page color. */
@Composable
fun rememberHomeModeState(): State<OrbMode> {
    val perms = rememberPermState()
    val master = BeatVeil.settings.masterEnabled.observeAsState()
    val connected = BeatVeil.serviceConnected.observeAsState()
    val permissionError = BeatVeil.permissionError.observeAsState()
    val muteUi = BeatVeil.muteUi.observeAsState()
    val watching = BeatVeil.nowWatching.observeAsState()
    val stalled = rememberListenerStalled(perms.value.listenerAccess, connected.value, master.value)
    return remember {
        derivedStateOf {
            when {
                !perms.value.listenerAccess || permissionError.value || stalled.value -> OrbMode.Setup
                !master.value -> OrbMode.Paused
                muteUi.value.muted -> OrbMode.Muted
                !connected.value -> OrbMode.Paused
                watching.value?.state == "Playing music" -> OrbMode.Music
                else -> OrbMode.Listening
            }
        }
    }
}

@Composable
fun rememberHomeMode(): OrbMode = rememberHomeModeState().value

/** The page color. Cobalt means "an ad is muted, the room is quiet". */
fun pageColor(mode: OrbMode?): Color = when (mode) {
    OrbMode.Muted -> QB.Cobalt
    OrbMode.Paused -> QB.PaperDeep
    OrbMode.Setup -> QB.Mustard
    else -> QB.Paper
}

fun inkOn(mode: OrbMode?): Color = if (mode == OrbMode.Muted) QB.Paper else QB.Ink

fun softInkOn(mode: OrbMode?): Color = if (mode == OrbMode.Muted) QB.Paper.copy(alpha = 0.82f) else QB.InkSoft

/** True when the page behind the status bar is dark, so its icons must be light. */
fun isDarkPage(mode: OrbMode?): Boolean = mode == OrbMode.Muted
