@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.PiPluginEntry
import com.zhizhu.zhicode.compose.model.PiPluginInstallDraft
import com.zhizhu.zhicode.compose.model.PiPluginResourceType
import com.zhizhu.zhicode.compose.model.PiPluginScope
import com.zhizhu.zhicode.compose.model.PiPluginSourceKind
import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.PiStandaloneExtension
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.compose.ui.expandIn
import com.zhizhu.zhicode.compose.ui.expandOut
import com.zhizhu.zhicode.compose.ui.rememberActionBusy
import com.zhizhu.zhicode.compose.ui.skinMotion

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3ePiPluginsPage(
    state: PiPluginsState?,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenDetail: (PiPluginEntry) -> Unit,
    onCloseDetail: () -> Unit,
    onOpenInstall: (PiPluginScope) -> Unit,
    onInstallDraftChange: ((PiPluginInstallDraft) -> PiPluginInstallDraft) -> Unit,
    onConfirmInstall: () -> Unit,
    onCancelInstall: () -> Unit,
    onImportDocument: (Uri, PiPluginScope) -> Unit,
    onImportTree: (Uri, PiPluginScope) -> Unit,
    onToggleEnabled: (PiPluginEntry) -> Unit,
    onToggleResourceType: (PiPluginEntry, PiPluginResourceType) -> Unit,
    onToggleStandalone: (PiStandaloneExtension) -> Unit,
    onDeleteStandalone: (PiStandaloneExtension) -> Unit,
    onUpdate: (PiPluginEntry) -> Unit,
    onUpdateAll: () -> Unit,
    onRemove: (PiPluginEntry) -> Unit,
    onInstallGit: () -> Unit,
    onDismissGitPrompt: () -> Unit,
    onSetProjectTrusted: (Boolean) -> Unit,
    onOpenMarket: () -> Unit,
) {
    if (state == null) return

    var showAddDialog by remember { mutableStateOf(false) }
    var importScope by rememberSaveable { mutableStateOf(PiPluginScope.USER) }
    var removeTarget by remember { mutableStateOf<PiPluginEntry?>(null) }
    var deleteStandaloneTarget by remember { mutableStateOf<PiStandaloneExtension?>(null) }

    val pickDocument = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { onImportDocument(it, importScope) } }

    val pickDirectory = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> uri?.let { onImportTree(it, importScope) } }

    val shownDetail = rememberLastNonNull(state.detail)
    val opBusy = rememberActionBusy("piPlugins.op") || state.busyAction != null

    val onBack: () -> Unit = when {
        state.installDraft != null -> onCancelInstall
        state.detail != null -> onCloseDetail
        else -> onDismiss
    }
    BackHandler(enabled = state.detail != null || state.installDraft != null, onBack = onBack)

    val page = if (state.detail == null) M3ePage("piPlugins.list", 0) else M3ePage("piPlugins.detail", 1)
    M3ePageStack(page) { shown ->
        val detail = if (shown.id == "piPlugins.detail") shownDetail else null
        if (detail == null) {
            M3eSubPageScaffold(
                title = "Pi 插件",
                onBack = onDismiss,
                actions = {
                    TextButton(onClick = onOpenMarket, enabled = !opBusy) { Text("市场") }
                    if (state.plugins.any { it.sourceKind != PiPluginSourceKind.LOCAL }) {
                        TextButton(onClick = onUpdateAll, enabled = !opBusy) {
                            Text(if (opBusy) "处理中…" else "更新")
                        }
                    }
                    TextButton(onClick = { showAddDialog = true }, enabled = !opBusy) { Text("添加") }
                },
            ) { padding, _ ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState()),
                ) {
                    M3ePiPluginListBody(
                        state = state,
                        opBusy = opBusy,
                        onQueryChange = onQueryChange,
                        onOpenDetail = onOpenDetail,
                        onToggleEnabled = onToggleEnabled,
                        onUpdate = onUpdate,
                        onRequestRemove = { removeTarget = it },
                        onToggleStandalone = onToggleStandalone,
                        onRequestDeleteStandalone = { deleteStandaloneTarget = it },
                        onSetProjectTrusted = onSetProjectTrusted,
                    )
                }
            }
        } else {
            M3eSubPageScaffold(
                title = detail.displayName,
                subtitle = detail.source,
                onBack = onCloseDetail,
            ) { padding, _ ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState()),
                ) {
                    M3ePiPluginDetailBody(
                        entry = detail,
                        busy = opBusy,
                        onToggleEnabled = { onToggleEnabled(detail) },
                        onToggleResourceType = { type -> onToggleResourceType(detail, type) },
                        onUpdate = { onUpdate(detail) },
                        onRequestRemove = { removeTarget = detail },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        M3eAddPiPluginDialog(
            scope = importScope,
            hasProject = state.projectPath.isNotBlank(),
            onScopeChange = { importScope = it },
            onDismiss = { showAddDialog = false },
            onInstallCommand = {
                showAddDialog = false
                onOpenInstall(importScope)
            },
            onImportArchiveOrFile = {
                showAddDialog = false
                pickDocument.launch(arrayOf("*/*"))
            },
            onImportFolder = {
                showAddDialog = false
                pickDirectory.launch(null)
            },
        )
    }

    state.installDraft?.let { draft ->
        M3eDialogShell(
            title = "安装 Pi 插件",
            onDismissRequest = onCancelInstall,
            actions = {
                TextButton(onClick = onCancelInstall) { Text("取消") }
                Button(onClick = onConfirmInstall, enabled = draft.ready && !opBusy) {
                    Text(if (opBusy) "安装中…" else "安装")
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.projectPath.isNotBlank()) {
                    M3eScopeSelector(
                        scope = draft.scope,
                        onSelect = { s -> onInstallDraftChange { it.copy(scope = s, error = null) } },
                    )
                }
                OutlinedTextField(
                    value = draft.source,
                    onValueChange = { v -> onInstallDraftChange { it.copy(source = v, error = null) } },
                    label = { Text("npm:@scope/pkg / git:github.com/... / 本地路径") },
                    singleLine = true,
                    isError = !draft.error.isNullOrBlank(),
                    supportingText = draft.error?.let { err -> { Text(err) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    state.gitPrompt?.let { prompt ->
        M3eDialogShell(
            title = "需要安装 Git",
            onDismissRequest = onDismissGitPrompt,
            actions = {
                TextButton(onClick = onDismissGitPrompt) { Text("取消") }
                Button(onClick = onInstallGit, enabled = !opBusy) {
                    Text(if (opBusy) "安装中…" else "安装 Git 并继续")
                }
            },
        ) {
            Text(
                text = "${prompt.message}。\n是否通过内置 Ubuntu apt 源自动安装 git 后继续执行？",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    removeTarget?.let { target ->
        M3eDialogShell(
            title = "移除插件",
            onDismissRequest = { removeTarget = null },
            actions = {
                TextButton(onClick = { removeTarget = null }) { Text("取消") }
                Button(
                    onClick = {
                        removeTarget = null
                        onRemove(target)
                    },
                ) { Text("移除") }
            },
        ) {
            Text("确定从 Pi 配置移除「${target.displayName}」？")
        }
    }

    deleteStandaloneTarget?.let { ext ->
        M3eDialogShell(
            title = "删除扩展文件",
            onDismissRequest = { deleteStandaloneTarget = null },
            actions = {
                TextButton(onClick = { deleteStandaloneTarget = null }) { Text("取消") }
                Button(
                    onClick = {
                        deleteStandaloneTarget = null
                        onDeleteStandalone(ext)
                    },
                ) { Text("删除") }
            },
        ) {
            Text("确定永久删除「${ext.displayName}」？")
        }
    }
}

@Composable
private fun M3ePiPluginListBody(
    state: PiPluginsState,
    opBusy: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenDetail: (PiPluginEntry) -> Unit,
    onToggleEnabled: (PiPluginEntry) -> Unit,
    onUpdate: (PiPluginEntry) -> Unit,
    onRequestRemove: (PiPluginEntry) -> Unit,
    onToggleStandalone: (PiStandaloneExtension) -> Unit,
    onRequestDeleteStandalone: (PiStandaloneExtension) -> Unit,
    onSetProjectTrusted: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = skinMotion()
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        AnimatedVisibility(
            visible = !state.busyAction.isNullOrBlank(),
            enter = motion.expandIn(),
            exit = motion.expandOut(),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
                shape = m3eSegmentShape(0, 1),
                color = scheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LoadingIndicator(modifier = Modifier.size(18.dp))
                    Text(
                        text = state.busyAction.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSecondaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (state.projectPath.isNotBlank() &&
            (state.plugins.any { it.scope == PiPluginScope.PROJECT } ||
                state.standaloneExtensions.any { it.scope == PiPluginScope.PROJECT })
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 4.dp),
                shape = m3eSegmentShape(0, 1),
                color = scheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("信任当前项目级插件", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (state.projectTrusted) "Pi 会话启动时自动加载项目内 .pi 插件" else "未信任时将忽略项目 .pi 配置",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.projectTrusted, onCheckedChange = onSetProjectTrusted)
                }
            }
        }

        when {
            state.loading -> Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LoadingIndicator(modifier = Modifier.size(M3eDimens.IconSmall))
                Text("正在读取…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
            state.plugins.isEmpty() && state.standaloneExtensions.isEmpty() -> M3ePiPluginEmptyState()
            else -> {
                val total = state.plugins.size + state.standaloneExtensions.size
                Text(
                    text = "$total 个插件 · ${state.enabledCount} 个已启用",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
                )

                if (state.plugins.size > 3) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        label = { Text("筛选插件（名称 / 来源 / 说明）") },
                        singleLine = true,
                        leadingIcon = { Icon(ZhiIcons.search, contentDescription = null, modifier = Modifier.size(M3eDimens.IconSmall)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
                    )
                }

                val visible = state.visiblePlugins
                if (visible.isEmpty() && state.plugins.isNotEmpty()) {
                    Text(
                        text = "没有匹配「${state.query}」的插件。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
                    )
                }
                visible.forEach { entry ->
                    M3ePiPluginCard(
                        entry = entry,
                        opBusy = opBusy,
                        onOpenDetail = { onOpenDetail(entry) },
                        onToggle = { onToggleEnabled(entry) },
                        onUpdate = { onUpdate(entry) },
                        onRemove = { onRequestRemove(entry) },
                    )
                }

                if (state.standaloneExtensions.isNotEmpty()) {
                    M3eSectionHeader("自动发现扩展")
                    M3eSegmentedColumn {
                        state.standaloneExtensions.forEachIndexed { idx, ext ->
                            M3eSegmentedItem(idx, state.standaloneExtensions.size) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ext.displayName, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "${if (ext.scope == PiPluginScope.PROJECT) "项目级" else "用户级"} · ${ext.relativePath}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = ext.enabled,
                                        onCheckedChange = { if (!opBusy) onToggleStandalone(ext) },
                                        enabled = !opBusy,
                                    )
                                    TextButton(onClick = { onRequestDeleteStandalone(ext) }, enabled = !opBusy) {
                                        Text("删除", color = scheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun M3ePiPluginCard(
    entry: PiPluginEntry,
    opBusy: Boolean,
    onOpenDetail: () -> Unit,
    onToggle: () -> Unit,
    onUpdate: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 4.dp),
        shape = m3eSegmentShape(0, 1),
        color = scheme.surfaceContainer,
        onClick = onOpenDetail,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (entry.version.isNotBlank()) "${entry.displayName} v${entry.version}" else entry.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (entry.enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(6.dp)
                            .background(
                                color = if (entry.enabled) scheme.primary else scheme.error,
                                shape = CircleShape,
                            ),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    M3ePluginPill(entry.sourceKind.label)
                    M3ePluginPill(if (entry.scope == PiPluginScope.PROJECT) "项目级" else "用户级")
                    if (!entry.installed) M3ePluginPill("未下载")
                }
                val subtitle = entry.description.ifBlank { m3eResourceSummaryText(entry) }.ifBlank { entry.source }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = entry.enabled, onCheckedChange = { if (!opBusy) onToggle() }, enabled = !opBusy)
            Box {
                TextButton(onClick = { menuOpen = true }) {
                    Icon(ZhiIcons.more, contentDescription = "更多操作", modifier = Modifier.size(M3eDimens.IconSmall))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("详情与资源过滤") }, onClick = { menuOpen = false; onOpenDetail() })
                    if (entry.sourceKind != PiPluginSourceKind.LOCAL) {
                        DropdownMenuItem(text = { Text("检查更新") }, onClick = { menuOpen = false; onUpdate() })
                    }
                    DropdownMenuItem(text = { Text("移除") }, onClick = { menuOpen = false; onRemove() })
                }
            }
        }
    }
}

@Composable
private fun M3ePiPluginDetailBody(
    entry: PiPluginEntry,
    busy: Boolean,
    onToggleEnabled: () -> Unit,
    onToggleResourceType: (PiPluginResourceType) -> Unit,
    onUpdate: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        M3eSectionHeader("插件状态")
        M3eSegmentedColumn {
            M3eSegmentedItem(0, 2) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("启用此插件", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (entry.enabled) "Pi 会话启动时加载已开启的资源" else "已停用（保留本地安装文件）",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = entry.enabled, onCheckedChange = { if (!busy) onToggleEnabled() }, enabled = !busy)
                }
            }
            M3eSegmentedItem(1, 2) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        "${entry.sourceKind.label} · ${entry.scope.label}" + if (entry.version.isNotBlank()) " · v${entry.version}" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (entry.installedPath.isNotBlank()) {
                        Text(
                            entry.installedPath,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    if (entry.description.isNotBlank()) {
                        Text(
                            entry.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        M3eSectionHeader("资源与按类型启停")
        M3eSegmentedColumn {
            val types = PiPluginResourceType.entries
            types.forEachIndexed { idx, type ->
                val items = entry.resources.itemsOf(type)
                val typeEnabled = type !in entry.disabledTypes
                M3eSegmentedItem(idx, types.size) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${type.label}（${items.size}）", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    when {
                                        !typeEnabled -> "已过滤禁用（[]）"
                                        items.isEmpty() -> "未声明或无此类型文件"
                                        else -> items.take(3).joinToString(" · ")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = typeEnabled,
                                onCheckedChange = { if (!busy) onToggleResourceType(type) },
                                enabled = !busy,
                            )
                        }
                        if (items.size > 3) {
                            Text(
                                text = items.drop(3).joinToString("\n"),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = M3eDimens.RowPaddingH, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (entry.sourceKind != PiPluginSourceKind.LOCAL) {
                OutlinedButton(onClick = onUpdate, enabled = !busy, modifier = Modifier.weight(1f)) {
                    Text(if (busy) "更新中…" else "检查更新")
                }
            }
            OutlinedButton(onClick = onRequestRemove, enabled = !busy, modifier = Modifier.weight(1f)) {
                Text("移除插件", color = scheme.error)
            }
        }
    }
}

@Composable
private fun M3eAddPiPluginDialog(
    scope: PiPluginScope,
    hasProject: Boolean,
    onScopeChange: (PiPluginScope) -> Unit,
    onDismiss: () -> Unit,
    onInstallCommand: () -> Unit,
    onImportArchiveOrFile: () -> Unit,
    onImportFolder: () -> Unit,
) {
    M3eDialogShell(
        title = "添加 Pi 插件",
        onDismissRequest = onDismiss,
        actions = { TextButton(onClick = onDismiss) { Text("取消") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasProject) {
                M3eScopeSelector(scope = scope, onSelect = onScopeChange)
            }
            OutlinedButton(onClick = onInstallCommand, modifier = Modifier.fillMaxWidth()) {
                Text("从 npm / Git / 本地路径安装")
            }
            OutlinedButton(onClick = onImportArchiveOrFile, modifier = Modifier.fillMaxWidth()) {
                Text("导入 .zip 包或 .ts / .js 扩展文件")
            }
            OutlinedButton(onClick = onImportFolder, modifier = Modifier.fillMaxWidth()) {
                Text("导入本地插件目录")
            }
        }
    }
}

@Composable
private fun M3eScopeSelector(scope: PiPluginScope, onSelect: (PiPluginScope) -> Unit) {
    val entries = PiPluginScope.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index, item ->
            val selected = scope == item
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index, entries.size),
                selected = selected,
                onClick = { onSelect(item) },
                icon = {},
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (item == PiPluginScope.USER) "用户级" else item.label,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selected) {
                            Icon(
                                painter = ZhiIcons.check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun M3ePiPluginEmptyState() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = ZhiIcons.skill,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp),
        )
        Text("还没有安装 Pi 插件", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Text(
            "点右上角「添加」从 npm / Git 安装，或导入本地插件包",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun M3ePluginPill(label: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

private fun m3eResourceSummaryText(entry: PiPluginEntry): String = buildList {
    if (entry.resources.extensions.isNotEmpty()) add("扩展 ${entry.resources.extensions.size}")
    if (entry.resources.skills.isNotEmpty()) add("Skill ${entry.resources.skills.size}")
    if (entry.resources.prompts.isNotEmpty()) add("Prompt ${entry.resources.prompts.size}")
    if (entry.resources.themes.isNotEmpty()) add("主题 ${entry.resources.themes.size}")
}.joinToString(" · ")
