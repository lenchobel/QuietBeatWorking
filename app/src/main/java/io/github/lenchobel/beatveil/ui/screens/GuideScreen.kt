package io.github.lenchobel.beatveil.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.lenchobel.beatveil.ui.components.QBCallout
import io.github.lenchobel.beatveil.ui.components.QBCard
import io.github.lenchobel.beatveil.ui.components.QBOverlayScaffold
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp
import kotlinx.coroutines.launch

/** Topic indexes in [guideTopics]. Deep links use these values. */
const val GUIDE_TOPIC_FIX = 6
const val GUIDE_TOPIC_PRIVACY = 7

private class GuideTopic(
    val title: String,
    val summary: String,
    val content: @Composable () -> Unit,
)

@Composable
fun GuideScreen(onClose: () -> Unit, initialSection: Int? = null) {
    val topics = guideTopics()
    var open by rememberSaveable(initialSection) { mutableStateOf(initialSection) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialSection) {
        if (initialSection != null) listState.scrollToItem(initialSection + 1)
    }

    QBOverlayScaffold(
        onClose = onClose,
        title = "Guide",
        subtitle = "Pick a topic. Tap a card to open it. Each card has short steps.",
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            state = listState,
            contentPadding = PaddingValues(bottom = Sp.xxl),
            verticalArrangement = Arrangement.spacedBy(Sp.m),
        ) {
            item(key = "fix_shortcut") {
                QBCard(
                    modifier = Modifier.fillMaxWidth(),
                    fill = QB.Mustard,
                    onClick = {
                        open = GUIDE_TOPIC_FIX
                        scope.launch { listState.animateScrollToItem(GUIDE_TOPIC_FIX + 1) }
                    },
                    padding = PaddingValues(horizontal = Sp.m, vertical = Sp.s),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = Sp.s)) {
                            Text("Fix a problem", style = MaterialTheme.typography.titleMedium, color = QB.Ink)
                            Text("Start here if BeatVeil does not work.", style = MaterialTheme.typography.bodyMedium, color = QB.Ink)
                        }
                        Text("\u2192", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                    }
                }
            }
            itemsIndexed(topics, key = { index, _ -> "guide:$index" }) { index, topic ->
                GuideCard(
                    number = index + 1,
                    topic = topic,
                    open = open == index,
                    onToggle = { open = if (open == index) null else index },
                )
            }
        }
    }
}

@Composable
private fun GuideCard(number: Int, topic: GuideTopic, open: Boolean, onToggle: () -> Unit) {
    QBCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .heightIn(min = 56.dp)
                .padding(Sp.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(if (open) QB.Cobalt else QB.PaperDeep, CircleShape)
                    .border(2.dp, QB.Ink, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$number",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (open) QB.Paper else QB.Ink,
                )
            }
            Spacer(Modifier.width(Sp.m))
            Column(Modifier.weight(1f)) {
                Text(topic.title, style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                Spacer(Modifier.height(2.dp))
                Text(topic.summary, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
            }
            Spacer(Modifier.width(Sp.s))
            Box(
                Modifier
                    .size(30.dp)
                    .background(if (open) QB.Mustard else QB.PaperDeep, CircleShape)
                    .border(2.dp, QB.Ink, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (open) "\u2212" else "+",
                    style = MaterialTheme.typography.titleMedium,
                    color = QB.Ink,
                )
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(start = Sp.m, end = Sp.m, bottom = Sp.m)) {
                QBRule(Modifier.padding(bottom = Sp.m))
                topic.content()
            }
        }
    }
}

@Composable
private fun GuideText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = QB.Ink,
        modifier = Modifier.padding(bottom = Sp.s),
    )
}

@Composable
private fun GuideHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = QB.Ink,
        modifier = Modifier.padding(top = Sp.s, bottom = Sp.xs),
    )
}

