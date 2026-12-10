package com.memorandum.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.memorandum.app.data.ThemeMode

/** 品牌色 */
private val Brand = Color(0xFF2F7A8C)
private val BrandLight = Color(0xFF8CD3E0)

/**
 * 备忘录额外的配色（Material3 里没有的语义色）。
 *
 * 任务圆点：
 * - [dotOn] 未完成 → 亮着的白点（浅色主题下为纯白，深色背景上同样明亮）；
 * - [dotOff] 已完成 → 熄灭的圆点，与已完成的灰字同色，不抢眼。
 */
data class MemoColorSet(
    val primary: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val primaryContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDone: Color,
    val dotOn: Color,
    val dotOff: Color,
    val divider: Color,
    val error: Color,
    val success: Color,
    val isDark: Boolean
)

val LocalMemoColors = staticCompositionLocalOf {
    MemoColorSet(
        primary = Brand,
        background = Color(0xFFF6F8F9),
        surface = Color.White,
        surfaceVariant = Color(0xFFEDF1F3),
        primaryContainer = Color(0xFFCDEBF1),
        textPrimary = Color(0xFF16212A),
        textSecondary = Color(0xFF5B6670),
        textDone = Color(0xFFA8B1B8),
        dotOn = Color(0xFFFFFFFF),
        dotOff = Color(0xFFA8B1B8),
        divider = Color(0xFFDDE4E8),
        error = Color(0xFFB3261E),
        success = Color(0xFF2E7D5B),
        isDark = false
    )
}

object MemoColors {
    val current: MemoColorSet
        @Composable @ReadOnlyComposable
        get() = LocalMemoColors.current
}

private val LightColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBF1),
    onPrimaryContainer = Color(0xFF06282F),
    secondary = Color(0xFF4C6A72),
    onSecondary = Color.White,
    background = Color(0xFFF6F8F9),
    onBackground = Color(0xFF16212A),
    surface = Color.White,
    onSurface = Color(0xFF16212A),
    surfaceVariant = Color(0xFFEDF1F3),
    onSurfaceVariant = Color(0xFF5B6670),
    outline = Color(0xFFC9D2D8),
    error = Color(0xFFB3261E)
)

private val DarkColors = darkColorScheme(
    primary = BrandLight,
    onPrimary = Color(0xFF00363F),
    primaryContainer = Color(0xFF1E4E58),
    onPrimaryContainer = Color(0xFFCDEBF1),
    secondary = Color(0xFFB4CCD2),
    onSecondary = Color(0xFF1E3238),
    background = Color(0xFF10161B),
    onBackground = Color(0xFFE6EDF1),
    surface = Color(0xFF1A2229),
    onSurface = Color(0xFFE6EDF1),
    surfaceVariant = Color(0xFF252F37),
    onSurfaceVariant = Color(0xFF9FADB7),
    outline = Color(0xFF3B4650),
    error = Color(0xFFFFB4AB)
)

private val LightMemo = MemoColorSet(
    primary = Brand,
    background = Color(0xFFF6F8F9),
    surface = Color.White,
    surfaceVariant = Color(0xFFEDF1F3),
    primaryContainer = Color(0xFFCDEBF1),
    textPrimary = Color(0xFF16212A),
    textSecondary = Color(0xFF5B6670),
    textDone = Color(0xFFA8B1B8),
    dotOn = Color(0xFFFFFFFF),
    dotOff = Color(0xFFA8B1B8),
    divider = Color(0xFFDDE4E8),
    error = Color(0xFFB3261E),
    success = Color(0xFF2E7D5B),
    isDark = false
)

private val DarkMemo = MemoColorSet(
    primary = BrandLight,
    background = Color(0xFF10161B),
    surface = Color(0xFF1A2229),
    surfaceVariant = Color(0xFF252F37),
    primaryContainer = Color(0xFF1E4E58),
    textPrimary = Color(0xFFE6EDF1),
    textSecondary = Color(0xFF9FADB7),
    textDone = Color(0xFF5F6A73),
    dotOn = Color(0xFFE6EDF1),
    dotOff = Color(0xFF5F6A73),
    divider = Color(0xFF2E3941),
    error = Color(0xFFFFB4AB),
    success = Color(0xFF8ED8B4),
    isDark = true
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelMedium = TextStyle(fontSize = 12.sp)
)

@Composable
fun MemorandumTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalMemoColors provides if (dark) DarkMemo else LightMemo) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            content = content
        )
    }
}
