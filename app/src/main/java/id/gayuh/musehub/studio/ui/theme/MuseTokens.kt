package id.gayuh.musehub.studio.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gayuh.musehub.studio.core.ThemePreference

@Immutable
data class MusePalette(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val well: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val statusGreen: Color,
    val statusGreenSoft: Color,
    val statusAmber: Color,
    val statusAmberSoft: Color,
    val statusRed: Color,
    val statusRedSoft: Color,
    val scrim: Color
)

private val LightPalette = MusePalette(
    isDark = false,
    canvas = Color(0xFFF5F6F8),
    surface = Color(0xFFFFFFFF),
    well = Color(0xFFECEEF2),
    glassSurface = Color(0xE8FFFFFF),
    glassBorder = Color(0x52FFFFFF),
    hairline = Color(0x1F0F172A),
    inkPrimary = Color(0xFF111827),
    inkSecondary = Color(0xFF4B5563),
    inkMuted = Color(0xFF8A94A6),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0x1A0A84FF),
    onAccent = Color(0xFFFFFFFF),
    statusGreen = Color(0xFF16A34A),
    statusGreenSoft = Color(0x1A16A34A),
    statusAmber = Color(0xFFD97706),
    statusAmberSoft = Color(0x1AD97706),
    statusRed = Color(0xFFDC2626),
    statusRedSoft = Color(0x1ADC2626),
    scrim = Color(0x66000000)
)

private val DarkPalette = MusePalette(
    isDark = true,
    canvas = Color(0xFF0B0E14),
    surface = Color(0xFF151922),
    well = Color(0xFF1E2430),
    glassSurface = Color(0xE0171C26),
    glassBorder = Color(0x2EFFFFFF),
    hairline = Color(0x24E2E8F0),
    inkPrimary = Color(0xFFF3F4F6),
    inkSecondary = Color(0xFFA6B0C2),
    inkMuted = Color(0xFF6B768A),
    accent = Color(0xFF3B9BFF),
    accentSoft = Color(0x263B9BFF),
    onAccent = Color(0xFFFFFFFF),
    statusGreen = Color(0xFF30D158),
    statusGreenSoft = Color(0x2230D158),
    statusAmber = Color(0xFFFF9F0A),
    statusAmberSoft = Color(0x22FF9F0A),
    statusRed = Color(0xFFFF453A),
    statusRedSoft = Color(0x22FF453A),
    scrim = Color(0x99000000)
)

val LocalMusePalette = staticCompositionLocalOf { LightPalette }

object MuseType {
    val Display = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
    val Title = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val Body = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp, fontFeatureSettings = "tnum")
    val Label = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val Meta = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
    val MonoMeta = TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
}

fun Modifier.calmCardSurface(
    palette: MusePalette,
    shape: Shape = RoundedCornerShape(20.dp)
): Modifier = this
    .clip(shape)
    .background(palette.surface)
    .border(0.75.dp, palette.hairline, shape)

fun Modifier.floatingOpticalGlass(
    palette: MusePalette,
    shape: Shape = RoundedCornerShape(24.dp)
): Modifier = this
    .shadow(elevation = 10.dp, shape = shape, clip = false)
    .clip(shape)
    .background(palette.glassSurface)
    .border(0.75.dp, palette.glassBorder, shape)

@Composable
fun MuseHubTheme(
    themePreference: ThemePreference,
    content: @Composable () -> Unit
) {
    val isDark = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (isDark) DarkPalette else LightPalette
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            background = palette.canvas,
            surface = palette.surface,
            onPrimary = palette.onAccent,
            onBackground = palette.inkPrimary,
            onSurface = palette.inkPrimary
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            background = palette.canvas,
            surface = palette.surface,
            onPrimary = palette.onAccent,
            onBackground = palette.inkPrimary,
            onSurface = palette.inkPrimary
        )
    }
    CompositionLocalProvider(LocalMusePalette provides palette) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}
