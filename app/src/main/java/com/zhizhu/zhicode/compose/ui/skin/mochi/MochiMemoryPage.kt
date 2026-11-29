package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import com.zhizhu.zhicode.compose.model.MemoryFile
import com.zhizhu.zhicode.compose.model.MemoryState
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiConfirmationDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun MochiMemoryPage(
    state: MemoryState?,
    onDismiss: () -> Unit,
    onEdit: (MemoryFile) -> Unit,
    onRunInit: () -> Unit,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    if (state == null) return
    val editing = state.editing
    var confirmDiscard by remember { mutableStateOf(false) }
    val requestExit: () -> Unit = {
        if (editing?.dirty == true) confirmDiscard = true else onCancelEdit()
    }

    MochiLazyCompactTitleScaffold(
        title = editing?.title ?: "记忆文件 · ZhiCode.md",
        navigationIcon = { MochiBackButton(onClick = if (editing == null) onDismiss else requestExit) },
        actions = {
            MochiBarButton(
                text = if (editing == null) "完善" else "保存",
                onClick = { if (editing == null) onRunInit() else onSave() },
            )
        },
    ) {
        if (editing == null) {
            item {
                MochiListSectionFooter(
                    "项目级与用户级两份说明文件。写入后**不会**自动注入模型——" +
                        "「让 ZhiCode 完善」会让 Agent 读取现有说明与构建清单后直接整理 ZhiCode.md；" +
                        "平时的任务里 Agent 也可以自己用 Read 打开它。",
                )
            }
            item {
                MochiListSection(header = "说明文件") {
                    if (state.files.isEmpty()) {
                        Text(
                            text = if (state.loading) "正在读取…" else "没有可用的说明文件",
                            style = MochiTheme.textStyles.body,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    } else {
                        state.files.forEach { file ->
                            MochiListRow(
                                title = file.scope.label,
                                subtitle = "${file.sizeLabel} · ${file.path}",
                                value = if (file.exists) "编辑" else "创建",
                                chevron = true,
                                onClick = { onEdit(file) },
                            )
                        }
                    }
                }
            }
        } else {
            item {
                MochiListSectionFooter(editing.path)
            }
            item {
                MochiListSection(header = "内容") {
                    MochiTextField(
                        value = editing.body,
                        onValueChange = onBodyChange,
                        singleLine = false,
                        maxLines = 14,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
            item {
                Text(
                    text = if (editing.empty) {
                        "内容为空。建议写清楚：构建/测试命令、目录结构、项目约定。"
                    } else {
                        "当前 ${editing.body.length} 字"
                    },
                    style = MochiTheme.textStyles.bodySmall,
                    color = if (editing.empty) MochiTheme.colorScheme.error else MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    MochiConfirmationDialog(
        visible = confirmDiscard,
        onDismissRequest = { confirmDiscard = false },
        title = "放弃未保存的改动？",
        message = "这一页的内容改过但还没保存，离开后改动会丢失。",
        actions = persistentListOf(
            MochiDialogAction("继续编辑", MochiDialogActionRole.Cancel, onClick = { confirmDiscard = false }),
            MochiDialogAction(
                "放弃",
                MochiDialogActionRole.Destructive,
                onClick = {
                    confirmDiscard = false
                    onCancelEdit()
                },
            ),
        ),
    )
}
