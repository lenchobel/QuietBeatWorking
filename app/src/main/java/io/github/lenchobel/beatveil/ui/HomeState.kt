package io.github.lenchobel.beatveil.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.ui.components.OrbMode
import io.github.lenchobel.beatveil.ui.theme.QB
import kotlinx.coroutines.delay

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
