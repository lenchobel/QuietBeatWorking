package app.quietbeat.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import app.quietbeat.ui.theme.QB
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class OrbMode { Setup, Paused, Listening, Music, Muted }

/**
 * The one memorable thing in the app: a two-ink print of a speaker.
 * Two discs of ink, slightly out of register, with a ring of sound bars around them.
 * Music: the bars dance and the ink turns hot. Ad muted: the page turns cobalt, the bars lie flat,
 * the discs shrink to a single red dot, and rings of sound drift inward and vanish.
 */
@Composable
fun Orb(mode: OrbMode, modifier: Modifier = Modifier, reduceMotion: Boolean = false) {
    val barTarget = when (mode) {
        OrbMode.Muted -> QB.Paper
        OrbMode.Paused -> QB.InkSoft
        else -> QB.Ink
    }
    val discATarget = when (mode) {
        OrbMode.Setup -> QB.Vermilion
        OrbMode.Paused -> QB.InkSoft.copy(alpha = 0.35f)
        OrbMode.Listening -> QB.Cobalt
        OrbMode.Music -> QB.Vermilion
        OrbMode.Muted -> QB.Paper
    }
    val discBTarget = when (mode) {
        OrbMode.Setup -> QB.Cobalt
        OrbMode.Paused -> QB.InkSoft.copy(alpha = 0.25f)
        OrbMode.Listening, OrbMode.Music -> QB.Mustard
        OrbMode.Muted -> QB.Vermilion
    }
    val ampTarget = when (mode) {
        OrbMode.Setup -> 0.10f
        OrbMode.Paused -> 0.05f
        OrbMode.Listening -> 0.28f
        OrbMode.Music -> 1.00f
        OrbMode.Muted -> 0.0f
    }

    val barColor by animateColorAsState(barTarget, tween(700), label = "bars")
    val discA by animateColorAsState(discATarget, tween(700), label = "discA")
    val discB by animateColorAsState(discBTarget, tween(700), label = "discB")
    val amp by animateFloatAsState(ampTarget, tween(900, easing = FastOutSlowInEasing), label = "amp")
    val coreScale by animateFloatAsState(
        if (mode == OrbMode.Muted) 0.72f else 1f,
        spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "core",
    )
    val dotScale by animateFloatAsState(
        if (mode == OrbMode.Muted) 0.30f else 0.82f,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "dot",
    )
    val ripple by animateFloatAsState(if (mode == OrbMode.Muted) 1f else 0f, tween(600), label = "ripple")
    val overprint = if (mode == OrbMode.Muted) BlendMode.SrcOver else BlendMode.Multiply

    val transition = rememberInfiniteTransition(label = "orb")
    val waveAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing)),
        label = "wave",
    )
    val rippleAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing)),
        label = "ripples",
    )
    val phase = if (reduceMotion) 0f else waveAnim
    val ripplePhase = if (reduceMotion) 0.3f else rippleAnim

    Canvas(modifier.aspectRatio(1f)) {
        val radius = size.minDimension / 2f
        val c = center
        val twoPi = (2.0 * PI).toFloat()

        // Ring of sound bars.
        val bars = 56
        val inner = radius * 0.70f
        for (i in 0 until bars) {
            val angle = twoPi * i / bars - twoPi / 4f
            val w1 = 0.5f + 0.5f * sin(twoPi * (phase + i * 3f / bars))
            val w2 = 0.5f + 0.5f * sin(twoPi * (phase * 2f - i * 5f / bars))
            val length = radius * (0.03f + 0.19f * amp * (0.6f * w1 + 0.4f * w2))
            val dx = cos(angle)
            val dy = sin(angle)
            drawLine(
                color = barColor,
                start = Offset(c.x + dx * inner, c.y + dy * inner),
                end = Offset(c.x + dx * (inner + length), c.y + dy * (inner + length)),
                strokeWidth = radius * 0.03f,
                cap = StrokeCap.Round,
            )
        }

        // Rings of sound being absorbed, only while muted.
        if (ripple > 0.01f) {
            for (k in 0..1) {
                val p = (ripplePhase + k * 0.5f) % 1f
                drawCircle(
                    color = QB.Paper.copy(alpha = 0.45f * (1f - p) * ripple),
                    radius = radius * (0.98f - 0.40f * p),
                    center = c,
                    style = Stroke(width = radius * 0.012f),
                )
            }
        }

        // Two discs of ink, a little out of register. Where they overlap, the colors mix like real print.
        val breathe = 1f + 0.02f * sin(twoPi * phase)
        val coreRadius = radius * 0.52f * coreScale * breathe
        drawCircle(
            color = discA,
            radius = coreRadius,
            center = Offset(c.x - radius * 0.035f, c.y + radius * 0.025f),
            blendMode = overprint,
        )
        drawCircle(
            color = discB,
            radius = coreRadius * dotScale,
            center = Offset(c.x + radius * 0.05f * coreScale, c.y - radius * 0.035f * coreScale),
            blendMode = overprint,
        )

        // A registration mark, because every proper print has one.
        val mark = Offset(size.width - radius * 0.07f, radius * 0.07f)
        val markR = radius * 0.035f
        val markColor = barColor.copy(alpha = 0.55f)
        drawCircle(markColor, markR, mark, style = Stroke(width = radius * 0.008f))
        drawLine(markColor, Offset(mark.x - markR * 1.7f, mark.y), Offset(mark.x + markR * 1.7f, mark.y), radius * 0.008f)
        drawLine(markColor, Offset(mark.x, mark.y - markR * 1.7f), Offset(mark.x, mark.y + markR * 1.7f), radius * 0.008f)
    }
}
