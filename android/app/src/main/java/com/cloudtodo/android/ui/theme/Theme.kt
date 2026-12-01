package com.cloudtodo.android.ui.theme

import android.app.Activity
import com.cloudtodo.android.data.prefs.AppearanceMode
import com.cloudtodo.android.ui.theme.scaledTypography
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/* 2026-11-25：色板同步 Web 端设计令牌（backend/.../static/css/styles.css 的 :root），
 * 主色由 #2564CF 降饱和为 #3B6FD4；表面 / 文本 / 线条 / 语义色一一对应，
 * 暗色沿用既有深色套（略作对齐）。新增 tertiary = 成功绿（滑动手势 / 进度条用）。 */
private val Blue = Color(0xFF3B6FD4)
private val BlueDark = Color(0xFF2F5EBF)
private val BlueContainer = Color(0xFFEAF0FC)
private val BlueOnContainer = Color(0xFF244C9E)
private val Star = Color(0xFFF5A623)
private val Danger = Color(0xFFC93B3B)
private val Success = Color(0xFF1E8E4E)
private val BgGray = Color(0xFFF7F8FA)
private val SurfaceVariantGray = Color(0xFFF1F3F6)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = BlueContainer,
    onPrimaryContainer = BlueOnContainer,
    secondary = Star,
    onSecondary = Color.White,
    error = Danger,
    onError = Color.White,
    // 成功色（完成 / 进度 / 滑动手势右滑）
    tertiary = Success,
    onTertiary = Color.White,
    background = BgGray,
    onBackground = Color(0xFF1A1D23),
    surface = Color.White,
    onSurface = Color(0xFF1A1D23),
    surfaceVariant = SurfaceVariantGray,
    onSurfaceVariant = Color(0xFF5C6472),
    outline = Color(0xFFE7E9EE),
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
    tertiary = Color(0xFF3FB950),
    onTertiary = Color.White,
    background = Color(0xFF14181F),
    onBackground = Color(0xFFE8EBF0),
    surface = Color(0xFF1C222D),
    onSurface = Color(0xFFE8EBF0),
    surfaceVariant = Color(0xFF232B38),
    onSurfaceVariant = Color(0xFFA6B0BF),
    outline = Color(0xFF2C3542),
)

@Composable
fun CloudTodoTheme(
    appearance: AppearanceMode = AppearanceMode.SYSTEM,
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (appearance) {
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
        AppearanceMode.SYSTEM -> systemDark
    }
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = scaledTypography(fontScale),
        shapes = CloudTodoShapes,
        content = content,
    )
}
