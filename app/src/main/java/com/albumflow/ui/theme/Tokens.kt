package com.albumflow.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 卷阅设计令牌（纸本 · 墨色 · 朱印）。
 * 所有页面均应引用此处或 MaterialTheme.colorScheme，禁止页面内散落 Color(0x...)。
 */
object AppSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

object CoverTokens {
    const val Ratio = 0.71f
    val CornerDefault = 6.dp
    val CornerSmall = 4.dp
    val ShadowElevation = 3.dp
    val DetailShadowElevation = 6.dp
    val WarmShadowColor = Color(0x402A2520)
}

object ReaderColors {
    val BgBlack = Color(0xFF000000)
    val BgGray = Color(0xFF1A1918)
    val Chrome = Color(0xE6151311)
    val ChromeSheet = Color(0xFF1C1A18)
    val ChromeLine = Color(0x1FFFFFFF)
    val TopScrim = Color(0x99000000)
    val BadgeScrim = Color(0x66000000)
    val TrackColor = Color(0x33FFFFFF)
    val Text = Color(0xFFF2ECE2)
    val TextDim = Color(0xB3F2ECE2)
    val Accent = Color(0xFFE07A5F)
    val OnAccent = Color(0xFF2A1208)
}

object PreviewOverlayColors {
    val BadgeScrim = Color(0x73000000)
    val BadgeText = Color(0xFFFFFFFF)
}

object AppTextStyles {
    const val TabularNums = "tnum"

    val displayTitle = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    )

    val onboardingTitle = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp
    )

    val sectionLabel = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.5.sp
    )
}
