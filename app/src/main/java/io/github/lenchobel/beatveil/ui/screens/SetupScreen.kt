package io.github.lenchobel.beatveil.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.paperGrain
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.rememberPermState
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp

@Composable
fun SetupScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val perms by rememberPermState()
    val connected by BeatVeil.serviceConnected.observeAsState()
    val permissionError by BeatVeil.permissionError.observeAsState()
    val step1Done = perms.listenerAccess && connected && !permissionError

    LaunchedEffect(perms.listenerAccess, connected) {
        if (perms.listenerAccess && !connected) {
            BeatVeil.syncAccess(context)
        }
    }

    Box(Modifier.fillMaxSize().background(QB.Paper).paperGrain()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(start = Sp.l, end = Sp.l + 4.dp),
        ) {
            Spacer(Modifier.height(Sp.l))
            Text("Set up BeatVeil.", style = MaterialTheme.typography.displaySmall, color = QB.Ink)
            Spacer(Modifier.height(Sp.s))
            Text(
                "Three short steps. You can come back any time from Settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = QB.InkSoft,
            )
            Spacer(Modifier.height(Sp.xl))

            Step(
                number = 1,
                done = step1Done,
                title = "Allow notification access",
                body = "This is how Android lets an app see what your music player is doing. BeatVeil uses it to notice ads and for nothing else. " +
                    "It ignores your notifications and only watches the music apps you switch on.",
            ) {
                if (step1Done) {
                    Text("Allowed", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Sp.s)) {
                        if (perms.listenerAccess) {
                            Text(
                                if (permissionError) {
                                    "Android blocked media session access. Allow restricted settings in step 2, then toggle access off and back on."
                                } else {
                                    "Waiting for Android to connect. If it stays here, open settings and toggle access off and back on."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = QB.Vermilion,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Sp.s), verticalAlignment = Alignment.CenterVertically) {
                            QBButton(
                                "Open settings",
                                onClick = { open(context, Permissions.accessIntent(context), Permissions.generalAccessIntent()) },
                                fill = QB.Vermilion,
                            )
                            TextButton(onClick = { open(context, Permissions.generalAccessIntent()) }) {
                                Text("All access", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                            }
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= 33) {
                Step(
                    number = 2,
                    done = false,
                    showCheck = false,
                    title = "If the switch is grayed out",
                    body = "Android 13 and newer block this for apps installed from a file. Open App info, tap the three dots at the top right, " +
                        "choose Allow restricted settings, then go back to step 1.",
                ) {
                    QBButton("Open App info", onClick = { open(context, Permissions.appInfoIntent(context)) }, fill = QB.Paper, content = QB.Ink)
                }
            }

            Step(
                number = if (Build.VERSION.SDK_INT >= 33) 3 else 2,
                done = perms.batteryExempt,
                title = "Keep BeatVeil running",
                body = "Some phones shut down background apps to save battery. Set BeatVeil to Unrestricted, or to Don't optimize, so muting keeps working with the screen off.",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Sp.m), verticalAlignment = Alignment.CenterVertically) {
                    QBButton("Battery", onClick = { open(context, Permissions.batteryIntent()) }, fill = QB.Paper, content = QB.Ink)
                    TextButton(onClick = { open(context, Permissions.linkIntent("https://dontkillmyapp.com")) }) {
                        Text("Phone tips", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                    }
                }
            }

            Spacer(Modifier.height(Sp.s))
            QBButton(
                if (step1Done) "Done" else "Not now",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
                fill = if (step1Done) QB.Cobalt else QB.PaperDeep,
                content = if (step1Done) QB.Paper else QB.Ink,
            )
            Spacer(Modifier.height(Sp.xl))
        }
    }
}

@Composable
private fun Step(
    number: Int,
    done: Boolean,
    title: String,
    body: String,
    showCheck: Boolean = true,
    action: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(bottom = Sp.xl)) {
        Box(
            Modifier
                .size(38.dp)
                .background(if (done && showCheck) QB.Cobalt else QB.Paper, CircleShape)
                .border(2.dp, QB.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done && showCheck) {
                Icon(Icons.Filled.Check, contentDescription = "Done", tint = QB.Paper, modifier = Modifier.size(20.dp))
            } else {
                Text("$number", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
            }
        }
        Column(Modifier.padding(start = Sp.m)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = QB.Ink)
            Spacer(Modifier.height(Sp.xs))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
            Spacer(Modifier.height(Sp.m))
            action()
        }
    }
}

private fun open(context: Context, intent: Intent, fallback: Intent? = null) {
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        if (fallback != null) open(context, fallback)
        else Toast.makeText(context, "This phone can't open that page", Toast.LENGTH_SHORT).show()
    }
}
