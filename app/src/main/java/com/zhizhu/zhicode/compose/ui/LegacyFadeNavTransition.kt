package com.zhizhu.zhicode.compose.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.graphics.GraphicsLayerScope
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.navDirectionalTransition
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

internal object LegacyFadeNavTransition {
    private val motion = NavMotion(
        NavSettleSpec.Tween(180, FastOutSlowInEasing),
        NavSettleSpec.Tween(150, FastOutSlowInEasing),
        NavSettleSpec.Tween(180, FastOutSlowInEasing),
    )

    private fun applyFade(scope: GraphicsLayerScope, transition: NavTransitionScope) {
        scope.alpha = 1f - (-transition.relativeDepth).coerceIn(0f, 1f)
    }

    private fun branch(): NavTransition = navGraphicsTransition(
        1f,
        NavSwipeDirection.None,
        motion,
        { 0f },
        ::applyFade,
    )

    val transition: NavTransition = navDirectionalTransition(branch(), branch(), branch())
}
