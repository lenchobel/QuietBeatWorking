package io.github.lenchobel.beatveil.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.components.qbSwitchColors
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(padding: PaddingValues, onOpenSetup: () -> Unit, onOpenAbout: () -> Unit) {
    val context = LocalContext.current
    val master by BeatVeil.settings.masterEnabled.observeAsState()
    val zeroLeak by BeatVeil.settings.zeroLeak.observeAsState()
    val lead by BeatVeil.settings.edgeLeadMs.observeAsState()
    val delay by BeatVeil.settings.unmuteDelayMs.observeAsState()
    val fade by BeatVeil.settings.fadeMs.observeAsState()
    val guard by BeatVeil.settings.remoteGuard.observeAsState()
    val timeout by BeatVeil.settings.watchdogMin.observeAsState()
    val dev by BeatVeil.settings.devMode.observeAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        contentPadding = PaddingValues(top = Sp.m, bottom = Sp.l),
    ) {
        item {
            Column(Modifier.padding(start = Sp.l, end = Sp.l + 4.dp)) {
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = QB.Ink)
                Spacer(Modifier.height(Sp.m))

                SwitchRow(
                    title = "BeatVeil is on",
                    subtitle = "Turn off to let every ad play. The Quick Settings tile does the same.",
                    checked = master,
                    onChange = { BeatVeil.settings.setMaster(it) },
                )
                SwitchRow(
                    title = "Zero-leak mode",
                    subtitle = "Goes quiet a split second before each song ends, and while the next one loads, so no ad sound slips out. The price is a blink of silence at song changes.",
                    checked = zeroLeak,
                    onChange = { BeatVeil.settings.setZeroLeak(it) },
                )
                if (zeroLeak) {
                    SliderRow(
                        title = "How early",
                        value = lead,
                        range = 300f..3000f,
                        label = "${"%.1f".format(lead / 1000f)} s",
                        hint = "Longer is safer against leaks (especially with crossfade). Shorter clips less of your songs.",
                    ) { BeatVeil.settings.setEdgeLead(it) }
                }
                SwitchRow(
                    title = "Don't mute while casting",
                    subtitle = "If your music plays on a speaker or TV, muting this phone would not help.",
                    checked = guard,
                    onChange = { BeatVeil.settings.setRemoteGuard(it) },
                )

                Section("Timing")
                SliderRow(
                    title = "Wait before the sound returns",
                    value = delay,
                    range = 200f..2000f,
                    label = "${"%.1f".format(delay / 1000f)} s",
                    hint = "Stops the sound blinking back in the gap between two ads.",
                ) { BeatVeil.settings.setUnmuteDelay(it) }
                SliderRow(
                    title = "Gentle return",
                    value = fade,
                    range = 0f..2000f,
                    label = if (fade == 0) "Instant" else "${"%.1f".format(fade / 1000f)} s",
                    hint = "The sound fades back in instead of jumping to full volume.",
                ) { BeatVeil.settings.setFade(it) }
                SliderRow(
                    title = "Safety timeout",
                    value = timeout,
                    range = 1f..10f,
                    label = "$timeout min",
                    hint = "However long an ad seems to last, your sound always returns after this.",
                ) { BeatVeil.settings.setWatchdogMin(it) }

                Section("Keep it running")
                Text(
                    "Some phones close background apps to save battery. If BeatVeil stops muting after a while, try these.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
                Spacer(Modifier.height(Sp.m))
                Row(horizontalArrangement = Arrangement.spacedBy(Sp.m)) {
                    QBButton("Setup steps", onClick = onOpenSetup, fill = QB.Paper, content = QB.Ink)
                    QBButton("Battery", onClick = { open(context, Permissions.batteryIntent()) }, fill = QB.Paper, content = QB.Ink)
                }
                TextButton(onClick = { open(context, Permissions.linkIntent("https://dontkillmyapp.com")) }) {
                    Text("Tips for your phone brand", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                }

                Section("Privacy")
                Text(
                    "BeatVeil has no internet permission, so nothing can leave your phone. It never records audio and never uses the microphone. " +
                        "Notification access is the only way Android lets an app see what is playing. " +
                        "That permission technically covers all notifications, so for the record: BeatVeil ignores every notification and only reads the playing-now info of music apps you switch on. " +
                        "Counters and settings stay on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )

                Section("About")
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenAbout() }.padding(vertical = Sp.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("About BeatVeil", style = MaterialTheme.typography.titleMedium, color = QB.Ink)
                        Text("Who made it, and why it's like this.", style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
                    }
                    Text("\u2192", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                }
                TextButton(onClick = {
                    BeatVeil.stats.reset()
                    Toast.makeText(context, "Counters reset", Toast.LENGTH_SHORT).show()
                }) { Text("Reset counters", style = MaterialTheme.typography.labelLarge, color = QB.Vermilion) }

                if (dev) {
                    Section("Developer")
                    Text("Developer tools are on. The Lab tab is in the bar below.", style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
                    TextButton(onClick = { BeatVeil.settings.setDevMode(false) }) {
                        Text("Hide developer tools", style = MaterialTheme.typography.labelLarge, color = QB.Vermilion)
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(Sp.xl))
    QBRule()
    Spacer(Modifier.height(Sp.l))
    Text(title, style = MaterialTheme.typography.titleLarge, color = QB.Ink)
    Spacer(Modifier.height(Sp.xs))
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Sp.m)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = QB.Ink)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = qbSwitchColors())
    }
}

@Composable
private fun SliderRow(
    title: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    hint: String,
    onCommit: (Int) -> Unit,
) {
    var drag by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(vertical = Sp.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = QB.Ink, modifier = Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.labelMedium, color = QB.Cobalt)
        }
        Slider(
            value = drag,
            onValueChange = { drag = it },
            onValueChangeFinished = { onCommit(drag.roundToInt()) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = QB.Vermilion,
                activeTrackColor = QB.Cobalt,
                inactiveTrackColor = QB.Ink.copy(alpha = 0.18f),
            ),
        )
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
    }
}

private fun open(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "This phone can't open that page", Toast.LENGTH_SHORT).show()
    }
}
