package com.zhizhu.zhicode.compose.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.pages.ZhiSkin
import com.zhizhu.zhicode.compose.ui.skin.mochi.MochiSkinMotion

/** 当前皮肤的动效档位：进场走常规档，退场走快档。 */
internal interface SkinMotion {
    val fadeInSpec: FiniteAnimationSpec<Float>
    val fadeOutSpec: FiniteAnimationSpec<Float>
    val enterSpec: FiniteAnimationSpec<IntOffset>
    val exitSpec: FiniteAnimationSpec<IntOffset>
    val sizeSpec: FiniteAnimationSpec<IntSize>
    val sizeExitSpec: FiniteAnimationSpec<IntSize>
    val colorSpec: FiniteAnimationSpec<Color>
    val scaleEnterSpec: FiniteAnimationSpec<Float>
    val scaleExitSpec: FiniteAnimationSpec<Float>
    val pressSpec: AnimationSpec<Float>
}

private object MiuixSkinMotion : SkinMotion {
    override val fadeInSpec get() = ZhiMotion.fadeInSpec
    override val fadeOutSpec get() = ZhiMotion.fadeOutSpec
    override val enterSpec get() = ZhiMotion.enterSpec
    override val exitSpec get() = ZhiMotion.exitSpec
    override val sizeSpec get() = ZhiMotion.sizeSpec
    override val sizeExitSpec get() = ZhiMotion.sizeSpec
    override val colorSpec get() = ZhiMotion.colorSpec
    override val scaleEnterSpec get() = ZhiMotion.scaleEnterSpec
    override val scaleExitSpec get() = ZhiMotion.scaleExitSpec
    override val pressSpec get() = ZhiMotion.pressSpec
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class M3eSkinMotion(scheme: MotionScheme) : SkinMotion {
    override val fadeInSpec: FiniteAnimationSpec<Float> = scheme.defaultEffectsSpec<Float>()
    override val fadeOutSpec: FiniteAnimationSpec<Float> = scheme.fastEffectsSpec<Float>()
    override val enterSpec: FiniteAnimationSpec<IntOffset> = scheme.defaultSpatialSpec<IntOffset>()
    override val exitSpec: FiniteAnimationSpec<IntOffset> = scheme.fastSpatialSpec<IntOffset>()
    override val sizeSpec: FiniteAnimationSpec<IntSize> = scheme.defaultSpatialSpec<IntSize>()
    override val sizeExitSpec: FiniteAnimationSpec<IntSize> = scheme.fastSpatialSpec<IntSize>()
    override val colorSpec: FiniteAnimationSpec<Color> = scheme.defaultEffectsSpec<Color>()
    override val scaleEnterSpec: FiniteAnimationSpec<Float> = scheme.defaultSpatialSpec<Float>()
    override val scaleExitSpec: FiniteAnimationSpec<Float> = scheme.fastSpatialSpec<Float>()
    override val pressSpec: AnimationSpec<Float> = scheme.fastSpatialSpec<Float>()
}

/** 淡入 + 竖直展开。 */
internal fun SkinMotion.expandIn(): EnterTransition =
    fadeIn(fadeInSpec) + expandVertically(sizeSpec)

/** 淡出 + 竖直收起。 */
internal fun SkinMotion.expandOut(): ExitTransition =
    fadeOut(fadeOutSpec) + shrinkVertically(sizeExitSpec)

/** 内容尺寸变化的转场。 */
internal fun SkinMotion.sizeTransform(clip: Boolean = true): SizeTransform =
    SizeTransform(clip = clip, sizeAnimationSpec = { _, _ -> sizeSpec })

/** 列表项的移动与进出场。 */
internal fun LazyItemScope.animatedItem(motion: SkinMotion): Modifier =
    Modifier.animateItem(
        placementSpec = motion.enterSpec,
        fadeInSpec = motion.fadeInSpec,
        fadeOutSpec = motion.fadeOutSpec,
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun skinMotion(): SkinMotion = when (LocalZhiPageSet.current.skin) {
    ZhiSkin.Miuix -> MiuixSkinMotion
    ZhiSkin.Mochi -> MochiSkinMotion
    ZhiSkin.M3e -> {
        val scheme = MaterialTheme.motionScheme
        remember(scheme) { M3eSkinMotion(scheme) }
    }
}
