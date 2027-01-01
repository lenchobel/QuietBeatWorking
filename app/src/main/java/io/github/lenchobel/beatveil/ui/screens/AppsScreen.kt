package io.github.lenchobel.beatveil.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.core.AppProfile
import io.github.lenchobel.beatveil.core.ProfileTier
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.components.QBScreenHeader
import io.github.lenchobel.beatveil.ui.components.QBTag
import io.github.lenchobel.beatveil.ui.components.qbSwitchColors
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp

private data class Draft(val pkg: String = "", val label: String = "")

@Composable
fun AppsScreen(padding: PaddingValues) {
    val enabled by BeatVeil.settings.enabledPackages.observeAsState()
    val custom by BeatVeil.settings.customProfiles.observeAsState()
    val seen by BeatVeil.seenApps.observeAsState()
    var draft by remember { mutableStateOf<Draft?>(null) }

    val profiles = remember(custom) { BeatVeil.profiles.all() }
    val known = remember(profiles) { profiles.map { it.packageName }.toSet() + BeatVeil.appContext.packageName }
    val unknown = remember(seen, known) { seen.filter { it !in known }.sorted() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
        contentPadding = PaddingValues(top = Sp.m, bottom = Sp.l),
    ) {
        item {
            QBScreenHeader(
                title = "Apps",
                subtitle = "BeatVeil only listens to the apps you turn on.",
                modifier = Modifier.padding(horizontal = Sp.l),
            )
        }

        items(profiles, key = { it.packageName }) { profile ->
            AppRow(
                profile = profile,
                on = profile.packageName in enabled,
                heard = profile.packageName in seen,
                onToggle = { BeatVeil.settings.setEnabled(profile.packageName, it) },
                onRemove = if (profile.tier == ProfileTier.CUSTOM) {
                    { BeatVeil.settings.removeCustom(profile.packageName) }
                } else null,
            )
            QBRule(Modifier.padding(horizontal = Sp.l))
        }

        if (unknown.isNotEmpty()) {
            item {
                Column(Modifier.padding(start = Sp.l, end = Sp.l, top = Sp.xl, bottom = Sp.xs)) {
                    Text("Other music apps", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                    Text(
                        "BeatVeil saw music from these apps. It has no rules for them yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = QB.InkSoft,
                    )
                }
            }
            items(unknown, key = { "seen:$it" }) { pkg ->
                val label = remember(pkg) { BeatVeil.labelFor(pkg) }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Sp.l).heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium,
                        color = QB.Ink,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { draft = Draft(pkg, label) }) {
                        Text("Add this app", style = MaterialTheme.typography.labelLarge, color = QB.Cobalt)
                    }
                }
            }
        }

        item {
            QBButton(
                "Add an app by ID",
                onClick = { draft = Draft() },
                modifier = Modifier.padding(start = Sp.l, end = Sp.l + 4.dp, top = Sp.xl).fillMaxWidth(),
                fill = QB.Mustard,
                content = QB.Ink,
            )
        }
        item {
            Text(
                "Advanced. Use this only if the app is not in the list.",
                style = MaterialTheme.typography.bodyMedium,
                color = QB.InkSoft,
                modifier = Modifier.padding(start = Sp.l, end = Sp.l, top = Sp.s, bottom = Sp.l),
            )
        }
    }

    draft?.let { d ->
        AddAppDialog(
            initial = d,
            onDismiss = { draft = null },
            onSave = { profile ->
                BeatVeil.settings.addCustom(profile)
                draft = null
            },
        )
    }
}

