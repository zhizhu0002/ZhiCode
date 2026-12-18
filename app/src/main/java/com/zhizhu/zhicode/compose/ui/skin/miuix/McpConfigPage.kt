package com.zhizhu.zhicode.compose.ui.skin.miuix

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.Clipboard
import com.zhizhu.zhicode.compose.model.McpConfigState
import com.zhizhu.zhicode.compose.model.McpExposure
import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.McpServer
import com.zhizhu.zhicode.compose.model.McpServerDraft
import com.zhizhu.zhicode.compose.model.McpServerStatus
import com.zhizhu.zhicode.compose.model.McpToolInfo
import com.zhizhu.zhicode.compose.model.McpType
import com.zhizhu.zhicode.compose.ui.ZhiAnchoredActionMenu
import com.zhizhu.zhicode.compose.ui.rememberActionBusy
import com.zhizhu.zhicode.compose.ui.ZhiFieldError
import com.zhizhu.zhicode.compose.ui.ZhiFloatingActionButton
import com.zhizhu.zhicode.compose.ui.ZhiIconButton
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiSegmentedTabs
import com.zhizhu.zhicode.compose.ui.ZhiLoadingIndicator
import com.zhizhu.zhicode.compose.ui.ZhiSmallPill
import com.zhizhu.zhicode.compose.ui.ZhiTextField
import com.zhizhu.zhicode.compose.ui.TopBarTabRowPadding
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import com.zhizhu.zhicode.compose.ui.dialogs.DialogShell
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiDialogWidth
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiSheetCardColors
import com.zhizhu.zhicode.compose.ui.settings.SettingsGroup
import com.zhizhu.zhicode.compose.ui.settings.SettingsLoadingHint
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageKey
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageStack
import com.zhizhu.zhicode.compose.ui.settings.SettingsSubPage
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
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
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun McpConfigPage(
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
    /** 「全部测试」：一次测完所有启用的服务器（引擎本来就支持批量）。 */
    onTestAll: () -> Unit = {},
    onTrustProject: () -> Unit = {},
    /** 列表页筛选词（名称 / 命令 / 地址）。 */
    onQueryChange: (String) -> Unit = {},
) {
    if (config == null) return
    val form = config.form
    // 用「最后一次非空」而不是直接读 form：退出动画期间离场页还在画，
    // 那时 form 已经是 null 了。见 rememberLastNonNull 的说明。
    val shownForm = rememberLastNonNull(form)
    // 错误全文对话框：点某台服务器的错误摘要时打开。
    var errorDetail by remember { mutableStateOf<Pair<String, String>?>(null) }
    // FAB 拉起的「怎么添加」选择表。
    var showAddSheet by remember { mutableStateOf(false) }
    // 同 shownForm：退出动画期间这两个字段已经是 null，内容得靠「最后一次非空」兜住。
    val shownErrorDetail = rememberLastNonNull(errorDetail)
    val shownImportText = rememberLastNonNull(config.importText)

    // 表单有未保存的改动时，返回先问一次（顶栏返回 / 边缘滑动 / 系统返回都走 onBack）。
    // 判定在 McpServerDraft.dirty：与打开表单那一刻的字段指纹相比。
    var confirmDiscard by remember { mutableStateOf(false) }
    val requestCancelForm: () -> Unit = {
        if (form?.dirty == true) confirmDiscard = true else onCancelForm()
    }

    SettingsPageStack(
        // 路径含最底下那一页：栈要靠整条路径算层级与方向。
        path = listOf(
            SettingsPageKey("mcp.list", 0),
            if (form != null) SettingsPageKey("mcp.form", 1) else null,
        ).filterNotNull(),
        onBack = if (form == null) onDismiss else requestCancelForm,
    ) { key ->
        val draft = if (key.id == "mcp.form") shownForm else null
        if (draft == null) {
            SettingsSubPage(
                title = "MCP 服务器",
                onBack = onDismiss,
                // 「添加」与「导入」合成一个 FAB 拉起的底栏（与技能页同一形态）
                floatingActionButton = {
                    ZhiFloatingActionButton(
                        onClick = { showAddSheet = true },
                        description = "添加 MCP 服务器",
                    )
                },
                overlay = {
                    // 浮层**常驻组合、只翻 `show`**：Miuix 的退出动画在 `*ContentLayout`
                    // 内部的 `Animatable` 里，组件一被移除就再也没机会播（见 SkillsOverlay 文件头）。
                    AddMcpSheet(
                        show = showAddSheet,
                        onDismiss = { showAddSheet = false },
                        onManual = {
                            showAddSheet = false
                            onNew()
                        },
                        onImport = {
                            showAddSheet = false
                            onOpenImport()
                        },
                    )
                    shownErrorDetail?.let { detail ->
                        TextDetailDialog(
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
                },
            ) {
                McpServerList(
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
        } else {
            var tab by rememberSaveable { mutableIntStateOf(0) }
            val savedServer = config.servers.firstOrNull {
                it.name == (draft.originalName ?: draft.name) &&
                    it.scope == (draft.originalScope ?: draft.scope)
            } ?: config.servers.firstOrNull { it.name == draft.name }
            val statusKey = savedServer?.name ?: draft.originalName ?: draft.name
            val tabs = remember { MCP_FORM_TABS }
            val pagerState = rememberPagerState(initialPage = tab, pageCount = { tabs.size })
            val pagerScope = rememberCoroutineScope()
            val currentTab by rememberUpdatedState(tab)
            LaunchedEffect(pagerState, currentTab) {
                if (pagerState.currentPage != currentTab) pagerState.springAnimateToPage(currentTab)
            }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.currentPage to pagerState.isScrollInProgress }
                    .collect { (page, scrolling) ->
                        if (!scrolling && page in tabs.indices && page != currentTab) tab = page
                    }
            }
            SettingsSubPage(
                title = if (draft.isEditing) "编辑 MCP 服务器" else "添加 MCP 服务器",
                onBack = requestCancelForm,
                action = "保存" to (if (draft.saveable) onSave else null),
                // 保存动作在飞时禁用顶栏按钮：连点会写两份配置（第二次走进同名分支）。
                actionEnabled = !rememberActionBusy("mcp.save"),
                // TAB 栏走固定 header 槽位：切到「工具」往下滚几屏之后还得能切回去。
                header = {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = TopBarTabRowPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        ZhiSegmentedTabs(
                            tabs = tabs,
                            selectedIndex = pagerState.currentPage,
                            onSelect = { index -> pagerScope.launch { pagerState.springAnimateToPage(index) } },
                            modifier = Modifier.fillMaxWidth(),
                            matchWidth = true,
                        )
                    }
                },
                overlay = {
                    // 错误详情是从列表页拉起来的（见 onShowError），但表单页里也留着同一位客人：
                    // 它不套 `if`，退出动画才跑得起来。
                    shownErrorDetail?.let { detail ->
                        TextDetailDialog(
                            show = errorDetail != null,
                            title = detail.first,
                            body = detail.second,
                            onDismiss = { errorDetail = null },
                        )
                    }
                },
            ) {
                // 内容直接由 Pager 跟随 TAB 弹簧切换，页面位移与顶栏高亮同源；
                // 不再额外叠 AnimatedContent 淡变，避免两套动画互相竞争。
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth(),
                    userScrollEnabled = false,
                    beyondViewportPageCount = 0,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        snapAnimationSpec = PagerNavigationSpringSpec,
                    ),
                    key = { tabs[it] },
                ) { tabIndex ->
                    if (tabIndex == 0) {
                        McpConnectionForm(draft = draft, onChange = onDraftChange)
                    } else {
                        McpToolsTab(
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

    // 表单页的「放弃修改？」确认。放在页面栈外面：栈里每一页都会重画，
    // 而对话框是叠在整页之上的（与技能 / 角色卡 / 记忆三页同一写法）。
    UnsavedChangesDialog(
        visible = confirmDiscard,
        onKeepEditing = { confirmDiscard = false },
        onDiscard = {
            confirmDiscard = false
            onCancelForm()
        },
    )
}

/** 表单的两个 TAB。顺序即页面顺序；切换靠 [McpConfigOverlay] 里的 [rememberSaveable] 下标。 */
private val MCP_FORM_TABS = listOf("基本设置", "工具")

@Composable
private fun McpServerList(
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
    val scheme = MiuixTheme.colorScheme
    Column {
        Text(
            text = buildString {
                append("用户配置：").append(config.filePath)
                if (config.projectFilePath.isNotBlank()) {
                    append("\n项目配置：").append(config.projectFilePath)
                }
            },
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        )

        if (!config.projectTrusted && config.servers.any { it.scope == McpScope.PROJECT }) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "当前项目尚未加入 Pi 信任列表，项目级 .pi/mcp.json 中的服务器暂不会加载执行。",
                        color = scheme.error,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    )
                    TextButton(text = "信任项目并启用", onClick = onTrustProject)
                }
            }
        }

        if (config.parseErrors.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
            ) {
                Text(
                    text = config.parseErrors.joinToString("\n"),
                    color = scheme.error,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        if (config.loading) {
            SettingsLoadingHint()
        } else if (config.servers.isEmpty()) {
            McpEmptyState()
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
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
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    modifier = Modifier.weight(1f),
                )
                val testing = config.testing.isNotEmpty()
                TextButton(
                    text = if (testing) "测试中…" else "全部测试",
                    onClick = onTestAll,
                    enabled = !testing && config.enabledCount > 0,
                )
            }

            if (config.servers.size > 3) {
                ZhiTextField(
                    value = config.query,
                    onValueChange = onQueryChange,
                    label = "筛选服务器（名称 / 命令 / 地址 / 说明）",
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

            val visible = config.visibleServers
            if (visible.isEmpty()) {
                Text(
                    text = "没有匹配「${config.query}」的服务器。",
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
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
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

/** FAB 拉起的「怎么添加」选择表。 */
@Composable
private fun AddMcpSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onManual: () -> Unit,
    onImport: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    OverlayBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        title = "添加 MCP 服务器",
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            colors = ZhiSheetCardColors(),
        ) {
            BasicComponent(
                title = "手动添加",
                titleColor = BasicComponentDefaults.titleColor(color = scheme.onBackground),
                summary = "自己填名称、连接方式与地址（或启动命令）",
                summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                startAction = { RowIcon(ZhiIcons.edit, scheme.primary) },
                onClick = onManual,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            )
            BasicComponent(
                title = "从 JSON 导入",
                titleColor = BasicComponentDefaults.titleColor(color = scheme.onBackground),
                summary = "粘贴 {\"mcpServers\": { … }}，可一次导入多台",
                summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                startAction = { RowIcon(ZhiIcons.file, scheme.primary) },
                onClick = onImport,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

/** 行首的小图标，统一尺寸。与技能页那张表同一个写法。 */
@Composable
private fun RowIcon(icon: androidx.compose.ui.graphics.painter.Painter, tint: androidx.compose.ui.graphics.Color) {
    Icon(
        painter = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(18.dp).padding(end = 2.dp),
    )
}

/** 一台都没有时的空态：大图标 + 一句话 + 怎么开始。与技能页同一形态。 */
@Composable
private fun McpEmptyState() {
    val scheme = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            // 与设置主页那一行的图标**同一个**（ZhiIcons.sandbox）：点进来时看到的
            painter = ZhiIcons.sandbox,
            contentDescription = null,
            tint = scheme.onSurfaceVariantSummary.copy(alpha = 0.45f),
            modifier = Modifier.size(56.dp),
        )
        Text(
            text = "没有 MCP 服务器",
            color = scheme.onBackground,
            fontSize = MiuixTheme.textStyles.main.fontSize,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "点右下角 + 添加，或用右上角「导入」粘贴一份 JSON 配置",
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
        )
    }
}

/** 一台服务器一张卡。 */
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
    val scheme = MiuixTheme.colorScheme
    var menuAt by remember { mutableStateOf<DpOffset?>(null) }
    val busy = testing || authBusy
    val menuItems = buildList<Pair<String, () -> Unit>> {
        add("测试连接" to onTest)
        if (!server.type.needsCommand && server.enabled) {
            add("OAuth 登录" to onLogin)
            if (status?.connected == true) add("清除登录凭证" to onLogout)
        }
        add("编辑" to onEdit)
        add("删除" to onDelete)
    }

    Box {
        Card(
            onClick = onEdit,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        busy -> ZhiLoadingIndicator(size = 16.dp)
                        status?.connected == true -> Icon(
                            painter = ZhiIcons.done,
                            contentDescription = "已连接",
                            tint = scheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        status != null && status.stateLabel != "disabled" -> Icon(
                            painter = ZhiIcons.failed,
                            contentDescription = "未就绪",
                            tint = scheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        else -> Icon(
                            painter = ZhiIcons.sandbox,
                            contentDescription = "未测试",
                            tint = scheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = server.name,
                            color = if (server.enabled) scheme.onBackground else scheme.onSurfaceVariantSummary,
                            fontSize = MiuixTheme.textStyles.main.fontSize,
                            fontWeight = FontWeight.Medium,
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
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ZhiSmallPill(label = transportLabel(server.type))
                        ZhiSmallPill(label = if (server.scope == McpScope.PROJECT) "项目级" else "用户级")
                        ZhiSmallPill(label = server.exposure.shortLabel)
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
                            color = scheme.onSurfaceVariantSummary,
                            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = server.summary,
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = server.enabled,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.padding(end = 2.dp),
                )
                ZhiIconButton(
                    icon = ZhiIcons.more,
                    description = "更多操作",
                    onClick = { menuAt = DpOffset.Zero },
                    iconSize = 18.dp,
                )
            }
        }

        // 不套 `if`：`open` 是布尔入参，浮层常驻才播得完退出动画（见 ZhiAnchoredActionMenu）。
        ZhiAnchoredActionMenu(
            open = menuAt != null,
            labels = menuItems.map { it.first },
            onSelect = { index ->
                menuAt = null
                menuItems.getOrNull(index)?.second?.invoke()
            },
            onDismiss = { menuAt = null },
            fingerOffset = null,
        )
    }
}

/** 连接状态那一行：授权中 / 测试中 / 已停用 / 需要登录 / 已连接 N 个工具 / 失败。 */
@Composable
private fun McpStatusLine(
    server: McpServer,
    status: McpServerStatus?,
    testing: Boolean,
    authBusy: Boolean,
    onShowError: (String) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    when {
        authBusy -> Row(verticalAlignment = Alignment.CenterVertically) {
            ZhiLoadingIndicator(size = 13.dp)
            Text(
                text = "正在进行 OAuth 授权…",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                modifier = Modifier.padding(start = 6.dp),
            )
        }

        testing -> Row(verticalAlignment = Alignment.CenterVertically) {
            ZhiLoadingIndicator(size = 13.dp)
            Text(
                text = "正在连接…",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                modifier = Modifier.padding(start = 6.dp),
            )
        }

        !server.enabled || status?.stateLabel == "disabled" -> Text(
            text = "已停用",
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
        )

        status == null -> Text(
            text = "未测试 · 点 ⋮ 里的「测试连接」",
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
        )

        status.needsAuth -> Text(
            text = buildString {
                append("需要 OAuth 登录鉴权")
                if (status.authProvider.isNotBlank()) append("（").append(status.authProvider).append("）")
            },
            color = scheme.error,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
        )

        status.connected -> Text(
            text = buildString {
                append("已连接 · ${status.tools.size} 个工具")
                val overridden = status.tools.count { it.hasOverride }
                if (overridden > 0) append("（$overridden 个独立覆盖）")
                if (status.hasResources) append(" · 含资源")
            },
            color = scheme.primary,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
        )

        else -> Text(
            text = "连接失败：${status.error}（点这里看全文）",
            color = scheme.error,
            fontSize = MiuixTheme.textStyles.footnote2.fontSize,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .clickableText { onShowError(status.error) },
        )
    }
}

/** 只用来给「连接失败」那行加点击：名字直白，避免和 Compose 的 clickable 混淆。 */
private fun Modifier.clickableText(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(onClick = onClick))
private fun transportLabel(type: McpType): String = when (type) {
    McpType.STDIO -> "stdio"
    McpType.HTTP -> "HTTP"
}

/** 「基本设置」页：名称 / 连接方式 / 启用 / 暴露策略 / 作用范围 + 连接参数。 */
@Composable
private fun McpConnectionForm(
    draft: McpServerDraft,
    onChange: ((McpServerDraft) -> McpServerDraft) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    var nameTouched by remember(draft.originalName) { mutableStateOf(false) }
    var commandTouched by remember(draft.originalName) { mutableStateOf(false) }
    var urlTouched by remember(draft.originalName) { mutableStateOf(false) }
    var timeoutTouched by remember(draft.originalName) { mutableStateOf(false) }
    var envTouched by remember(draft.originalName) { mutableStateOf(false) }
    var headersTouched by remember(draft.originalName) { mutableStateOf(false) }
    Column {
        SettingsGroup("服务器") {
            ZhiTextField(
                value = draft.name,
                onValueChange = { v ->
                    nameTouched = true
                    onChange { it.copy(name = v) }
                },
                label = "服务器名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            )
            FieldError(draft.nameError, nameTouched)

            ZhiTextField(
                value = draft.description,
                onValueChange = { v -> onChange { it.copy(description = v) } },
                label = "服务器说明 description（可选）",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            )

            OverlayDropdownPreference(
                items = McpType.entries.map { it.label },
                selectedIndex = McpType.entries.indexOf(draft.type).coerceAtLeast(0),
                title = "连接方式",
                summary = null,
                onSelectedIndexChange = { index ->
                    McpType.entries.getOrNull(index)?.let { type -> onChange { it.copy(type = type) } }
                },
            )

            SwitchPreference(
                title = "启用",
                summary = "停用后配置仍保留，但 Agent 不会加载或连接该服务器。",
                checked = draft.enabled,
                onCheckedChange = { v -> onChange { it.copy(enabled = v) } },
            )

            OverlayDropdownPreference(
                items = McpScope.entries.map { it.label },
                selectedIndex = McpScope.entries.indexOf(draft.scope).coerceAtLeast(0),
                title = "作用范围",
                summary = if (draft.scope == McpScope.PROJECT) "<project>/.pi/mcp.json" else "~/.pi/agent/mcp.json",
                onSelectedIndexChange = { index ->
                    McpScope.entries.getOrNull(index)?.let { scope -> onChange { it.copy(scope = scope) } }
                },
            )

            OverlayDropdownPreference(
                items = McpExposure.entries.map { it.label },
                selectedIndex = McpExposure.entries.indexOf(draft.exposure).coerceAtLeast(0),
                title = "工具暴露策略 (exposure)",
                summary = null,
                onSelectedIndexChange = { index ->
                    McpExposure.entries.getOrNull(index)?.let { exposure -> onChange { it.copy(exposure = exposure) } }
                },
            )
        }

        SettingsGroup(if (draft.type.needsCommand) "启动参数" else "HTTP 连接") {
            if (draft.type.needsCommand) {
                ZhiTextField(
                    value = draft.command,
                    onValueChange = { v ->
                        commandTouched = true
                        onChange { it.copy(command = v) }
                    },
                    label = "启动命令",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
                FieldError(draft.commandError, commandTouched)
                ZhiTextField(
                    value = draft.argsText,
                    onValueChange = { v -> onChange { it.copy(argsText = v) } },
                    label = "命令参数（每行一个）",
                    useLabelAsPlaceholder = true,
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
                ZhiTextField(
                    value = draft.cwd,
                    onValueChange = { v -> onChange { it.copy(cwd = v) } },
                    label = "工作目录 cwd（可选）",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
                KeyValueEditor(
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
                ZhiTextField(
                    value = draft.url,
                    onValueChange = { v ->
                        urlTouched = true
                        onChange { it.copy(url = v) }
                    },
                    label = "服务器 URL",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
                FieldError(draft.urlError, urlTouched)
                KeyValueEditor(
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

            ZhiTextField(
                value = draft.timeoutText,
                onValueChange = { v ->
                    timeoutTouched = true
                    onChange { it.copy(timeoutText = v) }
                },
                label = "请求超时秒数 timeout（可选，默认 60）",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            )
            FieldError(draft.timeoutError, timeoutTouched)
        }

        Text(
            text = "「名称」支持字母、数字、_ 和 -；修改已有条目的名称或作用域会在保存时同步迁移记录。",
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** 「工具」页：连接测试、OAuth 登录与 Pi toolExposure 逐工具策略设置。 */
@Composable
private fun McpToolsTab(
    draft: McpServerDraft,
    savedServer: McpServer?,
    status: McpServerStatus?,
    testing: Boolean,
    authBusy: Boolean,
    onTest: () -> Unit,
    onLogin: () -> Unit,
    onToolExposureChange: (String, McpExposure?) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val defaultExposure = savedServer?.exposure ?: draft.exposure
    Column {
        if (!draft.isEditing || savedServer == null) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
            ) {
                BasicComponent(
                    title = "请先保存配置",
                    titleColor = BasicComponentDefaults.titleColor(color = scheme.onBackground),
                    summary = "保存服务器后，即可测试连接并调整各工具的 toolExposure 策略。",
                    summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        SettingsGroup("工具") {
            when {
                testing || authBusy -> Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ZhiLoadingIndicator(size = 15.dp)
                    Text(
                        text = if (authBusy) "正在等待 OAuth 授权…" else "正在连接服务器，读取工具清单…",
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                status?.needsAuth == true -> Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "此服务器需要 OAuth 授权登录后才能读取工具清单。",
                        color = scheme.error,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        fontWeight = FontWeight.Medium,
                    )
                    TextButton(
                        text = "浏览器登录",
                        onClick = onLogin,
                        enabled = savedServer != null,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                status == null -> Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "还没有工具清单。请先运行一次「测试连接」。",
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    )
                    TextButton(
                        text = "测试连接",
                        onClick = onTest,
                        enabled = savedServer != null,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                !status.connected -> Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "连接失败，读不到工具清单：${status.error}",
                        color = scheme.error,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        fontWeight = FontWeight.Medium,
                    )
                    TextButton(
                        text = "重试",
                        onClick = onTest,
                        enabled = savedServer != null,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                status.tools.isEmpty() -> Text(
                    text = "这台服务器声明了 0 个工具。",
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "共 ${status.tools.size} 个工具 · 默认 ${defaultExposure.shortLabel}",
                            color = scheme.onSurfaceVariantSummary,
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            modifier = Modifier.weight(1f),
                        )
                        if (savedServer != null && status.tools.any { it.hasOverride }) {
                            TextButton(
                                text = "全部恢复默认",
                                onClick = {
                                    status.tools.forEach { tool ->
                                        if (tool.hasOverride) onToolExposureChange(tool.name, null)
                                    }
                                },
                            )
                        }
                    }
                    status.tools.forEach { tool ->
                        McpToolRow(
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
                "CodeMode（通过 code tool 执行）、Deferred（按需检索）、Direct（直接暴露）、Hidden（隐藏不暴露）。",
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/** 一个工具一行：名称、toolExposure 选择胶囊，点开看描述与参数。 */
@Composable
private fun McpToolRow(
    tool: McpToolInfo,
    serverExposure: McpExposure,
    canEdit: Boolean,
    onExposureChange: (McpExposure?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val scheme = MiuixTheme.colorScheme
    val hidden = tool.effectiveExposure == McpExposure.HIDDEN
    val options = remember(serverExposure) {
        listOf("跟随服务器（${serverExposure.shortLabel}）" to null) +
            McpExposure.entries.map { it.label to it }
    }

    Column {
        BasicComponent(
            title = tool.name,
            titleColor = BasicComponentDefaults.titleColor(
                color = if (!hidden) scheme.onBackground else scheme.onSurfaceVariantSummary,
            ),
            summary = if (tool.parameters.isEmpty()) "无参数" else "${tool.parameters.size} 个参数",
            summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
            startAction = {
                Icon(
                    painter = if (expanded) ZhiIcons.collapse else ZhiIcons.expand,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(16.dp),
                )
            },
            endActions = {
                Box {
                    ZhiSmallPill(
                        label = if (tool.hasOverride) {
                            "${tool.effectiveExposure.shortLabel} *"
                        } else {
                            "跟随 · ${tool.effectiveExposure.shortLabel}"
                        },
                        onClick = { if (canEdit) menuOpen = true },
                        highlighted = tool.hasOverride,
                        outlined = !tool.hasOverride,
                    )
                    ZhiAnchoredActionMenu(
                        open = menuOpen,
                        labels = options.map { it.first },
                        onSelect = { idx ->
                            menuOpen = false
                            options.getOrNull(idx)?.let { (_, exp) -> onExposureChange(exp) }
                        },
                        onDismiss = { menuOpen = false },
                    )
                }
            },
            onClick = { expanded = !expanded },
            insideMargin = PaddingValues(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        )

        if (expanded) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (tool.description.isNotBlank()) {
                    Text(
                        text = tool.description,
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    )
                }
                if (tool.parameters.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tool.parameters.take(6).forEach { parameter ->
                            ZhiSmallPill(
                                label = parameter + if (parameter in tool.required) " *" else "",
                                highlighted = parameter in tool.required,
                            )
                        }
                        if (tool.parameters.size > 6) {
                            ZhiSmallPill(label = "+${tool.parameters.size - 6}")
                        }
                    }
                    Text(
                        text = "带 * 的是必填参数。",
                        color = scheme.onSurfaceVariantSummary,
                        fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                    )
                }
                Text(
                    text = if (tool.hasOverride) {
                        "当前工具已独立覆盖为：${tool.effectiveExposure.label}"
                    } else {
                        "当前工具继承服务器策略：${tool.effectiveExposure.label}"
                    },
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                )
            }
        }
    }
}

/** 长文本详情（连接错误的全文）。可滚动 + 复制。 */
@Composable
private fun TextDetailDialog(show: Boolean, title: String, body: String, onDismiss: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    OverlayDialog(
        show = show,
        onDismissRequest = onDismiss,
        // 居中形态（`largeScreen` 是**居中**开关，不是「大屏专用」）——
        // 不传的话手机竖屏会被判成「非大屏」，弹窗从底部升起。理由见 PermissionOverlay。
        largeScreen = true,
        maxWidth = ZhiDialogWidth.Compact,
    ) {
        DialogShell(
            title = title,
            actions = {
                TextButton(
                    text = "复制",
                    onClick = {
                        // 走共用的 Clipboard：它会挡掉空内容（清空用户的剪贴板），
                        // 也告诉我们系统是否已经自己弹了"已复制"提示。
                        Clipboard.copy(context, title, body)
                        onDismiss()
                    },
                )
                TextButton(text = "关闭", onClick = onDismiss)
            },
        ) {
            Text(
                text = body,
                color = scheme.onBackground,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 从 JSON 导入。格式是 Claude Desktop / 多数 MCP 文档里的那一份。 */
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
    val scheme = MiuixTheme.colorScheme
    OverlayDialog(
        show = show,
        onDismissRequest = onDismiss,
        largeScreen = true,
        maxWidth = ZhiDialogWidth.Compact,
    ) {
        DialogShell(
            title = "导入 MCP 配置",
            actions = {
                TextButton(text = "取消", onClick = onDismiss)
                TextButton(
                    text = "导入",
                    onClick = onConfirm,
                    enabled = text.isNotBlank(),
                )
            },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ZhiSegmentedTabs(
                    tabs = McpScope.entries.map { it.label },
                    selectedIndex = McpScope.entries.indexOf(scope).coerceAtLeast(0),
                    onSelect = { idx -> McpScope.entries.getOrNull(idx)?.let(onScopeChange) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    matchWidth = true,
                )
                ZhiTextField(
                    value = text,
                    onValueChange = onChange,
                    label = "JSON 配置",
                    useLabelAsPlaceholder = false,
                    singleLine = false,
                    minLines = 8,
                    textStyle = MiuixTheme.textStyles.main.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = error ?: "粘贴 {\"mcpServers\": { … }} 配置。支持 stdio / http、" +
                        "exposure、toolExposure、timeout、cwd 与 description；" +
                        "同名或 -/_ 命名空间冲突条目会被跳过，sse 类型将被拒绝。",
                    color = if (error != null) scheme.error else scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    fontWeight = if (error != null) FontWeight.Medium else FontWeight.Normal,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
}

/** MCP 表单里的校验提示：统一走 [ZhiFieldError]（见那里的两条纪律）。 */
@Composable
private fun FieldError(message: String?, touched: Boolean = true) =
    ZhiFieldError(message = message, touched = touched)

@Composable
private fun KeyValueEditor(
    title: String,
    value: String,
    onChange: (String) -> Unit,
    resetKey: String?,
    error: String?,
    touched: Boolean,
    keyHint: String,
    valueHint: String,
) {
    val scheme = MiuixTheme.colorScheme
    // 解析失败 = 显示原始文本框（见上面的说明）。
    val initialPairs = remember(resetKey, value) { parsePairsOrNull(value) }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(
            text = title,
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        )

        if (initialPairs == null) {
            // 退路：原样编辑那段文本。
            ZhiTextField(
                value = value,
                onValueChange = onChange,
                label = title,
                useLabelAsPlaceholder = true,
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
            ZhiFieldError(message = error, touched = touched)
            Text(
                text = "这段内容不是合法的 JSON 对象，暂时以原文编辑；改成 { } 形式的键值对后会切回逐行编辑。",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote2.fontSize,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            return@Column
        }

        // 逐行编辑：本地保留"还没填名字的空行"，写回时只序列化有名字的那些。
        var rows by remember(resetKey) { mutableStateOf(initialPairs) }
        rows.forEachIndexed { index, pair ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ZhiTextField(
                    value = pair.first,
                    onValueChange = { v ->
                        rows = rows.toMutableList().also { it[index] = v to it[index].second }
                        onChange(serializePairs(rows))
                    },
                    label = "名称",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                ZhiTextField(
                    value = pair.second,
                    onValueChange = { v ->
                        rows = rows.toMutableList().also { it[index] = it[index].first to v }
                        onChange(serializePairs(rows))
                    },
                    label = "值",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                ZhiIconButton(
                    icon = ZhiIcons.close,
                    description = "删除这一条",
                    onClick = {
                        rows = rows.toMutableList().also { it.removeAt(index) }
                        onChange(serializePairs(rows))
                    },
                    iconSize = 16.dp,
                )
            }
        }

        TextButton(
            text = "添加一条",
            onClick = {
                rows = rows + ("" to "")
                // 空行不写回：否则会先往磁盘塞一个空名字的头。
            },
            modifier = Modifier.padding(top = 2.dp),
        )
        ZhiFieldError(message = error, touched = touched)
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
    return org.json.JSONObject().apply { named.forEach { (k, v) -> put(k.trim(), v) } }.toString(2)
}
