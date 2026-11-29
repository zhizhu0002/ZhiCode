package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.zhizhu.zhicode.compose.ui.SkinMotion
import ui.feice.mochi.anim.MochiMotionTokens

/** 麻薯的动效档位。 */
internal object MochiSkinMotion : SkinMotion {

    override val fadeInSpec: FiniteAnimationSpec<Float> = MochiMotionTokens.Fade

    override val fadeOutSpec: FiniteAnimationSpec<Float> = MochiMotionTokens.FadeOut

    override val enterSpec: FiniteAnimationSpec<IntOffset> =
        MochiMotionTokens.Page.retype(IntOffset.VisibilityThreshold)

    override val exitSpec: FiniteAnimationSpec<IntOffset> =
        MochiMotionTokens.Settle.retype(IntOffset.VisibilityThreshold)

    override val sizeSpec: FiniteAnimationSpec<IntSize> = MochiMotionTokens.Settle.retype()

    override val sizeExitSpec: FiniteAnimationSpec<IntSize> = MochiMotionTokens.Settle.retype()

    override val colorSpec: FiniteAnimationSpec<Color> = tween(durationMillis = 150)

    override val scaleEnterSpec: FiniteAnimationSpec<Float> = MochiMotionTokens.Present

    override val scaleExitSpec: FiniteAnimationSpec<Float> = MochiMotionTokens.Settle

    override val pressSpec: FiniteAnimationSpec<Float> = MochiMotionTokens.PressDown
}

/** 换成另一种值类型，保留档位的弹簧参数。 */
private fun <T> FiniteAnimationSpec<Float>.retype(threshold: T? = null): FiniteAnimationSpec<T> {
    val spring = this as? SpringSpec<Float> ?: return tween(durationMillis = 280)
    return SpringSpec(spring.dampingRatio, spring.stiffness, threshold)
}
