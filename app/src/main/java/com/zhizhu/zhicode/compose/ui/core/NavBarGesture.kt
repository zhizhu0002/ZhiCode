package com.zhizhu.zhicode.compose.ui.core

import androidx.compose.runtime.MutableFloatState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * 胶囊/底栏隐藏时额外多移出的距离，用来把**阴影**也一起送出屏幕。
 *
 * 两套 skin 的底部胶囊都要整条移出屏幕，只移自身高度会把阴影留在边上。
 */
internal val NavBarShadowRoom = 24.dp

/**
 * 竖向拖动隐藏底部胶囊。
 *
 * 纯手势逻辑，不含任何外观依赖，Miuix 与 M3E 的底部胶囊共用。
 *
 * - [progress] 0f = 完全显示，1f = 完全隐藏，由调用方再映射成位移。
 * - [exitPx] 完全隐藏所需的像素距离；用它做分母，保证手势和动画终点一致。
 * - [scrollTick] 按下时的滚动计数。按住期间若它变了，说明列表在滚、这一下归列表管，
 *   手势会让位，不会和列表抢同一次触摸。
 */
internal fun Modifier.navBarHideOnVerticalDrag(
    progress: MutableFloatState,
    exitPx: Float,
    scrollTick: IntArray,
): Modifier = this.pointerInput(exitPx) {
    awaitPointerEventScope {
        val safety = exitPx.coerceAtLeast(1f)
        var startProgress = 0f
        var anchorY = Float.NaN
        // 按下时的滚动计数。按住期间若它变了，说明列表在滚、这一下归列表管。
        var tickAtPress = 0
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull() ?: continue

            if (change.pressed) {
                val y = change.position.y
                if (anchorY.isNaN()) {
                    anchorY = y
                    startProgress = progress.floatValue
                    tickAtPress = scrollTick[0]
                } else {
                    val listMoved = scrollTick[0] != tickAtPress
                    if (listMoved) {
                        anchorY = y
                        startProgress = progress.floatValue
                    } else {
                        // 手指向下 → 隐藏（进度增大），每一像素都反映到进度上。
                        val delta = (y - anchorY) / safety
                        progress.floatValue = (startProgress + delta).coerceIn(0f, 1f)
                    }
                }
            } else if (!anchorY.isNaN()) {
                // 抬手：保留当前进度，不回弹、不补齐。
                anchorY = Float.NaN
            }
        }
    }
}