@Composable
private fun GuideBullets(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(Sp.xs)) {
        for (item in items) {
            Row(Modifier.fillMaxWidth()) {
                Text("\u2022", style = MaterialTheme.typography.bodyMedium, color = QB.Cobalt, modifier = Modifier.padding(end = Sp.s))
                Text(item, style = MaterialTheme.typography.bodyMedium, color = QB.Ink, modifier = Modifier.weight(1f))
            }
        }
    }
    Spacer(Modifier.height(Sp.s))
}

@Composable
private fun GuideSteps(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(Sp.xs)) {
        items.forEachIndexed { index, item ->
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "${index + 1}.",
                    style = MaterialTheme.typography.titleMedium,
                    color = QB.Cobalt,
                    modifier = Modifier.width(24.dp),
                )
                Text(item, style = MaterialTheme.typography.bodyMedium, color = QB.Ink, modifier = Modifier.weight(1f))
            }
        }
    }
    Spacer(Modifier.height(Sp.s))
}

private fun guideTopics(): List<GuideTopic> = listOf(
    GuideTopic(
        title = "First setup",
        summary = "A short checklist. No computer needed.",
    ) {
        GuideText("BeatVeil mutes ads in your music apps. Muting is the main job. Skipping ads is optional.")
        GuideHeading("Do these steps in order")
        GuideSteps(
            listOf(
                "Open Setup and allow notification access. This lets BeatVeil find ads.",
                "Allow BeatVeil notifications. This shows the status notice. This step is only on Android 13 and newer.",
                "Set BeatVeil's battery use to Unrestricted. This keeps BeatVeil on when the screen is off.",
            ),
        )
        GuideText("Then open Apps and turn on the music apps you use. Spotify is on by default.")
        GuideText("When all steps show a check, tap Done. The tag on Home shows MUTE ON or SKIP READY.")
        QBCallout("You can finish setup later. Open Settings, then tap Setup steps.")
    },
    GuideTopic(
        title = "Everyday use",
        summary = "What the screen shows, and how to pause it.",
    ) {
        GuideText("Keep BeatVeil running in the background. You do not need to keep the app open.")
        GuideHeading("Home tag")
        GuideBullets(
            listOf(
                "MUTE ON: BeatVeil is ready. It mutes ads.",
                "SKIP READY: BeatVeil can mute ads and skip some Spotify ads.",
                "PAUSED: BeatVeil is off.",
                "SETUP: Some setup steps are not done.",
            ),
        )
        GuideHeading("Home headline")
        GuideBullets(
            listOf(
                "Listening for ads: Nothing is playing. BeatVeil is ready.",
                "Music is playing: Your music app is playing. BeatVeil is watching for ads.",
                "Ad muted: An ad is playing. BeatVeil made it quiet.",
                "Paused: BeatVeil is off. Ads play normally.",
                "Starting up: BeatVeil is connecting to Android.",
            ),
        )
        GuideText("The page turns blue while an ad is muted. Your music comes back when the ad ends.")
        GuideHeading("Buttons and switch")
        GuideBullets(
            listOf(
                "Pause BeatVeil / Resume: Turns all muting on or off.",
                "Skip ads: Turns skipping on or off after setup is finished. Muting still works when skipping is off.",
                "Quick Settings tile: Swipe down from the top of the screen. Tap BeatVeil to pause or resume. If you do not see the tile, edit your Quick Settings panel and add BeatVeil.",
            ),
        )
    },
    GuideTopic(
        title = "Mute and skip",
        summary = "Two ways BeatVeil handles an ad.",
    ) {
        GuideText("Muting is the main job. BeatVeil mutes the ad, then brings your music back when the ad ends.")
        GuideText("Skipping is optional. Skipping moves past an ad. It does not mute the ad.")
        GuideHeading("Two skip methods")
        GuideBullets(
            listOf(
                "Quick skip: Uses Spotify's own next and seek controls. It needs no extra app. It works on some ads.",
                "Shizuku skip: Uses Shizuku, a free helper app. It restarts Spotify to clear the ad. It works on more ads. It needs a short setup.",
            ),
        )
        GuideText("Finish setup first. Then turn on Skip ads on Home. BeatVeil tries quick skip first. If Spotify ignores it, BeatVeil uses Shizuku when it is set up.")
        GuideText("If both methods fail, BeatVeil mutes the ad. It tries to skip again on the next ad.")
        GuideText("Skipping works in Spotify only. Other apps are muted only.")
        QBCallout("Shizuku is optional. BeatVeil mutes ads without it.")
    },
    GuideTopic(
        title = "Skip ads with Shizuku",
        summary = "Optional. For a stronger Spotify skip.",
    ) {
        GuideText("Shizuku is a separate helper app. BeatVeil does not need it to mute ads. Use Shizuku only if you want stronger skipping in Spotify.")
        GuideHeading("Android 11 and newer")
        GuideText("You can start Shizuku on the phone with Wireless debugging. No computer is needed.")
        GuideHeading("Android 10")
        GuideText("Shizuku may need a computer or root. If you do not have one, use quick skip or mute only.")
        GuideHeading("Do these steps")
        GuideSteps(
            listOf(
                "Open Setup. Find the Shizuku card, then tap it to open it.",
                "Install Shizuku from the Play Store. Open it and start it. If Android asks, turn on Developer options and Wireless debugging.",
                "Come back to Setup. Tap Request access in the Shizuku card. Allow BeatVeil to use Shizuku.",
                "Keep Skip ads on. Then play Spotify. BeatVeil uses Shizuku when quick skip does not work.",
            ),
        )
        GuideText("Shizuku may stop when you restart your phone. Open Shizuku and start it again. BeatVeil keeps muting ads in the meantime.")
        QBCallout("If Shizuku does not work, turn off Skip ads. Muting still works.")
    },
    GuideTopic(
        title = "Choose your apps",
        summary = "BeatVeil only listens to apps you turn on.",
    ) {
        GuideText("Open Apps. Turn on the music apps you use. BeatVeil does not listen to apps that are off.")
        GuideHeading("What the tags mean")
        GuideBullets(
            listOf(
                "MAIN: The app BeatVeil is built for. Start here. Spotify is on by default.",
                "TEST: BeatVeil can try this app. It may not work well. Some ads may still play.",
                "YOURS: An app you added yourself.",
            ),
        )
        GuideText("Tap an app row to read what BeatVeil does with it.")
        GuideText("Seen on this phone means BeatVeil saw music from this app. It does not mean the app is on.")
        GuideText("Other music apps lists apps BeatVeil saw but has no rules for. Tap Add this app to add one.")
        GuideHeading("Add an app by ID")
        GuideText("Tap Add an app by ID. You need the app ID. It looks like com.example.music. You can find it in the app's store link.")
        GuideText("Ad text and ad code are optional. They help BeatVeil spot ads in this app.")
        GuideText("If an app does not mute ads, turn it off. Then read Fix a problem.")
    },
    GuideTopic(
        title = "Settings, explained",
        summary = "What each switch and slider does.",
    ) {
        GuideHeading("BeatVeil is on")
        GuideText("Turns BeatVeil on or off. This is the same as the main button on Home.")
        GuideHeading("Silence between songs")
        GuideText("Goes quiet a moment before each song ends and while the next song loads. This stops ad sound from slipping out. You may hear a short gap between songs. How early sets how long the quiet starts before the song ends.")
        GuideHeading("Keep sound on when casting")
        GuideText("When music plays on a TV or speaker, BeatVeil does not mute this phone. Muting the phone would not stop the sound on the other device.")
        GuideHeading("Timing")
        GuideBullets(
            listOf(
                "Wait before music returns: How long BeatVeil waits after an ad before the sound comes back. This stops the sound coming back between two ads.",
                "Music fade-in: How slowly the sound fades back in. Set it to Instant to skip the fade.",
                "Stop muting after: A safety limit. BeatVeil always stops muting after this time. This stops a long silence if something goes wrong.",
            ),
        )
        GuideHeading("Keep it running")
        GuideText("Setup steps checks access, battery, and Shizuku. Battery settings sets BeatVeil to Unrestricted. Tips for your phone brand opens a site with extra steps for some phones.")
        GuideHeading("Counters and reset")
        GuideText("Reset counters sets today's ad count and total quiet time to zero.")
        GuideText("About BeatVeil shows the maker, the version, and the limits. Privacy and limits opens the last topic in this Guide.")
    },
    GuideTopic(
        title = "Fix a problem",
        summary = "Start here if BeatVeil does not work.",
    ) {
        GuideText("Check these first.")
        GuideBullets(
            listOf(
                "The tag on Home says MUTE ON or SKIP READY.",
                "The music app is on in Apps.",
                "Notification access is on in Setup.",
                "Battery use is Unrestricted.",
                "BeatVeil is not paused.",
            ),
        )
        GuideHeading("Ads are not muted")
        GuideSteps(
            listOf(
                "Open Setup. Check that all required steps show a check.",
                "Open Apps. Turn on the music app you use.",
                "Play music in that app. Wait for an ad.",
                "If the ad still plays, turn the app off and on again in Apps.",
            ),
        )
        GuideHeading("BeatVeil stops by itself")
        GuideSteps(
            listOf(
                "Open Setup. Set battery use to Unrestricted.",
                "Open Settings, then tap Tips for your phone brand.",
                "Do not swipe BeatVeil away from your recent apps.",
            ),
        )
        GuideHeading("Skipping does not work")
        GuideSteps(
            listOf(
                "Finish setup. Then turn on Skip ads on Home.",
                "Quick skip needs no extra app. Try it first.",
                "If you set up Shizuku, open Shizuku and start it again.",
                "Some ads ignore skipping. Muting still works.",
            ),
        )
        GuideHeading("The phone stays silent after an ad")
        GuideSteps(
            listOf(
                "Wait until the Stop muting after time ends. The default is 3 minutes.",
                "Turn BeatVeil off and on with the main button on Home.",
                "Check that music is playing in your music app.",
            ),
        )
        GuideHeading("Music stays paused after a skip")
        GuideText("Tap Play on the BeatVeil notice in your notification shade. If you do not see it, allow notifications in Setup.")
        GuideText("If you still have a problem, check the version in About BeatVeil. Then read Privacy and limits.")
    },
    GuideTopic(
        title = "Privacy and limits",
        summary = "What BeatVeil can and cannot do.",
    ) {
        GuideText("BeatVeil works on your phone. It has no internet permission. It does not send your data anywhere.")
        GuideText("Android gives BeatVeil access to notifications. BeatVeil uses this access to find ads in the apps you turn on. It ignores your other notifications and does not send notification text off your phone.")
        GuideText("BeatVeil does not record audio. It does not read your files or storage.")
        GuideText("BeatVeil only listens to apps you turn on.")
        GuideHeading("What BeatVeil cannot do")
        GuideBullets(
            listOf(
                "It cannot mute every ad. Some ads are part of the audio, like most podcast ads. BeatVeil has no signal to detect them.",
                "Some ads may play for a moment before BeatVeil sees them. Silence between songs helps with this.",
                "It cannot skip every ad. Skipping works in Spotify only, and depends on your phone.",
                "Muting is on the whole music stream. Other apps that play sound go quiet during an ad too.",
                "Shizuku is optional. BeatVeil does not need it to mute ads.",
            ),
        )
        GuideHeading("Your data")
        GuideText("Counters and settings stay on your phone. Reset counters clears the counters.")
        GuideText("If you turn off notification access, BeatVeil cannot find ads. If you pause BeatVeil, it does not mute ads.")
    },
)
