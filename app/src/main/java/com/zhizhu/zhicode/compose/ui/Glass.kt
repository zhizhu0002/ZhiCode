package com.zhizhu.zhicode.compose.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

@Composable
fun rememberGlass(): Glass = remember { Glass() }

internal val NoGlass = Glass()

class Glass internal constructor() {
    val supported: Boolean = false

    fun capture(modifier: Modifier): Modifier = modifier

    fun blur(modifier: Modifier, shape: Shape, radius: Float = 0f): Modifier = modifier

    @Composable
    fun surfaceColor(color: Color): Color = color

    @Composable
    fun edgeHighlight(): Color = Color.Transparent
}
