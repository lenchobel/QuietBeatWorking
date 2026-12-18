package app.quietbeat.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import app.quietbeat.android.QuietBeat
import app.quietbeat.ui.components.OrbMode
import app.quietbeat.ui.theme.QB

/** What the app is doing right now, in one word. Drives the orb, the headline and the page color. */
@Composable
fun rememberHomeModeState(): State<OrbMode> {
    val perms = rememberPermState()
    val master = QuietBeat.settings.masterEnabled.observeAsState()
    val muteUi = QuietBeat.muteUi.observeAsState()
    val watching = QuietBeat.nowWatching.observeAsState()
    return remember {
        derivedStateOf {
            when {
                !perms.value.listenerAccess -> OrbMode.Setup
                !master.value -> OrbMode.Paused
                muteUi.value.muted -> OrbMode.Muted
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
