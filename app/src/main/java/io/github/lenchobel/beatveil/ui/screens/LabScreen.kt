package io.github.lenchobel.beatveil.ui.screens

import android.os.Build
import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lenchobel.beatveil.android.LabPlayer
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.core.DebugLog
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.components.qbSwitchColors
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.QBFonts
import io.github.lenchobel.beatveil.ui.theme.Sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Developer tool. Hidden from regular users until it is unlocked in About. */
@Composable
fun LabScreen(padding: PaddingValues) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val entries by DebugLog.entries.observeAsState()
    LaunchedEffect(Unit) { DebugLog.sync() }
    val labStatus by BeatVeil.lab.status.observeAsState()
    val tone by BeatVeil.lab.toneOn.observeAsState()
    val observeAll by BeatVeil.settings.observeAll.observeAsState()
    val showSongs by BeatVeil.settings.logSongNames.observeAsState()
    val testing by BeatVeil.selfTestRunning.observeAsState()
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        contentPadding = PaddingValues(top = Sp.m, bottom = Sp.l),
    ) {
        item {
            Column(Modifier.padding(start = Sp.l, end = Sp.l + 4.dp)) {
                Text("Lab", style = MaterialTheme.typography.headlineMedium, color = QB.Ink)
                Text(
                    "Developer tools. Test BeatVeil without a real ad, and see what music apps send.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = QB.InkSoft,
                )

                Spacer(Modifier.height(Sp.xl))
                Text("Pretend to be a music app", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                Text(
                    "Turn on the test tone to hear the mute. \"Song, then an ad\" is the zero-leak test: with Zero-leak mode on, you should never hear the ad.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
                Spacer(Modifier.height(Sp.s))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Quiet test tone", style = MaterialTheme.typography.bodyLarge, color = QB.Ink, modifier = Modifier.weight(1f))
                    Switch(checked = tone, onCheckedChange = { BeatVeil.lab.setTone(it) }, colors = qbSwitchColors())
                }
                Spacer(Modifier.height(Sp.s))
                for (pair in LabPlayer.Kind.entries.chunked(2)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(Sp.m)) {
                        for (kind in pair) {
                            QBButton(
                                kind.label,
                                onClick = { BeatVeil.lab.play(kind) },
                                modifier = Modifier.weight(1f),
                                fill = if (kind == LabPlayer.Kind.SONG_THEN_AD) QB.Mustard else QB.PaperDeep,
                                content = QB.Ink,
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(Sp.m)) {
                    QBButton("Pause", onClick = { BeatVeil.lab.pause() }, modifier = Modifier.weight(1f), fill = QB.Paper, content = QB.Ink)
                    QBButton("Stop", onClick = { BeatVeil.lab.stop() }, modifier = Modifier.weight(1f), fill = QB.Paper, content = QB.Ink)
                }
                Text(labStatus, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft, modifier = Modifier.padding(top = Sp.s))

                Spacer(Modifier.height(Sp.xl))
                Text("Self-test", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                Text(
                    "Mutes your music for 5 seconds with no app involved, then restores it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
                Spacer(Modifier.height(Sp.s))
                QBButton(
                    if (testing) "Muted. Restoring soon..." else "Mute for 5 seconds",
                    onClick = { BeatVeil.selfTest() },
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth(),
                    fill = QB.Cobalt,
                    content = QB.Paper,
                )

                Spacer(Modifier.height(Sp.xl))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = Sp.m)) {
                        Text("Learn mode", style = MaterialTheme.typography.titleMedium, color = QB.Ink)
                        Text(
                            "Log every music app, even ones that are switched off.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = QB.InkSoft,
                        )
                    }
                    Switch(checked = observeAll, onCheckedChange = { BeatVeil.settings.setObserveAll(it) }, colors = qbSwitchColors())
                }
                Spacer(Modifier.height(Sp.m))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = Sp.m)) {
                        Text("Show song names in the log", style = MaterialTheme.typography.titleMedium, color = QB.Ink)
                        Text(
                            "Off by default so the log doesn't reveal what you listen to. Ads are always shown in full.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = QB.InkSoft,
                        )
                    }
                    Switch(checked = showSongs, onCheckedChange = { BeatVeil.settings.setLogSongNames(it) }, colors = qbSwitchColors())
                }

                Spacer(Modifier.height(Sp.xl))
                Text("Log", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                Text(
                    "The last ${DebugLog.MAX_ENTRIES} events, kept in memory only.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
                Spacer(Modifier.height(Sp.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Sp.m)) {
                    QBButton(
                        "Copy",
                        onClick = {
                            clipboard.setText(AnnotatedString(DebugLog.exportText(deviceHeader())))
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        },
                        fill = QB.Mustard,
                        content = QB.Ink,
                    )
                    QBButton("Clear", onClick = { DebugLog.clear() }, fill = QB.Paper, content = QB.Ink)
                }
                Spacer(Modifier.height(Sp.m))
                QBRule()
            }
        }

        if (entries.isEmpty()) {
            item {
                Text(
                    "Nothing yet. Events show up here as music apps play.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                    modifier = Modifier.padding(Sp.l),
                )
            }
        }

        items(entries.asReversed(), key = { it.id }) { e ->
            Column(Modifier.fillMaxWidth().padding(horizontal = Sp.l, vertical = Sp.s)) {
                Text(
                    "${timeFormat.format(Date(e.timeMs))}  ${e.tag}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (e.tag == "engine") QB.Cobalt else QB.Vermilion,
                )
                Text(
                    e.text,
                    fontFamily = QBFonts.Mono,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = QB.Ink,
                )
            }
        }
    }
}

private fun deviceHeader(): String {
    val s = BeatVeil.settings
    val version = try {
        BeatVeil.appContext.packageManager.getPackageInfo(BeatVeil.appContext.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }
    return "BeatVeil $version | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | " +
        "${Build.MANUFACTURER} ${Build.MODEL}\n" +
        "master=${s.masterEnabled.value} zeroLeak=${s.zeroLeak.value} lead=${s.edgeLeadMs.value}ms " +
        "delay=${s.unmuteDelayMs.value}ms fade=${s.fadeMs.value}ms " +
        "castGuard=${s.remoteGuard.value} timeout=${s.watchdogMin.value}min " +
        "enabled=${s.enabledPackages.value.sorted()}"
}
