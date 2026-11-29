package com.zhizhu.zhicode.compose.ui.skin.mochi

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import com.zhizhu.zhicode.compose.data.SkillStore
import com.zhizhu.zhicode.compose.model.SkillCreateDraft
import com.zhizhu.zhicode.compose.model.SkillDetail
import com.zhizhu.zhicode.compose.model.SkillEditTarget
import com.zhizhu.zhicode.compose.model.SkillEntry
import com.zhizhu.zhicode.compose.model.SkillFile
import com.zhizhu.zhicode.compose.model.SkillFileDraft
import com.zhizhu.zhicode.compose.model.SkillFileNode
import com.zhizhu.zhicode.compose.model.SkillScope
import com.zhizhu.zhicode.compose.model.SkillUrlDraft
import com.zhizhu.zhicode.compose.model.SkillsState
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiConfirmationDialog
import ui.feice.mochi.basic.MochiDialog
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

/** 详情页 SKILL.md 预览的行数上限。 */
private const val SkillPreviewLines = 20

private val SkillImportMimeTypes = arrayOf(
    "text/*",
    "application/octet-stream",
    "application/zip",
)

@Composable
fun MochiSkillsPage(
    state: SkillsState?,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onNew: () -> Unit,
    onNewUrl: () -> Unit,
    onOpenDetail: (SkillEntry) -> Unit,
    onCloseDetail: () -> Unit,
    onEdit: (SkillEntry, String) -> Unit,
    onAttach: (SkillEntry) -> Unit,
    onDelete: (SkillEntry) -> Unit,
    onCreateDraftChange: ((SkillCreateDraft) -> SkillCreateDraft) -> Unit,
    onCreate: () -> Unit,
    onCancelCreate: () -> Unit,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
    onNewFile: () -> Unit,
    onFileDraftChange: ((SkillFileDraft) -> SkillFileDraft) -> Unit,
    onSaveFile: () -> Unit,
    onCancelFile: () -> Unit,
    onImportFile: (Uri) -> Unit,
    onDeleteFile: (String) -> Unit,
    onUrlDraftChange: ((SkillUrlDraft) -> SkillUrlDraft) -> Unit,
    onUrlImport: () -> Unit,
    onCancelUrl: () -> Unit,
) {
    if (state == null) return
    var showAddSheet by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SkillFile?>(null) }
    var confirmDiscardEdit by remember { mutableStateOf(false) }

    val pickSkillFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImportFile)
    }

    val requestCancelEdit: () -> Unit = {
        if (state.editing?.dirty == true) confirmDiscardEdit = true else onCancelEdit()
    }
    val detail = state.detail
    val onBack: () -> Unit = when {
        state.editing != null -> requestCancelEdit
        detail != null -> onCloseDetail
        else -> onDismiss
    }

    MochiLazyCompactTitleScaffold(
        title = detail?.entry?.name ?: "技能",
        navigationIcon = { MochiBackButton(onClick = onBack) },
        actions = {
            if (detail == null) {
                MochiBarButton(text = "添加", onClick = { showAddSheet = true })
            } else {
                MochiBarButton(text = "新建文件", onClick = onNewFile)
            }
        },
    ) {
        if (detail == null) {
            if (state.loading) {
                item { MochiListSectionFooter("正在读取…") }
            } else if (state.skills.isEmpty()) {
                item {
                    MochiListSection(header = "无技能") {
                        MochiListRow(
                            title = "手动添加",
                            subtitle = "粘贴一份 SKILL.md",
                            chevron = true,
                            onClick = onNew,
                        )
                        MochiListRow(
                            title = "从文件导入",
                            subtitle = "选一份 SKILL.md 或 zip",
                            chevron = true,
                            onClick = { pickSkillFile.launch(SkillImportMimeTypes) },
                        )
                        MochiListRow(
                            title = "从 URL 导入",
                            subtitle = "指向 SKILL.md 或 zip 的地址",
                            chevron = true,
                            onClick = onNewUrl,
                        )
                    }
                }
            } else {
                item {
                    MochiTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = "筛选技能",
                        clearButton = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (state.visibleSkills.isEmpty()) {
                    item { MochiListSectionFooter("没有匹配「${state.query}」的技能。") }
                }
                listOf(SkillScope.PROJECT, SkillScope.USER).forEach { scope ->
                    val group = state.visibleSkills.filter { it.scope == scope }
                    if (group.isNotEmpty()) {
                        item(key = "scope-${scope.name}") {
                            MochiListSection(header = "${scope.label} · ${group.size}") {
                                group.forEach { skill ->
                                    MochiListRow(
                                        title = skill.name,
                                        subtitle = skill.summary,
                                        value = skill.sizeLabel.takeIf { it.isNotBlank() },
                                        chevron = true,
                                        onClick = { onOpenDetail(skill) },
                                    )
                                }
                            }
                        }
                        item(key = "actions-${scope.name}") {
                            MochiListSection(header = "${scope.label} · 操作") {
                                group.forEach { skill ->
                                    MochiListRow(
                                        title = skill.name,
                                        value = "编辑 SKILL.md",
                                        onClick = { onEdit(skill, "SKILL.md") },
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    MochiListSectionFooter(
                        "技能按需加载：Agent 用 Skill 工具读取，你也可以把它附加到下一条消息。" +
                            "SKILL.md 是技能本体，同目录的其它文件会跟着一起分发。",
                    )
                }
            }
        } else {
            item { MochiListSectionFooter(detail.entry.path) }

            item {
                MochiListSection(header = "SKILL.md 预览") {
                    val preview = detail.body.lineSequence().take(SkillPreviewLines).joinToString("\n")
                    when {
                        detail.body.isBlank() && detail.entry.sizeLabel.isNotBlank() -> MochiListRow(
                            title = "读不到正文（可能是权限或文件被删除）。",
                            destructive = true,
                        )
                        preview.isBlank() -> MochiListRow(title = "SKILL.md 是空的。")
                        else -> SelectionContainer {
                            Text(
                                text = preview,
                                style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MochiTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                            )
                        }
                    }
                }
            }

            if (detail.tree.isEmpty()) {
                item { MochiListSectionFooter("这个目录里没有文件。点右上角的「新建文件」建一个。") }
            } else {
                item {
                    MochiListSection(header = "文件") {
                        SkillTree(
                            nodes = detail.tree,
                            depth = 0,
                            entry = detail.entry,
                            onEdit = onEdit,
                            onDeleteFile = { deleteTarget = it },
                        )
                    }
                }
            }

            item {
                MochiListSectionFooter(
                    "SKILL.md 是技能本体，引擎的 Skill 工具按这个名字加载，所以它的 name 字段" +
                        "必须和技能名一致；同目录的其它文件（含子目录）会跟着技能一起分发。",
                )
            }

            item {
                MochiListSection(header = "危险操作") {
                    MochiListRow(
                        title = "删除这个技能",
                        subtitle = "连整个目录一起删，包含上面列出的所有文件",
                        destructive = true,
                        onClick = { onDelete(detail.entry) },
                    )
                    MochiListRow(
                        title = "附加到下一步任务",
                        onClick = { onAttach(detail.entry) },
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        MochiDialog(
            visible = true,
            onDismissRequest = { showAddSheet = false },
            title = "添加技能",
            actions = persistentListOf(
                MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = { showAddSheet = false }),
            ),
        ) {
            MochiListSection {
                MochiListRow(
                    title = "手动添加",
                    subtitle = "粘贴一份 SKILL.md",
                    chevron = true,
                    onClick = {
                        showAddSheet = false
                        onNew()
                    },
                )
                MochiListRow(
                    title = "从文件导入",
                    subtitle = "选一份 SKILL.md 或 zip",
                    chevron = true,
                    onClick = {
                        showAddSheet = false
                        pickSkillFile.launch(SkillImportMimeTypes)
                    },
                )
                MochiListRow(
                    title = "从 URL 导入",
                    subtitle = "指向 SKILL.md 或 zip 的地址",
                    chevron = true,
                    onClick = {
                        showAddSheet = false
                        onNewUrl()
                    },
                )
            }
        }
    }

    state.createForm?.let { draft ->
        SkillCreateDialog(
            draft = draft,
            onChange = onCreateDraftChange,
            onConfirm = onCreate,
            onDismiss = onCancelCreate,
        )
    }

    state.urlDraft?.let { draft ->
        SkillUrlDialog(
            draft = draft,
            onChange = onUrlDraftChange,
            onConfirm = onUrlImport,
            onDismiss = onCancelUrl,
        )
    }

    state.editing?.let { target ->
        SkillEditDialog(
            target = target,
            onBodyChange = onBodyChange,
            onSave = onSave,
            onDismiss = requestCancelEdit,
        )
    }

    state.fileDraft?.let { draft ->
        SkillFileDialog(
            draft = draft,
            onChange = onFileDraftChange,
            onConfirm = onSaveFile,
            onDismiss = onCancelFile,
        )
    }

    deleteTarget?.let { file ->
        MochiConfirmationDialog(
            visible = true,
            onDismissRequest = { deleteTarget = null },
            title = "删除文件",
            message = "确定删除 ${file.relativePath} 吗？这个操作不可恢复。",
            actions = persistentListOf(
                MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = { deleteTarget = null }),
                MochiDialogAction(
                    "删除",
                    MochiDialogActionRole.Destructive,
                    onClick = {
                        deleteTarget = null
                        onDeleteFile(file.relativePath)
                    },
                ),
            ),
        )
    }

    MochiConfirmationDialog(
        visible = confirmDiscardEdit,
        onDismissRequest = { confirmDiscardEdit = false },
        title = "放弃未保存的改动？",
        message = "这个文件改过但还没保存，离开后改动会丢失。",
        actions = persistentListOf(
            MochiDialogAction("继续编辑", MochiDialogActionRole.Cancel, onClick = { confirmDiscardEdit = false }),
            MochiDialogAction(
                "放弃",
                MochiDialogActionRole.Destructive,
                onClick = {
                    confirmDiscardEdit = false
                    onCancelEdit()
                },
            ),
        ),
    )
}

@Composable
private fun SkillTree(
    nodes: List<SkillFileNode>,
    depth: Int,
    entry: SkillEntry,
    onEdit: (SkillEntry, String) -> Unit,
    onDeleteFile: (SkillFile) -> Unit,
) {
    nodes.forEach { node ->
        when (node) {
            is SkillFileNode.DirNode -> {
                var expanded by rememberSaveable(node.relativePath) { mutableStateOf(false) }
                MochiListRow(
                    title = node.name,
                    subtitle = "${countFiles(node.children)} 个文件",
                    value = if (expanded) "收起" else "展开",
                    modifier = Modifier.padding(start = (depth * 16).dp),
                    onClick = { expanded = !expanded },
                )
                if (expanded) {
                    SkillTree(node.children, depth + 1, entry, onEdit, onDeleteFile)
                }
            }

            is SkillFileNode.FileNode -> MochiListRow(
                title = node.file.name,
                subtitle = node.file.sizeLabel,
                value = "编辑",
                modifier = Modifier.padding(start = (depth * 16).dp),
                onClick = { onEdit(entry, node.file.relativePath) },
            )
        }
    }
}

private fun countFiles(nodes: List<SkillFileNode>): Int = nodes.sumOf { node ->
    when (node) {
        is SkillFileNode.FileNode -> 1
        is SkillFileNode.DirNode -> countFiles(node.children)
    }
}

@Composable
private fun SkillCreateDialog(
    draft: SkillCreateDraft,
    onChange: ((SkillCreateDraft) -> SkillCreateDraft) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val empty = draft.content.isBlank()
    val nameBroken = (draft.nameMissing || draft.nameInvalid) && !empty
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = "添加技能",
        actions = persistentListOf(
            MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = onDismiss),
            MochiDialogAction("保存", MochiDialogActionRole.Primary, enabled = draft.saveable, onClick = onConfirm),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            MochiTextField(
                value = draft.content,
                onValueChange = { value -> onChange { it.copy(content = value) } },
                placeholder = if (empty) SkillStore.starterTemplate else "SKILL.md 内容",
                singleLine = false,
                maxLines = 12,
                clearButton = false,
                textStyle = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when {
                    empty -> "把 name 里的 <技能名> 换成你自己的名字（只能用字母、数字、. _ -）"
                    draft.nameMissing -> "找不到名称：frontmatter 里必须有一行 name: <技能名>"
                    draft.nameInvalid -> "名称有非法字符：只能包含字母、数字、. _ -（1–64 个字符）"
                    draft.name.isNotBlank() -> "技能名称：${draft.name}"
                    else -> "粘贴完整的 SKILL.md 文件内容"
                },
                style = MochiTheme.textStyles.labelMedium,
                color = if (nameBroken) MochiTheme.colorScheme.error else MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            ScopePicker(scope = draft.scope, onScopeChange = { scope -> onChange { it.copy(scope = scope) } })
        }
    }
}

@Composable
private fun SkillUrlDialog(
    draft: SkillUrlDraft,
    onChange: ((SkillUrlDraft) -> SkillUrlDraft) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = "从 URL 导入",
        actions = persistentListOf(
            MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = onDismiss),
            MochiDialogAction("导入", MochiDialogActionRole.Primary, enabled = draft.ready, onClick = onConfirm),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            MochiTextField(
                value = draft.url,
                onValueChange = { value -> onChange { it.copy(url = value) } },
                placeholder = "链接",
                clearButton = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "支持 http(s)：指向一份 SKILL.md 就直接进确认框；指向 zip 压缩包" +
                    "（例如仓库的下载地址）会把里面每个 SKILL.md 都导入。",
                style = MochiTheme.textStyles.labelMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (draft.loading) {
                Text(
                    text = "正在下载…",
                    style = MochiTheme.textStyles.labelMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            ScopePicker(scope = draft.scope, onScopeChange = { scope -> onChange { it.copy(scope = scope) } })
        }
    }
}

@Composable
private fun ScopePicker(scope: SkillScope, onScopeChange: (SkillScope) -> Unit) {
    MochiListPickerRow(
        title = "保存位置",
        options = SkillScope.entries.map { it.label }.toImmutableList(),
        selectedIndex = SkillScope.entries.indexOf(scope).coerceAtLeast(0),
        onSelect = { index -> SkillScope.entries.getOrNull(index)?.let(onScopeChange) },
    )
}

@Composable
private fun SkillEditDialog(
    target: SkillEditTarget,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = target.fileName,
        actions = persistentListOf(
            MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = onDismiss),
            MochiDialogAction("保存", MochiDialogActionRole.Primary, enabled = target.saveable, onClick = onSave),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "${target.name} / ${target.relativePath}",
                style = MochiTheme.textStyles.labelMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            MochiTextField(
                value = target.body,
                onValueChange = onBodyChange,
                singleLine = false,
                maxLines = 14,
                clearButton = false,
                error = target.nameError,
                textStyle = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (target.empty) "内容为空：保存后会生成一个空文件。" else "当前 ${target.body.length} 字。",
                style = MochiTheme.textStyles.labelMedium,
                color = if (target.empty) MochiTheme.colorScheme.error else MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun SkillFileDialog(
    draft: SkillFileDraft,
    onChange: ((SkillFileDraft) -> SkillFileDraft) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var nameTouched by remember { mutableStateOf(false) }
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = "新建文件",
        actions = persistentListOf(
            MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = onDismiss),
            MochiDialogAction("创建", MochiDialogActionRole.Primary, enabled = draft.saveable, onClick = onConfirm),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            MochiTextField(
                value = draft.fileName,
                onValueChange = { value ->
                    nameTouched = true
                    onChange { it.copy(fileName = value) }
                },
                placeholder = "文件名",
                error = if (nameTouched) draft.nameError else null,
                clearButton = false,
                modifier = Modifier.fillMaxWidth(),
            )
            MochiTextField(
                value = draft.content,
                onValueChange = { value -> onChange { it.copy(content = value) } },
                placeholder = "内容",
                singleLine = false,
                maxLines = 8,
                clearButton = false,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Text(
                text = "文件会建在这个技能自己的目录里，跟着技能一起分发；" +
                    "名字里可以用 / 建子目录（例：reference/api.md）。",
                style = MochiTheme.textStyles.labelMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
    }
}
