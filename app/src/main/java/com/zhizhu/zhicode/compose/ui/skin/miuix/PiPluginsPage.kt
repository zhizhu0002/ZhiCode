package com.zhizhu.zhicode.compose.ui.skin.miuix

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.PiPluginEntry
import com.zhizhu.zhicode.compose.model.PiPluginInstallDraft
import com.zhizhu.zhicode.compose.model.PiPluginResourceType
import com.zhizhu.zhicode.compose.model.PiPluginScope
import com.zhizhu.zhicode.compose.model.PiPluginSourceKind
import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.PiStandaloneExtension
import com.zhizhu.zhicode.compose.ui.ZhiAnchoredActionMenu
import com.zhizhu.zhicode.compose.ui.ZhiFieldError
import com.zhizhu.zhicode.compose.ui.ZhiFloatingActionButton
import com.zhizhu.zhicode.compose.ui.ZhiIconButton
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiLoadingIndicator
import com.zhizhu.zhicode.compose.ui.ZhiSegmentedTabs
import com.zhizhu.zhicode.compose.ui.ZhiSmallPill
import com.zhizhu.zhicode.compose.ui.ZhiTextField
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.compose.ui.dialogs.DialogShell
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideInsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideOutsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.PrimaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.SecondaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiDialogWidth
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiSheetCardColors
import com.zhizhu.zhicode.compose.ui.expandIn
import com.zhizhu.zhicode.compose.ui.expandOut
import com.zhizhu.zhicode.compose.ui.rememberActionBusy
import com.zhizhu.zhicode.compose.ui.settings.SettingsGroup
import com.zhizhu.zhicode.compose.ui.settings.SettingsLoadingHint
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageKey
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageStack
import com.zhizhu.zhicode.compose.ui.settings.SettingsSubPage
import com.zhizhu.zhicode.compose.ui.skinMotion
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun PiPluginsPage(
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

    var showAddSheet by remember { mutableStateOf(false) }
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
    val shownInstallDraft = rememberLastNonNull(state.installDraft)
    val shownGitPrompt = rememberLastNonNull(state.gitPrompt)
    val shownRemoveTarget = rememberLastNonNull(removeTarget)
    val shownDeleteStandalone = rememberLastNonNull(deleteStandaloneTarget)
    val opBusy = rememberActionBusy("piPlugins.op") || state.busyAction != null

    val path = buildList {
        add(SettingsPageKey("piPlugins.list", 0))
        if (state.detail != null) add(SettingsPageKey("piPlugins.detail", 1))
    }
    val onBack: () -> Unit = when {
        state.installDraft != null -> onCancelInstall
        state.detail != null -> onCloseDetail
        else -> onDismiss
    }

    SettingsPageStack(path = path, onBack = onBack) { key ->
        when (key.id) {
            "piPlugins.detail" -> {
                val detail = shownDetail ?: return@SettingsPageStack
                SettingsSubPage(
                    title = detail.displayName,
                    subtitle = detail.source,
                    onBack = onCloseDetail,
                ) {
                    PiPluginDetailBody(
                        entry = detail,
                        busy = opBusy,
                        onToggleEnabled = { onToggleEnabled(detail) },
                        onToggleResourceType = { type -> onToggleResourceType(detail, type) },
                        onUpdate = { onUpdate(detail) },
                        onRequestRemove = { removeTarget = detail },
                    )
                }
            }
            else -> {
                SettingsSubPage(
                    title = "Pi 插件",
                    onBack = onDismiss,
                    action = "市场" to onOpenMarket,
                    actionEnabled = !opBusy,
                    floatingActionButton = {
                        ZhiFloatingActionButton(
                            onClick = { if (!opBusy) showAddSheet = true },
                            description = "添加 Pi 插件",
                        )
                    },
                    overlay = {
                        AddPiPluginSheet(
                            show = showAddSheet,
                            scope = importScope,
                            hasProject = state.projectPath.isNotBlank(),
                            onScopeChange = { importScope = it },
                            onDismiss = { showAddSheet = false },
                            onInstallCommand = {
                                showAddSheet = false
                                onOpenInstall(importScope)
                            },
                            onImportArchiveOrFile = {
                                showAddSheet = false
                                pickDocument.launch(arrayOf("*/*"))
                            },
                            onImportFolder = {
                                showAddSheet = false
                                pickDirectory.launch(null)
                            },
                        )
                    },
                ) {
                    PiPluginListBody(
                        state = state,
                        opBusy = opBusy,
                        onQueryChange = onQueryChange,
                        onOpenDetail = onOpenDetail,
                        onToggleEnabled = onToggleEnabled,
                        onUpdate = onUpdate,
                        onUpdateAll = onUpdateAll,
                        onRequestRemove = { removeTarget = it },
                        onToggleStandalone = onToggleStandalone,
                        onRequestDeleteStandalone = { deleteStandaloneTarget = it },
                        onSetProjectTrusted = onSetProjectTrusted,
                    )
                }
            }
        }
    }

    shownInstallDraft?.let { draft ->
        PiPluginInstallDialog(
            show = state.installDraft != null,
            draft = draft,
            hasProject = state.projectPath.isNotBlank(),
            busy = opBusy,
            onChange = onInstallDraftChange,
            onConfirm = onConfirmInstall,
            onDismiss = onCancelInstall,
        )
    }

    shownGitPrompt?.let { prompt ->
        GitInstallConfirmDialog(
            show = state.gitPrompt != null,
            message = prompt.message,
            busy = opBusy,
            onConfirm = onInstallGit,
            onDismiss = onDismissGitPrompt,
        )
    }

    shownRemoveTarget?.let { target ->
        ConfirmActionDialog(
            show = removeTarget != null,
            title = "移除插件",
            body = "确定从 Pi 配置移除「${target.displayName}」？",
            confirmLabel = "移除",
            onConfirm = {
                removeTarget = null
                onRemove(target)
            },
            onDismiss = { removeTarget = null },
        )
    }

    shownDeleteStandalone?.let { ext ->
        ConfirmActionDialog(
            show = deleteStandaloneTarget != null,
            title = "删除扩展文件",
            body = "确定永久删除「${ext.displayName}」？",
            confirmLabel = "删除",
            onConfirm = {
                deleteStandaloneTarget = null
                onDeleteStandalone(ext)
            },
            onDismiss = { deleteStandaloneTarget = null },
        )
    }
}

