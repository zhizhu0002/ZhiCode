package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import com.zhizhu.zhicode.UbuntuMirrorSource
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.AttachBrowserState
import com.zhizhu.zhicode.compose.model.ChoicePickerState
import com.zhizhu.zhicode.compose.model.CopySheetState
import com.zhizhu.zhicode.compose.model.FileEntry
import com.zhizhu.zhicode.compose.model.FileRoot
import com.zhizhu.zhicode.compose.model.PermissionRequest
import com.zhizhu.zhicode.compose.model.PlanApproval
import com.zhizhu.zhicode.compose.model.RiskLevel
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown
import com.zhizhu.zhicode.compose.ui.floatingNavSheetInset
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.theme.MochiTheme

/** 麻薯浮层宿主。 */
@Composable
internal fun MochiOverlayHost(state: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    MochiPermissionOverlay(
        request = state.permissionRequest,
        onDecision = viewModel::resolvePermission,
    )
    MochiPlanApprovalOverlay(
        plan = state.planApproval,
        onApprove = { viewModel.resolvePlan(true) },
        onRevise = { viewModel.resolvePlan(false) },
        onReviseWithFeedback = viewModel::resolvePlanWithFeedback,
    )
    MochiCopyOverlay(state.copySheet, viewModel::closeCopySheet, viewModel::copySheetAll)
    MochiChoiceOverlay(
        picker = state.choicePicker?.takeUnless { it.isActionMenu },
        onSubmit = viewModel::onSubmitSelection,
        onDismiss = viewModel::closeChoicePicker,
        onSubmitFreeForm = viewModel::onSubmitFreeForm,
    )
    MochiAttachOverlay(
        open = state.attachPickerOpen,
        browser = state.attachBrowser,
        onFilterChange = viewModel::updateAttachFilter,
        onNavigate = viewModel::attachNavigateTo,
        onSwitchRoot = viewModel::attachSwitchRoot,
        onPick = { entry -> viewModel.attachProjectFile(entry.path) },
        onDismiss = viewModel::closeAttachPicker,
    )
    MochiTaskOverlay(tasks = state.tasks, open = state.taskListOpen, onDismiss = viewModel::closeTaskList)
    MochiEnvironmentOverlay(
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
        onCopy = { viewModel.copyEnvironmentReport() },
    )
}

