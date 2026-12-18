package com.zhizhu.zhicode.compose.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.zhizhu.zhicode.compose.data.ThemeSettings

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ZhiMaterial3ExpressiveTheme(
    theme: ThemeSettings,
    fontFamily: FontFamily = FontFamily.Default,
    content: @Composable () -> Unit,
) {
    val isDark = ZhiThemeMode.rememberCurrentDark(theme.mode)
    MaterialExpressiveTheme(
        colorScheme = zhiM3eColors(theme = theme, isDark = isDark),
        motionScheme = MotionScheme.expressive(),
        typography = remember(fontFamily) { m3eTypography(fontFamily) },
    ) {
        CompositionLocalProvider(
            com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens provides
                com.zhizhu.zhicode.compose.ui.skin.m3e.rememberM3eSkinTokens(),
        ) {
            content()
        }
    }
}

private fun m3eTypography(family: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.withFamily(): TextStyle = copy(fontFamily = family)
    return Typography(
        displayLarge = base.displayLarge.withFamily(),
        displayMedium = base.displayMedium.withFamily(),
        displaySmall = base.displaySmall.withFamily(),
        headlineLarge = base.headlineLarge.withFamily(),
        headlineMedium = base.headlineMedium.withFamily(),
        headlineSmall = base.headlineSmall.withFamily(),
        titleLarge = base.titleLarge.withFamily(),
        titleMedium = base.titleMedium.withFamily(),
        titleSmall = base.titleSmall.withFamily(),
        bodyLarge = base.bodyLarge.withFamily(),
        bodyMedium = base.bodyMedium.withFamily(),
        bodySmall = base.bodySmall.withFamily(),
        labelLarge = base.labelLarge.withFamily(),
        labelMedium = base.labelMedium.withFamily(),
        labelSmall = base.labelSmall.withFamily(),
    )
}

@Composable
private fun zhiM3eColors(theme: ThemeSettings, isDark: Boolean): ColorScheme {
    val context = LocalContext.current
    val systemColorsAvailable = theme.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val base = remember(isDark, systemColorsAvailable) {
        if (systemColorsAvailable) {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else if (isDark) {
            darkColorScheme()
        } else {
            lightColorScheme()
        }
    }
    val seed = Color(theme.seedArgb)
    val onSeed = if (systemColorsAvailable) base.onPrimary else {
        if (seed.luminance() > 0.45f) Color(0xFF141414) else Color.White
    }
    val primaryContainer = if (systemColorsAvailable) base.primaryContainer else {
        if (isDark) lerp(seed, Color.Black, 0.62f) else lerp(seed, Color.White, 0.78f)
    }
    val onPrimaryContainer = if (systemColorsAvailable) base.onPrimaryContainer else {
        if (isDark) lerp(seed, Color.White, 0.55f) else lerp(seed, Color.Black, 0.45f)
    }
    val background = if (isDark) Color(theme.darkBackdropArgb ?: 0xFF101318) else Color(0xFFFBFCFF)
    val surface = if (isDark) Color(0xFF1D222B) else Color(0xFFEDF2FA)
    val container = if (isDark) Color(0xFF242B35) else Color(0xFFE5EDF8)
    val containerHigh = if (isDark) Color(0xFF2C3541) else Color(0xFFDDE7F5)
    val containerHighest = if (isDark) Color(0xFF354151) else Color(0xFFD4E1F1)
    val secondaryContainer = if (systemColorsAvailable) base.secondaryContainer else primaryContainer
    val onSecondaryContainer = if (systemColorsAvailable) base.onSecondaryContainer else onPrimaryContainer

    return base.copy(
        primary = if (systemColorsAvailable) base.primary else seed,
        onPrimary = onSeed,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = if (systemColorsAvailable) base.secondary else seed,
        onSecondary = if (systemColorsAvailable) base.onSecondary else onSeed,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        background = background,
        surface = surface,
        surfaceVariant = containerHighest,
        surfaceTint = if (systemColorsAvailable) base.primary else seed,
        surfaceDim = if (isDark) background else containerHighest,
        surfaceBright = if (isDark) containerHighest else background,
        surfaceContainerLowest = if (isDark) Color(0xFF11151C) else Color.White,
        surfaceContainerLow = if (isDark) Color(0xFF202630) else Color(0xFFF4F7FC),
        surfaceContainer = container,
        surfaceContainerHigh = containerHigh,
        surfaceContainerHighest = containerHighest,
    )
}
