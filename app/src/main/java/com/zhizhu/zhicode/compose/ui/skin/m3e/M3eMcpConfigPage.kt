@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.McpConfigState
import com.zhizhu.zhicode.compose.model.McpExposure
import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.McpServer
import com.zhizhu.zhicode.compose.model.McpServerDraft
import com.zhizhu.zhicode.compose.model.McpServerStatus
import com.zhizhu.zhicode.compose.model.McpToolInfo
import com.zhizhu.zhicode.compose.model.McpType
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.rememberActionBusy
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.compose.data.Clipboard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3eMcpConfigPage(
    config: McpConfigState?,
    onDismiss: () -> Unit,
    onNew: () -> Unit,
    onEdit: (McpServer) -> Unit,
    onToggle: (McpServer) -> Unit,
    onDelete: (McpServer) -> Unit,
    onDraftChange: ((McpServerDraft) -> McpServerDraft) -> Unit,
    onSave: () -> Unit,
    onCancelForm: () -> Unit,
    onTest: (String) -> Unit,
    onLogin: (McpServer) -> Unit,
    onLogout: (McpServer) -> Unit,
    onToolExposureChange: (McpServer, String, McpExposure?) -> Unit,
    onOpenImport: () -> Unit,
    onImportScopeChange: (McpScope) -> Unit,
    onImportTextChange: (String) -> Unit,
    onImportConfirm: () -> Unit,
    onImportCancel: () -> Unit,
    onTestAll: () -> Unit,
    onTrustProject: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    if (config == null) return
    val form = config.form
    val shownForm = rememberLastNonNull(form)
    val shownImportText = rememberLastNonNull(config.importText)
    var errorDetail by remember { mutableStateOf<Pair<String, String>?>(null) }
    val shownErrorDetail = rememberLastNonNull(errorDetail)
    var confirmDiscard by remember { mutableStateOf(false) }
    val saving = rememberActionBusy("mcp.save")

    val requestCancelForm: () -> Unit = {
        if (form?.dirty == true) confirmDiscard = true else onCancelForm()
    }
    BackHandler(enabled = form != null, onBack = requestCancelForm)

    val page = if (form == null) M3ePage("mcp.list", 0) else M3ePage("mcp.form", 1)
    M3ePageStack(page) { shown ->
        val draft = if (shown.id == "mcp.form") shownForm else null
        if (draft == null) {
            M3eSubPageScaffold(
                title = "MCP 服务器",
                onBack = onDismiss,
                actions = {
                    TextButton(onClick = onOpenImport) { Text("导入") }
                    TextButton(onClick = onNew) { Text("新增") }
                },
            ) { padding, _ ->
                Column(
                    modifier = Modifier
                        // 滚动容器写在 padding 之前，否则会被固定成父级高度。
                        .verticalScroll(rememberScrollState())
                        .padding(padding),
                ) {
                    M3eServerList(
                        config = config,
                        onEdit = onEdit,
                        onToggle = onToggle,
                        onDelete = onDelete,
                        onTest = onTest,
                        onLogin = onLogin,
                        onLogout = onLogout,
                        onTestAll = onTestAll,
                        onTrustProject = onTrustProject,
                        onQueryChange = onQueryChange,
                        onShowError = { name, detail -> errorDetail = name to detail },
                    )
                }
            }
        } else {
            var tab by remember { mutableIntStateOf(0) }
            val savedServer = config.servers.firstOrNull {
                it.name == (draft.originalName ?: draft.name) &&
                    it.scope == (draft.originalScope ?: draft.scope)
            } ?: config.servers.firstOrNull { it.name == draft.name }
            val statusKey = savedServer?.name ?: draft.originalName ?: draft.name
            M3eSubPageScaffold(
                title = if (draft.isEditing) "编辑 MCP 服务器" else "添加 MCP 服务器",
                onBack = requestCancelForm,
                actions = {
                    TextButton(onClick = onSave, enabled = draft.saveable && !saving) { Text("保存") }
                },
            ) { padding, _ ->
                Column(
                    modifier = Modifier
                        // 同上：滚动容器写在 padding 之前。
                        .verticalScroll(rememberScrollState())
                        .padding(padding),
                ) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = M3eDimens.RowPaddingH, vertical = 8.dp),
                    ) {
                        McpFormTabs.forEachIndexed { index, label ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index, McpFormTabs.size),
                                selected = tab == index,
                                onClick = { tab = index },
                                label = { Text(label, maxLines = 1) },
                            )
                        }
                    }
                    if (tab == 0) {
                        M3eConnectionForm(draft = draft, onChange = onDraftChange)
                    } else {
                        M3eToolsTab(
                            draft = draft,
                            savedServer = savedServer,
                            status = config.status[statusKey],
                            testing = config.testing.contains(statusKey),
                            authBusy = config.authBusyServer == statusKey,
                            onTest = { onTest(statusKey) },
                            onLogin = { savedServer?.let(onLogin) },
                            onToolExposureChange = { tool, exposure ->
                                savedServer?.let { onToolExposureChange(it, tool, exposure) }
                            },
                        )
                    }
                }
            }
        }
    }

    shownErrorDetail?.let { detail ->
        McpTextDetailDialog(
            show = errorDetail != null,
            title = detail.first,
            body = detail.second,
            onDismiss = { errorDetail = null },
        )
    }
    shownImportText?.let { text ->
        McpImportDialog(
            show = config.importText != null,
            text = text,
            scope = config.importScope,
            error = config.importError,
            onScopeChange = onImportScopeChange,
            onChange = onImportTextChange,
            onConfirm = onImportConfirm,
            onDismiss = onImportCancel,
        )
    }
    if (confirmDiscard) {
        M3eDialogShell(
            title = "放弃未保存的修改？",
            onDismissRequest = { confirmDiscard = false },
            actions = {
                TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") }
                Button(
                    onClick = {
                        confirmDiscard = false
                        onCancelForm()
                    },
                ) { Text("放弃修改") }
            },
        ) {
            Text("离开后这些改动不会写进配置文件。")
        }
    }
}

