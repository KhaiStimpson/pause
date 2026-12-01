package app.pause.night.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.pause.night.R

/** Graphite and moonlight. One accent, used only for the main action on each screen. */
object P {
    val ink = Color(0xFF0F1013)
    val raised = Color(0xFF18191D)
    val raised2 = Color(0xFF222328)
    val hair = Color(0xFF2C2D33)
    val text = Color(0xFFECEBE6)
    val dim = Color(0xFF8F8E96)
    val faint = Color(0xFF5D5C64)
    val moon = Color(0xFFC8C2F5)
    val moonInk = Color(0xFF17142E)
    val moonSoft = Color(0xFF3A3758)
    val warn = Color(0xFFE5A07E)
}

@OptIn(ExperimentalTextApi::class)
private fun instrument(weight: Int) = Font(
    R.font.instrument_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Instrument = FontFamily(instrument(400), instrument(500), instrument(600), instrument(700))

object Type {
    val h1 = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(600), fontSize = 32.sp, lineHeight = 35.sp, letterSpacing = (-0.025).em, color = P.text)
    val h2 = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(600), fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.02).em, color = P.text)
    val body = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(400), fontSize = 16.sp, lineHeight = 23.sp, color = P.text)
    val bodyDim = body.copy(color = P.dim)
    val item = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(500), fontSize = 16.sp, lineHeight = 21.sp, color = P.text)
    val small = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(400), fontSize = 13.sp, lineHeight = 18.sp, color = P.dim)
    val label = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(600), fontSize = 12.sp, letterSpacing = 0.08.em, color = P.dim)
    val button = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(600), fontSize = 16.sp)
    val bar = TextStyle(fontFamily = Instrument, fontWeight = FontWeight(500), fontSize = 14.sp, color = P.dim)
}

@Composable
fun PauseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = P.moon,
            onPrimary = P.moonInk,
            background = P.ink,
            surface = P.raised,
            onSurface = P.text,
            onBackground = P.text,
            outline = P.hair,
        ),
        content = content,
    )
}
