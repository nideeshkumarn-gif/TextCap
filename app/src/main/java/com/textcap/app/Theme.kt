package com.textcap.app

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Light / dark choice made inside the app (independent of the phone's setting). */
enum class ThemeMode(val label: String) { System("Auto"), Light("Light"), Dark("Dark") }

/** Colour themes. "Wallpaper" follows the phone's wallpaper colours on Android 12+. */
enum class AppPalette(val label: String, val seed: Color) {
    Wallpaper("Wallpaper", Color(0xFF6750A4)),
    Ink("Ink blue", Color(0xFF2B5BD7)),
    Teal("Teal", Color(0xFF00897B)),
    Plum("Plum", Color(0xFF8E3A8C)),
    Forest("Forest", Color(0xFF2E7D32)),
    Sunset("Sunset", Color(0xFFD9541E)),
    Graphite("Graphite", Color(0xFF4E5D6C)),
}

/** Current appearance; changing it re-colours the whole app immediately. */
object ThemeState {
    var mode by mutableStateOf(ThemeMode.System)
    var palette by mutableStateOf(AppPalette.Wallpaper)
}

private fun lightFrom(seed: Color): ColorScheme {
    fun tint(f: Float) = lerp(Color(0xFFFDFDFF), seed, f)
    return lightColorScheme(
        primary = seed,
        onPrimary = Color.White,
        primaryContainer = lerp(Color.White, seed, 0.20f),
        onPrimaryContainer = lerp(Color.Black, seed, 0.55f),
        secondary = lerp(Color(0xFF5A5F6E), seed, 0.35f),
        onSecondary = Color.White,
        secondaryContainer = lerp(Color.White, seed, 0.13f),
        onSecondaryContainer = lerp(Color.Black, seed, 0.45f),
        tertiary = lerp(seed, Color(0xFF7D5260), 0.5f),
        background = tint(0.03f),
        onBackground = Color(0xFF1B1C20),
        surface = tint(0.03f),
        onSurface = Color(0xFF1B1C20),
        surfaceVariant = tint(0.12f),
        onSurfaceVariant = Color(0xFF45474F),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = tint(0.05f),
        surfaceContainer = tint(0.08f),
        surfaceContainerHigh = tint(0.11f),
        surfaceContainerHighest = tint(0.14f),
        outline = Color(0xFF767884),
        outlineVariant = tint(0.22f),
    )
}

private fun darkFrom(seed: Color): ColorScheme {
    val base = Color(0xFF111318)
    fun tint(f: Float) = lerp(base, seed, f)
    return darkColorScheme(
        primary = lerp(seed, Color.White, 0.45f),
        onPrimary = lerp(Color.Black, seed, 0.55f),
        primaryContainer = lerp(base, seed, 0.50f),
        onPrimaryContainer = lerp(seed, Color.White, 0.82f),
        secondary = lerp(seed, Color.White, 0.6f),
        onSecondary = lerp(Color.Black, seed, 0.4f),
        secondaryContainer = tint(0.28f),
        onSecondaryContainer = lerp(seed, Color.White, 0.78f),
        tertiary = lerp(lerp(seed, Color(0xFFEFB8C8), 0.5f), Color.White, 0.2f),
        background = tint(0.04f),
        onBackground = Color(0xFFE3E2E8),
        surface = tint(0.04f),
        onSurface = Color(0xFFE3E2E8),
        surfaceVariant = tint(0.16f),
        onSurfaceVariant = Color(0xFFC5C6D0),
        surfaceContainerLowest = tint(0.08f),
        surfaceContainerLow = tint(0.08f),
        surfaceContainer = tint(0.11f),
        surfaceContainerHigh = tint(0.15f),
        surfaceContainerHighest = tint(0.19f),
        outline = Color(0xFF8F909A),
        outlineVariant = tint(0.30f),
    )
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semi_bold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_bold_italic, FontWeight.Bold, FontStyle.Italic),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun TextCapTheme(content: @Composable () -> Unit) {
    val dark = when (ThemeState.mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val context = LocalContext.current
    val palette = ThemeState.palette
    val scheme = when {
        // Android 12+: follow the phone's wallpaper colours (Material You)
        palette == AppPalette.Wallpaper && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> {
            val seed = if (palette == AppPalette.Wallpaper) AppPalette.Ink.seed else palette.seed
            if (dark) darkFrom(seed) else lightFrom(seed)
        }
    }
    // Status / navigation bar icons: light icons on dark theme, dark icons on light theme
    val activity = context as? ComponentActivity
    LaunchedEffect(dark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
        )
    }
    val d = Typography()
    val base = Typography(
        displayLarge = d.displayLarge.copy(fontFamily = Inter),
        displayMedium = d.displayMedium.copy(fontFamily = Inter),
        displaySmall = d.displaySmall.copy(fontFamily = Inter),
        headlineLarge = d.headlineLarge.copy(fontFamily = Inter),
        headlineMedium = d.headlineMedium.copy(fontFamily = Inter),
        headlineSmall = d.headlineSmall.copy(fontFamily = Inter),
        titleLarge = d.titleLarge.copy(fontFamily = Inter),
        titleMedium = d.titleMedium.copy(fontFamily = Inter),
        titleSmall = d.titleSmall.copy(fontFamily = Inter),
        bodyLarge = d.bodyLarge.copy(fontFamily = Inter),
        bodyMedium = d.bodyMedium.copy(fontFamily = Inter),
        bodySmall = d.bodySmall.copy(fontFamily = Inter),
        labelLarge = d.labelLarge.copy(fontFamily = Inter),
        labelMedium = d.labelMedium.copy(fontFamily = Inter),
        labelSmall = d.labelSmall.copy(fontFamily = Inter),
    )
    val typography = base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(lineHeight = 20.sp, letterSpacing = 0.sp),
    )
    MaterialTheme(colorScheme = scheme, shapes = AppShapes, typography = typography, content = content)
}
