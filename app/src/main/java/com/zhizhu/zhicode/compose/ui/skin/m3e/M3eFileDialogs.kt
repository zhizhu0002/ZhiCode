@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.zhizhu.zhicode.compose.model.FileDeletePrompt
import com.zhizhu.zhicode.compose.model.FileNameForm

/** 新建文件 / 文件夹。 */
@Composable
internal fun M3eNewEntryDialog(
    form: FileNameForm?,
    onDraftChange: (String) -> Unit,
    onSubmit: (directory: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    if (form == null) return
    M3eDialogShell(
        title = form.title,
        onDismissRequest = onCancel,
        actions = {
            TextButton(onClick = onCancel) { Text("取消") }
            Button(onClick = { onSubmit(true) }, enabled = form.saveable) {
                Text("文件夹")
            }
            Button(onClick = { onSubmit(false) }, enabled = form.saveable) {
                Text("文件")
            }
        },
    ) {
        M3eNameField(form, onDraftChange, "名称")
    }
}

/** 重命名。 */
@Composable
internal fun M3eRenameEntryDialog(
    form: FileNameForm?,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
) {
    if (form == null) return
    M3eDialogShell(
        title = form.title,
        onDismissRequest = onCancel,
        actions = {
            TextButton(onClick = onCancel) { Text("取消") }
            Button(onClick = onSubmit, enabled = form.saveable) { Text("确定") }
        },
    ) {
        M3eNameField(form, onDraftChange, "新名字")
    }
}

@Composable
private fun M3eNameField(
    form: FileNameForm,
    onDraftChange: (String) -> Unit,
    hint: String,
) {
    val error = form.error
    val showError = error != null && (form.draft.isNotEmpty() || form.failure != null)
    M3eDialogTextField(
        value = form.draft,
        onValueChange = onDraftChange,
        hint = hint,
        isError = showError,
        supportingText = error.takeIf { showError },
    )
}

/** 删除确认。 */
@Composable
internal fun M3eDeleteConfirmDialog(
    prompt: FileDeletePrompt?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    if (prompt == null) return
    val scheme = MaterialTheme.colorScheme
    M3eDialogShell(
        title = "删除",
        onDismissRequest = onCancel,
        actions = {
            TextButton(onClick = onCancel) { Text("取消") }
            Button(onClick = onConfirm) {
                Text("删除", color = scheme.onErrorContainer)
            }
        },
    ) {
        Text(
            text = if (prompt.destructive) {
                "删除${prompt.label}？\n其中的 ${prompt.count - prompt.entries.size} 项内容会一起消失，无法撤销。"
            } else {
                "删除${prompt.label}？无法撤销。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (prompt.destructive) scheme.error else scheme.onSurface,
        )
    }
}
