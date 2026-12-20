package com.termux.x11.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Primitive AMOLED & Neon Cyan tokens mirroring ModernTermuxTheme
val X11OledBlack = Color(0xFF000000)
val X11SurfaceLowest = Color(0xFF05070A)
val X11SurfaceLow = Color(0xFF0B1016)
val X11SurfaceDefault = Color(0xFF111821)
val X11SurfaceHigh = Color(0xFF17212D)
val X11SurfaceHighest = Color(0xFF1E2A38)

val X11NeonCyan = Color(0xFF00E5FF)
val X11NeonCyanDeep = Color(0xFF001F26)
val X11NeonCyanContainer = Color(0xFF003844)
val X11NeonCyanSoft = Color(0xFFA2F2FF)

val X11TealSecondary = Color(0xFF5EEAD4)
val X11TealSecondaryDeep = Color(0xFF042F2E)
val X11TealSecondaryContainer = Color(0xFF0F3D3C)
val X11TealSecondarySoft = Color(0xFFCCFBF1)

val X11CobaltTertiary = Color(0xFF7C9EFF)
val X11CobaltTertiaryDeep = Color(0xFF0C1D4A)
val X11CobaltTertiaryContainer = Color(0xFF1A2F66)
val X11CobaltTertiarySoft = Color(0xFFDCE6FF)

val X11TextPrimary = Color(0xFFF1F5F9)
val X11TextSecondary = Color(0xFF94A3B8)
val X11OutlineSubtle = Color(0xFF334155)
val X11OutlineHairline = Color(0xFF1E293B)

val X11SemanticError = Color(0xFFFF6B6B)
val X11SemanticOnError = Color(0xFF3B0909)
val X11SemanticErrorContainer = Color(0xFF5C1414)
val X11SemanticOnErrorContainer = Color(0xFFFFDAD6)

val X11SemanticWarning = Color(0xFFFFB74D)
val X11SemanticOnWarning = Color(0xFF331C00)
val X11SemanticWarningContainer = Color(0xFF472A00)

val X11DarkColorScheme = darkColorScheme(
    primary = X11NeonCyan,
    onPrimary = X11NeonCyanDeep,
    primaryContainer = X11NeonCyanContainer,
    onPrimaryContainer = X11NeonCyanSoft,
    secondary = X11TealSecondary,
    onSecondary = X11TealSecondaryDeep,
    secondaryContainer = X11TealSecondaryContainer,
    onSecondaryContainer = X11TealSecondarySoft,
    tertiary = X11CobaltTertiary,
    onTertiary = X11CobaltTertiaryDeep,
    tertiaryContainer = X11CobaltTertiaryContainer,
    onTertiaryContainer = X11CobaltTertiarySoft,
    background = X11OledBlack,
    onBackground = X11TextPrimary,
    surface = X11OledBlack,
    onSurface = X11TextPrimary,
    surfaceVariant = X11SurfaceHigh,
    onSurfaceVariant = X11TextSecondary,
    surfaceContainerLowest = X11SurfaceLowest,
    surfaceContainerLow = X11SurfaceLow,
    surfaceContainer = X11SurfaceDefault,
    surfaceContainerHigh = X11SurfaceHigh,
    surfaceContainerHighest = X11SurfaceHighest,
    outline = X11OutlineSubtle,
    outlineVariant = X11OutlineHairline,
    error = X11SemanticError,
    onError = X11SemanticOnError,
    errorContainer = X11SemanticErrorContainer,
    onErrorContainer = X11SemanticOnErrorContainer,
)

@Immutable
data class X11ExtendedColors(
    val warning: Color = X11SemanticWarning,
    val onWarning: Color = X11SemanticOnWarning,
    val warningContainer: Color = X11SemanticWarningContainer,
    val cyanGlow: Color = X11NeonCyan.copy(alpha = 0.14f),
    val sectionBadgeContainer: Color = X11SurfaceHigh,
    val sectionBadgeContent: Color = X11NeonCyanSoft,
)

val LocalX11ExtendedColors = staticCompositionLocalOf { X11ExtendedColors() }
