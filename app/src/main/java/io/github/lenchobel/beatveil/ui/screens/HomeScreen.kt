package io.github.lenchobel.beatveil.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.android.GuardService
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.core.SkipPolicy
import io.github.lenchobel.beatveil.ui.components.Orb
import io.github.lenchobel.beatveil.ui.components.OrbMode
import io.github.lenchobel.beatveil.ui.components.QBCard
import io.github.lenchobel.beatveil.ui.components.QBTag
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.qbSwitchColors
import io.github.lenchobel.beatveil.ui.formatQuietTime
import io.github.lenchobel.beatveil.ui.inkOn
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.rememberPermState
import io.github.lenchobel.beatveil.ui.rememberReduceMotion
import io.github.lenchobel.beatveil.ui.rememberSkipStatus
import io.github.lenchobel.beatveil.ui.softInkOn
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp

@Composable
fun HomeScreen(
    padding: PaddingValues,
    mode: OrbMode,
    onOpenSetup: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val perms by rememberPermState()
    val master by BeatVeil.settings.masterEnabled.observeAsState()
    val permissionError by BeatVeil.permissionError.observeAsState()
    val muteUi by BeatVeil.muteUi.observeAsState()
    val watching by BeatVeil.nowWatching.observeAsState()
    val stats by BeatVeil.stats.stats.observeAsState()
    val skipStats by BeatVeil.skipStats.stats.observeAsState()
    val skipStatus by rememberSkipStatus()
    val guardRunning by GuardService.running.observeAsState()
    val shizukuNeedsReconnect by BeatVeil.settings.shizukuNeedsReconnect.observeAsState()
    val shizukuAlive by BeatVeil.shizuku.binderAlive.observeAsState()
    val reduceMotion = rememberReduceMotion()
    val context = LocalContext.current
    val ink = inkOn(mode)
    val soft = softInkOn(mode)

    val skipSetupAccessReady = SkipPolicy.requirementsMet(
        listenerAccess = perms.listenerAccess,
        permissionError = permissionError,
        batteryExempt = perms.batteryExempt,
        notificationsGranted = perms.notifications,
    )
    LaunchedEffect(skipStatus.enabled, skipSetupAccessReady) {
        if (skipStatus.enabled && !skipSetupAccessReady) {
            BeatVeil.skipStats.setSkipModeEnabled(false)
        }
    }

    val (headline, sub) = when (mode) {
        OrbMode.Setup ->
            if (!perms.listenerAccess) {
                "Turn access back on." to "Without notification access, BeatVeil cannot tell when an ad starts."
            } else {
                "Finish setup." to "Android has not connected BeatVeil's listener yet. Open setup and switch access off and on."
            }
        OrbMode.Paused ->
            if (!master) {
                "Paused." to "Ads play normally until you resume."
            } else {
                "Starting up." to "Connecting to Android so BeatVeil can watch your music."
            }
        OrbMode.Muted ->
            "Ad muted." to "${muteUi.by ?: "An app"} is playing an ad. Your music comes back when the ad ends."
        OrbMode.Music ->
            "Music is playing." to "${watching?.label ?: "Your player"} is playing. BeatVeil is watching for ads."
        OrbMode.Listening ->
            "Listening for ads." to "Nothing is playing right now."
    }

    val todayKey = remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        todayKey.value = java.time.LocalDate.now().toString()
        BeatVeil.shizuku.refreshStatus()
    }
    val todayCount = if (stats.dayKey == todayKey.value) stats.todayAds else 0
    val todayShown by animateIntAsState(todayCount, tween(800), label = "today")
    val quietShown by animateIntAsState((stats.totalSilencedMs / 1000).toInt(), tween(900), label = "quiet")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Sp.l),
    ) {
        Spacer(Modifier.height(Sp.m))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("BeatVeil", style = MaterialTheme.typography.titleLarge, color = ink)
            Spacer(Modifier.weight(1f))
            val tag = SkipPolicy.homeTag(
                masterEnabled = master,
                setupMode = mode == OrbMode.Setup,
                skipEnabled = skipStatus.enabled,
                skipReady = skipStatus.ready,
            )
            val skipTag = tag == "SKIP READY"
            QBTag(
                text = tag,
                fill = when {
                    skipTag -> QB.Cobalt
                    !master || mode == OrbMode.Setup -> QB.PaperDeep
                    else -> QB.Paper
                },
                content = if (skipTag) QB.Paper else QB.Ink,
            )
        }

        Spacer(Modifier.height(Sp.m))
        Orb(
            mode = mode,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth(0.58f)
                .widthIn(max = 228.dp)
                .semantics { contentDescription = "$headline $sub" },
        )

        Spacer(Modifier.height(Sp.m))
        AnimatedContent(
            targetState = headline,
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
            label = "headline",
        ) { text -> Text(text, style = MaterialTheme.typography.displaySmall, color = ink) }
        Spacer(Modifier.height(Sp.xs))
        Text(sub, style = MaterialTheme.typography.bodyLarge, color = soft, modifier = Modifier.widthIn(max = 340.dp))

        Spacer(Modifier.height(Sp.m))

        // Warn when the guard is down, Shizuku needs reconnect after reboot, or battery use is not Unrestricted.
        val guardDown = perms.listenerAccess && master && mode != OrbMode.Setup && !guardRunning
        val reconnectShizuku = shizukuNeedsReconnect && !shizukuAlive
        val batterySoft = !guardDown && !reconnectShizuku && perms.listenerAccess && master && mode != OrbMode.Setup && !perms.batteryExempt
        if (guardDown || reconnectShizuku || batterySoft) {
            val warnFill = if (guardDown) QB.Vermilion else QB.Mustard
            val warnInk = if (guardDown) QB.Paper else QB.Ink
            QBCard(
                modifier = Modifier.fillMaxWidth(),
                fill = warnFill,
                onClick = onOpenSetup,
                padding = PaddingValues(horizontal = Sp.m, vertical = Sp.s),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            guardDown -> "Background protection is off"
                            reconnectShizuku -> "Shizuku stopped · Skip ads disabled"
                            else -> "Battery use isn't Unrestricted"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = warnInk,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Setup \u2192", style = MaterialTheme.typography.labelLarge, color = warnInk)
                }
            }
            Spacer(Modifier.height(Sp.s))
        }

        // Auto-skip toggle row; disabled with clear guidance after reboot until Shizuku is reconnected.
        val toggleSkip: (Boolean) -> Unit = { on ->
            if (on && !skipStatus.ready) {
                onOpenSetup()
            } else {
                BeatVeil.skipStats.setSkipModeEnabled(on)
                if (on) BeatVeil.shizuku.refreshStatus()
            }
        }
        QBCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = { toggleSkip(!(skipStatus.enabled && skipStatus.ready)) },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = Sp.s)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Skip ads", style = MaterialTheme.typography.titleMedium, color = QB.Ink)
                        if (!skipStatus.ready) {
                            Spacer(Modifier.width(Sp.s))
                            QBTag(if (reconnectShizuku) "RECONNECT" else "FINISH SETUP", QB.Mustard)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(skipStatus.detail, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
                }
                Switch(
                    checked = skipStatus.enabled && skipStatus.ready,
                    onCheckedChange = toggleSkip,
                    colors = qbSwitchColors(),
                    modifier = Modifier.testTag("home_skip_mode_switch"),
                )
            }
        }

        Spacer(Modifier.height(Sp.m))

        val setupNeeded = mode == OrbMode.Setup || !perms.listenerAccess || permissionError
        when {
            setupNeeded -> Column(verticalArrangement = Arrangement.spacedBy(Sp.s)) {
                QBButton(
                    if (perms.listenerAccess) "Reconnect notification access" else "Open notification access",
                    onClick = {
                        if (perms.listenerAccess) {
                            Permissions.requestRebind(context)
                            BeatVeil.syncAccess(context)
                            if (BeatVeil.serviceConnected.value && !BeatVeil.permissionError.value) {
                                Toast.makeText(context, "Notification access connected", Toast.LENGTH_SHORT).show()
                                return@QBButton
                            }
                        }
                        openAccessPage(context)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("home_access_button"),
                    fill = QB.Vermilion, content = QB.Paper,
                )
                QBButton(
                    "See setup steps", onClick = onOpenSetup,
                    modifier = Modifier.fillMaxWidth().testTag("home_setup_button"),
                    fill = QB.Paper, content = QB.Ink,
                )
            }
            master -> QBButton(
                "Pause BeatVeil", onClick = { BeatVeil.settings.setMaster(false) },
                modifier = Modifier.fillMaxWidth().testTag("home_pause_button"),
                fill = QB.Paper, content = QB.Ink,
            )
            else -> QBButton(
                "Resume", onClick = { BeatVeil.settings.setMaster(true) },
                modifier = Modifier.fillMaxWidth().testTag("home_resume_button"),
                fill = QB.Cobalt, content = QB.Paper,
            )
        }

        Spacer(Modifier.height(Sp.m))
        QBCard(modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Stat(todayShown.toString(), if (todayShown == 1) "ad silenced today" else "ads silenced today", QB.Ink, QB.InkSoft)
                Stat(formatQuietTime(quietShown * 1000L), "of quiet in total", QB.Ink, QB.InkSoft, alignEnd = true)
            }
            if (skipStats.adsSkipped > 0) {
                Spacer(Modifier.height(Sp.s))
                Text(
                    if (skipStats.adsSkipped == 1) "1 ad skipped for you" else "${skipStats.adsSkipped} ads skipped for you",
                    style = MaterialTheme.typography.labelMedium,
                    color = QB.InkSoft,
                )
            }
        }
        Spacer(Modifier.height(Sp.s))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Setup",
                style = MaterialTheme.typography.labelLarge,
                color = soft,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .testTag("home_setup_link")
                    .clickable(role = Role.Button, onClick = onOpenSetup)
                    .padding(horizontal = Sp.m, vertical = Sp.s),
            )
            Text("\u00B7", style = MaterialTheme.typography.labelLarge, color = soft)
            Text(
                "Guide",
                style = MaterialTheme.typography.labelLarge,
                color = soft,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .testTag("home_guide_button")
                    .clickable(role = Role.Button, onClick = onOpenGuide)
                    .padding(horizontal = Sp.m, vertical = Sp.s),
            )
        }
        Spacer(Modifier.height(Sp.m))
    }
}

private fun openAccessPage(context: Context) {
    try {
        context.startActivity(Permissions.accessIntent(context))
    } catch (_: Exception) {
        try {
            context.startActivity(Permissions.generalAccessIntent())
        } catch (_: Exception) {
            Toast.makeText(context, "This phone can't open that page", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun Stat(value: String, caption: String, ink: Color, soft: Color, alignEnd: Boolean = false) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = ink)
        Text(caption, style = MaterialTheme.typography.bodyMedium, color = soft)
    }
}
