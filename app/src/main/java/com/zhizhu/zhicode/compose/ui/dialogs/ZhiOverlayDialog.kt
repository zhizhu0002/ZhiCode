package com.zhizhu.zhicode.compose.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay

@Composable
internal fun ZhiOverlayDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    maxWidth: Dp = 420.dp,
    outsideMargin: DpSize = DpSize(12.dp, 8.dp),
    insideMargin: DpSize = DpSize(24.dp, 24.dp),
    cornerRadius: Dp = 28.dp,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    enableWindowDim: Boolean = true,
    defaultWindowInsetsPadding: Boolean = true,
    largeScreen: Boolean = false,
    content: @Composable () -> Unit,
) {
    var keepOpen by remember { mutableStateOf(show) }
    LaunchedEffect(show) {
        if (show) keepOpen = true else {
            delay(180)
            keepOpen = false
        }
    }
    if (!keepOpen) return
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(if (enableWindowDim) 0.32f else 0f) }
        Box(
            modifier = Modifier.fillMaxSize().then(
                if (defaultWindowInsetsPadding) Modifier.safeDrawingPadding() else Modifier,
            ).padding(horizontal = outsideMargin.width, vertical = outsideMargin.height),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = show,
                enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f),
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = maxWidth),
                    shape = RoundedCornerShape(cornerRadius),
                    color = backgroundColor,
                ) {
                    Box(Modifier.padding(PaddingValues(horizontal = insideMargin.width, vertical = insideMargin.height))) {
                        content()
                    }
                }
            }
        }
    }
}
