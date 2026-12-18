package app.quietbeat.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import app.quietbeat.android.QuietBeat
import app.quietbeat.ui.components.OrbMode
import app.quietbeat.ui.theme.QB

/** What the app is doing right now, in one word. Drives the orb, the headline and the page color. */
@Composable
fun rememberHomeMode(): OrbMode {
    val perms by rememberPermState()
    val master by QuietBeat.settings.masterEnabled.observeAsState()
    val muteUi by QuietBeat.muteUi.observeAsState()
    val watching by QuietBeat.nowWatching.observeAsState()
    return when {
        !perms.listenerAccess -> OrbMode.Setup
        !master -> OrbMode.Paused
        muteUi.muted -> OrbMode.Muted
        watching?.state == "Playing music" -> OrbMode.Music
        else -> OrbMode.Listening
    }
}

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
