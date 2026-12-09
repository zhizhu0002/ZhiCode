package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.skinMotion

@Composable
internal fun ChatDockVisibility(visible: Boolean, content: @Composable () -> Unit) {
    val motion = skinMotion()
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(motion.sizeSpec, expandFrom = Alignment.Top) + fadeIn(motion.fadeInSpec),
        exit = shrinkVertically(motion.sizeExitSpec, shrinkTowards = Alignment.Top) + fadeOut(motion.fadeOutSpec),
    ) {
        Box(Modifier.animateContentSize(motion.sizeSpec)) { content() }
    }
}

@Composable
internal fun rememberChatDockAlignment(centered: Boolean): Alignment {
    val bias = animateFloatAsState(if (centered) 0f else 1f, ZhiMotion.progressSpec, label = "chatDockAlignment")
    return remember(bias) {
        Alignment { size, space, direction -> BiasAlignment(0f, bias.value).align(size, space, direction) }
    }
}
