package com.zhizhu.zhicode.compose.ui.skin.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.MemoryEditor
import com.zhizhu.zhicode.compose.model.MemoryFile
import com.zhizhu.zhicode.compose.model.MemoryState
import com.zhizhu.zhicode.compose.ui.ZhiTextField
import com.zhizhu.zhicode.compose.ui.settings.SettingsGroup
import com.zhizhu.zhicode.compose.ui.settings.SettingsLoadingHint
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageKey
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageStack
import com.zhizhu.zhicode.compose.ui.settings.SettingsSubPage
import com.zhizhu.zhicode.compose.ui.rememberActionBusy
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MemoryPage(
    state: MemoryState?,
    onDismiss: () -> Unit,
    onEdit: (MemoryFile) -> Unit,
    onMigrateLegacy: (MemoryFile) -> Unit = {},
    onRunInit: () -> Unit,
    onBodyChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
) {
    if (state == null) return
    val editing = state.editing
    // 退出动画期间离场页仍在绘制，那时 editing 已经是 null —— 见 rememberLastNonNull 的说明。
    val shownEditing = rememberLastNonNull(editing)

    // 有未保存的改动时，返回先问一次（顶栏返回、边缘滑动、系统返回都走 onBack）。
    // 判定来自 MemoryEditor.dirty —— 界面不自己记快照，否则保存成功后仍会以为还脏。
    var confirmDiscard by remember { mutableStateOf(false) }
    val dirty = editing?.dirty == true
    val requestExit: () -> Unit = {
        if (dirty) confirmDiscard = true else onCancelEdit()
    }

    SettingsPageStack(
        // 路径含最底下那一页：栈要靠整条路径算层级与方向。
        path = listOf(
            SettingsPageKey("memory.list", 0),
            if (editing != null) SettingsPageKey("memory.editor", 1) else null,
        ).filterNotNull(),
        onBack = if (editing == null) onDismiss else requestExit,
    ) { key ->
        // ⚠️ 分支必须看**正在渲染的那一页**（key），不能看当前状态。
        val open = if (key.id == "memory.editor") shownEditing else null
        if (open == null) {
            SettingsSubPage(
                title = "指令文件 · AGENTS.md",
                onBack = onDismiss,
                action = "完善" to onRunInit,
            ) {
                MemoryFileList(
                    state = state,
                    onEdit = onEdit,
                    onMigrateLegacy = onMigrateLegacy,
                )
            }
        } else {
            SettingsSubPage(
                title = open.title,
                onBack = requestExit,
                action = "保存" to onSave,
                actionEnabled = !rememberActionBusy("memory.save"),
            ) {
                MemoryEditorBody(
                    editing = open,
                    onBodyChange = onBodyChange,
                )
            }
        }
    }

    UnsavedChangesDialog(
        visible = confirmDiscard,
        onKeepEditing = { confirmDiscard = false },
        onDiscard = {
            confirmDiscard = false
            onCancelEdit()
        },
    )
}

@Composable
private fun MemoryFileList(
    state: MemoryState,
    onEdit: (MemoryFile) -> Unit,
    onMigrateLegacy: (MemoryFile) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Column {
        Text(
            text = "全局与项目级 AGENTS.md 会由 Pi 在启动或重载后自动注入上下文。",
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        )

        SettingsGroup("AGENTS.md") {
            if (state.files.isEmpty()) {
                SettingsLoadingHint()
            } else state.files.forEach { file ->
                BasicComponent(
                    title = file.scope.label,
                    titleColor = BasicComponentDefaults.titleColor(
                        color = if (file.exists) scheme.onBackground else scheme.onSurfaceVariantSummary,
                    ),
                    summary = "${file.sizeLabel} · ${file.path}",
                    summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                    endActions = {
                        Text(
                            text = if (file.exists) "编辑" else "创建",
                            color = scheme.primary,
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    },
                    onClick = { onEdit(file) },
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        val legacyFiles = state.files.filter { !it.exists && it.legacyPath != null }
        if (legacyFiles.isNotEmpty()) {
            SettingsGroup("旧版兼容迁移") {
                legacyFiles.forEach { file ->
                    BasicComponent(
                        title = "从 ${file.scope.label.substringBefore(' ')} ZhiCode.md 迁移",
                        summary = file.legacyPath.orEmpty(),
                        summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                        endActions = {
                            Text(
                                text = "迁移",
                                color = scheme.primary,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                        },
                        onClick = { onMigrateLegacy(file) },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }

        val extraContext = state.contextFiles.filter { path -> state.files.none { it.path == path } }
        if (extraContext.isNotEmpty()) {
            SettingsGroup("Pi 额外发现的上下文文件") {
                extraContext.forEach { path ->
                    BasicComponent(
                        title = path.substringAfterLast('/'),
                        summary = path,
                        summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                        endActions = {
                            Text(
                                text = "自动加载",
                                color = scheme.onSurfaceVariantSummary,
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryEditorBody(
    editing: MemoryEditor,
    onBodyChange: (String) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Column {
        Text(
            text = editing.path,
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        )
        // 与设置主页同形态：编辑区放进分组卡（分组卡 insideMargin=0，行自带边距）。
        // 滚动由外层 SettingsSubPage 负责，这里不再套滚动容器。
        SettingsGroup("内容") {
            ZhiTextField(
                value = editing.body,
                onValueChange = onBodyChange,
                label = "AGENTS.md",
                useLabelAsPlaceholder = false,
                singleLine = false,
                minLines = 12,
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        Text(
            text = if (editing.empty) {
                "内容为空。建议写清楚：构建/测试命令、目录结构、项目约定。"
            } else {
                "当前 ${editing.body.length} 字"
            },
            color = if (editing.empty) scheme.error else scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