private val McpFormTabs = listOf("基本设置", "工具")

/** 列表页：文件位置、汇总、筛选、每台一张卡。 */
@Composable
private fun M3eServerList(
    config: McpConfigState,
    onEdit: (McpServer) -> Unit,
    onToggle: (McpServer) -> Unit,
    onDelete: (McpServer) -> Unit,
    onTest: (String) -> Unit,
    onLogin: (McpServer) -> Unit,
    onLogout: (McpServer) -> Unit,
    onTestAll: () -> Unit,
    onTrustProject: () -> Unit,
    onQueryChange: (String) -> Unit,
    onShowError: (String, String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Text(
            text = buildString {
                append("用户配置：").append(config.filePath)
                if (config.projectFilePath.isNotBlank()) {
                    append("\n项目配置：").append(config.projectFilePath)
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
        )

        if (!config.projectTrusted && config.servers.any { it.scope == McpScope.PROJECT }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 4.dp),
                shape = m3eSegmentShape(0, 1),
                color = scheme.errorContainer,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "当前项目尚未加入 Pi 信任列表，项目级 .pi/mcp.json 中的服务器暂不会加载执行。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onErrorContainer,
                    )
                    Button(onClick = onTrustProject) {
                        Text("信任项目并启用")
                    }
                }
            }
        }

        if (config.parseErrors.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 4.dp),
                shape = m3eSegmentShape(0, 1),
                color = scheme.errorContainer,
            ) {
                Text(
                    text = config.parseErrors.joinToString("\n"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        if (config.loading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoadingIndicator(modifier = Modifier.size(M3eDimens.IconSmall))
                Text(
                    text = "正在加载…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        } else if (config.servers.isEmpty()) {
            McpEmptyState()
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = M3eDimens.RowPaddingH, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = buildString {
                        append("${config.servers.size} 台 · ${config.enabledCount} 台启用")
                        val tested = config.status.values
                        if (tested.isNotEmpty()) {
                            append(" · ").append(tested.count { it.connected }).append(" 台已连接")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                val testing = config.testing.isNotEmpty()
                TextButton(
                    onClick = onTestAll,
                    enabled = !testing && config.enabledCount > 0,
                ) { Text(if (testing) "测试中…" else "全部测试") }
            }

            if (config.servers.size > 3) {
                OutlinedTextField(
                    value = config.query,
                    onValueChange = onQueryChange,
                    label = { Text("筛选服务器（名称 / 命令 / 地址 / 说明）") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            painter = ZhiIcons.search,
                            contentDescription = null,
                            modifier = Modifier.size(M3eDimens.IconSmall),
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
                )
            }

            val visible = config.visibleServers
            if (visible.isEmpty()) {
                Text(
                    text = "没有匹配「${config.query}」的服务器。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
                )
            }
            visible.forEach { server ->
                McpServerCard(
                    server = server,
                    status = config.status[server.name],
                    testing = config.testing.contains(server.name),
                    authBusy = config.authBusyServer == server.name,
                    onEdit = { onEdit(server) },
                    onToggle = { onToggle(server) },
                    onDelete = { onDelete(server) },
                    onTest = { onTest(server.name) },
                    onLogin = { onLogin(server) },
                    onLogout = { onLogout(server) },
                    onShowError = { detail -> onShowError(server.name, detail) },
                )
            }
        }

        Text(
            text = "测试连接会在容器内运行 pi mcp list --json（最长等 60 秒）；" +
                "仅支持 stdio 与 Streamable HTTP（含 OAuth 登录）。停用或在未信任项目中的服务器不会被加载。",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
        )
    }
}

@Composable
private fun McpEmptyState() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = ZhiIcons.sandbox,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = "没有 MCP 服务器",
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Text(
            text = "点右上角「新增」添加，或「导入」粘贴一份 JSON 配置",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun McpServerCard(
    server: McpServer,
    status: McpServerStatus?,
    testing: Boolean,
    authBusy: Boolean,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onShowError: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val busy = testing || authBusy

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = M3eDimens.RowPaddingH, vertical = 4.dp),
        shape = m3eSegmentShape(0, 1),
        color = scheme.surfaceContainer,
        onClick = onEdit,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = M3eDimens.RowPaddingH, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(M3eDimens.IconSmall), contentAlignment = Alignment.Center) {
                when {
                    busy -> LoadingIndicator(modifier = Modifier.size(M3eDimens.IconSmall))
                    status?.connected == true -> Icon(
                        painter = ZhiIcons.done,
                        contentDescription = "已连接",
                        tint = scheme.primary,
                        modifier = Modifier.size(M3eDimens.IconSmall),
                    )
                    status != null && status.stateLabel != "disabled" -> Icon(
                        painter = ZhiIcons.failed,
                        contentDescription = "未就绪",
                        tint = scheme.error,
                        modifier = Modifier.size(M3eDimens.IconSmall),
                    )
                    else -> Icon(
                        painter = ZhiIcons.sandbox,
                        contentDescription = "未测试",
                        tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(M3eDimens.IconSmall),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (server.enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
                    )
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(6.dp)
                            .background(
                                color = if (server.enabled) scheme.primary else scheme.error,
                                shape = CircleShape,
                            ),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    M3ePill(label = mcpTransportLabel(server.type))
                    M3ePill(label = if (server.scope == McpScope.PROJECT) "项目级" else "用户级")
                    M3ePill(label = server.exposure.shortLabel)
                }
                McpStatusLine(
                    server = server,
                    status = status,
                    testing = testing,
                    authBusy = authBusy,
                    onShowError = onShowError,
                )
                if (server.description.isNotBlank()) {
                    Text(
                        text = server.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = server.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = server.enabled,
                onCheckedChange = { onToggle() },
            )
            Box {
                TextButton(onClick = { menuOpen = true }) {
                    Icon(
                        painter = ZhiIcons.more,
                        contentDescription = "更多操作",
                        modifier = Modifier.size(M3eDimens.IconSmall),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("测试连接") }, onClick = { menuOpen = false; onTest() })
                    if (!server.type.needsCommand && server.enabled) {
                        DropdownMenuItem(text = { Text("OAuth 登录") }, onClick = { menuOpen = false; onLogin() })
                        if (status?.connected == true) {
                            DropdownMenuItem(text = { Text("清除登录凭证") }, onClick = { menuOpen = false; onLogout() })
                        }
                    }
                    DropdownMenuItem(text = { Text("编辑") }, onClick = { menuOpen = false; onEdit() })
                    DropdownMenuItem(text = { Text("删除") }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun McpStatusLine(
    server: McpServer,
    status: McpServerStatus?,
    testing: Boolean,
    authBusy: Boolean,
    onShowError: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyMedium
    when {
        authBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
            LoadingIndicator(modifier = Modifier.size(13.dp))
            Text(
                text = "正在进行 OAuth 授权…",
                style = style,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }

        testing -> Row(verticalAlignment = Alignment.CenterVertically) {
            LoadingIndicator(modifier = Modifier.size(13.dp))
            Text(
                text = "正在连接…",
                style = style,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }

        !server.enabled || status?.stateLabel == "disabled" -> Text(
            text = "已停用",
            style = style,
            color = scheme.onSurfaceVariant,
        )

        status == null -> Text(
            text = "未测试 · 点 ⋮ 里的「测试连接」",
            style = style,
            color = scheme.onSurfaceVariant,
        )

        status.needsAuth -> Text(
            text = buildString {
                append("需要 OAuth 登录鉴权")
                if (status.authProvider.isNotBlank()) append("（").append(status.authProvider).append("）")
            },
            style = style,
            color = scheme.error,
        )

        status.connected -> Text(
            text = buildString {
                append("已连接 · ${status.tools.size} 个工具")
                val overridden = status.tools.count { it.hasOverride }
                if (overridden > 0) append("（$overridden 个独立覆盖）")
                if (status.hasResources) append(" · 含资源")
            },
            style = style,
            color = scheme.primary,
        )

        else -> Text(
            text = "连接失败：${status.error}（点这里看全文）",
            style = style,
            color = scheme.error,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .clickable { onShowError(status.error) },
        )
    }
}

@Composable
private fun M3ePill(label: String) {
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

private fun mcpTransportLabel(type: McpType): String = when (type) {
    McpType.STDIO -> "stdio"
    McpType.HTTP -> "HTTP"
}

@Composable
private fun M3eConnectionForm(
    draft: McpServerDraft,
    onChange: ((McpServerDraft) -> McpServerDraft) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var nameTouched by remember(draft.originalName) { mutableStateOf(false) }
    var commandTouched by remember(draft.originalName) { mutableStateOf(false) }
    var urlTouched by remember(draft.originalName) { mutableStateOf(false) }
    var timeoutTouched by remember(draft.originalName) { mutableStateOf(false) }
    var envTouched by remember(draft.originalName) { mutableStateOf(false) }
    var headersTouched by remember(draft.originalName) { mutableStateOf(false) }

    Column {
        M3eSectionHeader("服务器")
        OutlinedTextField(
            value = draft.name,
            onValueChange = { v ->
                nameTouched = true
                onChange { it.copy(name = v) }
            },
            label = { Text("服务器名称") },
            singleLine = true,
            isError = nameTouched && draft.nameError != null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
        )
        McpFieldError(draft.nameError, nameTouched)

        OutlinedTextField(
            value = draft.description,
            onValueChange = { v -> onChange { it.copy(description = v) } },
            label = { Text("服务器说明 description（可选）") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
        )

        M3eSegmentedColumn {
            M3eChoiceRow(
                index = 0,
                count = 4,
                title = "连接方式",
                options = McpType.entries.map { it.label },
                selectedIndex = McpType.entries.indexOf(draft.type).coerceAtLeast(0),
                onSelect = { index ->
                    McpType.entries.getOrNull(index)?.let { type -> onChange { it.copy(type = type) } }
                },
            )
            M3eSwitchRow(
                index = 1,
                count = 4,
                title = "启用",
                summary = "停用后配置仍保留，但 Agent 不会加载或连接该服务器。",
                checked = draft.enabled,
                onCheckedChange = { v -> onChange { it.copy(enabled = v) } },
            )
            M3eChoiceRow(
                index = 2,
                count = 4,
                title = "作用范围",
                summary = if (draft.scope == McpScope.PROJECT) "<project>/.pi/mcp.json" else "~/.pi/agent/mcp.json",
                options = McpScope.entries.map { it.label },
                selectedIndex = McpScope.entries.indexOf(draft.scope).coerceAtLeast(0),
                onSelect = { index ->
                    McpScope.entries.getOrNull(index)?.let { scope -> onChange { it.copy(scope = scope) } }
                },
            )
            M3eChoiceRow(
                index = 3,
                count = 4,
                title = "工具暴露策略 (exposure)",
                options = McpExposure.entries.map { it.label },
                selectedIndex = McpExposure.entries.indexOf(draft.exposure).coerceAtLeast(0),
                onSelect = { index ->
                    McpExposure.entries.getOrNull(index)?.let { exposure -> onChange { it.copy(exposure = exposure) } }
                },
            )
        }

        M3eSectionHeader(if (draft.type.needsCommand) "启动参数" else "HTTP 连接")
        if (draft.type.needsCommand) {
            OutlinedTextField(
                value = draft.command,
                onValueChange = { v ->
                    commandTouched = true
                    onChange { it.copy(command = v) }
                },
                label = { Text("启动命令") },
                singleLine = true,
                isError = commandTouched && draft.commandError != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
            )
            McpFieldError(draft.commandError, commandTouched)
            OutlinedTextField(
                value = draft.argsText,
                onValueChange = { v -> onChange { it.copy(argsText = v) } },
                label = { Text("命令参数（每行一个）") },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
            )
            OutlinedTextField(
                value = draft.cwd,
                onValueChange = { v -> onChange { it.copy(cwd = v) } },
                label = { Text("工作目录 cwd（可选）") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
            )
            McpKeyValueEditor(
                title = "环境变量（可选）",
                value = draft.envText,
                onChange = { v ->
                    envTouched = true
                    onChange { it.copy(envText = v) }
                },
                resetKey = draft.originalName,
                error = draft.envError,
                touched = envTouched,
                keyHint = "名称，例如 API_KEY",
                valueHint = "值",
            )
        } else {
            OutlinedTextField(
                value = draft.url,
                onValueChange = { v ->
                    urlTouched = true
                    onChange { it.copy(url = v) }
                },
                label = { Text("服务器 URL") },
                singleLine = true,
                isError = urlTouched && draft.urlError != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
            )
            McpFieldError(draft.urlError, urlTouched)
            McpKeyValueEditor(
                title = "请求头（可选）",
                value = draft.headersText,
                onChange = { v ->
                    headersTouched = true
                    onChange { it.copy(headersText = v) }
                },
                resetKey = draft.originalName,
                error = draft.headersError,
                touched = headersTouched,
                keyHint = "名称，例如 Authorization",
                valueHint = "值，例如 Bearer …",
            )
        }

        OutlinedTextField(
            value = draft.timeoutText,
            onValueChange = { v ->
                timeoutTouched = true
                onChange { it.copy(timeoutText = v) }
            },
            label = { Text("请求超时秒数 timeout（可选，默认 60）") },
            singleLine = true,
            isError = timeoutTouched && draft.timeoutError != null,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
        )
        McpFieldError(draft.timeoutError, timeoutTouched)

        Text(
            text = "「名称」支持字母、数字、_ 和 -；修改已有条目的名称或作用域会在保存时同步迁移记录。",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
        )
    }
}

@Composable
private fun M3eToolsTab(
    draft: McpServerDraft,
    savedServer: McpServer?,
    status: McpServerStatus?,
    testing: Boolean,
    authBusy: Boolean,
    onTest: () -> Unit,
    onLogin: () -> Unit,
    onToolExposureChange: (String, McpExposure?) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val defaultExposure = savedServer?.exposure ?: draft.exposure
    Column {
        if (!draft.isEditing || savedServer == null) {
            Text(
                text = "请先保存服务器配置，再测试连接或覆盖单个工具的暴露策略。",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 8.dp),
            )
        }

        M3eSectionHeader("工具")
        when {
            testing || authBusy -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoadingIndicator(modifier = Modifier.size(M3eDimens.IconSmall))
                Text(
                    text = if (authBusy) "正在等待 OAuth 授权…" else "正在连接服务器，读取工具清单…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            status?.needsAuth == true -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "此服务器需要 OAuth 授权登录后才能获取工具清单。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.error,
                )
                Button(onClick = onLogin, enabled = savedServer != null) { Text("浏览器登录") }
            }

            status == null -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
            ) {
                Text(
                    text = "还没有工具清单。请先运行一次「测试连接」。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                TextButton(onClick = onTest, enabled = savedServer != null) { Text("测试连接") }
            }

            !status.connected -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
            ) {
                Text(
                    text = "连接失败，读不到工具清单：${status.error}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.error,
                )
                TextButton(onClick = onTest, enabled = savedServer != null) { Text("重试") }
            }

            status.tools.isEmpty() -> Text(
                text = "这台服务器声明了 0 个工具。",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = 12.dp),
            )

            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = M3eDimens.RowPaddingH, end = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "共 ${status.tools.size} 个工具 · 默认 ${defaultExposure.shortLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (savedServer != null && status.tools.any { it.hasOverride }) {
                        TextButton(
                            onClick = {
                                status.tools.forEach { tool ->
                                    if (tool.hasOverride) onToolExposureChange(tool.name, null)
                                }
                            },
                        ) { Text("全部恢复默认") }
                    }
                }
                M3eSegmentedColumn {
                    status.tools.forEachIndexed { index, tool ->
                        McpToolRow(
                            index = index,
                            count = status.tools.size,
                            tool = tool,
                            serverExposure = defaultExposure,
                            canEdit = savedServer != null,
                            onExposureChange = { exp -> onToolExposureChange(tool.name, exp) },
                        )
                    }
                }
            }
        }

        Text(
            text = "通过 Pi toolExposure 可为单个工具覆写暴露策略：" +
                "CodeMode（通过 code tool 执行）、Deferred（按需检索）、Direct（直接作为工具暴露）、Hidden（隐藏不暴露）。",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
        )
    }
}

@Composable
private fun McpToolRow(
    index: Int,
    count: Int,
    tool: McpToolInfo,
    serverExposure: McpExposure,
    canEdit: Boolean,
    onExposureChange: (McpExposure?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val hidden = tool.effectiveExposure == McpExposure.HIDDEN

    M3eSegmentedItem(index = index, count = count, onClick = { expanded = !expanded }) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .padding(
                        start = M3eDimens.RowPaddingH,
                        end = 12.dp,
                        top = M3eDimens.RowSpaceV,
                        bottom = M3eDimens.RowSpaceV,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = if (expanded) ZhiIcons.collapse else ZhiIcons.expand,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(M3eDimens.IconSmall),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                ) {
                    Text(
                        text = tool.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (!hidden) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
                    )
                    Text(
                        text = if (tool.parameters.isEmpty()) "无参数" else "${tool.parameters.size} 个参数",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Box {
                    Surface(
                        shape = CircleShape,
                        color = if (tool.hasOverride) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        contentColor = if (tool.hasOverride) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        onClick = { if (canEdit) menuOpen = true },
                    ) {
                        Text(
                            text = if (tool.hasOverride) {
                                "${tool.effectiveExposure.shortLabel} *"
                            } else {
                                "跟随 · ${tool.effectiveExposure.shortLabel}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("跟随服务器（${serverExposure.shortLabel}）") },
                            onClick = {
                                menuOpen = false
                                onExposureChange(null)
                            },
                        )
                        McpExposure.entries.forEach { exposure ->
                            DropdownMenuItem(
                                text = { Text(exposure.label) },
                                onClick = {
                                    menuOpen = false
                                    onExposureChange(exposure)
                                },
                            )
                        }
                    }
                }
            }
            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 40.dp, end = M3eDimens.RowPaddingH, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (tool.description.isNotBlank()) {
                        Text(
                            text = tool.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    if (tool.parameters.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            tool.parameters.take(6).forEach { parameter ->
                                M3ePill(label = parameter + if (parameter in tool.required) " *" else "")
                            }
                            if (tool.parameters.size > 6) {
                                M3ePill(label = "+${tool.parameters.size - 6}")
                            }
                        }
                        Text(
                            text = "带 * 的是必填参数。",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = if (tool.hasOverride) {
                            "当前工具已独立覆盖为：${tool.effectiveExposure.label}"
                        } else {
                            "当前工具继承服务器策略：${tool.effectiveExposure.label}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun McpTextDetailDialog(
    show: Boolean,
    title: String,
    body: String,
    onDismiss: () -> Unit,
) {
    if (!show) return
    val context = LocalContext.current
    M3eDialogShell(
        title = title,
        onDismissRequest = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) { Text("关闭") }
            Button(
                onClick = {
                    Clipboard.copy(context, title, body)
                    onDismiss()
                },
            ) { Text("复制") }
        },
    ) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun McpImportDialog(
    show: Boolean,
    text: String,
    scope: McpScope,
    error: String?,
    onScopeChange: (McpScope) -> Unit,
    onChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!show) return
    val scheme = MaterialTheme.colorScheme
    M3eDialogShell(
        title = "导入 MCP 配置",
        onDismissRequest = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
            Button(onClick = onConfirm, enabled = text.isNotBlank()) { Text("导入") }
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                McpScope.entries.forEachIndexed { index, item ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index, McpScope.entries.size),
                        selected = scope == item,
                        onClick = { onScopeChange(item) },
                        label = { Text(item.label, maxLines = 1) },
                    )
                }
            }
            M3eDialogTextField(
                value = text,
                onValueChange = onChange,
                hint = "JSON 配置",
                singleLine = false,
                isError = error != null,
            )
            Text(
                text = error ?: "粘贴 {\"mcpServers\": { … }} 配置。支持 stdio / http、" +
                    "exposure、toolExposure、timeout、cwd 与 description；" +
                    "同名或 -/_ 命名空间冲突条目会被跳过，sse 类型将被拒绝。",
                style = MaterialTheme.typography.bodyMedium,
                color = if (error != null) scheme.error else scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun McpFieldError(message: String?, touched: Boolean) {
    if (message == null || !touched) return
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(start = M3eDimens.RowPaddingH, bottom = 4.dp),
    )
}

@Composable
private fun McpKeyValueEditor(
    title: String,
    value: String,
    onChange: (String) -> Unit,
    resetKey: String?,
    error: String?,
    touched: Boolean,
    keyHint: String,
    valueHint: String,
) {
    val scheme = MaterialTheme.colorScheme
    val initialPairs = remember(resetKey, value) { parsePairsOrNull(value) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = M3eDimens.RowPaddingH, vertical = 6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
        )

        if (initialPairs == null) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(title) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            McpFieldError(error, touched)
            Text(
                text = "这段内容不是合法的 JSON 对象，暂时以原文编辑；" +
                    "改成 { } 形式的键值对后会切回逐行编辑。",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            return@Column
        }

        var rows by remember(resetKey) { mutableStateOf(initialPairs) }
        rows.forEachIndexed { index, pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = pair.first,
                    onValueChange = { v ->
                        rows = rows.toMutableList().also { it[index] = v to it[index].second }
                        onChange(serializePairs(rows))
                    },
                    label = { Text(keyHint) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = pair.second,
                    onValueChange = { v ->
                        rows = rows.toMutableList().also { it[index] = it[index].first to v }
                        onChange(serializePairs(rows))
                    },
                    label = { Text(valueHint) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp),
                )
                TextButton(
                    onClick = {
                        rows = rows.toMutableList().also { it.removeAt(index) }
                        onChange(serializePairs(rows))
                    },
                ) {
                    Icon(
                        painter = ZhiIcons.close,
                        contentDescription = "删除这一条",
                        modifier = Modifier.size(M3eDimens.IconSmall),
                    )
                }
            }
        }

        TextButton(onClick = { rows = rows + ("" to "") }) { Text("添加一条") }
        McpFieldError(error, touched)
    }
}

/** JSON 文本 → 有序键值对；不是合法对象时返回 null（调用方退回原文编辑）。 */
private fun parsePairsOrNull(text: String): List<Pair<String, String>>? {
    if (text.isBlank()) return emptyList()
    return runCatching {
        val obj = org.json.JSONObject(text)
        obj.keys().asSequence().map { key -> key to obj.optString(key, "") }.toList()
    }.getOrNull()
}

/** 键值对 → JSON 文本。 */
private fun serializePairs(pairs: List<Pair<String, String>>): String {
    val named = pairs.filter { it.first.isNotBlank() }
    if (named.isEmpty()) return ""
    return org.json.JSONObject().apply {
        named.forEach { (k, v) -> put(k.trim(), v) }
    }.toString(2)
}
