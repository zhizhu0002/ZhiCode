package com.zhizhu.zhicode.compose.ui.skin.mochi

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
import com.zhizhu.zhicode.compose.model.McpConfigState
import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.McpServer
import com.zhizhu.zhicode.compose.model.McpServerDraft
import com.zhizhu.zhicode.compose.model.McpServerStatus
import com.zhizhu.zhicode.compose.model.McpToolInfo
import com.zhizhu.zhicode.compose.model.McpType
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiConfirmationDialog
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSwitch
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
fun MochiMcpConfigPage(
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
    onToolOptionsChange: (String, String, Boolean, Boolean) -> Unit,
    onOpenImport: () -> Unit,
    onImportTextChange: (String) -> Unit,
    onImportConfirm: () -> Unit,
    onImportCancel: () -> Unit,
    onTestAll: () -> Unit = {},
    onQueryChange: (String) -> Unit = {},
) {
    if (config == null) return
    val form = config.form
    var errorDetail by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val requestCancelForm: () -> Unit = {
        if (form?.dirty == true) confirmDiscard = true else onCancelForm()
    }

    MochiLazyCompactTitleScaffold(
        title = if (form == null) "MCP 服务器" else if (form.isEditing) "编辑 MCP 服务器" else "新增 MCP 服务器",
        navigationIcon = { MochiBackButton(onClick = if (form == null) onDismiss else requestCancelForm) },
        actions = {
            if (form == null) {
                MochiBarButton(text = "添加", onClick = { showAddSheet = true })
            } else {
                MochiBarButton(text = "保存", enabled = form.saveable, onClick = onSave)
            }
        },
    ) {
        if (form == null) {
            item { MochiListSectionFooter("配置文件：${config.filePath}") }

            if (config.loading) {
                item { MochiListSectionFooter("正在读取…") }
            } else if (config.servers.isEmpty()) {
                item {
                    MochiListSection(header = "还没有服务器") {
                        MochiListRow(
                            title = "手动添加",
                            subtitle = "逐项填写命令或地址",
                            chevron = true,
                            onClick = onNew,
                        )
                        MochiListRow(
                            title = "从 JSON 导入",
                            subtitle = "粘贴一份 mcpServers 配置",
                            chevron = true,
                            onClick = onOpenImport,
                        )
                    }
                }
            } else {
                item {
                    MochiListSection(header = "概览") {
                        MochiListRow(
                            title = "服务器",
                            subtitle = buildString {
                                append("${config.servers.size} 台 · ${config.enabledCount} 台启用")
                                val tested = config.status.values
                                if (tested.isNotEmpty()) {
                                    append(" · ").append(tested.count { it.connected }).append(" 台已连接")
                                }
                            },
                            value = if (config.testing.isNotEmpty()) "测试中…" else "全部测试",
                            enabled = config.testing.isEmpty() && config.enabledCount > 0,
                            onClick = onTestAll,
                        )
                    }
                }
                if (config.servers.size > 3) {
                    item {
                        MochiTextField(
                            value = config.query,
                            onValueChange = onQueryChange,
                            placeholder = "筛选服务器（名称 / 命令 / 地址）",
                            clearButton = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                val visible = config.visibleServers
                if (visible.isEmpty()) {
                    item { MochiListSectionFooter("没有匹配「${config.query}」的服务器。") }
                }
                visible.forEach { server ->
                    item(key = "mcp-${server.name}") {
                        MochiServerSection(
                            server = server,
                            status = config.status[server.name],
                            testing = config.testing.contains(server.name),
                            onEdit = { onEdit(server) },
                            onToggle = { onToggle(server) },
                            onDelete = { onDelete(server) },
                            onTest = { onTest(server.name) },
                            onShowError = { detail -> errorDetail = server.name to detail },
                        )
                    }
                }
                item {
                    MochiListSectionFooter(
                        "测试连接会真的启动本地进程或访问远端地址（每台最长等 30 秒），所以只在点「测试连接」时才执行。" +
                            "停用的服务器不会被 Agent 调用，也不会被测试。",
                    )
                }
            }
        } else {
            item {
                MochiListSection(header = "服务器") {
                    var nameTouched by remember(form.originalName) { mutableStateOf(false) }
                    MochiTextField(
                        value = form.name,
                        onValueChange = { value ->
                            nameTouched = true
                            onDraftChange { it.copy(name = value) }
                        },
                        placeholder = "服务器名称",
                        error = if (nameTouched) form.nameError else null,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                    MochiListPickerRow(
                        title = "连接方式",
                        options = McpType.entries.map { it.label }.toImmutableList(),
                        selectedIndex = McpType.entries.indexOf(form.type).coerceAtLeast(0),
                        onSelect = { index ->
                            McpType.entries.getOrNull(index)?.let { type -> onDraftChange { it.copy(type = type) } }
                        },
                    )
                    MochiListRow(
                        title = "启用",
                        subtitle = "停用后配置仍然保留，但 Agent 不会调用该服务器，也不会被测试",
                        trailing = {
                            MochiSwitch(
                                checked = form.enabled,
                                onCheckedChange = { on -> onDraftChange { it.copy(enabled = on) } },
                            )
                        },
                    )
                }
            }

            item {
                MochiListSection(header = if (form.type.needsCommand) "启动参数" else "HTTP 连接") {
                    if (form.type.needsCommand) {
                        var commandTouched by remember(form.originalName) { mutableStateOf(false) }
                        MochiTextField(
                            value = form.command,
                            onValueChange = { value ->
                                commandTouched = true
                                onDraftChange { it.copy(command = value) }
                            },
                            placeholder = "启动命令",
                            error = if (commandTouched) form.commandError else null,
                            clearButton = false,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                        MochiTextField(
                            value = form.argsText,
                            onValueChange = { value -> onDraftChange { it.copy(argsText = value) } },
                            placeholder = "命令参数（每行一个）",
                            singleLine = false,
                            maxLines = 4,
                            clearButton = false,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                        var envTouched by remember(form.originalName) { mutableStateOf(false) }
                        MochiTextField(
                            value = form.envText,
                            onValueChange = { value ->
                                envTouched = true
                                onDraftChange { it.copy(envText = value) }
                            },
                            placeholder = "环境变量（可选，每行 KEY=VALUE）",
                            singleLine = false,
                            maxLines = 4,
                            supportingText = if (envTouched) form.envError else null,
                            clearButton = false,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    } else {
                        var urlTouched by remember(form.originalName) { mutableStateOf(false) }
                        MochiTextField(
                            value = form.url,
                            onValueChange = { value ->
                                urlTouched = true
                                onDraftChange { it.copy(url = value) }
                            },
                            placeholder = "服务器 URL",
                            error = if (urlTouched) form.urlError else null,
                            clearButton = false,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                        var headersTouched by remember(form.originalName) { mutableStateOf(false) }
                        MochiTextField(
                            value = form.headersText,
                            onValueChange = { value ->
                                headersTouched = true
                                onDraftChange { it.copy(headersText = value) }
                            },
                            placeholder = "请求头（可选，每行 NAME: VALUE）",
                            singleLine = false,
                            maxLines = 4,
                            supportingText = if (headersTouched) form.headersError else null,
                            clearButton = false,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    }
                    MochiListPickerRow(
                        title = "作用范围",
                        options = McpScope.entries.map { it.label }.toImmutableList(),
                        selectedIndex = McpScope.entries.indexOf(form.scope).coerceAtLeast(0),
                        onSelect = { index ->
                            McpScope.entries.getOrNull(index)?.let { scope -> onDraftChange { it.copy(scope = scope) } }
                        },
                    )
                }
            }

            item {
                MochiListSectionFooter(
                    "「名称」用来在 Agent 调用时标识这台服务器，改动名称等于换了一台（原名称的记录会被覆盖）。",
                )
            }

            item {
                MochiListSection(header = "工具") {
                    val status = config.status[form.name]
                    if (!form.isEditing || !form.saveable) {
                        MochiListRow(
                            title = "先把上面的设置填完",
                            subtitle = "工具开关要按服务器名写进配置，所以名称与连接信息得先有效",
                        )
                    } else if (config.testing.contains(form.name)) {
                        MochiListRow(title = "正在连接服务器，读取工具清单…")
                    } else if (status == null) {
                        MochiListRow(
                            title = "还没有工具清单",
                            subtitle = "工具由服务器自己声明，要先连上去才拿得到",
                            value = "测试连接",
                            chevron = true,
                            onClick = { onTest(form.name) },
                        )
                    } else if (!status.connected) {
                        MochiListRow(
                            title = "连接失败，读不到工具清单",
                            subtitle = status.error,
                            value = "重试",
                            destructive = true,
                            onClick = { onTest(form.name) },
                        )
                    } else if (status.tools.isEmpty()) {
                        MochiListRow(title = "这台服务器声明了 0 个工具")
                    } else {
                        val allEnabled = status.tools.all { it.enabled }
                        MochiListRow(
                            title = "共 ${status.tools.size} 个工具",
                            subtitle = "${status.tools.count { !it.enabled }} 个已停用",
                            value = if (allEnabled) "全部停用" else "全部启用",
                            onClick = {
                                status.tools.forEach { tool ->
                                    if (tool.enabled == allEnabled) {
                                        onToolOptionsChange(form.name, tool.name, !allEnabled, tool.approval)
                                    }
                                }
                            },
                        )
                        status.tools.forEach { tool ->
                            MochiToolRow(
                                tool = tool,
                                onEnabledChange = { on -> onToolOptionsChange(form.name, tool.name, on, tool.approval) },
                                onApprovalChange = { on -> onToolOptionsChange(form.name, tool.name, tool.enabled, on) },
                            )
                        }
                    }
                }
            }

            item {
                MochiListSectionFooter(
                    "工具开关只影响本机：关掉的工具不会出现在 Agent 看到的清单里，也调用不了。" +
                        "「调用前需要确认」是让每次调用都弹一次确认框。",
                )
            }
        }
    }

    if (showAddSheet) {
        MochiDialog(
            visible = true,
            onDismissRequest = { showAddSheet = false },
            title = "添加 MCP 服务器",
            actions = persistentListOf(
                MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = { showAddSheet = false }),
            ),
        ) {
            MochiListSection {
                MochiListRow(
                    title = "手动添加",
                    subtitle = "逐项填写命令或地址",
                    chevron = true,
                    onClick = {
                        showAddSheet = false
                        onNew()
                    },
                )
                MochiListRow(
                    title = "从 JSON 导入",
                    subtitle = "粘贴一份 mcpServers 配置",
                    chevron = true,
                    onClick = {
                        showAddSheet = false
                        onOpenImport()
                    },
                )
            }
        }
    }

    errorDetail?.let { detail ->
        MochiDialog(
            visible = true,
            onDismissRequest = { errorDetail = null },
            title = detail.first,
            actions = persistentListOf(
                MochiDialogAction("关闭", MochiDialogActionRole.Cancel, onClick = { errorDetail = null }),
            ),
        ) {
            SelectionContainer {
                Text(
                    text = detail.second,
                    style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }

    config.importText?.let { text ->
        var draftText by rememberSaveable { mutableStateOf(text) }
        MochiDialog(
            visible = true,
            onDismissRequest = onImportCancel,
            title = "从 JSON 导入",
            actions = persistentListOf(
                MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = onImportCancel),
                MochiDialogAction("导入", MochiDialogActionRole.Primary, onClick = onImportConfirm),
            ),
        ) {
            Column {
                MochiTextField(
                    value = draftText,
                    onValueChange = {
                        draftText = it
                        onImportTextChange(it)
                    },
                    placeholder = "{ \"mcpServers\": { … } }",
                    singleLine = false,
                    maxLines = 10,
                    error = config.importError,
                    clearButton = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    MochiConfirmationDialog(
        visible = confirmDiscard,
        onDismissRequest = { confirmDiscard = false },
        title = "放弃未保存的改动？",
        message = "这台服务器的配置改过但还没保存，离开后改动会丢失。",
        actions = persistentListOf(
            MochiDialogAction("继续编辑", MochiDialogActionRole.Cancel, onClick = { confirmDiscard = false }),
            MochiDialogAction(
                "放弃",
                MochiDialogActionRole.Destructive,
                onClick = {
                    confirmDiscard = false
                    onCancelForm()
                },
            ),
        ),
    )
}

@Composable
private fun MochiServerSection(
    server: McpServer,
    status: McpServerStatus?,
    testing: Boolean,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit,
    onShowError: (String) -> Unit,
) {
    MochiListSection(header = server.name) {
        MochiListRow(
            title = server.name,
            subtitle = server.summary,
            value = when {
                testing -> "测试中…"
                status?.connected == true -> "已连接"
                status != null -> "失败"
                else -> "未测试"
            },
            chevron = true,
            onClick = onEdit,
        )
        status?.let {
            if (it.connected) {
                MochiListRow(title = "已连接 ${it.tools.size} 个工具")
            } else {
                MochiListRow(
                    title = "连接失败",
                    subtitle = it.error,
                    chevron = true,
                    destructive = true,
                    onClick = { onShowError(it.error) },
                )
            }
        }
        MochiListRow(title = "测试连接", enabled = !testing, onClick = onTest)
        MochiListRow(title = if (server.enabled) "停用" else "启用", onClick = onToggle)
        MochiListRow(title = "删除", destructive = true, onClick = onDelete)
    }
}

@Composable
private fun MochiToolRow(
    tool: McpToolInfo,
    onEnabledChange: (Boolean) -> Unit,
    onApprovalChange: (Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        MochiListRow(
            title = tool.name,
            subtitle = if (tool.parameters.isEmpty()) "无参数" else "${tool.parameters.size} 个参数",
            value = if (expanded) "收起" else "展开",
            chevron = true,
            onClick = { expanded = !expanded },
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MochiSwitch(
                checked = tool.approval,
                enabled = tool.enabled,
                onCheckedChange = onApprovalChange,
            )
            Text(
                text = "审批",
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
            MochiSwitch(checked = tool.enabled, onCheckedChange = onEnabledChange)
            Text(
                text = "启用",
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (tool.description.isNotBlank()) {
                    Text(
                        text = tool.description,
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (tool.parameters.isNotEmpty()) {
                    Text(
                        text = tool.parameters.joinToString("  ") { p ->
                            if (p in tool.required) "$p *" else p
                        },
                        style = MochiTheme.textStyles.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (tool.enabled) {
                        "「审批」开：每次调用这个工具都会弹出确认框。"
                    } else {
                        "工具已停用，「审批」开关暂时不起作用。"
                    },
                    style = MochiTheme.textStyles.labelMedium,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
