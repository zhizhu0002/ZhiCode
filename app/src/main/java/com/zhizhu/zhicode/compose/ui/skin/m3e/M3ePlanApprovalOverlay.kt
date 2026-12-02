package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.PlanApproval
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown

@Composable
internal fun M3ePlanApprovalOverlay(
    plan: PlanApproval?,
    onApprove: () -> Unit,
    onRevise: () -> Unit,
    onReviseWithFeedback: (String) -> Unit,
) {
    if (plan == null) return
    var feedback by remember(plan.id, plan.revision) { mutableStateOf("") }
    M3eDialogShell(
        title = if (plan.title.contains("revision")) plan.title else "${plan.title} · revision ${plan.revision}",
        onDismissRequest = onRevise,
        // 反馈输入框固定在滚动区下方：计划正文可能很长，输入框不该跟着滚走。
        footer = {
            M3eDialogTextField(
                value = feedback,
                onValueChange = { feedback = it },
                hint = "继续规划时填写反馈（可选）",
                singleLine = false,
            )
        },
        actions = {
            TextButton(onClick = { onReviseWithFeedback(feedback) }) { Text("继续规划") }
            Button(onClick = onApprove) { Text("批准并开始") }
        },
    ) {
        Column {
            if (plan.path.isNotEmpty()) Text(plan.path, fontFamily = FontFamily.Monospace)
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            ) {
                ZhiMarkdown(source = plan.body)
            }
            if (plan.permissionNote.isNotEmpty()) Text(plan.permissionNote)
        }
    }
}
