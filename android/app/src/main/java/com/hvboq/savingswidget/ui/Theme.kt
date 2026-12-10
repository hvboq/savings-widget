package com.hvboq.savingswidget.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 앱과 위젯이 공유하는 그룹 배경, 표면, 강조색. */
val LightColors = lightColorScheme(
    primary = Color(0xFF248A3D), onPrimary = Color.White,
    primaryContainer = Color(0xFFE2F6E7), onPrimaryContainer = Color(0xFF0A3D18),
    secondary = Color(0xFF248A3D), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2F6E7), onSecondaryContainer = Color(0xFF0A3D18),
    error = Color(0xFFFF3B30), onError = Color.White,
    background = Color(0xFFF2F2F7), onBackground = Color(0xFF1C1C1E),
    surface = Color.White, onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFE5E5EA), onSurfaceVariant = Color(0xFF6C6C70),
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE5E5EA), surfaceTint = Color.Transparent,
    outline = Color(0xFF6C6C70), outlineVariant = Color(0xFFC6C6C8),
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF30D158), onPrimary = Color(0xFF00210B),
    primaryContainer = Color(0xFF133A1E), onPrimaryContainer = Color(0xFF9DF0B0),
    secondary = Color(0xFF30D158), onSecondary = Color(0xFF00210B),
    secondaryContainer = Color(0xFF133A1E), onSecondaryContainer = Color(0xFF9DF0B0),
    error = Color(0xFFFF453A), onError = Color.White,
    background = Color.Black, onBackground = Color.White,
    surface = Color(0xFF1C1C1E), onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFF98989F),
    surfaceContainer = Color(0xFF1C1C1E), surfaceContainerHigh = Color(0xFF636366),
    surfaceContainerHighest = Color(0xFF2C2C2E), surfaceTint = Color.Transparent,
    outline = Color(0xFF98989F), outlineVariant = Color(0xFF38383A),
)

private val LocalCupertinoDark = staticCompositionLocalOf { false }

internal object CupertinoTheme {
    val cardShape = RoundedCornerShape(20.dp)
    val groupShape = RoundedCornerShape(14.dp)
    val alertShape = RoundedCornerShape(14.dp)
    val hairline = 0.5.dp

    @Composable
    fun fillTertiary(): Color =
        if (LocalCupertinoDark.current) Color(0x3D767680) else Color(0x1F767680)

    @Composable
    fun segmentedThumbColor(): Color =
        if (LocalCupertinoDark.current) Color(0xFF636366) else Color.White

    @Composable
    fun placeholderColor(): Color =
        if (LocalCupertinoDark.current) Color(0xFF636366) else Color(0xFFAEAEB2)

    @Composable
    fun chevronColor(): Color =
        if (LocalCupertinoDark.current) Color(0xFF545458) else Color(0xFFC7C7CC)

    private fun type(
        size: Int,
        height: Int,
        weight: FontWeight = FontWeight.Normal,
        letterSpacing: TextUnit = TextUnit.Unspecified,
    ) = TextStyle(
        fontSize = size.sp,
        lineHeight = height.sp,
        fontWeight = weight,
        letterSpacing = letterSpacing,
        fontFeatureSettings = "tnum",
    )

    val typography = Typography(
        headlineLarge = type(34, 41, FontWeight.Bold, (-0.5).sp),
        headlineMedium = type(28, 34, FontWeight.Bold, (-0.3).sp),
        titleLarge = type(22, 28, FontWeight.Bold, (-0.2).sp),
        titleMedium = type(17, 22, FontWeight.SemiBold),
        bodyLarge = type(17, 24),
        bodyMedium = type(15, 21),
        bodySmall = type(13, 18),
        labelLarge = type(15, 20, FontWeight.SemiBold),
        labelMedium = type(13, 18, FontWeight.SemiBold),
        labelSmall = type(12, 16, FontWeight.Medium),
    )
}

@Composable
fun SavingsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalCupertinoDark provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = CupertinoTheme.typography,
            content = content,
        )
    }
}
