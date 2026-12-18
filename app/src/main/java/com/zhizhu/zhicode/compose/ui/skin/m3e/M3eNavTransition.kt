package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.scene.Scene
import androidx.navigationevent.NavigationEvent

internal object M3eNavTransition {

    private const val CoveredScale = 0.7f
    private const val CoveredShift = 0.5f

    fun <T : Any> forward(
        layoutDirection: LayoutDirection,
    ): AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform = {
        val direction = layoutDirectionSign(layoutDirection)
        (slideInHorizontally(animationSpec = intSpring()) { direction * it } +
            fadeIn(animationSpec = floatSpring())) togetherWith
            (slideOutHorizontally(animationSpec = intSpring()) { -direction * (it * CoveredShift).toInt() } +
                scaleOut(animationSpec = floatSpring(), targetScale = CoveredScale))
    }

    fun <T : Any> pop(
        layoutDirection: LayoutDirection,
    ): AnimatedContentTransitionScope<Scene<T>>.() -> ContentTransform = {
        popTransform(layoutDirectionSign(layoutDirection))
    }

    fun <T : Any> predictivePop(
        layoutDirection: LayoutDirection,
    ): AnimatedContentTransitionScope<Scene<T>>.(Int) -> ContentTransform = { swipeEdge ->
        val direction = when (swipeEdge) {
            NavigationEvent.EDGE_LEFT -> 1
            NavigationEvent.EDGE_RIGHT -> -1
            else -> layoutDirectionSign(layoutDirection)
        }
        popTransform(direction)
    }

    private fun <T : Any> AnimatedContentTransitionScope<Scene<T>>.popTransform(
        direction: Int,
    ): ContentTransform =
        (slideInHorizontally(
            animationSpec = intSpring(),
            initialOffsetX = { -direction * (it * CoveredShift).toInt() },
        ) + scaleIn(animationSpec = floatSpring(), initialScale = CoveredScale)) togetherWith
            (slideOutHorizontally(animationSpec = intSpring()) { direction * it } +
                fadeOut(animationSpec = floatSpring()))

    private fun layoutDirectionSign(layoutDirection: LayoutDirection): Int =
        if (layoutDirection == LayoutDirection.Ltr) 1 else -1

    private fun intSpring() = spring<IntOffset>(dampingRatio = 1f, stiffness = 380f)

    private fun floatSpring() = spring<Float>(dampingRatio = 1f, stiffness = 380f)
}
