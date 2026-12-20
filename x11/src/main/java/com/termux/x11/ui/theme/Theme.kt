package com.termux.x11.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

object X11Theme {
    val extendedColors: X11ExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalX11ExtendedColors.current
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun X11Theme(
    content: @Composable () -> Unit,
) {
    val extendedColors = X11ExtendedColors()
    CompositionLocalProvider(LocalX11ExtendedColors provides extendedColors) {
        MaterialExpressiveTheme(
            colorScheme = X11DarkColorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = X11Shapes,
            typography = X11Typography,
            content = content,
        )
    }
}
