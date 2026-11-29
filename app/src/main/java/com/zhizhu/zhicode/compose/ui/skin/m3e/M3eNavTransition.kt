package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.navDirectionalTransition
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

/** M3E 页面转场：横向滑动 + 被覆盖页缩小。 */
internal object M3eNavTransition {

    /** 被覆盖页缩小到的比例。 */
    private const val CoveredScale = 0.7f

    /** 被覆盖页横向让出的宽度（相对屏宽）。 */
    private const val CoveredShift = 0.5f

    /**
     * 临界阻尼、不过冲：`progress` 本身会被 [applyM3e] 夹进 `0..1`，
     * 欠阻尼的过冲会被这一夹裁掉，画面在终点停一拍再被拉回，看起来就是卡。
     */
    private val spatial = NavMotion(
        NavSettleSpec.Spring(dampingRatio = 1f, stiffness = 380f, clampOvershoot = true),
        NavSettleSpec.Spring(dampingRatio = 1f, stiffness = 380f, clampOvershoot = true),
        NavSettleSpec.Spring(dampingRatio = 1f, stiffness = 380f, clampOvershoot = true),
    )

    private fun lerpF(from: Float, to: Float, fraction: Float): Float =
        from + (to - from) * fraction

    private fun GraphicsLayerScope.applyM3e(scope: NavTransitionScope) {
        val width = scope.layoutSize.width.toFloat()
        val rtl = scope.layoutDirection == LayoutDirection.Rtl
        val depth = scope.relativeDepth
        if (depth <= 0f) {
            val progress = (-depth).coerceIn(0f, 1f)
            translationX = (if (rtl) -1f else 1f) * progress * width
            alpha = 1f - progress
            scaleX = 1f
            scaleY = 1f
            translationY = 0f
        } else {
            // 被覆盖页只做位移与缩放：整屏层带透明度每帧都要离线合成，
            // 底下还有模糊背板，是掉帧主因。
            val progress = depth.coerceIn(0f, 1f)
            translationX = (if (rtl) 1f else -1f) * progress * width * CoveredShift
            val scale = lerpF(1f, CoveredScale, progress)
            scaleX = scale
            scaleY = scale
            alpha = 1f
            translationY = 0f
        }
    }

    private fun branch(): NavTransition = navGraphicsTransition(
        1f,
        NavSwipeDirection.None,
        spatial,
        { 0f },
        { scope -> applyM3e(scope) },
    )

    /** 前进、返回、预测性返回共用同一套形变，只有方向由 role 决定。 */
    val transition: NavTransition = navDirectionalTransition(branch(), branch(), branch())
}
