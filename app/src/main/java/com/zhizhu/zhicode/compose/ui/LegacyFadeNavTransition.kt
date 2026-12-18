package com.zhizhu.zhicode.compose.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
private const val LEGACY_PAGE_FADE_MILLIS = 180

internal fun legacyPageFade(): ContentTransform = ContentTransform(
    targetContentEnter = fadeIn(tween(LEGACY_PAGE_FADE_MILLIS)),
    initialContentExit = fadeOut(tween(LEGACY_PAGE_FADE_MILLIS)),
    sizeTransform = null,
)
