package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.model.AppSurfaceStyle
import com.example.model.AppThemeMode
import com.example.model.GlassIntensity

@Immutable
data class ResonysTokens(
    val mode: AppThemeMode,
    val surfaceStyle: AppSurfaceStyle,
    val glassIntensity: GlassIntensity,
    val isDark: Boolean,
    val isLiquidGlass: Boolean,
    val useAmbientGlow: Boolean,
    val magneticTabEnabled: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val glassSurface: Color,
    val glassCard: Color,
    val glassBorder: Color,
    val glassHairline: Color,
    val miniPlayerBg: Color,
    val navBarBg: Color,
    val floatingPillBg: Color,
    val floatingPillBorderTop: Color,
    val floatingPillBorderBottom: Color,
    val pillHighlightTop: Color,
    val pillHighlightBottom: Color,
    val floatingIndicatorBg: Color,
    val floatingIndicatorBorder: Color,
    val floatingShadowElevation: Dp,
    val heartColor: Color,
    val lyricsActive: Color,
    val lyricsInactive: Color
)

private val LightCleanScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = Color.White,
    background = LightBgBottom,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFE9EEF5)
)

private val DarkGlassScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = Color(0xFF04131E),
    background = DarkBgBottom,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF20273B)
)

private val SpotifyScheme = darkColorScheme(
    primary = SpotifyPrimary,
    onPrimary = SpotifyOnPrimary,
    primaryContainer = SpotifyPrimaryContainer,
    onPrimaryContainer = SpotifyOnPrimaryContainer,
    secondary = Color(0xFFFFFFFF),
    onSecondary = Color(0xFF000000),
    background = SpotifyBgBottom,
    onBackground = SpotifyTextPrimary,
    surface = SpotifySurface,
    onSurface = SpotifyTextPrimary,
    surfaceVariant = SpotifySurfaceVariant,
    onSurfaceVariant = SpotifyTextSecondary,
    outline = SpotifyOutline,
    outlineVariant = Color(0xFF242424)
)

/**
 * Membangun token visual dinamis untuk gaya Flat (solid ringan) atau Liquid Glass
 * (kaca tembus pandang berlapis dengan kilau tepi dan cahaya latar opsional).
 */
