package com.cloudtodo.android.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val Blue = Color(0xFF2564CF)
private val BlueDark = Color(0xFF1B4FB0)
private val BlueLight = Color(0xFFE8F0FE)
private val Star = Color(0xFFFFB900)
private val Danger = Color(0xFFD13438)
private val Green = Color(0xFF107C10)
private val SurfaceGray = Color(0xFFF5F6F8)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = BlueLight,
    onPrimaryContainer = BlueDark,
    secondary = Star,
    onSecondary = Color.White,
    error = Danger,
    onError = Color.White,
    background = SurfaceGray,
    onBackground = Color(0xFF1B1B1B),
    surface = Color.White,
    onSurface = Color(0xFF1B1B1B),
    surfaceVariant = SurfaceGray,
    onSurfaceVariant = Color(0xFF616161),
    outline = Color(0xFFE3E6EA),
    tertiary = Green,
    onTertiary = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4D8DEA),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF22384F),
    onPrimaryContainer = Color(0xFFB3D1F7),
    secondary = Star,
    onSecondary = Color.White,
    error = Color(0xFFF1666B),
    onError = Color.White,
    background = Color(0xFF14181F),
    onBackground = Color(0xFFE8EBF0),
    surface = Color(0xFF1C222D),
    onSurface = Color(0xFFE8EBF0),
    surfaceVariant = Color(0xFF232B38),
    onSurfaceVariant = Color(0xFFA6B0BF),
    outline = Color(0xFF2C3542),
    tertiary = Color(0xFF3FB950),
    onTertiary = Color.White,
)

@Composable
fun CloudTodoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
