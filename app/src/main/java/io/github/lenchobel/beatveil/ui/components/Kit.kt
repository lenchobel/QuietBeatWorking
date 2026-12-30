package io.github.lenchobel.beatveil.ui.components

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.Sp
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
    val shiftState = animateDpAsState(if (pressed && enabled) 4.dp else 0.dp, tween(80), label = "press")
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
            .graphicsLayer {
                val px = shiftState.value.toPx()
                translationX = px
                translationY = px
            }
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

/** The hard ink shadow used by sticker buttons and cards. */
fun Modifier.stickerShadow(radius: Dp = 16.dp, offset: Dp = 5.dp): Modifier = drawBehind {
    drawRoundRect(
        color = QB.Ink,
        topLeft = Offset(offset.toPx(), offset.toPx()),
        size = size,
        cornerRadius = CornerRadius(radius.toPx()),
    )
}

/** A print "sticker" card: paper fill, thick ink outline and the same hard shadow as buttons. */
@Composable
fun QBCard(
    modifier: Modifier = Modifier,
    fill: Color = QB.Paper,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(Sp.m),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .stickerShadow()
            .background(fill, shape)
            .border(2.dp, QB.Ink, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** One shared page title block: serif title, soft subtitle and a dashed rule. */
@Composable
fun QBScreenHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = QB.Ink)
        if (subtitle != null) {
            Spacer(Modifier.height(Sp.xs))
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = QB.InkSoft)
        }
        Spacer(Modifier.height(Sp.m))
        QBRule()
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
    Spacer(
        modifier
            .fillMaxWidth()
            .height(2.dp)
            .drawWithCache {
                val stroke = 1.5.dp.toPx()
                val effect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))
                onDrawBehind {
                    drawLine(
                        color = color,
                        start = Offset(0f, 1f),
                        end = Offset(size.width, 1f),
                        strokeWidth = stroke,
                        pathEffect = effect,
                    )
                }
            },
    )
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

private val grainTile: ImageBitmap by lazy {
    val size = 256
    val bitmap = createBitmap(size, size)
    val canvas = AndroidCanvas(bitmap)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { style = AndroidPaint.Style.FILL }
    val random = Random(7)
    val darkCount = (size * size) / 1200
    paint.color = 0x12000000
    repeat(darkCount) {
        canvas.drawCircle(random.nextFloat() * size, random.nextFloat() * size, 1f, paint)
    }
    paint.color = 0x1AFFFFFF
    repeat(darkCount / 2) {
        canvas.drawCircle(random.nextFloat() * size, random.nextFloat() * size, 1f, paint)
    }
    bitmap.asImageBitmap()
}

private val grainBrush: ShaderBrush by lazy {
    ShaderBrush(ImageShader(grainTile, TileMode.Repeated, TileMode.Repeated))
}

/** Fine paper grain: tiny specks rasterized once into a repeatable tile texture. */
fun Modifier.paperGrain(): Modifier = drawBehind {
    drawRect(brush = grainBrush)
}

/**
 * Shared chrome for full-screen overlays (Setup, Guide, About): a pinned Back button,
 * an optional title block, and a body that scrolls below it.
 */
@Composable
fun QBOverlayScaffold(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    background: Color = QB.Paper,
    content: @Composable (PaddingValues) -> Unit,
) {
    Box(modifier.fillMaxSize().background(background).paperGrain()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.padding(horizontal = Sp.l)) {
                Spacer(Modifier.height(Sp.m))
                Row(Modifier.fillMaxWidth()) {
                    QBButton("Back", onClick = onClose, fill = QB.Paper, content = QB.Ink)
                }
                if (title != null) {
                    Spacer(Modifier.height(Sp.l))
                    Text(title, style = MaterialTheme.typography.displaySmall, color = QB.Ink)
                    if (subtitle != null) {
                        Spacer(Modifier.height(Sp.s))
                        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = QB.InkSoft)
                    }
                }
                Spacer(Modifier.height(Sp.l))
            }
            content(PaddingValues(start = Sp.l, end = Sp.l + 4.dp, bottom = Sp.xxl))
        }
    }
}

/** A soft mustard note used for short, important messages. */
@Composable
fun QBCallout(
    text: String,
    modifier: Modifier = Modifier,
    fill: Color = QB.Mustard,
    content: Color = QB.Ink,
) {
    val shape = RoundedCornerShape(12.dp)
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = content,
        modifier = modifier
            .fillMaxWidth()
            .background(fill.copy(alpha = 0.35f), shape)
            .border(1.5.dp, QB.Ink.copy(alpha = 0.5f), shape)
            .padding(Sp.m),
    )
}

/** A full-width row that opens a page or a guide topic. Same look as the About row in Settings. */
@Composable
fun QBLinkRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = Sp.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Sp.m)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = QB.Ink)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
            }
        }
        Text("\u2192", style = MaterialTheme.typography.titleLarge, color = QB.Ink)
    }
}

/** The one shared switch row: label, short hint, and switch. */
@Composable
fun QBSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().padding(vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Sp.m)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = QB.Ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = QB.InkSoft)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = qbSwitchColors())
    }
}