private fun buildTokens(
    themeMode: AppThemeMode,
    surfaceStyle: AppSurfaceStyle,
    glassIntensity: GlassIntensity,
    ambientGlowEnabled: Boolean,
    magneticTabEnabled: Boolean
): ResonysTokens {
    val isGlass = surfaceStyle == AppSurfaceStyle.LIQUID_GLASS
    val isFrosted = glassIntensity == GlassIntensity.FROSTED_SOLID
    val useGlow = isGlass && ambientGlowEnabled

    return when (themeMode) {
        AppThemeMode.LIGHT_CLEAN -> {
            val pillAlpha = if (isGlass) (if (isFrosted) 0.64f else 0.44f) else 1f
            val miniAlpha = if (isGlass) (if (isFrosted) 0.70f else 0.54f) else 1f
            ResonysTokens(
                mode = AppThemeMode.LIGHT_CLEAN,
                surfaceStyle = surfaceStyle,
                glassIntensity = glassIntensity,
                isDark = false,
                isLiquidGlass = isGlass,
                useAmbientGlow = false,
                magneticTabEnabled = magneticTabEnabled,
                bgTop = LightBgTop,
                bgBottom = LightBgBottom,
                glowPrimary = Color.Transparent,
                glowSecondary = Color.Transparent,
                glassSurface = Color(0xFFFFFFFF).copy(alpha = pillAlpha),
                glassCard = Color(0xFFFFFFFF),
                glassBorder = if (isFrosted) Color(0xFFD5D7DC) else Color(0x18000000),
                glassHairline = if (isFrosted) Color(0xFFD5D7DC) else Color(0x14000000),
                miniPlayerBg = LightMiniPlayerBg.copy(alpha = miniAlpha),
                navBarBg = Color(0xFFFFFFFF).copy(alpha = pillAlpha),
                floatingPillBg = Color(0xFFFFFFFF).copy(alpha = pillAlpha),
                floatingPillBorderTop = if (isGlass) {
                    Color.White.copy(alpha = if (isFrosted) 0.94f else 0.88f)
                } else {
                    if (isFrosted) Color(0xFFCBCED6) else Color(0xFFDDDFE4)
                },
                floatingPillBorderBottom = if (isGlass) {
                    Color(0xFF000000).copy(alpha = 0.14f)
                } else {
                    if (isFrosted) Color(0xFFCBCED6) else Color(0xFFDDDFE4)
                },
                pillHighlightTop = if (isGlass) Color.White.copy(alpha = 0.36f) else Color.Transparent,
                pillHighlightBottom = if (isGlass) Color.White.copy(alpha = 0.06f) else Color.Transparent,
                floatingIndicatorBg = if (isGlass) {
                    LightMiniPlayerBg.copy(alpha = if (isFrosted) 0.84f else 0.72f)
                } else {
                    LightMiniPlayerBg
                },
                floatingIndicatorBorder = if (isGlass) Color.White.copy(alpha = 0.78f) else Color.Transparent,
                floatingShadowElevation = 0.dp,
                heartColor = HeartActive,
                lyricsActive = LightTextPrimary,
                lyricsInactive = LightTextSecondary.copy(alpha = 0.65f)
            )
        }

        AppThemeMode.DARK_GLASS -> {
            if (isGlass) {
                ResonysTokens(
                    mode = AppThemeMode.DARK_GLASS,
                    surfaceStyle = surfaceStyle,
                    glassIntensity = glassIntensity,
                    isDark = true,
                    isLiquidGlass = true,
                    useAmbientGlow = useGlow,
                    magneticTabEnabled = magneticTabEnabled,
                    bgTop = DarkBgTop,
                    bgBottom = DarkBgBottom,
                    glowPrimary = Color(0x3D7C5CFF),
                    glowSecondary = Color(0x2E38BDF8),
                    glassSurface = Color(0xFF1A2138).copy(alpha = if (isFrosted) 0.68f else 0.48f),
                    glassCard = Color(0xFF171E33).copy(alpha = if (isFrosted) 0.82f else 0.62f),
                    glassBorder = Color(0xFFFFFFFF).copy(alpha = if (isFrosted) 0.24f else 0.18f),
                    glassHairline = Color(0xFFFFFFFF).copy(alpha = if (isFrosted) 0.20f else 0.14f),
                    miniPlayerBg = Color(0xFF19213A).copy(alpha = if (isFrosted) 0.66f else 0.46f),
                    navBarBg = Color(0xFF151C32).copy(alpha = if (isFrosted) 0.62f else 0.42f),
                    floatingPillBg = Color(0xFF171F36).copy(alpha = if (isFrosted) 0.60f else 0.40f),
                    floatingPillBorderTop = Color(0xFFFFFFFF).copy(alpha = 0.44f),
                    floatingPillBorderBottom = Color(0xFFFFFFFF).copy(alpha = 0.12f),
                    pillHighlightTop = Color(0x2CFFFFFF),
                    pillHighlightBottom = Color(0x04FFFFFF),
                    floatingIndicatorBg = DarkPrimary.copy(alpha = if (isFrosted) 0.36f else 0.28f),
                    floatingIndicatorBorder = Color(0xFFFFFFFF).copy(alpha = 0.34f),
                    floatingShadowElevation = 0.dp,
                    heartColor = Color(0xFFFF5A79),
                    lyricsActive = Color(0xFFFFFFFF),
                    lyricsInactive = Color(0x8094A3B8)
                )
            } else {
                ResonysTokens(
                    mode = AppThemeMode.DARK_GLASS,
                    surfaceStyle = surfaceStyle,
                    glassIntensity = glassIntensity,
                    isDark = true,
                    isLiquidGlass = false,
                    useAmbientGlow = false,
                    magneticTabEnabled = magneticTabEnabled,
                    bgTop = DarkBgBottom,
                    bgBottom = DarkBgBottom,
                    glowPrimary = Color.Transparent,
                    glowSecondary = Color.Transparent,
                    glassSurface = Color(0xFF151A2B),
                    glassCard = Color(0xFF161C2E),
                    glassBorder = if (isFrosted) Color(0xFF334155) else Color(0xFF252D45),
                    glassHairline = if (isFrosted) Color(0xFF334155) else Color(0xFF252D45),
                    miniPlayerBg = Color(0xFF171E33),
                    navBarBg = Color(0xFF14192B),
                    floatingPillBg = Color(0xFF14192B),
                    floatingPillBorderTop = if (isFrosted) Color(0xFF384566) else Color(0xFF26304A),
                    floatingPillBorderBottom = if (isFrosted) Color(0xFF384566) else Color(0xFF26304A),
                    pillHighlightTop = Color.Transparent,
                    pillHighlightBottom = Color.Transparent,
                    floatingIndicatorBg = DarkPrimaryContainer,
                    floatingIndicatorBorder = Color.Transparent,
                    floatingShadowElevation = 0.dp,
                    heartColor = Color(0xFFFF5A79),
                    lyricsActive = Color(0xFFFFFFFF),
                    lyricsInactive = Color(0x8094A3B8)
                )
            }
        }

        AppThemeMode.SPOTIFY -> {
            if (isGlass) {
                ResonysTokens(
                    mode = AppThemeMode.SPOTIFY,
                    surfaceStyle = surfaceStyle,
                    glassIntensity = glassIntensity,
                    isDark = true,
                    isLiquidGlass = true,
                    useAmbientGlow = useGlow,
                    magneticTabEnabled = magneticTabEnabled,
                    bgTop = SpotifyBgTop,
                    bgBottom = SpotifyBgBottom,
                    glowPrimary = Color(0x2E1DB954),
                    glowSecondary = Color(0x1E10B981),
                    glassSurface = Color(0xFF222222).copy(alpha = if (isFrosted) 0.68f else 0.48f),
                    glassCard = Color(0xFF1E1E1E).copy(alpha = if (isFrosted) 0.82f else 0.64f),
                    glassBorder = Color(0xFFFFFFFF).copy(alpha = if (isFrosted) 0.22f else 0.16f),
                    glassHairline = Color(0xFFFFFFFF).copy(alpha = if (isFrosted) 0.18f else 0.12f),
                    miniPlayerBg = Color(0xFF222422).copy(alpha = if (isFrosted) 0.66f else 0.46f),
                    navBarBg = Color(0xFF1C1F1D).copy(alpha = if (isFrosted) 0.62f else 0.44f),
                    floatingPillBg = Color(0xFF1C1E1C).copy(alpha = if (isFrosted) 0.60f else 0.42f),
                    floatingPillBorderTop = Color(0xFFFFFFFF).copy(alpha = 0.36f),
                    floatingPillBorderBottom = Color(0xFFFFFFFF).copy(alpha = 0.10f),
                    pillHighlightTop = Color(0x26FFFFFF),
                    pillHighlightBottom = Color(0x04FFFFFF),
                    floatingIndicatorBg = SpotifyPrimary.copy(alpha = if (isFrosted) 0.30f else 0.22f),
                    floatingIndicatorBorder = SpotifyPrimary.copy(alpha = 0.48f),
                    floatingShadowElevation = 0.dp,
                    heartColor = SpotifyHeartActive,
                    lyricsActive = Color(0xFFFFFFFF),
                    lyricsInactive = Color(0x80B3B3B3)
                )
            } else {
                ResonysTokens(
                    mode = AppThemeMode.SPOTIFY,
                    surfaceStyle = surfaceStyle,
                    glassIntensity = glassIntensity,
                    isDark = true,
                    isLiquidGlass = false,
                    useAmbientGlow = false,
                    magneticTabEnabled = magneticTabEnabled,
                    bgTop = SpotifyBgBottom,
                    bgBottom = SpotifyBgBottom,
                    glowPrimary = Color.Transparent,
                    glowSecondary = Color.Transparent,
                    glassSurface = Color(0xFF181818),
                    glassCard = Color(0xFF1B1B1B),
                    glassBorder = if (isFrosted) Color(0xFF383838) else Color(0xFF2B2B2B),
                    glassHairline = if (isFrosted) Color(0xFF383838) else Color(0xFF2B2B2B),
                    miniPlayerBg = Color(0xFF1F1F1F),
                    navBarBg = Color(0xFF181818),
                    floatingPillBg = Color(0xFF181818),
                    floatingPillBorderTop = if (isFrosted) Color(0xFF3B3B3B) else Color(0xFF2C2C2C),
                    floatingPillBorderBottom = if (isFrosted) Color(0xFF3B3B3B) else Color(0xFF2C2C2C),
                    pillHighlightTop = Color.Transparent,
                    pillHighlightBottom = Color.Transparent,
                    floatingIndicatorBg = SpotifyPrimaryContainer,
                    floatingIndicatorBorder = Color.Transparent,
                    floatingShadowElevation = 0.dp,
                    heartColor = SpotifyHeartActive,
                    lyricsActive = Color(0xFFFFFFFF),
                    lyricsInactive = Color(0x80B3B3B3)
                )
            }
        }
    }
}

