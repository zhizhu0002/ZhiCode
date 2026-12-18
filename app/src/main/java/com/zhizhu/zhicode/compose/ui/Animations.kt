package com.zhizhu.zhicode.compose.ui

import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.DurationBasedAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

object ZhiMotion {

    /** 淡入时长：`PopupDimEnter`。 */
    const val FADE_IN_MILLIS = 300

    /** 淡出时长：`PopupDimExit`。 */
    const val FADE_OUT_MILLIS = 150

    /** 位移退出时长：`DialogDimExit` 的手机分支。 */
    const val EXIT_MILLIS = 200

    /** 出现（淡入）。 */
    val fadeInSpec: FiniteAnimationSpec<Float> =
        tween(FADE_IN_MILLIS, easing = FastOutSlowInEasing)

    /** 消失（淡出）。 */
    val fadeOutSpec: FiniteAnimationSpec<Float> =
        tween(FADE_OUT_MILLIS, easing = FastOutSlowInEasing)

    /** 进入位移。 */
    val enterSpec: SpringSpec<IntOffset> = spring(dampingRatio = 0.9f, stiffness = 450f)

    /** 退出位移：200ms + `DecelerateEasing(1.5f)`。 */
    val exitSpec: FiniteAnimationSpec<IntOffset> =
        tween(EXIT_MILLIS, easing = FastOutSlowInEasing)

    /** 尺寸变化（展开/收起、`animateContentSize`）：与退出位移同一条曲线。 */
    val sizeSpec: FiniteAnimationSpec<IntSize> =
        tween(EXIT_MILLIS, easing = FastOutSlowInEasing)

    /** 颜色和透明度淡变。 */
    val colorSpec: FiniteAnimationSpec<Color> =
        tween(FADE_OUT_MILLIS, easing = FastOutSlowInEasing)

    /** 循环闪烁（光标、呼吸点）。 */
    val pulseSpec: DurationBasedAnimationSpec<Float> =
        tween(FADE_IN_MILLIS, easing = FastOutSlowInEasing)

    /** `AnimatedContent` 的内容尺寸转场。 */
    val sizeTransform: SizeTransform = SizeTransform(sizeAnimationSpec = { _, _ -> sizeSpec })

    /** 连续量（进度、比例）的收敛。 */
    val progressSpec: AnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 450f)

    /** 按压下沉：阈值压到 `0.001f`，否则 `1f → 0.97f` 的行程会被默认 `0.01f` 吃掉三分之一。 */
    val pressSpec: SpringSpec<Float> =
        spring(dampingRatio = 0.95f, stiffness = 350f, visibilityThreshold = 0.001f)

    /** 缩放进入。 */
    val scaleEnterSpec: FiniteAnimationSpec<Float> =
        spring(dampingRatio = 0.9f, stiffness = 438.6f, visibilityThreshold = 0.0001f)

    /** 缩放退出。 */
    val scaleExitSpec: FiniteAnimationSpec<Float> =
        tween(EXIT_MILLIS, easing = FastOutSlowInEasing)
}
