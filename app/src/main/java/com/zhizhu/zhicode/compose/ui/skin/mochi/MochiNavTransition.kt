package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.navDirectionalTransition
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

/** 麻薯页面转场：横向侧推，被覆盖页跟着让开一小段。 */
internal object MochiNavTransition {

    /** 被覆盖页横向让出的宽度（相对屏宽）。 */
    private const val CoveredShift = 0.3f

    private val spatial = NavMotion(
        NavSettleSpec.Spring(dampingRatio = 1f, stiffness = 340f, clampOvershoot = true),
        NavSettleSpec.Spring(dampingRatio = 1f, stiffness = 340f, clampOvershoot = true),
        NavSettleSpec.Spring(dampingRatio = 1f, stiffness = 340f, clampOvershoot = true),
    )

    private fun GraphicsLayerScope.applyMochi(scope: NavTransitionScope) {
        val width = scope.layoutSize.width.toFloat()
        val rtl = scope.layoutDirection == LayoutDirection.Rtl
        val depth = scope.relativeDepth
        if (depth <= 0f) {
            val progress = (-depth).coerceIn(0f, 1f)
            translationX = (if (rtl) -1f else 1f) * progress * width
            alpha = 1f - progress
        } else {
            val progress = depth.coerceIn(0f, 1f)
            translationX = (if (rtl) 1f else -1f) * progress * width * CoveredShift
            alpha = 1f
        }
        scaleX = 1f
        scaleY = 1f
        translationY = 0f
    }

    private fun branch(): NavTransition = navGraphicsTransition(
        1f,
        NavSwipeDirection.None,
        spatial,
        { 0f },
        { scope -> applyMochi(scope) },
    )

    val transition: NavTransition = navDirectionalTransition(branch(), branch(), branch())
}
