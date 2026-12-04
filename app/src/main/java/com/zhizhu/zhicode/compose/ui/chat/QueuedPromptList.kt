package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.QueuedPrompt
import com.zhizhu.zhicode.compose.ui.ZhiIconButton
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiTextField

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
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 168.dp)) {
        items(prompts, key = { it.chatItemId }) { prompt ->
            val id = prompt.chatItemId
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (prompt.editing) {
                    val draft = rememberTextFieldState(initialText = prompt.text)
                    ZhiTextField(
                        state = draft,
                        modifier = Modifier.weight(1f),
                        label = "编辑排队消息",
                        maxLines = 3,
                        textStyle = textStyle,
                    )
                    ZhiIconButton(ZhiIcons.close, "取消编辑", { onFinishEdit(id, null) }, tint = actionColor)
                    ZhiIconButton(
                        ZhiIcons.check, "保存修改", { onFinishEdit(id, draft.text.toString()) },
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
                    ZhiIconButton(ZhiIcons.edit, "编辑排队消息", { onEdit(id) }, tint = actionColor, enabled = !editInProgress)
                    ZhiIconButton(ZhiIcons.delete, "删除排队消息", { onRemove(id) }, tint = actionColor)
                    ZhiIconButton(ZhiIcons.send, "打断当前回复并发送此消息", { onSendNow(id) }, tint = actionColor)
                }
            }
        }
    }
}
