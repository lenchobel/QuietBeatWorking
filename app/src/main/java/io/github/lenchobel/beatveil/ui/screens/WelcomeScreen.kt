package io.github.lenchobel.beatveil.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.ui.components.QBButton
import io.github.lenchobel.beatveil.ui.components.QBCard
import io.github.lenchobel.beatveil.ui.components.QBRule
import io.github.lenchobel.beatveil.ui.components.QBTag
import io.github.lenchobel.beatveil.ui.components.paperGrain
import io.github.lenchobel.beatveil.ui.components.stickerShadow
import io.github.lenchobel.beatveil.ui.rememberReduceMotion
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TELEGRAM_CHANNEL_URL = "https://t.me/LeoLabscom"

/**
 * First-run welcome. The app stays behind this screen until the Telegram channel is opened and confirmed.
 * The fireworks keep moving softly, and a bigger burst celebrates the moment the user comes back.
 */
@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    val context = LocalContext.current
    val reduceMotion = rememberReduceMotion()
    var joinOpened by rememberSaveable { mutableStateOf(false) }

    val celebrate = remember { Animatable(0f) }
    LaunchedEffect(joinOpened, reduceMotion) {
        if (!joinOpened) {
            celebrate.snapTo(0f)
        } else if (reduceMotion) {
            celebrate.snapTo(1f)
        } else {
            celebrate.snapTo(0f)
            celebrate.animateTo(1f, tween(durationMillis = 1500, easing = FastOutSlowInEasing))
        }
    }

    val joinFill by animateColorAsState(
        targetValue = if (joinOpened) QB.Paper else QB.Cobalt,
        animationSpec = tween(260),
        label = "welcomeJoinFill",
    )
    val joinContent by animateColorAsState(
        targetValue = if (joinOpened) QB.Ink else QB.Paper,
        animationSpec = tween(260),
        label = "welcomeJoinContent",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(QB.Paper)
            .paperGrain()
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Sp.l, vertical = Sp.l),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QBTag("BEATVEIL", QB.Cobalt, content = QB.Paper)
                Spacer(Modifier.weight(1f))
                Text(
                    "BY LEO LABS",
                    style = MaterialTheme.typography.labelMedium,
                    color = QB.InkSoft,
                )
            }
            Spacer(Modifier.height(Sp.m))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .stickerShadow(radius = 20.dp)
                    .background(QB.Paper, RoundedCornerShape(20.dp))
                    .border(2.dp, QB.Ink, RoundedCornerShape(20.dp)),
            ) {
                WelcomeFireworks(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(20.dp)),
                    celebrate = celebrate.value,
                    reduceMotion = reduceMotion,
                )
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    QBTag("HELLO, QUIET LISTENER", QB.Mustard)
                    Spacer(Modifier.height(Sp.s))
                    Text(
                        "Welcome in.",
                        style = MaterialTheme.typography.displaySmall,
                        color = QB.Ink,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(Sp.m))

            Text(
                "Hi, I'm Leo. BeatVeil keeps ads quiet on your phone. No tracking, no accounts, and no data leaves your device.",
                style = MaterialTheme.typography.bodyLarge,
                color = QB.Ink,
            )
            Spacer(Modifier.height(Sp.s))
            Text(
                "Before you start, join the Leo Labs Telegram channel for release notes, fixes, and new builds.",
                style = MaterialTheme.typography.bodyLarge,
                color = QB.Ink,
            )
            Spacer(Modifier.height(Sp.m))

            QBCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(Sp.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Leo Labs on Telegram",
                            style = MaterialTheme.typography.titleMedium,
                            color = QB.Ink,
                        )
                        Spacer(Modifier.height(Sp.xs))
                        Text(
                            "t.me/LeoLabscom",
                            style = MaterialTheme.typography.labelMedium,
                            color = QB.Cobalt,
                        )
                    }
                    QBTag(
                        text = if (joinOpened) "THANK YOU" else "CHANNEL",
                        fill = if (joinOpened) QB.Mustard else QB.PaperDeep,
                    )
                }
            }
            Spacer(Modifier.height(Sp.m))

            QBButton(
                text = if (joinOpened) "Open Telegram again" else "Join @LeoLabscom on Telegram",
                onClick = {
                    if (openLink(context, TELEGRAM_CHANNEL_URL)) joinOpened = true
                },
                modifier = Modifier.fillMaxWidth().testTag("welcome_join_button"),
                fill = joinFill,
                content = joinContent,
            )
            Spacer(Modifier.height(Sp.m))
            QBButton(
                text = "I've joined - continue",
                onClick = onContinue,
                enabled = joinOpened,
                modifier = Modifier.fillMaxWidth().testTag("welcome_continue_button"),
                fill = QB.Vermilion,
                content = QB.Paper,
            )
            Spacer(Modifier.height(Sp.s))
            Crossfade(
                targetState = joinOpened,
                animationSpec = tween(320),
                label = "welcomeHelper",
            ) { opened ->
                Text(
                    if (opened) {
                        "You're all set. Tap continue to open BeatVeil."
                    } else {
                        "Join in Telegram, then come back and confirm you've joined."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (opened) QB.Cobalt else QB.InkSoft,
                )
            }
            Spacer(Modifier.height(Sp.m))
            QBRule()
            Spacer(Modifier.height(Sp.s))
            Text(
                "No internet permission. The Telegram link opens outside BeatVeil.",
                style = MaterialTheme.typography.bodyMedium,
                color = QB.InkSoft,
            )
            Spacer(Modifier.height(Sp.m))
        }
    }
}

