package com.zhizhu.zhicode.compose.ui

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import com.zhizhu.zhicode.compose.data.ThemeSettings

internal object LegacyVisualPolicy {
    fun usesReducedVisuals(apiLevel: Int = Build.VERSION.SDK_INT): Boolean =
        apiLevel <= Build.VERSION_CODES.Q

    fun themeForDisplay(theme: ThemeSettings): ThemeSettings = theme

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    fun shaderEffectsEnabled(): Boolean = shaderEffectsEnabled(Build.VERSION.SDK_INT)

    fun shaderEffectsEnabled(apiLevel: Int): Boolean =
        apiLevel >= Build.VERSION_CODES.TIRAMISU && !usesReducedVisuals(apiLevel)
}
