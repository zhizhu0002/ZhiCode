package com.zhizhu.zhicode.compose.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings

internal val LocalBottomBarInset = compositionLocalOf<Dp> { 0.dp }

/** 应用级安全区内边距，开启「忽略刘海屏」时不再并入 displayCutout。 */
@Composable
internal fun rememberAppWindowInsets(): WindowInsets {
    val ignoreCutout = LocalThemeSettings.current.ignoreDisplayCutout
    return if (ignoreCutout) {
        WindowInsets.systemBars
    } else {
        WindowInsets.systemBars.union(WindowInsets.displayCutout)
    }
}