@Composable
private fun WelcomeFireworks(
    modifier: Modifier = Modifier,
    celebrate: Float,
    reduceMotion: Boolean,
) {
    val infinite = rememberInfiniteTransition(label = "welcomeFireworks")
    val progress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "welcomeFireworksProgress",
    )
    val t = if (reduceMotion) 0f else progress
    Canvas(modifier) {
        val colors = listOf(QB.Cobalt, QB.Vermilion, QB.Mustard, QB.Ink)
        drawConfetti(if (reduceMotion) 0.18f else t)
        val w = size.width
        val h = size.height
        val bursts = listOf(
            Triple(Offset(w * 0.18f, h * 0.62f), h * 0.30f, 0f),
            Triple(Offset(w * 0.82f, h * 0.34f), h * 0.28f, 0.36f),
            Triple(Offset(w * 0.50f, h * 0.46f), h * 0.42f, 0.68f),
        )
        for ((index, burst) in bursts.withIndex()) {
            val (center, radius, phase) = burst
            val cycle = if (reduceMotion) 0.24f + index * 0.07f else (t + phase) % 1f
            drawBurst(cycle, center, radius, colors, seed = index * 3 + 1)
        }
        if (celebrate > 0.001f) {
            drawBurst(
                cycle = (celebrate * 0.62f).coerceAtMost(0.62f),
                center = Offset(w * 0.5f, h * 0.45f),
                maxRadius = h * 0.48f,
                colors = colors,
                seed = 9,
            )
        }
    }
}

private fun DrawScope.drawBurst(
    cycle: Float,
    center: Offset,
    maxRadius: Float,
    colors: List<Color>,
    seed: Int,
) {
    if (cycle < 0f || cycle > 0.62f) return
    val p = (cycle / 0.62f).coerceIn(0f, 1f)
    val eased = 1f - (1f - p) * (1f - p) * (1f - p)
    val radius = maxRadius * (0.12f + 0.88f * eased)
    val alpha = (1f - p * 0.92f).coerceIn(0f, 1f)
    val gravity = p * p * 16.dp.toPx()
    val count = 16
    val dotRadius = 3.dp.toPx() * (1f - 0.4f * p)
    for (i in 0 until count) {
        val angle = (i * 360f / count + seed * 17f) * PI.toFloat() / 180f
        val jitter = 0.72f + ((i * 13 + seed * 7) % 29) / 100f
        val distance = radius * jitter
        val dx = cos(angle) * distance
        val dy = sin(angle) * distance + gravity
        val end = Offset(center.x + dx, center.y + dy)
        val trail = Offset(
            center.x + dx * 0.68f,
            center.y + dy * 0.68f + gravity * 0.25f,
        )
        val color = colors[(i + seed) % colors.size]
        drawLine(
            color = color.copy(alpha = alpha * 0.55f),
            start = trail,
            end = end,
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = color.copy(alpha = alpha),
            radius = dotRadius,
            center = end,
        )
    }
    if (p < 0.5f) {
        drawCircle(
            color = QB.Mustard.copy(alpha = (1f - p * 2f).coerceIn(0f, 1f) * 0.9f),
            radius = 4.dp.toPx() * (1f - p),
            center = center,
        )
    }
}

private fun DrawScope.drawConfetti(progress: Float) {
    val colors = listOf(QB.Cobalt, QB.Vermilion, QB.Mustard, QB.Ink)
    for (i in 0 until 18) {
        val x = size.width * ((i * 0.173f + 0.09f) % 1f)
        val cycle = (progress + i * 0.137f) % 1f
        val y = size.height * (0.08f + cycle * 0.84f)
        val color = colors[i % colors.size]
        val alpha = (0.22f + 0.36f * sin(cycle * PI.toFloat())).coerceIn(0f, 1f)
        val angle = cycle * 300f + i * 23f
        rotate(degrees = angle, pivot = Offset(x, y)) {
            drawRoundRect(
                color = color.copy(alpha = alpha),
                topLeft = Offset(x - 3.dp.toPx(), y - 1.2.dp.toPx()),
                size = Size(6.dp.toPx(), 2.4.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
    }
}

private fun openLink(context: Context, url: String): Boolean = try {
    context.startActivity(Permissions.linkIntent(url))
    true
} catch (_: Exception) {
    Toast.makeText(
        context,
        "This phone can't open Telegram. Visit t.me/LeoLabscom in a browser.",
        Toast.LENGTH_LONG,
    ).show()
    false
}
