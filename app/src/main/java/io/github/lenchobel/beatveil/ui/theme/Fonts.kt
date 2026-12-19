package io.github.lenchobel.beatveil.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.lenchobel.beatveil.R

/**
 * Three typefaces, all under the SIL Open Font License:
 * - Young Serif: warm, chunky headlines and big numbers. Looks like a printed poster.
 * - Atkinson Hyperlegible: body text, made by the Braille Institute to be easy to read.
 * - DM Mono: tiny labels and the log, like stamped tags.
 */
object QBFonts {
    val Display = FontFamily(Font(R.font.young_serif, FontWeight.Normal))
    val Body = FontFamily(
        Font(R.font.atkinson_regular, FontWeight.Normal),
        Font(R.font.atkinson_bold, FontWeight.Bold),
    )
    val Mono = FontFamily(
        Font(R.font.dm_mono_regular, FontWeight.Normal),
        Font(R.font.dm_mono_medium, FontWeight.Medium),
    )
}
