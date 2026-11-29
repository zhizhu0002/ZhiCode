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
import kotlinx.collections.immutable.toImmutableList
import com.zhizhu.zhicode.compose.model.RoleCard
import com.zhizhu.zhicode.compose.model.RoleCardEditor
import com.zhizhu.zhicode.compose.model.RoleCardsState
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiConfirmationDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun MochiRoleCardsPage(
    state: RoleCardsState?,
    onDismiss: () -> Unit,
    onNew: () -> Unit,
    onEdit: (RoleCard) -> Unit,
    onSelect: (RoleCard) -> Unit,
    onDisable: () -> Unit,
    onDelete: (RoleCard) -> Unit,
    onDraftChange: ((RoleCardEditor) -> RoleCardEditor) -> Unit,
    onSave: () -> Unit,
    onCancelEditor: () -> Unit,
) {
    if (state == null) return
    val editor = state.editor
    var confirmDiscard by remember { mutableStateOf(false) }
    val requestExit: () -> Unit = {
        if (editor?.dirty == true) confirmDiscard = true else onCancelEditor()
    }

    MochiLazyCompactTitleScaffold(
        title = when {
            editor == null -> "自定义角色卡"
            editor.isEditing -> "编辑角色卡"
            else -> "新建角色卡"
        },
        navigationIcon = { MochiBackButton(onClick = if (editor == null) onDismiss else requestExit) },
        actions = {
            if (editor == null) {
                MochiBarButton(text = "新建", onClick = onNew)
            } else {
                MochiBarButton(text = "保存", onClick = onSave, enabled = editor.saveable)
            }
        },
    ) {
        if (editor == null) {
            item {
                MochiListSectionFooter(
                    "启用中的角色卡会作为 <role_card> 块随每一次系统提示词发送。" +
                        "同一时刻只有一张生效；它不能覆盖应用安全规则、权限模式或 Root 限制。",
                )
            }
            item {
                MochiListSection(header = "角色卡") {
                    if (state.loading) {
                        Text(
                            text = "正在读取…",
                            style = MochiTheme.textStyles.body,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    } else if (state.cards.isEmpty()) {
                        Text(
                            text = "还没有角色卡。点「新建」写一段人设指令，保存后会立即启用。",
                            style = MochiTheme.textStyles.bodySmall,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    } else {
                        MochiListPickerRow(
                            title = "当前生效",
                            options = (listOf("不启用") + state.cards.map { it.name }).toImmutableList(),
                            selectedIndex = state.cards.indexOfFirst { it.id == state.activeId } + 1,
                            onSelect = { index ->
                                if (index == 0) {
                                    onDisable()
                                } else {
                                    state.cards.getOrNull(index - 1)?.let(onSelect)
                                }
                            },
                        )
                        state.cards.forEach { card ->
                            MochiListRow(
                                title = card.name,
                                subtitle = card.summary,
                                value = if (card.id == state.activeId) "生效中" else null,
                                chevron = true,
                                onClick = { onEdit(card) },
                            )
                        }
                    }
                }
            }
            if (state.cards.isNotEmpty()) {
                item {
                    MochiListSection(header = "危险操作") {
                        state.cards.forEach { card ->
                            MochiListRow(
                                title = "删除 ${card.name}",
                                destructive = true,
                                onClick = { onDelete(card) },
                            )
                        }
                    }
                }
            }
        } else {
            item {
                MochiListSection(header = "基本信息") {
                    var nameTouched by remember(editor.id) { mutableStateOf(false) }
                    MochiTextField(
                        value = editor.name,
                        onValueChange = { value ->
                            nameTouched = true
                            onDraftChange { it.copy(name = value) }
                        },
                        placeholder = "角色名称",
                        error = if (nameTouched) editor.nameError else null,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
            item {
                MochiListSection(header = "角色卡内容") {
                    MochiTextField(
                        value = editor.content,
                        onValueChange = { value -> onDraftChange { it.copy(content = value) } },
                        placeholder = "角色卡内容",
                        singleLine = false,
                        maxLines = 10,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
            item {
                MochiListSectionFooter("从下一完整任务生效。请勿填写 API 密钥——这段文本会进入每一次请求。")
            }
        }
    }

    MochiConfirmationDialog(
        visible = confirmDiscard,
        onDismissRequest = { confirmDiscard = false },
        title = "放弃未保存的改动？",
        message = "这张角色卡改过但还没保存，离开后改动会丢失。",
        actions = persistentListOf(
            MochiDialogAction("继续编辑", MochiDialogActionRole.Cancel, onClick = { confirmDiscard = false }),
            MochiDialogAction(
                "放弃",
                MochiDialogActionRole.Destructive,
                onClick = {
                    confirmDiscard = false
                    onCancelEditor()
                },
            ),
        ),
    )
}
