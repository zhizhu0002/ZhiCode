package com.zhizhu.zhicode.compose.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.zhizhu.zhicode.compose.data.ChatFontLoader
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.skin.m3e.Material3ExpressivePageSet

@Composable
fun ZhiAppTheme(theme: ThemeSettings, content: @Composable () -> Unit) {
    val isDark = ZhiThemeMode.rememberCurrentDark(theme.mode)
    ZhiThemeMode.ApplySystemBars(isDark)

    val context = LocalContext.current
    val fontFamily = remember(theme.appFontPath, ChatFontLoader.stamp(context, theme.appFontPath)) {
        ChatFontLoader.appFontFamily(context, theme)
    }

    CompositionLocalProvider(
        LocalZhiDark provides isDark,
        LocalThemeSettings provides theme,
        LocalZhiPageSet provides Material3ExpressivePageSet,
        LocalDensity provides scaledDensity(theme.uiScale),
    ) {
        ZhiMaterial3ExpressiveTheme(theme = theme, fontFamily = fontFamily, content = content)
    }
}

/** 当前主题设置。 */
val LocalThemeSettings = compositionLocalOf { ThemeSettings() }

/** 见 [ZhiAppTheme] 里的界面缩放说明。 */
@Composable
private fun scaledDensity(scale: Float): Density {
    val base = LocalDensity.current
    val clamped = clampUiScale(scale)
    return if (clamped == 1.0f) base else Density(base.density * clamped, base.fontScale)
}
