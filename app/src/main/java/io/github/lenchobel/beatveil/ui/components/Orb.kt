package io.github.lenchobel.beatveil.ui.components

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
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import io.github.lenchobel.beatveil.ui.theme.QB
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class OrbMode { Setup, Paused, Listening, Music, Muted }

private const val BAR_COUNT = 56
private const val TWO_PI = (2.0 * PI).toFloat()
private val BAR_DX = FloatArray(BAR_COUNT) { i -> cos(TWO_PI * i / BAR_COUNT - TWO_PI / 4f) }
private val BAR_DY = FloatArray(BAR_COUNT) { i -> sin(TWO_PI * i / BAR_COUNT - TWO_PI / 4f) }
private val BAR_P1 = FloatArray(BAR_COUNT) { i -> i * 3f / BAR_COUNT }
private val BAR_P2 = FloatArray(BAR_COUNT) { i -> -i * 5f / BAR_COUNT }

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
    val backdropTarget = when (mode) {
        OrbMode.Muted -> QB.Cobalt
        OrbMode.Paused -> QB.PaperDeep
        OrbMode.Setup -> QB.Mustard
        else -> QB.Paper
    }

    // Keep animated values as State<T> and read them only inside Canvas so frame ticks never recompose Orb.
    val barColor = animateColorAsState(barTarget, tween(700), label = "bars")
    val discA = animateColorAsState(discATarget, tween(700), label = "discA")
    val discB = animateColorAsState(discBTarget, tween(700), label = "discB")
    val backdrop = animateColorAsState(backdropTarget, tween(900), label = "backdrop")
    val amp = animateFloatAsState(ampTarget, tween(900, easing = FastOutSlowInEasing), label = "amp")
    val coreScale = animateFloatAsState(
        if (mode == OrbMode.Muted) 0.72f else 1f,
        spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "core",
    )
    val dotScale = animateFloatAsState(
        if (mode == OrbMode.Muted) 0.30f else 0.82f,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "dot",
    )
    val ripple = animateFloatAsState(if (mode == OrbMode.Muted) 1f else 0f, tween(600), label = "ripple")

    val waveActive = !reduceMotion && (mode == OrbMode.Listening || mode == OrbMode.Music)
    val rippleActive = !reduceMotion && mode == OrbMode.Muted
    val wavePhase = rememberLoopPhase(active = waveActive, durationMs = 6000, restValue = 0f, label = "wave")
    val ripplePhase = rememberLoopPhase(active = rippleActive, durationMs = 3200, restValue = 0.3f, label = "ripples")
    val useOverprint = mode != OrbMode.Muted
    val discAPath = remember { Path() }

    Canvas(modifier.aspectRatio(1f)) {
        val radius = size.minDimension / 2f
        val c = center
        val phase = wavePhase.value
        val curAmp = amp.value
        val curBarColor = barColor.value
        val curDiscA = discA.value
        val curDiscB = discB.value
        val curBackdrop = backdrop.value
        val curCoreScale = coreScale.value
        val curDotScale = dotScale.value
        val curRipple = ripple.value
        val curRipplePhase = ripplePhase.value

        // Ring of sound bars.
        val inner = radius * 0.70f
        val barStroke = radius * 0.03f
        for (i in 0 until BAR_COUNT) {
            val w1 = 0.5f + 0.5f * sin(TWO_PI * (phase + BAR_P1[i]))
            val w2 = 0.5f + 0.5f * sin(TWO_PI * (phase * 2f + BAR_P2[i]))
            val length = radius * (0.03f + 0.19f * curAmp * (0.6f * w1 + 0.4f * w2))
            val dx = BAR_DX[i]
            val dy = BAR_DY[i]
            drawLine(
                color = curBarColor,
                start = Offset(c.x + dx * inner, c.y + dy * inner),
                end = Offset(c.x + dx * (inner + length), c.y + dy * (inner + length)),
                strokeWidth = barStroke,
                cap = StrokeCap.Round,
            )
        }

        // Rings of sound being absorbed, only while muted.
        if (curRipple > 0.01f) {
            val stroke = Stroke(width = radius * 0.012f)
            for (k in 0..1) {
                val p = (curRipplePhase + k * 0.5f) % 1f
                drawCircle(
                    color = QB.Paper.copy(alpha = 0.45f * (1f - p) * curRipple),
                    radius = radius * (0.98f - 0.40f * p),
                    center = c,
                    style = stroke,
                )
            }
        }

        // Two discs of ink, a little out of register. Overlap color is blended in code to avoid offscreen saveLayers.
        val breathe = 1f + 0.02f * sin(TWO_PI * phase)
        val coreRadius = radius * 0.52f * curCoreScale * breathe
        val dotRadius = coreRadius * curDotScale
        val centerA = Offset(c.x - radius * 0.035f, c.y + radius * 0.025f)
        val centerB = Offset(c.x + radius * 0.05f * curCoreScale, c.y - radius * 0.035f * curCoreScale)

        if (useOverprint) {
            val printedA = overprintMultiply(curDiscA, curBackdrop)
            val printedB = overprintMultiply(curDiscB, curBackdrop)
            val overlap = overprintMultiply(curDiscB, printedA)
            drawCircle(color = printedA, radius = coreRadius, center = centerA)
            drawCircle(color = printedB, radius = dotRadius, center = centerB)
            discAPath.reset()
            discAPath.addOval(
                Rect(
                    left = centerA.x - coreRadius,
                    top = centerA.y - coreRadius,
                    right = centerA.x + coreRadius,
                    bottom = centerA.y + coreRadius,
                ),
            )
            clipPath(discAPath) {
                drawCircle(color = overlap, radius = dotRadius, center = centerB)
            }
        } else {
            drawCircle(color = curDiscA, radius = coreRadius, center = centerA)
            drawCircle(color = curDiscB, radius = dotRadius, center = centerB)
        }

        // A registration mark, because every proper print has one.
        val mark = Offset(size.width - radius * 0.07f, radius * 0.07f)
        val markR = radius * 0.035f
        val markColor = curBarColor.copy(alpha = 0.55f)
        val markStroke = radius * 0.008f
        drawCircle(markColor, markR, mark, style = Stroke(width = markStroke))
        drawLine(markColor, Offset(mark.x - markR * 1.7f, mark.y), Offset(mark.x + markR * 1.7f, mark.y), markStroke)
        drawLine(markColor, Offset(mark.x, mark.y - markR * 1.7f), Offset(mark.x, mark.y + markR * 1.7f), markStroke)
    }
}

@Composable
private fun rememberLoopPhase(active: Boolean, durationMs: Int, restValue: Float, label: String): State<Float> {
    if (!active) return remember(restValue) { mutableFloatStateOf(restValue) }
    val transition = rememberInfiniteTransition(label = "orb_$label")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing)),
        label = label,
    )
}

/** Alpha-aware Porter-Duff multiply in sRGB, matching BlendMode.Multiply without offscreen blending. */
private fun overprintMultiply(src: Color, dst: Color): Color {
    val sa = src.alpha
    val da = dst.alpha
    val outA = sa + da * (1f - sa)
    if (outA <= 0f) return Color.Transparent
    fun channel(s: Float, d: Float): Float =
        ((s * d * sa * da) + (s * sa * (1f - da)) + (d * da * (1f - sa))) / outA
    return Color(channel(src.red, dst.red), channel(src.green, dst.green), channel(src.blue, dst.blue), outA)
}
