package io.github.lenchobel.beatveil.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * BeatVeil looks like a two-ink print on warm paper. Five colors, no gradients.
 * Cobalt is calm (the room goes blue and quiet when an ad is muted), vermilion is loud,
 * sage green is gentle attention. Ink is for everything you read.
 */
object QB {
    val Paper = Color(0xFFF2E9D8)
    val PaperDeep = Color(0xFFE7DBC1)
    val PaperEdge = Color(0xFFD3C4A5)
    val Ink = Color(0xFF1B1714)
    val InkSoft = Color(0xFF5C5147)
    val Vermilion = Color(0xFFE5432A)
    val Cobalt = Color(0xFF2A3FBF)
    val Mustard = Color(0xFF93B89E)
}

/** Spacing on a 4dp grid. Pages have 24dp margins. */
object Sp {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

private val colors = lightColorScheme(
    primary = QB.Vermilion,
    onPrimary = QB.Paper,
    secondary = QB.Cobalt,
    onSecondary = QB.Paper,
    tertiary = QB.Mustard,
    onTertiary = QB.Ink,
    background = QB.Paper,
    onBackground = QB.Ink,
    surface = QB.Paper,
    onSurface = QB.Ink,
    surfaceVariant = QB.PaperDeep,
    onSurfaceVariant = QB.InkSoft,
    outline = QB.Ink,
    outlineVariant = QB.PaperEdge,
    error = QB.Vermilion,
)

private val type = Typography(
    displayLarge = TextStyle(fontFamily = QBFonts.Display, fontSize = 64.sp, lineHeight = 66.sp, letterSpacing = (-1.5).sp),
    displaySmall = TextStyle(fontFamily = QBFonts.Display, fontSize = 46.sp, lineHeight = 50.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = QBFonts.Display, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontFamily = QBFonts.Display, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = QBFonts.Body, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp),
    bodyLarge = TextStyle(fontFamily = QBFonts.Body, fontSize = 17.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = QBFonts.Body, fontSize = 15.sp, lineHeight = 23.sp),
    labelLarge = TextStyle(fontFamily = QBFonts.Body, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontFamily = QBFonts.Mono, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
)

@Composable
fun BeatVeilTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = type, shapes = shapes, content = content)
}