@Composable
private fun MochiPermissionOverlay(
    request: PermissionRequest?,
    onDecision: (String, Boolean, Boolean) -> Unit,
) {
    if (request == null) return
    var alwaysAllow by remember(request.id) { mutableStateOf(false) }
    MochiDialog(
        visible = true,
        onDismissRequest = { onDecision(request.id, false, false) },
        title = "工具授权",
        message = request.tool,
        actions = persistentListOf(
            MochiDialogAction("拒绝", MochiDialogActionRole.Cancel, onClick = { onDecision(request.id, false, false) }),
            MochiDialogAction("允许", MochiDialogActionRole.Primary, onClick = { onDecision(request.id, true, alwaysAllow) }),
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (request.subtitle.isNotBlank()) {
                Text(
                    text = request.subtitle,
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (request.riskLevel == RiskLevel.HIGH) {
                Text(
                    text = "高风险",
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.error,
                )
            }
            SelectionContainer {
                Text(
                    text = request.detail,
                    style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                MochiSwitch(checked = alwaysAllow, onCheckedChange = { alwaysAllow = it })
                Text(
                    text = "始终允许",
                    style = MochiTheme.textStyles.body,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MochiPlanApprovalOverlay(
    plan: PlanApproval?,
    onApprove: () -> Unit,
    onRevise: () -> Unit,
    onReviseWithFeedback: (String) -> Unit,
) {
    if (plan == null) return
    var feedback by remember(plan.id, plan.revision) { mutableStateOf("") }
    val sheet = rememberMochiSheetState()
    LaunchedEffect(plan.id) { sheet.show() }
    MochiSheet(state = sheet, onDismiss = onRevise) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp + floatingNavSheetInset()),
        ) {
            Text(
                text = "${plan.title} · revision ${plan.revision}",
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurface,
            )
            if (plan.path.isNotEmpty()) {
                Text(
                    text = plan.path,
                    style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Column(Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                ZhiMarkdown(source = plan.body)
                if (plan.permissionNote.isNotEmpty()) {
                    Text(
                        text = plan.permissionNote,
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            MochiTextField(
                value = feedback,
                onValueChange = { feedback = it },
                placeholder = "继续规划时填写反馈（可选）",
                singleLine = false,
                maxLines = 3,
                clearButton = false,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MochiButton(
                    onClick = { onReviseWithFeedback(feedback) },
                    style = MochiButtonStyle.Tonal,
                    modifier = Modifier.weight(1f),
                ) { Text("继续规划") }
                MochiButton(onClick = onApprove, modifier = Modifier.weight(1f)) { Text("批准并开始") }
            }
        }
    }
}

@Composable
private fun MochiCopyOverlay(sheet: CopySheetState?, onDismiss: () -> Unit, onCopyAll: () -> Unit) {
    val state = rememberMochiSheetState()
    LaunchedEffect(sheet) { if (sheet != null) state.show() else state.hide() }
    val shown = sheet ?: return
    MochiSheet(state = state, onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp + floatingNavSheetInset()),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = shown.title,
                    style = MochiTheme.textStyles.titleMedium,
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                MochiButton(onClick = onCopyAll, style = MochiButtonStyle.Text) { Text("复制全部") }
            }
            SelectionContainer {
                Text(
                    text = shown.text,
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MochiChoiceOverlay(
    picker: ChoicePickerState?,
    onSubmit: (List<Int>) -> Unit,
    onDismiss: () -> Unit,
    onSubmitFreeForm: (String) -> Unit,
) {
    if (picker == null) return
    var freeForm by remember(picker) { mutableStateOf(picker.initialFreeForm) }
    var single by remember(picker) { mutableStateOf(picker.options.indexOfFirst { it.checked }) }
    var multiple by remember(picker) {
        mutableStateOf(picker.options.indices.filter { picker.options[it].checked }.toSet())
    }
    val selected = if (picker.multiSelect) multiple else if (single >= 0) setOf(single) else emptySet()
    val usingFreeForm = freeForm.isNotBlank()

    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = picker.title,
        message = picker.prompt.takeIf { it.isNotBlank() },
        actions = persistentListOf(
            MochiDialogAction(picker.cancelLabel, MochiDialogActionRole.Cancel, onClick = onDismiss),
            MochiDialogAction(
                label = picker.submitLabel,
                role = MochiDialogActionRole.Primary,
                enabled = usingFreeForm || selected.isNotEmpty(),
                onClick = { if (usingFreeForm) onSubmitFreeForm(freeForm) else onSubmit(selected.sorted()) },
            ),
        ),
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            picker.options.forEachIndexed { index, option ->
                val checked = index in selected && !usingFreeForm
                MochiListRow(
                    title = option.label,
                    subtitle = option.detail.takeIf { it.isNotBlank() },
                    checked = checked,
                    onClick = {
                        freeForm = ""
                        if (picker.multiSelect) {
                            multiple = if (index in multiple) multiple - index else multiple + index
                        } else {
                            single = index
                        }
                    },
                )
            }
        }
        if (picker.allowFreeForm) {
            MochiTextField(
                value = freeForm,
                onValueChange = { freeForm = it },
                placeholder = picker.freeFormHint,
                singleLine = picker.freeFormSingleLine,
                maxLines = if (picker.freeFormSingleLine) 1 else 4,
                clearButton = false,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun MochiAttachOverlay(
    open: Boolean,
    browser: AttachBrowserState,
    onFilterChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onSwitchRoot: (FileRoot) -> Unit,
    onPick: (FileEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberMochiSheetState()
    LaunchedEffect(open) { if (open) sheet.show() else sheet.hide() }
    MochiSheet(state = sheet, onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp + floatingNavSheetInset()),
        ) {
            Text(
                text = "附加项目文件",
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurface,
            )
            MochiListSection(header = "位置") {
                FileRoot.entries.forEach { root ->
                    MochiListRow(
                        title = root.label,
                        checked = browser.root == root,
                        onClick = { onSwitchRoot(root) },
                    )
                }
            }
            MochiTextField(
                value = browser.filter,
                onValueChange = onFilterChange,
                placeholder = "过滤当前目录",
                clearButton = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            if (browser.note.isNotBlank()) {
                Text(
                    text = browser.note,
                    style = MochiTheme.textStyles.bodySmall,
                    color = MochiTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                if (browser.visibleEntries.isEmpty()) {
                    MochiListSectionFooter(
                        when {
                            browser.filter.isNotBlank() -> "没有匹配文件"
                            browser.note.isNotBlank() -> browser.note
                            else -> "目录为空"
                        },
                    )
                } else {
                    browser.visibleEntries.forEach { entry ->
                        MochiListRow(
                            title = entry.name,
                            value = if (entry.directory) null else entry.size.toString(),
                            chevron = entry.directory,
                            onClick = { if (entry.directory) onNavigate(entry.path) else onPick(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MochiTaskOverlay(tasks: List<AgentTask>, open: Boolean, onDismiss: () -> Unit) {
    val sheet = rememberMochiSheetState()
    LaunchedEffect(open) { if (open) sheet.show() else sheet.hide() }
    MochiSheet(state = sheet, onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 560.dp)
                .padding(bottom = 12.dp + floatingNavSheetInset()),
        ) {
            Text(
                text = "${tasks.count { it.state == TaskState.DONE }} / ${tasks.size} 已完成",
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Column(
                Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                tasks.forEach { task ->
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            text = task.title,
                            style = MochiTheme.textStyles.bodyLarge,
                            color = MochiTheme.colorScheme.onSurface,
                        )
                        if (task.detail.isNotBlank()) {
                            ZhiMarkdown(task.detail, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            MochiButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("完成") }
        }
    }
}

@Composable
private fun MochiEnvironmentOverlay(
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
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = "环境自检",
        message = "Ubuntu 24.04 · ${if (runtimeReady) "已就绪" else "未安装"}",
        actions = persistentListOf(
            MochiDialogAction("复制报告", MochiDialogActionRole.Default, onClick = onCopy),
            if (runtimeReady) {
                MochiDialogAction("修复", MochiDialogActionRole.Default, onClick = onRepair)
            } else {
                MochiDialogAction("关闭", MochiDialogActionRole.Cancel, onClick = onDismiss)
            },
            MochiDialogAction(
                label = if (runtimeReady) "重新安装" else "安装",
                role = MochiDialogActionRole.Primary,
                enabled = !installing && (runtimeReady || selected != null),
                onClick = onInstall,
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!installing) {
                UbuntuMirrorSource.entries.forEach { mirror ->
                    MochiListRow(
                        title = mirror.displayName,
                        subtitle = mirror.summary,
                        checked = selected == mirror,
                        onClick = { onSelectMirror(mirror.id) },
                    )
                }
            }
            if (installing) {
                MochiProgressBar(progress = progress.coerceIn(0, 100) / 100f)
                Text(
                    text = "$progress% · $message",
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurface,
                )
            } else if (message.isNotBlank()) {
                Text(
                    text = message,
                    style = MochiTheme.textStyles.bodyMedium,
                    color = MochiTheme.colorScheme.onSurface,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "诊断报告",
                    style = MochiTheme.textStyles.titleMedium,
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                MochiButton(onClick = onRefresh, style = MochiButtonStyle.Text) { Text("重新检测") }
            }
            SelectionContainer {
                Text(
                    text = report.ifBlank { "（无内容）" },
                    style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
