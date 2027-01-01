package io.github.lenchobel.beatveil.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.android.ShizukuSkipController
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.QBCallout
import io.github.lenchobel.beatveil.ui.components.QBCard
import io.github.lenchobel.beatveil.ui.components.QBOverlayScaffold
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.components.QBTag
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.rememberPermState
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp

private const val SHIZUKU_STORE_URL = "https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"

@Composable
fun SetupScreen(onClose: () -> Unit, onOpenGuide: () -> Unit) {
    val context = LocalContext.current
    val perms by rememberPermState()
    val connected by BeatVeil.serviceConnected.observeAsState()
    val permissionError by BeatVeil.permissionError.observeAsState()
    val shizukuInstalled by BeatVeil.shizuku.shizukuInstalled.observeAsState()
    val shizukuAlive by BeatVeil.shizuku.binderAlive.observeAsState()
    val shizukuGranted by BeatVeil.shizuku.permissionGranted.observeAsState()
    val shizukuNeedsReconnect by BeatVeil.settings.shizukuNeedsReconnect.observeAsState()
    val skipEnabled by BeatVeil.skipStats.skipModeEnabled.observeAsState()
    val step1Done = perms.listenerAccess && connected && !permissionError
    var batteryDone by remember { mutableStateOf(Permissions.isBatteryExempt(context)) }
    LaunchedEffect(perms.batteryExempt) { batteryDone = perms.batteryExempt }

    var notifyGranted by remember { mutableStateOf(Permissions.hasNotificationPermission(context)) }
    LaunchedEffect(perms.notifications) { notifyGranted = perms.notifications }
    val notifyAsked by BeatVeil.settings.notifyPermissionAsked.observeAsState()
    val activity = remember(context) {
        var c: Context? = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) {
            c = c.baseContext
        }
        c as? android.app.Activity
    }
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val nowGranted = granted || Permissions.hasNotificationPermission(context)
        notifyGranted = nowGranted
        BeatVeil.syncAccess(context)
        if (!nowGranted && Build.VERSION.SDK_INT >= 33) {
            val canShowAgain = activity?.let {
                androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
            } ?: false
            if (!canShowAgain) {
                Toast.makeText(context, "Turn on Notifications in App settings", Toast.LENGTH_SHORT).show()
                open(context, Permissions.appNotificationSettingsIntent(context), Permissions.appInfoIntent(context))
            }
        }
    }

    LaunchedEffect(perms.listenerAccess, connected) {
        if (perms.listenerAccess && !connected) {
            BeatVeil.syncAccess(context)
        }
    }
    LaunchedEffect(Unit) {
        BeatVeil.shizuku.refreshStatus()
    }
    // Shizuku state changes while the user is in the Shizuku app. Refresh on return.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        BeatVeil.shizuku.refreshStatus()
    }
    var requestSent by remember { mutableStateOf(false) }
    LaunchedEffect(shizukuGranted) {
        if (shizukuGranted) requestSent = false
    }
    var optionalOpen by rememberSaveable { mutableStateOf(shizukuNeedsReconnect) }
    LaunchedEffect(shizukuAlive, shizukuGranted, shizukuNeedsReconnect) {
        if (shizukuAlive || shizukuGranted || shizukuNeedsReconnect) optionalOpen = true
    }

    val totalSteps = if (Build.VERSION.SDK_INT >= 33) 3 else 2
    val doneSteps = listOfNotNull(
        step1Done,
        batteryDone,
        if (Build.VERSION.SDK_INT >= 33) notifyGranted else null,
    ).count { it }
    val requiredDone = doneSteps == totalSteps

    QBOverlayScaffold(
        onClose = onClose,
        title = "Set up BeatVeil",
        subtitle = "A few short steps. You can come back any time from Settings.",
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QBTag(
                    text = "$doneSteps of $totalSteps done",
                    fill = if (requiredDone) QB.Cobalt else QB.PaperDeep,
                    content = if (requiredDone) QB.Paper else QB.Ink,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpenGuide) {
                    Text("Open the Guide", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                }
            }
            Spacer(Modifier.height(Sp.s))

            Step(
                number = 1,
                done = step1Done,
                title = "Allow notification access",
                body = "This lets BeatVeil see what your music app is playing. It uses this to find ads and nothing else. " +
                    "It ignores your other notifications and only watches the music apps you turn on.",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Sp.xs)) {
                    if (perms.listenerAccess) {
                        Text(
                            if (permissionError) {
                                "Android blocked media session access. Allow restricted settings, then switch access off and on."
                            } else {
                                "Access is switched on, waiting for Android to connect. Tap Check again, or switch access off and on."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = QB.Vermilion,
                        )
                        QBButton(
                            "Check again",
                            onClick = {
                                Permissions.requestRebind(context)
                                BeatVeil.syncAccess(context)
                                if (BeatVeil.serviceConnected.value && !BeatVeil.permissionError.value) {
                                    Toast.makeText(context, "Notification access connected", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Still waiting on Android. Try toggling access off and on.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("setup_step1_recheck_button"),
                            fill = QB.Mustard,
                            content = QB.Ink,
                        )
                    }
                    QBButton(
                        if (perms.listenerAccess) "Open notification access again" else "Open notification access",
                        onClick = { open(context, Permissions.accessIntent(context), Permissions.generalAccessIntent()) },
                        modifier = Modifier.fillMaxWidth(),
                        fill = QB.Vermilion,
                    )
                    TextButton(onClick = { open(context, Permissions.generalAccessIntent()) }) {
                        Text("All settings", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        Text(
                            "Is the switch grayed out? Open App info, tap the menu at the top, and choose Allow restricted settings.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = QB.InkSoft,
                        )
                        TextButton(onClick = { open(context, Permissions.appInfoIntent(context)) }) {
                            Text("Open App info", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= 33) {
                Step(
                    number = 2,
                    done = notifyGranted,
                    title = "Allow notifications",
                    body = "This shows the BeatVeil notice in your shade. It also shows a Play button if your music stays paused after a skip.",
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(Sp.xs)) {
                        QBButton(
                            "Allow notifications",
                            onClick = {
                                val canShowRationale = activity?.let {
                                    androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
                                } ?: false
                                if (notifyAsked && !canShowRationale) {
                                    open(context, Permissions.appNotificationSettingsIntent(context), Permissions.appInfoIntent(context))
                                } else {
                                    BeatVeil.settings.setNotifyPermissionAsked(true)
                                    notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("setup_step2_notify_button"),
                            fill = QB.Mustard,
                            content = QB.Ink,
                        )
                        TextButton(
                            onClick = {
                                open(context, Permissions.appNotificationSettingsIntent(context), Permissions.appInfoIntent(context))
                            },
                        ) {
                            Text("Open notification settings", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                        }
                    }
                }
            }

            Step(
                number = if (Build.VERSION.SDK_INT >= 33) 3 else 2,
                done = batteryDone,
                title = "Keep BeatVeil running",
                body = "Set BeatVeil's battery use to Unrestricted (App info \u2192 Battery \u2192 Unrestricted) so ads stay muted with the screen off.",
            ) {
                QBButton(
                    "Open battery settings",
                    onClick = { open(context, Permissions.appInfoIntent(context), Permissions.batteryIntent()) },
                    modifier = Modifier.fillMaxWidth().testTag("setup_step3_battery_button"),
                    fill = QB.Paper,
                    content = QB.Ink,
                )
            }

            QBCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { optionalOpen = !optionalOpen }
                        .heightIn(min = 56.dp)
                        .padding(Sp.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = Sp.s)) {
                        Text("Skip ads with Shizuku", style = MaterialTheme.typography.titleMedium, color = QB.Ink)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                shizukuNeedsReconnect && !shizukuAlive -> "Phone restarted. Open Shizuku to reconnect."
                                shizukuGranted -> "Set up. Skip ads can use Shizuku."
                                else -> "Optional. For a stronger Spotify skip."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (shizukuNeedsReconnect && !shizukuAlive) QB.Vermilion else QB.InkSoft,
                        )
                    }
                    Box(
                        Modifier
                            .size(30.dp)
                            .background(if (optionalOpen) QB.Mustard else QB.PaperDeep, CircleShape)
                            .border(2.dp, QB.Ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (optionalOpen) "\u2212" else "+",
                            style = MaterialTheme.typography.titleMedium,
                            color = QB.Ink,
                        )
                    }
                }
                AnimatedVisibility(optionalOpen) {
                    Column(Modifier.fillMaxWidth().padding(start = Sp.m, end = Sp.m, bottom = Sp.m)) {
                        QBRule(Modifier.padding(bottom = Sp.m))
                        Text(
                            "Shizuku is a free separate app. BeatVeil mutes ads without it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = QB.Ink,
                        )
                        Spacer(Modifier.height(Sp.s))
                        QBCallout("Skipping works in Spotify only. Quick skip needs no extra app. Shizuku adds a stronger way to skip Spotify ads.")
                        Spacer(Modifier.height(Sp.m))

                        MiniStep(
                            number = 1,
                            done = shizukuAlive,
                            title = "Install and start Shizuku",
                            body = if (shizukuInstalled) {
                                "Open Shizuku and start it. On Android 11 and newer, use Wireless debugging. No computer is needed."
                            } else {
                                "Install Shizuku, open it, and start it. On Android 11 and newer, use Wireless debugging. No computer is needed."
                            },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(Sp.xs)) {
                                QBButton(
                                    if (shizukuInstalled) "Open Shizuku" else "Get Shizuku",
                                    onClick = {
                                        if (shizukuInstalled) {
                                            val intent = ShizukuSkipController.launchIntent(context)
                                            if (intent != null) open(context, intent) else BeatVeil.shizuku.refreshStatus()
                                        } else {
                                            open(context, Permissions.linkIntent(SHIZUKU_STORE_URL))
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("setup_shizuku_step1_button"),
                                    fill = QB.Paper,
                                    content = QB.Ink,
                                )
                                TextButton(onClick = { open(context, Permissions.developerOptionsIntent()) }) {
                                    Text("Open Developer options", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                                }
                                TextButton(onClick = {
                                    BeatVeil.shizuku.refreshStatus()
                                    val msg = if (BeatVeil.shizuku.isAvailable()) "Shizuku is running" else "Shizuku is not running yet"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }) {
                                    Text("Check again", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                                }
                            }
                        }

                        MiniStep(
                            number = 2,
                            done = shizukuGranted,
                            title = "Allow BeatVeil access",
                            body = "Allow BeatVeil to use Shizuku. BeatVeil then restarts Spotify to clear an ad.",
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(Sp.xs)) {
                                QBButton(
                                    "Request access",
                                    onClick = {
                                        BeatVeil.shizuku.refreshStatus()
                                        if (!BeatVeil.shizuku.isAvailable()) {
                                            Toast.makeText(context, "Start Shizuku first", Toast.LENGTH_SHORT).show()
                                            val intent = ShizukuSkipController.launchIntent(context)
                                            if (intent != null) open(context, intent)
                                        } else if (BeatVeil.shizuku.requestPermission()) {
                                            requestSent = !BeatVeil.shizuku.hasPermission()
                                            if (!requestSent) {
                                                Toast.makeText(context, "Access is already allowed", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            Toast.makeText(context, "Shizuku did not answer. Open Shizuku and start it again.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("setup_shizuku_step2_button"),
                                    fill = QB.Mustard,
                                    content = QB.Ink,
                                )
                                if (requestSent) {
                                    Text(
                                        "If no popup appears, open Shizuku and start it again. Then tap Request access.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = QB.InkSoft,
                                    )
                                }
                            }
                        }

                        if (!skipEnabled) {
                            if (requiredDone && !(shizukuNeedsReconnect && !shizukuAlive)) {
                                MiniStep(
                                    number = 3,
                                    done = false,
                                    title = "Turn on Skip ads",
                                    body = "Skip ads is off right now. Turn it on to skip Spotify ads. You can change this any time on Home.",
                                ) {
                                    QBButton(
                                        "Turn on Skip ads",
                                        onClick = { BeatVeil.skipStats.setSkipModeEnabled(true) },
                                        modifier = Modifier.fillMaxWidth().testTag("setup_shizuku_step3_button"),
                                        fill = QB.Vermilion,
                                        content = QB.Paper,
                                    )
                                }
                            } else {
                                Text(
                                    if (shizukuNeedsReconnect && !shizukuAlive) {
                                        "Start Shizuku above first to reconnect Skip ads."
                                    } else {
                                        "Finish the required steps above first. Then turn on Skip ads here or on Home."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = QB.InkSoft,
                                )
                            }
                        }

                        QBCallout("After a phone restart, open Shizuku and start it again. BeatVeil keeps muting ads in the meantime.")
                    }
                }
            }

            Spacer(Modifier.height(Sp.l))
            if (requiredDone) {
                QBCallout("All required steps are done. BeatVeil is ready to mute ads.")
                Spacer(Modifier.height(Sp.m))
            }
            QBButton(
                if (requiredDone) "Done" else "Not now",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().testTag("setup_done_button"),
                fill = if (requiredDone) QB.Cobalt else QB.Paper,
                content = if (requiredDone) QB.Paper else QB.Ink,
            )
            if (!requiredDone) {
                Spacer(Modifier.height(Sp.s))
                Text(
                    "You can finish later from Home or Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
            }
            Spacer(Modifier.height(Sp.l))
        }
    }
}

@Composable
private fun Step(
    number: Int,
    done: Boolean,
    title: String,
    body: String,
    action: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(bottom = Sp.l)) {
        Box(
            Modifier
                .size(38.dp)
                .background(if (done) QB.Cobalt else QB.Paper, CircleShape)
                .border(2.dp, QB.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(Icons.Filled.Check, contentDescription = "Done", tint = QB.Paper, modifier = Modifier.size(20.dp))
            } else {
                Text("$number", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
            }
        }
        Column(Modifier.padding(start = Sp.m).weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = QB.Ink)
            Spacer(Modifier.height(Sp.xs))
            if (done) {
                Text("Done", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
            } else {
                Text(body, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
                Spacer(Modifier.height(Sp.m))
                action()
            }
        }
    }
}

@Composable
private fun MiniStep(
    number: Int,
    done: Boolean,
    title: String,
    body: String,
    action: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(bottom = Sp.m)) {
        Box(
            Modifier
                .size(30.dp)
                .background(if (done) QB.Cobalt else QB.Paper, CircleShape)
                .border(2.dp, QB.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(Icons.Filled.Check, contentDescription = "Done", tint = QB.Paper, modifier = Modifier.size(16.dp))
            } else {
                Text("$number", style = MaterialTheme.typography.titleMedium, color = QB.Ink)
            }
        }
        Column(Modifier.padding(start = Sp.s).weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = QB.Ink)
            if (done) {
                Spacer(Modifier.height(2.dp))
                Text("Done", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
            } else {
                Spacer(Modifier.height(Sp.xs))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
                Spacer(Modifier.height(Sp.s))
                action()
            }
        }
    }
}

private fun open(context: Context, intent: Intent, fallback: Intent? = null) {
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        if (fallback != null) open(context, fallback)
        else Toast.makeText(context, "This phone can't open that page", Toast.LENGTH_SHORT).show()
    }
}
