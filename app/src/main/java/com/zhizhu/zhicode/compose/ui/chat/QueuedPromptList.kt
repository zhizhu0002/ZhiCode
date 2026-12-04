package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.QueuedPrompt
import com.zhizhu.zhicode.compose.ui.ZhiIconButton
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiTextField
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.animatedItem
import com.zhizhu.zhicode.compose.ui.floatingHorizontalInset
import com.zhizhu.zhicode.compose.ui.skinMotion
import com.zhizhu.zhicode.compose.ui.sizeTransform

@Composable
internal fun QueuedPromptSurface(
    glass: Glass,
    wide: Boolean,
    shape: Shape,
    containerColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().padding(horizontal = floatingHorizontalInset(wide), vertical = 4.dp)) {
        Box(glass.blur(Modifier.matchParentSize(), shape))
        Column(
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(glass.surfaceColor(containerColor))
                .border(1.dp, borderColor, shape)
                .padding(vertical = 6.dp),
        ) { content() }
    }
}

@Composable
internal fun QueuedPromptList(
    prompts: List<QueuedPrompt>,
    textStyle: TextStyle,
    actionColor: Color,
    onEdit: (String) -> Unit,
    onFinishEdit: (String, String?) -> Unit,
    onRemove: (String) -> Unit,
    onSendNow: (String) -> Unit,
) {
    val editInProgress = prompts.any { it.editing }
    val motion = skinMotion()
    val actionModifier = Modifier.padding(4.dp).border(1.dp, actionColor.copy(alpha = 0.3f), CircleShape)
    LazyColumn(Modifier.fillMaxWidth().animateContentSize(motion.sizeSpec).heightIn(max = 168.dp)) {
        items(prompts, key = { it.chatItemId }) { prompt ->
            val id = prompt.chatItemId
            AnimatedContent(
                targetState = prompt.editing,
                modifier = animatedItem(motion).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn(motion.fadeInSpec) + slideInVertically(motion.enterSpec) { it / 4 })
                        .togetherWith(fadeOut(motion.fadeOutSpec) + slideOutVertically(motion.exitSpec) { -it / 4 })
                        .using(motion.sizeTransform())
                },
                label = "queued-prompt-edit",
            ) { editing ->
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (editing) {
                        val draft = rememberTextFieldState(initialText = prompt.text)
                        ZhiTextField(
                            state = draft,
                            modifier = Modifier.weight(1f),
                            label = "编辑排队消息",
                            maxLines = 3,
                            textStyle = textStyle,
                        )
                        ZhiIconButton(ZhiIcons.close, "取消编辑", { onFinishEdit(id, null) }, modifier = actionModifier, tint = actionColor)
                        ZhiIconButton(
                            ZhiIcons.check, "保存修改", { onFinishEdit(id, draft.text.toString()) },
                            modifier = actionModifier,
                            tint = actionColor, enabled = draft.text.isNotBlank(),
                        )
                    } else {
                        BasicText(
                            text = prompt.text,
                            modifier = Modifier.weight(1f),
                            style = textStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ZhiIconButton(ZhiIcons.edit, "编辑排队消息", { onEdit(id) }, modifier = actionModifier, tint = actionColor, enabled = !editInProgress)
                        ZhiIconButton(ZhiIcons.delete, "删除排队消息", { onRemove(id) }, modifier = actionModifier, tint = actionColor)
                        ZhiIconButton(ZhiIcons.send, "打断当前回复并发送此消息", { onSendNow(id) }, modifier = actionModifier, tint = actionColor)
                    }
                }
            }
        }
    }
}
