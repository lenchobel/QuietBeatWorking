package app.quietbeat.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.quietbeat.ui.theme.QB
import kotlin.random.Random

/**
 * A "sticker" button: thick ink outline and a hard offset shadow, like a misprinted label.
 * Pressing it pushes the face down onto the shadow.
 */
@Composable
fun QBButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = QB.Vermilion,
    content: Color = QB.Paper,
    edge: Color = QB.Ink,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift by animateDpAsState(if (pressed && enabled) 4.dp else 0.dp, tween(80), label = "press")
    val edgeColor = if (enabled) edge else edge.copy(alpha = 0.3f)
    Box(
        modifier = modifier
            .drawBehind {
                drawRoundRect(
                    color = edgeColor,
                    topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(14.dp.toPx()),
                )
            }
            .offset(shift, shift)
            .background(if (enabled) fill else fill.copy(alpha = 0.5f), shape)
            .border(2.dp, edgeColor, shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, textAlign = TextAlign.Center)
    }
}

/** A small stamped tag. */
@Composable
fun QBTag(text: String, fill: Color, modifier: Modifier = Modifier, content: Color = QB.Ink) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = modifier
            .background(fill, shape)
            .border(1.5.dp, QB.Ink, shape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** A dashed ink rule, used instead of solid dividers. */
@Composable
fun QBRule(modifier: Modifier = Modifier, color: Color = QB.Ink.copy(alpha = 0.28f)) {
    Canvas(modifier.fillMaxWidth().height(2.dp)) {
        drawLine(
            color = color,
            start = Offset(0f, 1f),
            end = Offset(size.width, 1f),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx())),
        )
    }
}

@Composable
fun qbSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = QB.Paper,
    checkedTrackColor = QB.Cobalt,
    checkedBorderColor = QB.Ink,
    uncheckedThumbColor = QB.Ink,
    uncheckedTrackColor = QB.Paper,
    uncheckedBorderColor = QB.Ink,
)

/** Fine paper grain: thousands of tiny specks, drawn once and cached. */
fun Modifier.paperGrain(): Modifier = drawWithCache {
    val random = Random(7)
    val count = ((size.width * size.height) / 1200f).toInt().coerceIn(300, 2600)
    val dark = List(count) { Offset(random.nextFloat() * size.width, random.nextFloat() * size.height) }
    val light = List(count / 2) { Offset(random.nextFloat() * size.width, random.nextFloat() * size.height) }
    onDrawBehind {
        drawPoints(dark, PointMode.Points, Color(0x12000000), 2f, StrokeCap.Round)
        drawPoints(light, PointMode.Points, Color(0x1AFFFFFF), 2f, StrokeCap.Round)
    }
}
