package com.zhizhu.zhicode.compose.ui

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.ui.pages.M3E_PAGE_SET_ID

internal object LegacyVisualPolicy {
    fun usesReducedVisuals(apiLevel: Int = Build.VERSION.SDK_INT): Boolean =
        apiLevel <= Build.VERSION_CODES.Q

    fun themeForDisplay(theme: ThemeSettings, apiLevel: Int = Build.VERSION.SDK_INT): ThemeSettings =
        if (usesReducedVisuals(apiLevel) && theme.pageSetId != M3E_PAGE_SET_ID) {
            theme.copy(pageSetId = M3E_PAGE_SET_ID)
        } else {
            theme
        }

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    fun shaderEffectsEnabled(): Boolean = shaderEffectsEnabled(Build.VERSION.SDK_INT)

    fun shaderEffectsEnabled(apiLevel: Int): Boolean =
        apiLevel >= Build.VERSION_CODES.TIRAMISU && !usesReducedVisuals(apiLevel)
}