private val DefaultLightCleanTokens = buildTokens(
    themeMode = AppThemeMode.LIGHT_CLEAN,
    surfaceStyle = AppSurfaceStyle.LIQUID_GLASS,
    glassIntensity = GlassIntensity.SOFT_TRANSLUCENT,
    ambientGlowEnabled = true,
    magneticTabEnabled = true
)

val LocalResonysTokens = staticCompositionLocalOf { DefaultLightCleanTokens }

val ResonysShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ResonysTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT_CLEAN,
    surfaceStyle: AppSurfaceStyle = AppSurfaceStyle.LIQUID_GLASS,
    glassIntensity: GlassIntensity = GlassIntensity.SOFT_TRANSLUCENT,
    ambientGlowEnabled: Boolean = true,
    magneticTabEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.LIGHT_CLEAN -> LightCleanScheme
        AppThemeMode.DARK_GLASS -> DarkGlassScheme
        AppThemeMode.SPOTIFY -> SpotifyScheme
    }
    val tokens = remember(themeMode, surfaceStyle, glassIntensity, ambientGlowEnabled, magneticTabEnabled) {
        buildTokens(
            themeMode = themeMode,
            surfaceStyle = surfaceStyle,
            glassIntensity = glassIntensity,
            ambientGlowEnabled = ambientGlowEnabled,
            magneticTabEnabled = magneticTabEnabled
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !tokens.isDark
                isAppearanceLightNavigationBars = !tokens.isDark
            }
            window.decorView.setBackgroundColor(tokens.bgBottom.toArgb())
        }
    }

    CompositionLocalProvider(LocalResonysTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ResonysTypography,
            shapes = ResonysShapes,
            content = content
        )
    }
}
