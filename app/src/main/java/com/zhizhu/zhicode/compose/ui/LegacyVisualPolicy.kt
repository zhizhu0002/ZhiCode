package com.zhizhu.zhicode.compose.ui

import android.os.Build
import com.zhizhu.zhicode.compose.ui.pages.M3E_PAGE_SET_ID
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported

internal object LegacyVisualPolicy {
    const val FALLBACK_MAX_API = Build.VERSION_CODES.Q

    fun usesReducedVisuals(apiLevel: Int = Build.VERSION.SDK_INT): Boolean =
        apiLevel <= FALLBACK_MAX_API

    fun effectivePageSetId(
        preferredPageSetId: String,
        apiLevel: Int = Build.VERSION.SDK_INT,
    ): String = if (usesReducedVisuals(apiLevel)) M3E_PAGE_SET_ID else preferredPageSetId

    fun shaderEffectsEnabled(apiLevel: Int = Build.VERSION.SDK_INT): Boolean =
        !usesReducedVisuals(apiLevel) && isRuntimeShaderSupported()

    fun canUseShaderEffects(apiLevel: Int, runtimeShaderSupported: Boolean): Boolean =
        !usesReducedVisuals(apiLevel) && runtimeShaderSupported
}
