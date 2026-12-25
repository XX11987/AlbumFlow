package com.albumflow.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 当前 Compose 主题是否为深色。
 * 因应用内手动切换主题不改变 Android uiMode，插图等资源通过此 Local 判断深浅。
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/**
 * 纸本 · 墨色 · 朱印（浅色：宣纸底 + 墨色主控 + 朱砂点缀）
 */
val PaperLightColors = lightColorScheme(
    primary = Color(0xFF2A2520),
    onPrimary = Color(0xFFF6F2EA),
    primaryContainer = Color(0xFFE9E2D6),
    onPrimaryContainer = Color(0xFF2A2520),
    secondary = Color(0xFF6B6258),
    onSecondary = Color(0xFFF6F2EA),
    secondaryContainer = Color(0xFFECE6DB),
    onSecondaryContainer = Color(0xFF1F1B17),
    tertiary = Color(0xFFC2502F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF6DED5),
    onTertiaryContainer = Color(0xFF4A1809),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Color(0xFFF6F2EA),
    onBackground = Color(0xFF1F1B17),
    surface = Color(0xFFF6F2EA),
    onSurface = Color(0xFF1F1B17),
    surfaceVariant = Color(0xFFECE6DB),
    onSurfaceVariant = Color(0xFF6B6258),
    surfaceContainerLowest = Color(0xFFFFFDF9),
    surfaceContainerLow = Color(0xFFF1ECE3),
    surfaceContainer = Color(0xFFECE6DB),
    surfaceContainerHigh = Color(0xFFE5DED2),
    surfaceContainerHighest = Color(0xFFDDD5C7),
    outline = Color(0xFFA89E92),
    outlineVariant = Color(0xFFDDD5C9),
    inverseSurface = Color(0xFF2A2520),
    inverseOnSurface = Color(0xFFF6F2EA)
)

/**
 * 夜读（深色：暖调墨黑 + 宣纸白字 + 暖朱砂）
 */
val InkDarkColors = darkColorScheme(
    primary = Color(0xFFECE5DA),
    onPrimary = Color(0xFF1F1B17),
    primaryContainer = Color(0xFF3A342D),
    onPrimaryContainer = Color(0xFFECE5DA),
    secondary = Color(0xFFA39A8E),
    onSecondary = Color(0xFF1F1B17),
    secondaryContainer = Color(0xFF282420),
    onSecondaryContainer = Color(0xFFECE5DA),
    tertiary = Color(0xFFE07A5F),
    onTertiary = Color(0xFF2A1208),
    tertiaryContainer = Color(0xFF4A2318),
    onTertiaryContainer = Color(0xFFFFDBD1),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF141210),
    onBackground = Color(0xFFECE5DA),
    surface = Color(0xFF141210),
    onSurface = Color(0xFFECE5DA),
    surfaceVariant = Color(0xFF1F1C19),
    onSurfaceVariant = Color(0xFFA39A8E),
    surfaceContainerLowest = Color(0xFF0F0D0C),
    surfaceContainerLow = Color(0xFF1A1816),
    surfaceContainer = Color(0xFF1F1C19),
    surfaceContainerHigh = Color(0xFF282420),
    surfaceContainerHighest = Color(0xFF322D28),
    outline = Color(0xFF6E665C),
    outlineVariant = Color(0xFF3A352F),
    inverseSurface = Color(0xFFECE5DA),
    inverseOnSurface = Color(0xFF1F1B17)
)

/**
 * 阅读器弹层强制深色色板，确保浅色主题下在黑色阅读器里弹出设置时不刺眼。
 */
val ReaderDarkScheme = InkDarkColors.copy(
    surface = ReaderColors.ChromeSheet,
    surfaceContainerLow = ReaderColors.ChromeSheet,
    surfaceContainer = Color(0xFF26221E),
    surfaceContainerHigh = Color(0xFF302B26),
    surfaceContainerLowest = Color(0xFF141210),
    onSurface = ReaderColors.Text,
    onSurfaceVariant = ReaderColors.TextDim,
    tertiary = ReaderColors.Accent,
    onTertiary = ReaderColors.OnAccent
)

val AppTypography = Typography(
    displaySmall = AppTextStyles.displayTitle,
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AlbumFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> InkDarkColors
        else -> PaperLightColors
    }

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
