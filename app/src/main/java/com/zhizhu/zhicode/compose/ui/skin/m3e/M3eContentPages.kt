package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.MemoryFile
import com.zhizhu.zhicode.compose.model.MemoryState
import com.zhizhu.zhicode.compose.model.PromptSlot
import com.zhizhu.zhicode.compose.model.RoleCard
import com.zhizhu.zhicode.compose.model.RoleCardEditor
import com.zhizhu.zhicode.compose.model.RoleCardsState
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.compose.ui.rememberActionBusy

@Composable
internal fun M3ePromptsPage(
    initPrompt: String,
    summaryPrompt: String,
    compactPromptHead: String,
    onDismiss: () -> Unit,
    onChange: (PromptSlot, String) -> Unit,
    onReset: (PromptSlot) -> Unit,
) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val editing = PromptSlot.byId(editingId.orEmpty())
    val custom = mapOf(
        PromptSlot.INIT to initPrompt,
        PromptSlot.COMPACT_SYSTEM to summaryPrompt,
        PromptSlot.COMPACT_HEAD to compactPromptHead,
    )
    val goBack = { if (editing != null) editingId = null else onDismiss() }
    BackHandler(enabled = editing != null, onBack = goBack)
    // 退场期间 editing 已为 null，离场页还要继续画。
    val shownEditing = rememberLastNonNull(editing)
    val page = if (editing == null) M3ePage("prompts.list", 0) else M3ePage("prompts.editor", 1)

    M3ePageStack(page) { shown ->
        val open = if (shown.id == "prompts.editor") shownEditing else null
        M3eSubPageScaffold(title = open?.title ?: "提示词", onBack = goBack) { padding, _ ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (open == null) {
                    Text(
                        text = "这三项影响对应任务的措辞，主系统提示不开放编辑。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    M3eSectionHeader("可自定义")
                    M3eSegmentedColumn {
                        PromptSlot.entries.forEachIndexed { index, slot ->
                            val value = custom[slot]
                            M3eNavigationRow(
                                index = index,
                                count = PromptSlot.entries.size,
                                title = slot.title,
                                summary = PromptSlot.preview(slot.resolve(value)),
                                valueText = if (value.isNullOrBlank()) "默认" else "已自定义",
                                onClick = { editingId = slot.id },
                            )
                        }
                    }
                } else {
                    val value = custom[open]
                    Text(open.detail, modifier = Modifier.padding(horizontal = 16.dp))
                    M3eSectionHeader("可用变量")
                    Text(
                        text = open.variables,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    M3eSectionHeader("正文")
                    OutlinedTextField(
                        value = open.resolve(value),
                        onValueChange = { onChange(open, it) },
                        label = { Text(open.title) },
                        minLines = 10,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    TextButton(
                        onClick = { onReset(open) },
                        enabled = !value.isNullOrBlank(),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) { Text("恢复默认") }
                }
            }
        }
    }
}

@Composable
internal fun M3eRoleCardsPage(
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
    val requestBack = {
        if (editor == null) onDismiss()
        else if (editor.dirty) confirmDiscard = true
        else onCancelEditor()
    }
    BackHandler(enabled = editor != null, onBack = requestBack)
    val saving = rememberActionBusy("roleCards.save")
    // 退场期间 editor 已为 null，离场页还要继续画，所以留一份上一次的非空值。
    val shownEditor = rememberLastNonNull(editor)
    val page = if (editor == null) M3ePage("roleCards.list", 0) else M3ePage("roleCards.editor", 1)
    M3ePageStack(page) { shown ->
        val open = if (shown.id == "roleCards.editor") shownEditor else null
        M3eSubPageScaffold(
            title = if (open == null) "自定义角色卡" else if (open.isEditing) "编辑角色卡" else "新建角色卡",
            onBack = requestBack,
            actions = {
                if (open == null) {
                    TextButton(onClick = onNew) { Text("新建") }
                } else {
                    TextButton(onClick = onSave, enabled = open.saveable && !saving) { Text("保存") }
                }
            },
        ) { padding, _ ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (open == null) {
                    Text(
                        text = "启用中的角色卡会随系统提示词发送，同一时刻只有一张生效。",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    M3eSectionHeader("角色卡")
                    if (state.loading || state.cards.isEmpty()) {
                        Text(
                            if (state.loading) "正在加载…" else "还没有角色卡",
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    } else {
                        M3eSegmentedColumn {
                            state.cards.forEachIndexed { index, card ->
                                val active = card.id == state.activeId
                                M3eSegmentedItem(index = index, count = state.cards.size) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = active,
                                            onCheckedChange = { if (active) onDisable() else onSelect(card) },
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            val nameColor by animateColorAsState(
                                                targetValue = if (active) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                                label = "roleCardName",
                                            )
                                            Text(
                                                text = card.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = nameColor,
                                            )
                                            if (card.summary.isNotBlank()) {
                                                Text(card.summary, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                            }
                                        }
                                        IconButton(onClick = { onEdit(card) }) {
                                            Icon(ZhiIcons.edit, contentDescription = "编辑")
                                        }
                                        IconButton(onClick = { onDelete(card) }) {
                                            Icon(ZhiIcons.close, contentDescription = "删除")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    var nameTouched by remember(open.id) { mutableStateOf(false) }
                    OutlinedTextField(
                        value = open.name,
                        onValueChange = { value ->
                            nameTouched = true
                            onDraftChange { it.copy(name = value) }
                        },
                        label = { Text("角色名称") },
                        isError = nameTouched && open.nameError != null,
                        supportingText = if (nameTouched && open.nameError != null) {
                            { Text(open.nameError.orEmpty()) }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    OutlinedTextField(
                        value = open.content,
                        onValueChange = { value -> onDraftChange { it.copy(content = value) } },
                        label = { Text("角色卡内容") },
                        minLines = 8,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    Text(
                        text = "从下一完整任务生效。这段文本会进入每一次请求。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
    if (confirmDiscard) {
        M3eDialogShell(
            title = "放弃未保存的修改？",
            onDismissRequest = { confirmDiscard = false },
            actions = {
                TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") }
                Button(onClick = {
                    confirmDiscard = false
                    onCancelEditor()
                }) { Text("放弃修改") }
            },
        )
    }
}

@Composable
internal fun M3eMemoryPage(
    state: MemoryState?,
    onDismiss: () -> Unit,
    onEdit: (MemoryFile) -> Unit,
    onMigrateLegacy: (MemoryFile) -> Unit,
    onRunInit: () -> Unit,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    if (state == null) return
    val editing = state.editing
    var confirmDiscard by remember { mutableStateOf(false) }
    val requestBack = {
        if (editing == null) onDismiss()
        else if (editing.dirty) confirmDiscard = true
        else onCancelEdit()
    }
    BackHandler(enabled = editing != null, onBack = requestBack)
    val saving = rememberActionBusy("memory.save")
    // 退场期间 editing 已为 null，离场页还要继续画。
    val shownEditing = rememberLastNonNull(editing)
    val page = if (editing == null) M3ePage("memory.list", 0) else M3ePage("memory.editor", 1)
    M3ePageStack(page) { shown ->
        val open = if (shown.id == "memory.editor") shownEditing else null
        M3eSubPageScaffold(
            title = open?.title ?: "指令文件 · AGENTS.md",
            onBack = requestBack,
            actions = {
                if (open == null) {
                    TextButton(onClick = onRunInit) { Text("完善") }
                } else {
                    TextButton(onClick = onSave, enabled = !saving) { Text("保存") }
                }
            },
        ) { padding, _ ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (open == null) {
                    Text(
                        text = "全局与项目级 AGENTS.md 会由 Pi 在启动或重载后自动注入上下文。",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    M3eSectionHeader("AGENTS.md")
                    if (state.loading && state.files.isEmpty()) {
                        Text("正在加载…", modifier = Modifier.padding(horizontal = 16.dp))
                    } else {
                        M3eSegmentedColumn {
                            state.files.forEachIndexed { index, file ->
                                M3eNavigationRow(
                                    index = index,
                                    count = state.files.size,
                                    title = file.scope.label,
                                    summary = "${file.sizeLabel} · ${file.path}",
                                    valueText = if (file.exists) "编辑" else "创建",
                                    onClick = { onEdit(file) },
                                )
                            }
                        }
                        val legacyFiles = state.files.filter { !it.exists && it.legacyPath != null }
                        if (legacyFiles.isNotEmpty()) {
                            M3eSectionHeader("旧版兼容迁移")
                            M3eSegmentedColumn {
                                legacyFiles.forEachIndexed { index, file ->
                                    M3eNavigationRow(
                                        index = index,
                                        count = legacyFiles.size,
                                        title = "从 ${file.scope.label.substringBefore(' ')} ZhiCode.md 迁移",
                                        summary = file.legacyPath.orEmpty(),
                                        valueText = "迁移",
                                        onClick = { onMigrateLegacy(file) },
                                    )
                                }
                            }
                        }
                        val extraContext = state.contextFiles.filter { path -> state.files.none { it.path == path } }
                        if (extraContext.isNotEmpty()) {
                            M3eSectionHeader("Pi 额外发现的上下文文件")
                            M3eSegmentedColumn {
                                extraContext.forEachIndexed { index, path ->
                                    M3eNavigationRow(
                                        index = index,
                                        count = extraContext.size,
                                        title = path.substringAfterLast('/'),
                                        summary = path,
                                        valueText = "自动加载",
                                        onClick = {},
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(open.path, modifier = Modifier.padding(horizontal = 16.dp))
                    OutlinedTextField(
                        value = open.body,
                        onValueChange = onBodyChange,
                        label = { Text("AGENTS.md") },
                        minLines = 12,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                    Text(
                        text = if (open.empty) "内容为空" else "当前 ${open.body.length} 字",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    if (confirmDiscard) {
        M3eDialogShell(
            title = "放弃未保存的修改？",
            onDismissRequest = { confirmDiscard = false },
            actions = {
                TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") }
                Button(onClick = {
                    confirmDiscard = false
                    onCancelEdit()
                }) { Text("放弃修改") }
            },
        )
    }
}
