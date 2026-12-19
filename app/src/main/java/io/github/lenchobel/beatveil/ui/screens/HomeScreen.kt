package io.github.lenchobel.beatveil.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.ui.components.Orb
import io.github.lenchobel.beatveil.ui.components.OrbMode
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.formatQuietTime
import io.github.lenchobel.beatveil.ui.inkOn
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.rememberPermState
import io.github.lenchobel.beatveil.ui.rememberReduceMotion
import io.github.lenchobel.beatveil.ui.softInkOn
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp

@Composable
fun HomeScreen(padding: PaddingValues, mode: OrbMode, onOpenSetup: () -> Unit) {
    val perms by rememberPermState()
    val master by BeatVeil.settings.masterEnabled.observeAsState()
    val connected by BeatVeil.serviceConnected.observeAsState()
    val permissionError by BeatVeil.permissionError.observeAsState()
    val muteUi by BeatVeil.muteUi.observeAsState()
    val watching by BeatVeil.nowWatching.observeAsState()
    val stats by BeatVeil.stats.stats.observeAsState()
    val reduceMotion = rememberReduceMotion()
    val ink = inkOn(mode)
    val soft = softInkOn(mode)

    val (headline, sub) = when (mode) {
        OrbMode.Setup ->
            if (!perms.listenerAccess) {
                "One more step." to "Allow notification access so BeatVeil can tell when an ad starts."
            } else {
                "Finish setup." to "Android has not connected BeatVeil's listener yet. Open setup to allow access or toggle it off and back on."
            }
        OrbMode.Paused ->
            if (!master) {
                "Paused." to "Ads play normally until you resume."
            } else {
                "Waking up." to "Connecting to Android so BeatVeil can hear your player..."
            }
        OrbMode.Muted ->
            "Ad muted." to "${muteUi.by ?: "An app"} is playing an ad. Your sound comes back with the music."
        OrbMode.Music ->
            "Listening." to "${watching?.label ?: "Your player"} is playing music."
        OrbMode.Listening ->
            "Listening for ads." to "Nothing is playing right now."
    }

    val todayKey = remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { todayKey.value = java.time.LocalDate.now().toString() }
    val todayCount = if (stats.dayKey == todayKey.value) stats.todayAds else 0
    val todayShown by animateIntAsState(todayCount, tween(800), label = "today")
    val quietShown by animateIntAsState((stats.totalSilencedMs / 1000).toInt(), tween(900), label = "quiet")

    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = Sp.l),
    ) {
        Spacer(Modifier.height(Sp.m))
        Text("BeatVeil", style = MaterialTheme.typography.titleLarge, color = ink)

        Spacer(Modifier.weight(0.4f))
        Orb(
            mode = mode,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth(0.84f)
                .widthIn(max = 340.dp)
                .semantics { contentDescription = "$headline $sub" },
        )

        Spacer(Modifier.height(Sp.l))
        AnimatedContent(
            targetState = headline,
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
            label = "headline",
        ) { text -> Text(text, style = MaterialTheme.typography.displaySmall, color = ink) }
        Spacer(Modifier.height(Sp.s))
        Text(sub, style = MaterialTheme.typography.bodyLarge, color = soft, modifier = Modifier.widthIn(max = 340.dp))

        Spacer(Modifier.weight(1f))

        when {
            mode == OrbMode.Setup || !perms.listenerAccess || permissionError -> QBButton(
                "Finish setup", onClick = onOpenSetup,
                modifier = Modifier.fillMaxWidth(),
                fill = QB.Vermilion, content = QB.Paper,
            )
            master -> QBButton(
                "Pause BeatVeil", onClick = { BeatVeil.settings.setMaster(false) },
                modifier = Modifier.fillMaxWidth(),
                fill = QB.Paper, content = QB.Ink,
            )
            else -> QBButton(
                "Resume", onClick = { BeatVeil.settings.setMaster(true) },
                modifier = Modifier.fillMaxWidth(),
                fill = QB.Cobalt, content = QB.Paper,
            )
        }

        Spacer(Modifier.height(Sp.xl))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Stat(todayShown.toString(), if (todayShown == 1) "ad silenced today" else "ads silenced today", ink, soft)
            Stat(formatQuietTime(quietShown * 1000L), "of quiet in total", ink, soft, alignEnd = true)
        }
        Spacer(Modifier.height(Sp.l))
    }
}

@Composable
private fun Stat(value: String, caption: String, ink: Color, soft: Color, alignEnd: Boolean = false) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = ink)
        Text(caption, style = MaterialTheme.typography.bodyMedium, color = soft)
    }
}