@Composable
private fun AppRow(profile: AppProfile, on: Boolean, heard: Boolean, onToggle: (Boolean) -> Unit, onRemove: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = Sp.l, vertical = Sp.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = Sp.m)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Sp.s)) {
                    Text(profile.label, style = MaterialTheme.typography.titleMedium, color = QB.Ink)
                    when (profile.tier) {
                        ProfileTier.CORE -> QBTag("MAIN", QB.Mustard)
                        ProfileTier.EXPERIMENTAL -> QBTag("TEST", QB.PaperDeep)
                        ProfileTier.CUSTOM -> QBTag("YOURS", QB.Vermilion, content = QB.Paper)
                        ProfileTier.LAB -> Unit
                    }
                }
                if (heard) {
                    Spacer(Modifier.height(Sp.xs))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.size(8.dp).background(QB.Cobalt, CircleShape))
                        Text(
                            "  Seen on this phone",
                            style = MaterialTheme.typography.bodyMedium,
                            color = QB.InkSoft,
                        )
                    }
                }
            }
            Switch(checked = on, onCheckedChange = onToggle, colors = qbSwitchColors())
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = Sp.s)) {
                val text = when (profile.tier) {
                    ProfileTier.CORE -> "BeatVeil is built for this app. It watches the playing-now info and mutes ads."
                    ProfileTier.EXPERIMENTAL -> "BeatVeil can try this app. It may not work well. Some ads may still play."
                    ProfileTier.CUSTOM -> "Your own rule."
                    ProfileTier.LAB -> ""
                }
                Text(text, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
                if (onRemove != null) {
                    TextButton(onClick = onRemove) {
                        Text("Remove this app", style = MaterialTheme.typography.labelLarge, color = QB.Vermilion)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAppDialog(initial: Draft, onDismiss: () -> Unit, onSave: (AppProfile) -> Unit) {
    var pkg by remember { mutableStateOf(initial.pkg) }
    var label by remember { mutableStateOf(initial.label) }
    var title by remember { mutableStateOf("") }
    var idPrefix by remember { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = QB.Ink,
        unfocusedBorderColor = QB.InkSoft,
        cursorColor = QB.Ink,
        focusedLabelColor = QB.Ink,
        unfocusedLabelColor = QB.InkSoft,
        focusedTextColor = QB.Ink,
        unfocusedTextColor = QB.Ink,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = QB.Paper,
        title = { Text("Add an app", style = MaterialTheme.typography.titleLarge, color = QB.Ink) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Sp.s),
            ) {
                Text(
                    "BeatVeil always checks Android's ad mark. Add ad text or ad code only if the app marks ads another way.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QB.InkSoft,
                )
                OutlinedTextField(
                    pkg,
                    { pkg = it },
                    label = { Text("App ID") },
                    supportingText = { Text("For example: com.example.music") },
                    singleLine = true,
                    colors = fieldColors,
                )
                OutlinedTextField(label, { label = it }, label = { Text("App name") }, singleLine = true, colors = fieldColors)
                OutlinedTextField(
                    title,
                    { title = it },
                    label = { Text("Ad text (optional)") },
                    supportingText = { Text("Words in the ad title, like Advertisement") },
                    singleLine = true,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    idPrefix,
                    { idPrefix = it },
                    label = { Text("Ad code (optional)") },
                    supportingText = { Text("Start of the ad ID, like ad:") },
                    singleLine = true,
                    colors = fieldColors,
                )
            }
        },
        confirmButton = {
            val validPkg = remember(pkg) {
                Regex("^[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+$").matches(pkg.trim())
            }
            TextButton(
                enabled = validPkg,
                onClick = {
                    val p = pkg.trim()
                    onSave(
                        AppProfile(
                            packageName = p,
                            label = label.trim().ifEmpty { p },
                            tier = ProfileTier.CUSTOM,
                            idPrefixes = listOfNotNull(idPrefix.trim().ifEmpty { null }),
                            titleKeywords = listOfNotNull(title.trim().ifEmpty { null }),
                            note = "Your own rule.",
                        ),
                    )
                },
            ) {
                Text(
                    "Add",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (validPkg) QB.Cobalt else QB.InkSoft.copy(alpha = 0.45f),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = MaterialTheme.typography.labelLarge, color = QB.InkSoft) }
        },
    )
}
