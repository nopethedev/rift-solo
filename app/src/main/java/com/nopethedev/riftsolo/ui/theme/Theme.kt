package com.nopethedev.riftsolo.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nopethedev.riftsolo.core.theme.Themes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Rift's palette (src/app/globals.css): near-black background, violet accent. The accent and background follow the
 * theme picked in Settings → Appearance ([use]); reading them in a composable or draw block redraws it on a change.
 */
object Rift {
    private var accent by mutableStateOf(Themes.accents[0])
    private var bgPreset by mutableStateOf(Themes.backgrounds[0])

    fun use(accentId: String, backgroundId: String) {
        if (accent.id != accentId) accent = Themes.accent(accentId)
        if (bgPreset.id != backgroundId) bgPreset = Themes.background(backgroundId)
    }

    val Bg get() = Color(bgPreset.bg)
    val Surface get() = Color(bgPreset.surface)
    val Surface2 get() = Color(bgPreset.surface2)
    val Line get() = Color(bgPreset.line)
    val Accent get() = Color(accent.accent)
    val AccentDark get() = Color(accent.dark)
    val AccentLight get() = Color(accent.light)
    val AccentPale get() = Color(accent.pale)
    /** Deep accent tint behind the profile header and the now playing screen. */
    val Deep get() = Color(accent.deep)
    /** A softer tint for the home screen's header glow. */
    val Glow get() = lerp(Color(accent.deep), Bg, 0.45f)
    val Muted = Color(0xFF9A9AB2)
    val Text = Color(0xFFF3F3FA)
    val Success = Color(0xFF34D399)
    val Danger = Color(0xFFF87171)
}

private fun scheme() = darkColorScheme(
    primary = Rift.Accent,
    onPrimary = Color.White,
    primaryContainer = Rift.AccentDark,
    onPrimaryContainer = Color.White,
    secondary = Rift.AccentLight,
    onSecondary = lerp(Rift.Deep, Color.Black, 0.6f),
    secondaryContainer = lerp(Rift.Deep, Rift.Bg, 0.5f),
    onSecondaryContainer = Rift.AccentPale,
    tertiary = Rift.AccentPale,
    background = Rift.Bg,
    onBackground = Rift.Text,
    surface = Rift.Bg,
    onSurface = Rift.Text,
    surfaceVariant = Rift.Surface2,
    onSurfaceVariant = Rift.Muted,
    surfaceContainerLowest = lerp(Rift.Bg, Color.Black, 0.4f),
    surfaceContainerLow = lerp(Rift.Bg, Rift.Surface, 0.5f),
    surfaceContainer = Rift.Surface,
    surfaceContainerHigh = Rift.Surface2,
    surfaceContainerHighest = lerp(Rift.Surface2, Rift.Line, 0.6f),
    outline = Rift.Line,
    outlineVariant = lerp(Rift.Surface, Rift.Line, 0.4f),
    error = Rift.Danger,
)

private val base = Typography()
private val type = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Bold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    bodyMedium = base.bodyMedium,
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun RiftSoloTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme(), typography = type) {
    // Screens draw on Rift.Bg without a Surface, so set the default text / icon colour here.
    CompositionLocalProvider(LocalContentColor provides Rift.Text, content = content)
}
