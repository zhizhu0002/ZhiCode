package com.zhizhu.zhicode.compose.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

private const val LEGACY_PAGE_FADE_MILLIS = 180

internal object LegacyFadeNavTransition {
    private val fade = NavSettleSpec.Tween(LEGACY_PAGE_FADE_MILLIS, FastOutSlowInEasing)

    val transition = navGraphicsTransition(
        dismissDirection = NavSwipeDirection.None,
        motion = NavMotion(commit = fade, cancel = fade, programmatic = fade),
        scrim = { 0f },
    ) { scope ->
        alpha = 1f + scope.relativeDepth.coerceIn(-1f, 0f)
    }
}

internal fun legacyPageFade(): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(tween(LEGACY_PAGE_FADE_MILLIS)),
    initialContentExit = fadeOut(tween(LEGACY_PAGE_FADE_MILLIS)),
    sizeTransform = null,
)
