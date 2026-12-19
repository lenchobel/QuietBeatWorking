package io.github.lenchobel.beatveil.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.components.QBTag
import io.github.lenchobel.beatveil.ui.components.paperGrain
import io.github.lenchobel.beatveil.ui.observeAsState
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp
import kotlin.random.Random

private val sillyLines = listOf(
    "Ads had one job: be skippable. I gave them a quieter one.",
    "Built with spite, snacks, and a notification listener.",
    "No ads were harmed. Their feelings, maybe.",
    "Fifty-four unit tests and one very smug developer.",
    "Debugged at 9% battery. Respect the grind.",
    "If your music gets too quiet, that's a feature request.",
    "Zero microphones. Zero trackers. Zero patience for ads.",
    "Silence is golden. Ads are gold-plated annoyance.",
    "Somewhere, a jingle just got muted. You're welcome.",
    "Made with love, caffeine, and mild irritation at 30-second ads.",
)

@Composable
fun AboutScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val dev by BeatVeil.settings.devMode.observeAsState()
    var index by rememberSaveable { mutableIntStateOf(Random.nextInt(sillyLines.size)) }
    var taps by remember { mutableIntStateOf(0) }
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Box(Modifier.fillMaxSize().background(QB.Mustard).paperGrain()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(start = Sp.l, end = Sp.l + 4.dp),
        ) {
            Spacer(Modifier.height(Sp.m))
            QBButton("Back", onClick = onClose, fill = QB.Paper, content = QB.Ink)

            Spacer(Modifier.height(Sp.xxl))
            Text("Made by", style = MaterialTheme.typography.bodyLarge, color = QB.Ink)
            Text("Lencho", style = MaterialTheme.typography.displayLarge, color = QB.Ink)
            Spacer(Modifier.height(Sp.s))
            QBTag("DEVELOPER", fill = QB.Vermilion, content = QB.Paper)

            Spacer(Modifier.height(Sp.xl))
            val shape = RoundedCornerShape(18.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        drawRoundRect(
                            color = QB.Ink,
                            topLeft = Offset(5.dp.toPx(), 5.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(18.dp.toPx()),
                        )
                    }
                    .background(QB.Paper, shape)
                    .border(2.dp, QB.Ink, shape)
                    .clickable { index = (index + 1) % sillyLines.size }
                    .padding(Sp.l),
            ) {
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        (fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 6 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 6 })
                    },
                    label = "line",
                ) { i ->
                    Text("\u201C${sillyLines[i]}\u201D", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
                }
            }

            Spacer(Modifier.height(Sp.xl))
            QBButton("Another one", onClick = { index = (index + 1) % sillyLines.size }, fill = QB.Ink, content = QB.Paper, edge = QB.Ink)

            Spacer(Modifier.height(Sp.xxl))
            QBRule(color = QB.Ink.copy(alpha = 0.4f))
            Spacer(Modifier.height(Sp.m))
            Text(
                "BeatVeil $version" + if (dev) "  \u00B7  developer tools on" else "",
                style = MaterialTheme.typography.labelMedium,
                color = QB.Ink,
                modifier = Modifier.clickable {
                    taps += 1
                    if (taps >= 5 && !dev) {
                        BeatVeil.settings.setDevMode(true)
                        taps = 0
                        Toast.makeText(context, "Lab unlocked. Look in the tab bar.", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            Spacer(Modifier.height(Sp.s))
            Text(
                "Not affiliated with Spotify or any music service. Their names belong to their owners.",
                style = MaterialTheme.typography.bodyMedium,
                color = QB.Ink,
            )
            Spacer(Modifier.height(Sp.xs))
            Text(
                "Type: Young Serif, Atkinson Hyperlegible and DM Mono, used under the SIL Open Font License.",
                style = MaterialTheme.typography.bodyMedium,
                color = QB.Ink,
            )
            Spacer(Modifier.height(Sp.xl))
        }
    }
}
