package io.github.lenchobel.beatveil.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.ui.components.QBLinkRow
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.components.QBScreenHeader
import io.github.lenchobel.beatveil.ui.components.QBSwitchRow
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    padding: PaddingValues,
    onOpenSetup: () -> Unit,
    onOpenGuide: (Int?) -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val master by BeatVeil.settings.masterEnabled.observeAsState()
    val zeroLeak by BeatVeil.settings.zeroLeak.observeAsState()
    val lead by BeatVeil.settings.edgeLeadMs.observeAsState()
    val delay by BeatVeil.settings.unmuteDelayMs.observeAsState()
    val fade by BeatVeil.settings.fadeMs.observeAsState()
    val guard by BeatVeil.settings.remoteGuard.observeAsState()
    val timeout by BeatVeil.settings.watchdogMin.observeAsState()
    val dev by BeatVeil.settings.devMode.observeAsState()
    var confirmReset by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        contentPadding = PaddingValues(top = Sp.m, bottom = Sp.l),
    ) {
        item {
            Column(Modifier.padding(start = Sp.l, end = Sp.l + 4.dp)) {
                QBScreenHeader(
                    title = "Settings",
                    subtitle = "Tune how BeatVeil protects your music.",
                )

                SectionTitle("Muting")
                QBSwitchRow(
                    title = "BeatVeil is on",
                    subtitle = "Turn off to let every ad play. The Quick Settings tile does the same.",
                    checked = master,
                    onChange = { BeatVeil.settings.setMaster(it) },
                )
                QBSwitchRow(
                    title = "Silence between songs",
                    subtitle = "Goes quiet a moment before each song ends and while the next song loads. This stops ad sound from slipping out. You may hear a short gap between songs.",
                    checked = zeroLeak,
                    onChange = { BeatVeil.settings.setZeroLeak(it) },
                )
                if (zeroLeak) {
                    Column(Modifier.padding(start = Sp.m)) {
                        SliderRow(
                            title = "How early",
                            value = lead,
                            range = 300f..3000f,
                            label = "%.1f".format(lead / 1000f) + " s",
                            hint = "Longer is safer against leaks, especially with crossfade. Shorter clips less of your songs.",
                        ) { BeatVeil.settings.setEdgeLead(it) }
                    }
                }
                QBSwitchRow(
                    title = "Keep sound on when casting",
                    subtitle = "When music plays on a TV or speaker, BeatVeil does not mute this phone. Muting the phone would not stop the sound on the other device.",
                    checked = guard,
                    onChange = { BeatVeil.settings.setRemoteGuard(it) },
                )

                Section("Timing")
                SliderRow(
                    title = "Wait before music returns",
                    value = delay,
                    range = 200f..2000f,
                    label = "%.1f".format(delay / 1000f) + " s",
                    hint = "Stops the sound coming back in the gap between two ads.",
                ) { BeatVeil.settings.setUnmuteDelay(it) }
                SliderRow(
                    title = "Music fade-in",
                    value = fade,
                    range = 0f..2000f,
                    label = if (fade == 0) "Instant" else "%.1f".format(fade / 1000f) + " s",
                    hint = "The sound fades back in instead of jumping to full volume.",
                ) { BeatVeil.settings.setFade(it) }
                SliderRow(
                    title = "Stop muting after",
                    value = timeout,
                    range = 1f..10f,
                    label = "$timeout min",
                    hint = "A safety limit. Your sound always returns after this time, even if something goes wrong.",
                ) { BeatVeil.settings.setWatchdogMin(it) }

                Section("Keep it running")
                Text(
                    "BeatVeil keeps a silent notice in your shade while it protects you. If it stops muting after a while, set its battery use to Unrestricted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
                Spacer(Modifier.height(Sp.s))
                QBLinkRow("Setup steps", onClick = onOpenSetup, subtitle = "Check access, battery, and Shizuku.")
                QBLinkRow(
                    "Battery settings",
                    onClick = { open(context, Permissions.batteryIntent()) },
                    subtitle = "Set BeatVeil to Unrestricted.",
                )
                QBLinkRow(
                    "Tips for your phone brand",
                    onClick = { open(context, Permissions.linkIntent("https://dontkillmyapp.com")) },
                    subtitle = "Extra steps some phone brands need.",
                )

                Section("Help")
                QBLinkRow(
                    "How to use BeatVeil",
                    onClick = { onOpenGuide(null) },
                    subtitle = "Read the full guide.",
                )
                QBLinkRow(
                    "Fix a problem",
                    onClick = { onOpenGuide(GUIDE_TOPIC_FIX) },
                    subtitle = "Start here if ads are not muted.",
                )

                Section("Privacy")
                Text(
                    "BeatVeil has no internet permission and never records audio. It only watches the playing-now info of the apps you turn on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
                Spacer(Modifier.height(Sp.s))
                QBLinkRow(
                    "Privacy and limits",
                    onClick = { onOpenGuide(GUIDE_TOPIC_PRIVACY) },
                    subtitle = "See what BeatVeil can and cannot do.",
                )

                Section("About")
                QBLinkRow(
                    "About BeatVeil",
                    onClick = onOpenAbout,
                    subtitle = "Who made it, and why it is like this.",
                )
                Spacer(Modifier.height(Sp.s))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { confirmReset = true }) {
                        Text("Reset counters", style = MaterialTheme.typography.labelLarge, color = QB.Vermilion)
                    }
                }

                if (dev) {
                    Section("Developer")
                    Text(
                        "Developer tools are on. The Lab tab is in the bar below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = QB.InkSoft,
                    )
                    TextButton(onClick = { BeatVeil.settings.setDevMode(false) }) {
                        Text("Hide developer tools", style = MaterialTheme.typography.labelLarge, color = QB.Vermilion)
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = QB.Paper,
            title = { Text("Reset counters?", style = MaterialTheme.typography.titleLarge, color = QB.Ink) },
            text = {
                Text(
                    "This clears ads silenced, quiet time, and skip counts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    BeatVeil.stats.reset()
                    BeatVeil.skipStats.resetStats()
                    confirmReset = false
                    Toast.makeText(context, "Counters reset", Toast.LENGTH_SHORT).show()
                }) { Text("Reset", style = MaterialTheme.typography.labelLarge, color = QB.Vermilion) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = QB.InkSoft)
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Spacer(Modifier.height(Sp.l))
    Text(title, style = MaterialTheme.typography.titleLarge, color = QB.Ink)
    Spacer(Modifier.height(Sp.xs))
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
