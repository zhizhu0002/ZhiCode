package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.UbuntuMirrorSource
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.AttachBrowserState
import com.zhizhu.zhicode.compose.model.ChoicePickerState
import com.zhizhu.zhicode.compose.model.CopySheetState
import com.zhizhu.zhicode.compose.model.FileEntry
import com.zhizhu.zhicode.compose.model.FileRoot
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.compose.ui.floatingNavSheetInset
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown

/** 消息操作项。 */
private data class M3eMessageAction(
    val label: String,
    val icon: androidx.compose.ui.graphics.painter.Painter,
    val destructive: Boolean = false,
)

/** 按文案取图标与危险标记。 */
@Composable
private fun m3eMessageActions(labels: List<String>): List<M3eMessageAction> = labels.map { label ->
    when {
        label.contains("删除") -> M3eMessageAction(label, ZhiIcons.delete, destructive = true)
        label.contains("重新生成") -> M3eMessageAction(label, ZhiIcons.refresh)
        label.contains("编辑") -> M3eMessageAction(label, ZhiIcons.edit)
        label.contains("再次发送") -> M3eMessageAction(label, ZhiIcons.send)
        else -> M3eMessageAction(label, ZhiIcons.copy)
    }
}

/** 消息操作面板：分段列表 + 图标，删除项走 errorContainer。 */
@Composable
internal fun M3eMessageActionSheet(
    labels: List<String>,
    open: Boolean,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val actions = m3eMessageActions(labels)
    M3eSheetHost(open = open, onDismissRequest = onDismiss) {
        M3eSegmentedColumn(modifier = Modifier.padding(bottom = 8.dp + floatingNavSheetInset())) {
            actions.forEachIndexed { index, action ->
                M3eSegmentedItem(
                    index = index,
                    count = actions.size,
                    onClick = {
                        onSelect(index)
                        onDismiss()
                    },
                    containerColor = if (action.destructive) scheme.errorContainer else scheme.surfaceContainerLow,
                    contentColor = if (action.destructive) scheme.onErrorContainer else scheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        androidx.compose.material3.Icon(
                            painter = action.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(action.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun M3eCopyOverlay(sheet: CopySheetState?, onDismiss: () -> Unit, onCopyAll: () -> Unit) {
    // 退场时 sheet 已为 null，内容仍需保留到抽屉滑完。
    val shown = rememberLastNonNull(sheet) ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(sheet) {
        if (sheet != null) {
            visible = true
        } else if (visible) {
            sheetState.hide()
            visible = false
        }
    }
    val latestDismiss by rememberUpdatedState(onDismiss)
    if (!visible) return
    ModalBottomSheet(onDismissRequest = latestDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp + floatingNavSheetInset())) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(shown.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onCopyAll) { Text("复制全部") }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Text(
                        shown.text,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun M3eChoiceOverlay(
    picker: ChoicePickerState?,
    onSubmit: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
    onSubmitFreeForm: (String) -> Unit,
) {
    if (picker == null) return
    var freeForm by remember(picker) { mutableStateOf(picker.initialFreeForm) }
    var single by remember(picker) { mutableStateOf(picker.options.indexOfFirst { it.checked }) }
    var multiple by remember(picker) { mutableStateOf(picker.options.indices.filter { picker.options[it].checked }.toSet()) }
    val selected = if (picker.multiSelect) multiple else if (single >= 0) setOf(single) else emptySet()
    val usingFreeForm = freeForm.isNotBlank()
    M3eDialogShell(
        title = picker.title,
        onDismissRequest = onDismiss,
        prompt = picker.prompt.takeIf { it.isNotBlank() },
        // 自由输入框固定在底部，不随选项列表滚走。
        footer = if (!picker.allowFreeForm) null else {
            {
                M3eDialogTextField(
                    value = freeForm,
                    onValueChange = { freeForm = it },
                    hint = picker.freeFormHint,
                    singleLine = picker.freeFormSingleLine,
                )
            }
        },
        actions = {
            TextButton(onClick = onDismiss) { Text(picker.cancelLabel) }
            Button(
                enabled = usingFreeForm || selected.isNotEmpty(),
                onClick = { if (usingFreeForm) onSubmitFreeForm(freeForm) else onSubmit(selected.sorted()) },
            ) { Text(picker.submitLabel) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            picker.options.forEachIndexed { index, option ->
                val checked = index in selected && !usingFreeForm
                Surface(
                    color = if (checked) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().toggleable(value = checked, onValueChange = {
                        freeForm = ""
                        if (picker.multiSelect) multiple = if (index in multiple) multiple - index else multiple + index
                        else single = index
                    }),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (picker.multiSelect) Checkbox(checked, onCheckedChange = null) else RadioButton(checked, onClick = null)
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(
                                option.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (option.detail.isNotBlank()) {
                                Text(
                                    option.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 抽屉外壳，退场时等滑完再移出组合。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun M3eSheetHost(
    open: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open) {
            visible = true
        } else if (visible) {
            sheetState.hide()
            visible = false
        }
    }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    if (!visible) return
    ModalBottomSheet(onDismissRequest = latestDismiss, sheetState = sheetState, content = content)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3eTaskOverlay(tasks: List<AgentTask>, open: Boolean, onDismiss: () -> Unit) {
    val complete = tasks.count { it.state == TaskState.DONE }
    M3eSheetHost(open = open, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(max = 560.dp).padding(bottom = 12.dp + floatingNavSheetInset())) {
            Text("$complete / ${tasks.size} 已完成", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tasks) { task ->
                    M3eSegmentedItem(0, 1) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                M3eTaskStatusIndicator(state = task.state)
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            if (task.detail.isNotBlank()) ZhiMarkdown(task.detail, modifier = Modifier.padding(start = 24.dp, top = 6.dp))
                        }
                    }
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("完成") }
        }
    }
}

@Composable
internal fun M3eEnvironmentOverlay(
    open: Boolean,
    report: String,
    runtimeReady: Boolean,
    installing: Boolean,
    progress: Int,
    message: String,
    selectedMirrorId: String,
    onSelectMirror: (String) -> Unit,
    onDismiss: () -> Unit,
    onInstall: () -> Unit,
    onRepair: () -> Unit,
    onRefresh: () -> Unit,
    onCopy: () -> Unit,
) {
    if (!open) return
    val selected = UbuntuMirrorSource.findById(selectedMirrorId)
    M3eDialogShell(
        title = "环境自检",
        onDismissRequest = onDismiss,
        prompt = "Ubuntu 24.04 · ${if (runtimeReady) "已就绪" else "未安装"}",
        actions = {
            // 只有「关闭」是无副作用的；安装与修复都会改运行时状态。
            TextButton(onClick = onCopy) { Text("复制报告") }
            if (runtimeReady) TextButton(onClick = onRepair) { Text("修复") }
            TextButton(onClick = onDismiss) { Text("关闭") }
            Button(onClick = onInstall, enabled = !installing && (runtimeReady || selected != null)) {
                Text(if (runtimeReady) "重新安装" else "安装")
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!installing) UbuntuMirrorSource.entries.forEach { mirror ->
                Row(
                    Modifier.fillMaxWidth().toggleable(value = selected == mirror, onValueChange = { onSelectMirror(mirror.id) }).padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected == mirror, onClick = null)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(mirror.displayName, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            mirror.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (installing) {
                // M3E 波浪形进度条，波峰随进度推进
                androidx.compose.material3.LinearWavyProgressIndicator(
                    progress = { progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("$progress% · $message", style = MaterialTheme.typography.bodyMedium)
            } else if (message.isNotBlank()) {
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("诊断报告", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onRefresh) { Text("重新检测") }
            }
            SelectionContainer {
                Text(
                    report.ifBlank { "（无内容）" },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun M3eAttachOverlay(
    open: Boolean,
    browser: AttachBrowserState,
    onFilterChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onSwitchRoot: (FileRoot) -> Unit,
    onPick: (FileEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    M3eSheetHost(open = open, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(max = 600.dp).padding(bottom = 8.dp + floatingNavSheetInset())) {
            Text("附加项目文件", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FileRoot.entries.forEach { root ->
                    if (browser.root == root) Button(onClick = { onSwitchRoot(root) }) { Text(root.label) }
                    else OutlinedButton(onClick = { onSwitchRoot(root) }) { Text(root.label) }
                }
            }
            val parts = browser.path.split('/').filter { it.isNotBlank() }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onSwitchRoot(browser.root) }) { Text(browser.root.label) }
                var prefix = ""
                parts.forEach { part ->
                    prefix += "/$part"
                    val target = prefix
                    Text("/")
                    TextButton(onClick = { onNavigate(target) }) { Text(part) }
                }
            }
            OutlinedTextField(browser.filter, onFilterChange, label = { Text("过滤当前目录") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (browser.note.isNotBlank()) Text(browser.note, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
            LazyColumn(Modifier.weight(1f, fill = false).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(browser.visibleEntries, key = { it.path }) { entry ->
                    M3eSegmentedItem(0, 1, onClick = { if (entry.directory) onNavigate(entry.path) else onPick(entry) }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(if (entry.directory) ZhiIcons.directory else ZhiIcons.file, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(entry.name, modifier = Modifier.weight(1f).padding(start = 12.dp))
                            if (!entry.directory) Text(entry.size.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (browser.visibleEntries.isEmpty()) item {
                    Text(
                        when {
                            browser.filter.isNotBlank() -> "没有匹配文件"
                            browser.note.isNotBlank() -> browser.note
                            else -> "目录为空"
                        },
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun M3eOverlayHost(state: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    M3eCopyOverlay(state.copySheet, viewModel::closeCopySheet, viewModel::copySheetAll)
    M3eChoiceOverlay(state.choicePicker?.takeUnless { it.isActionMenu }, viewModel::onSubmitSelection, viewModel::closeChoicePicker, viewModel::onSubmitFreeForm)
    M3eAttachOverlay(state.attachPickerOpen, state.attachBrowser, viewModel::updateAttachFilter, viewModel::attachNavigateTo, viewModel::attachSwitchRoot, { viewModel.attachProjectFile(it.path) }, viewModel::closeAttachPicker)
    M3eTaskOverlay(state.tasks, state.taskListOpen, viewModel::closeTaskList)
    M3eEnvironmentOverlay(
        open = state.environmentOpen,
        report = state.environmentReport,
        runtimeReady = state.runtimeReady,
        installing = state.runtimeInstalling,
        progress = state.runtimeProgress,
        message = state.runtimeMessage,
        selectedMirrorId = state.ubuntuMirrorId,
        onSelectMirror = viewModel::selectUbuntuMirror,
        onDismiss = viewModel::closeEnvironment,
        onInstall = viewModel::installRuntime,
        onRepair = viewModel::repairRuntime,
        onRefresh = viewModel::refreshEnvironmentReport,
        onCopy = viewModel::copyEnvironmentReport,
    )
}