@Composable
private fun PiPluginListBody(
    state: PiPluginsState,
    opBusy: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenDetail: (PiPluginEntry) -> Unit,
    onToggleEnabled: (PiPluginEntry) -> Unit,
    onUpdate: (PiPluginEntry) -> Unit,
    onUpdateAll: () -> Unit,
    onRequestRemove: (PiPluginEntry) -> Unit,
    onToggleStandalone: (PiStandaloneExtension) -> Unit,
    onRequestDeleteStandalone: (PiStandaloneExtension) -> Unit,
    onSetProjectTrusted: (Boolean) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val motion = skinMotion()
    Column {
        AnimatedVisibility(
            visible = !state.busyAction.isNullOrBlank(),
            enter = motion.expandIn(),
            exit = motion.expandOut(),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                colors = CardDefaults.defaultColors(color = scheme.secondaryContainer),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ZhiLoadingIndicator(size = 16.dp)
                    Text(
                        text = state.busyAction.orEmpty(),
                        color = scheme.onSecondaryContainer,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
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
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "信任当前项目级插件",
                            color = scheme.onBackground,
                            fontSize = MiuixTheme.textStyles.body1.fontSize,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = if (state.projectTrusted) "Pi 会话启动时自动加载项目内 .pi 插件" else "未信任时将忽略项目 .pi 配置",
                            color = scheme.onSurfaceVariantSummary,
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        )
                    }
                    Switch(checked = state.projectTrusted, onCheckedChange = onSetProjectTrusted)
                }
            }
        }

        when {
            state.loading -> SettingsLoadingHint()
            state.plugins.isEmpty() && state.standaloneExtensions.isEmpty() -> PiPluginEmptyState()
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val total = state.plugins.size + state.standaloneExtensions.size
                    Text(
                        text = "$total 个插件 · ${state.enabledCount} 个已启用",
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.plugins.any { it.sourceKind != PiPluginSourceKind.LOCAL }) {
                        TextButton(
                            text = if (opBusy) "处理中…" else "检查更新",
                            onClick = onUpdateAll,
                            enabled = !opBusy,
                        )
                    }
                }

                if (state.plugins.size > 3) {
                    ZhiTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        label = "筛选插件（名称 / 来源 / 说明）",
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                painter = ZhiIcons.search,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                val visible = state.visiblePlugins
                if (visible.isEmpty() && state.plugins.isNotEmpty()) {
                    Text(
                        text = "没有匹配「${state.query}」的插件。",
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                visible.forEach { entry ->
                    PiPluginCard(
                        entry = entry,
                        opBusy = opBusy,
                        onOpenDetail = { onOpenDetail(entry) },
                        onToggle = { onToggleEnabled(entry) },
                        onUpdate = { onUpdate(entry) },
                        onRemove = { onRequestRemove(entry) },
                    )
                }

                if (state.standaloneExtensions.isNotEmpty()) {
                    Text(
                        text = "自动发现扩展",
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                    )
                    state.standaloneExtensions.forEach { ext ->
                        StandaloneExtensionCard(
                            ext = ext,
                            opBusy = opBusy,
                            onToggle = { onToggleStandalone(ext) },
                            onDelete = { onRequestDeleteStandalone(ext) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PiPluginCard(
    entry: PiPluginEntry,
    opBusy: Boolean,
    onOpenDetail: () -> Unit,
    onToggle: () -> Unit,
    onUpdate: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    var menuAt by remember { mutableStateOf<DpOffset?>(null) }

    Box {
        Card(
            onClick = onOpenDetail,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (entry.version.isNotBlank()) "${entry.displayName} v${entry.version}" else entry.displayName,
                            color = if (entry.enabled) scheme.onBackground else scheme.onSurfaceVariantSummary,
                            fontSize = MiuixTheme.textStyles.main.fontSize,
                            fontWeight = FontWeight.Medium,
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ZhiSmallPill(label = entry.sourceKind.label)
                        ZhiSmallPill(label = if (entry.scope == PiPluginScope.PROJECT) "项目级" else "用户级")
                        if (!entry.installed) ZhiSmallPill(label = "未下载")
                    }
                    val subtitle = entry.description.ifBlank { resourceSummaryText(entry) }.ifBlank { entry.source }
                    Text(
                        text = subtitle,
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(checked = entry.enabled, onCheckedChange = { if (!opBusy) onToggle() }, enabled = !opBusy)
                ZhiIconButton(
                    icon = ZhiIcons.more,
                    description = "更多操作",
                    tint = scheme.onSurfaceVariantSummary,
                    onClick = { menuAt = DpOffset.Zero },
                )
            }
        }

        val labels = buildList {
            add("详情与资源过滤")
            if (entry.sourceKind != PiPluginSourceKind.LOCAL) add("检查更新")
            add("移除")
        }
        ZhiAnchoredActionMenu(
            open = menuAt != null,
            labels = labels,
            onSelect = { idx ->
                when (labels[idx]) {
                    "详情与资源过滤" -> onOpenDetail()
                    "检查更新" -> onUpdate()
                    "移除" -> onRemove()
                }
            },
            onDismiss = { menuAt = null },
            fingerOffset = menuAt,
        )
    }
}

@Composable
private fun StandaloneExtensionCard(
    ext: PiStandaloneExtension,
    opBusy: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = ext.displayName,
                    color = if (ext.enabled) scheme.onBackground else scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.body1.fontSize,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${if (ext.scope == PiPluginScope.PROJECT) "项目级" else "用户级"} · ${ext.relativePath}",
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                )
            }
            Switch(checked = ext.enabled, onCheckedChange = { if (!opBusy) onToggle() }, enabled = !opBusy)
            ZhiIconButton(
                icon = ZhiIcons.delete,
                description = "删除",
                tint = scheme.error,
                onClick = { if (!opBusy) onDelete() },
            )
        }
    }
}

@Composable
private fun PiPluginDetailBody(
    entry: PiPluginEntry,
    busy: Boolean,
    onToggleEnabled: () -> Unit,
    onToggleResourceType: (PiPluginResourceType) -> Unit,
    onUpdate: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsGroup("插件状态") {
            BasicComponent(
                title = "启用此插件",
                summary = if (entry.enabled) "Pi 会话启动时加载已开启的资源" else "已停用（保留本地安装文件）",
                endActions = { Switch(checked = entry.enabled, onCheckedChange = { if (!busy) onToggleEnabled() }, enabled = !busy) },
                onClick = { if (!busy) onToggleEnabled() },
            )
            if (entry.version.isNotBlank()) {
                BasicComponent(title = "版本", summary = entry.version)
            }
            BasicComponent(title = "来源类型", summary = "${entry.sourceKind.label} · ${entry.scope.label}")
            if (entry.installedPath.isNotBlank()) {
                BasicComponent(
                    title = "本地目录",
                    summary = entry.installedPath,
                )
            }
            if (entry.description.isNotBlank()) {
                BasicComponent(title = "说明", summary = entry.description)
            }
        }

        SettingsGroup("资源与按类型启停") {
            PiPluginResourceType.entries.forEach { type ->
                val items = entry.resources.itemsOf(type)
                val typeEnabled = type !in entry.disabledTypes
                Column(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "${type.label}（${items.size}）",
                        summary = when {
                            !typeEnabled -> "已过滤禁用（[]）"
                            items.isEmpty() -> "未声明或无此类型文件"
                            else -> items.take(3).joinToString(" · ")
                        },
                        endActions = {
                            Switch(
                                checked = typeEnabled,
                                onCheckedChange = { if (!busy) onToggleResourceType(type) },
                                enabled = !busy,
                            )
                        },
                        onClick = { if (!busy) onToggleResourceType(type) },
                    )
                    if (items.size > 3) {
                        Text(
                            text = items.drop(3).joinToString("\n"),
                            color = scheme.onSurfaceVariantSummary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        }

        SettingsGroup("管理") {
            if (entry.sourceKind != PiPluginSourceKind.LOCAL) {
                BasicComponent(
                    title = if (busy) "正在更新…" else "检查并更新插件",
                    summary = "执行 `pi update ${entry.source}`",
                    onClick = { if (!busy) onUpdate() },
                )
            }
            BasicComponent(
                title = "移除插件",
                titleColor = BasicComponentDefaults.titleColor(color = scheme.error),
                summary = if (entry.managedLocalImport) "从配置移除并清理导入目录" else "从 Pi 配置并卸载插件包",
                onClick = { if (!busy) onRequestRemove() },
            )
        }
    }
}

@Composable
private fun PiPluginEmptyState() {
    val scheme = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = ZhiIcons.skill,
            contentDescription = null,
            tint = scheme.onSurfaceVariantSummary.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = "还没有安装 Pi 插件",
            color = scheme.onBackground,
            fontSize = MiuixTheme.textStyles.main.fontSize,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "点右下角 + 从 npm / Git 安装，或导入本地插件包",
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
        )
    }
}

@Composable
private fun AddPiPluginSheet(
    show: Boolean,
    scope: PiPluginScope,
    hasProject: Boolean,
    onScopeChange: (PiPluginScope) -> Unit,
    onDismiss: () -> Unit,
    onInstallCommand: () -> Unit,
    onImportArchiveOrFile: () -> Unit,
    onImportFolder: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    OverlayBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        title = "添加 Pi 插件",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasProject) {
                ZhiSegmentedTabs(
                    tabs = PiPluginScope.entries.map { it.label },
                    selectedIndex = PiPluginScope.entries.indexOf(scope).coerceAtLeast(0),
                    onSelect = { onScopeChange(PiPluginScope.entries[it]) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    matchWidth = true,
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                colors = ZhiSheetCardColors(),
            ) {
                BasicComponent(
                    title = "输入 npm 包 / Git 地址 / 路径",
                    titleColor = BasicComponentDefaults.titleColor(color = scheme.onBackground),
                    summary = "例如 npm:@scope/pi-plugin、git:github.com/user/repo",
                    summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                    startAction = { Icon(ZhiIcons.cloud, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp)) },
                    onClick = onInstallCommand,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                )
                BasicComponent(
                    title = "导入本地 .zip 或扩展文件",
                    titleColor = BasicComponentDefaults.titleColor(color = scheme.onBackground),
                    summary = "从手机存储选取插件压缩包或 .ts / .js 扩展",
                    summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                    startAction = { Icon(ZhiIcons.file, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp)) },
                    onClick = onImportArchiveOrFile,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                )
                BasicComponent(
                    title = "导入本地插件目录",
                    titleColor = BasicComponentDefaults.titleColor(color = scheme.onBackground),
                    summary = "整目录拷贝含 package.json 或 extensions/skills 的插件",
                    summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                    startAction = { Icon(ZhiIcons.directory, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp)) },
                    onClick = onImportFolder,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun PiPluginInstallDialog(
    show: Boolean,
    draft: PiPluginInstallDraft,
    hasProject: Boolean,
    busy: Boolean,
    onChange: ((PiPluginInstallDraft) -> PiPluginInstallDraft) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = show,
        onDismissRequest = onDismiss,
        outsideMargin = DialogWideOutsideMargin,
        insideMargin = DialogWideInsideMargin,
    ) {
        DialogShell(
            title = "安装 Pi 插件",
            actions = {
                SecondaryButton("取消", onDismiss)
                PrimaryButton(if (busy) "安装中…" else "安装", onConfirm, enabled = draft.ready && !busy)
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasProject) {
                    ZhiSegmentedTabs(
                        tabs = PiPluginScope.entries.map { it.label },
                        selectedIndex = PiPluginScope.entries.indexOf(draft.scope).coerceAtLeast(0),
                        onSelect = { idx -> onChange { it.copy(scope = PiPluginScope.entries[idx], error = null) } },
                        modifier = Modifier.fillMaxWidth(),
                        matchWidth = true,
                    )
                }
                ZhiTextField(
                    value = draft.source,
                    onValueChange = { v -> onChange { it.copy(source = v, error = null) } },
                    label = "npm:@scope/pkg / git:github.com/... / https://... / 本地路径",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ZhiFieldError(draft.error)
            }
        }
    }
}

@Composable
private fun GitInstallConfirmDialog(
    show: Boolean,
    message: String,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = show,
        onDismissRequest = onDismiss,
        outsideMargin = DialogWideOutsideMargin,
        insideMargin = DialogWideInsideMargin,
    ) {
        DialogShell(
            title = "需要安装 Git",
            actions = {
                SecondaryButton("取消", onDismiss)
                PrimaryButton(if (busy) "安装中…" else "安装 Git 并继续", onConfirm, enabled = !busy)
            },
        ) {
            Text(
                text = "$message。\n是否通过内置 Ubuntu apt 源自动安装 git 后继续执行？",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.body2.fontSize,
            )
        }
    }
}

@Composable
private fun ConfirmActionDialog(
    show: Boolean,
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    OverlayDialog(
        show = show,
        onDismissRequest = onDismiss,
        outsideMargin = DialogWideOutsideMargin,
        insideMargin = DialogWideInsideMargin,
    ) {
        DialogShell(
            title = title,
            actions = {
                SecondaryButton("取消", onDismiss)
                PrimaryButton(confirmLabel, onConfirm)
            },
        ) {
            Text(
                text = body,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.body2.fontSize,
            )
        }
    }
}

private fun resourceSummaryText(entry: PiPluginEntry): String = buildList {
    if (entry.resources.extensions.isNotEmpty()) add("扩展 ${entry.resources.extensions.size}")
    if (entry.resources.skills.isNotEmpty()) add("Skill ${entry.resources.skills.size}")
    if (entry.resources.prompts.isNotEmpty()) add("Prompt ${entry.resources.prompts.size}")
    if (entry.resources.themes.isNotEmpty()) add("主题 ${entry.resources.themes.size}")
}.joinToString(" · ")
