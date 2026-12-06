package com.zhizhu.zhicode.compose.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.WorkspaceTab
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eFileSelectionToolbar
import com.zhizhu.zhicode.compose.ui.skin.miuix.FileSelectionToolbar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun WideWorkspace(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    glass: Glass,
    drawerOverlay: @Composable () -> Unit = {},
    sidebarContent: @Composable (Modifier, SidebarLaunch?, () -> Unit, @Composable () -> Unit) -> Unit =
        { modifier, launch, handled, header ->
            ZhiSidebarHost(state, viewModel, modifier, launch, handled, header)
        },
) {
    val geometry = rememberAdaptiveWorkspaceGeometry()
    var preferExpanded by rememberSaveable { mutableStateOf(true) }
    var sidebarLaunch by rememberSaveable { mutableStateOf<SidebarLaunch?>(null) }
    val expanded = preferExpanded && geometry.canPinSidebar
    val placement = geometry.panelPlacement(state.tab != WorkspaceTab.CHAT, expanded)
    val pageSet = LocalZhiPageSet.current
    val chatState = rememberSaveableStateHolder()
    val sidebarState = rememberSaveableStateHolder()
    val isM3e = pageSet.isM3e
    val panelColor = if (isM3e) MaterialTheme.colorScheme.surfaceContainerLow else ZhiColors.panelSurface()
    val ink = if (isM3e) MaterialTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface
    val divider = if (isM3e) MaterialTheme.colorScheme.outlineVariant else ink.copy(alpha = 0.12f)
    val toggleSidebar: () -> Unit = {
        if (geometry.canPinSidebar) {
            preferExpanded = !expanded
        } else {
            viewModel.openSidebar()
        }
    }
    fun openSidebarAction(launch: SidebarLaunch) {
        sidebarLaunch = launch
        if (geometry.canPinSidebar) preferExpanded = true else viewModel.openSidebar()
    }
    LaunchedEffect(expanded) {
        if (expanded) viewModel.refreshSessions()
    }
    LaunchedEffect(expanded, state.sidebarOpen) {
        if (expanded && state.sidebarOpen) viewModel.closeSidebar()
    }
    BackHandler(enabled = placement != WorkspacePanelPlacement.Closed && !state.sidebarOpen) {
        if (state.tab == WorkspaceTab.FILES && (state.fileSelectionMode || state.fileSelection.isNotEmpty())) {
            viewModel.clearFileSelection()
        } else {
            viewModel.selectTab(WorkspaceTab.CHAT)
        }
    }
    // 侧栏内容直接复用 ZhiSidebarHost，顶部只额外挂一个收起按钮。
    val pinHeader: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            LandscapeIcon(ZhiIcons.menu, "收起侧栏", toggleSidebar)
        }
    }
    val drawerHeader: @Composable () -> Unit = {}
    val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
    Row(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
        // 展开/收起时宽度过渡，避免对话区被瞬间挤一下。
        val sidebarWidth by androidx.compose.animation.core.animateDpAsState(
            targetValue = (if (expanded) ExpandedSidebarDp else SidebarRailDp).dp,
            animationSpec = androidx.compose.animation.core.tween(
                durationMillis = ZhiMotion.EXIT_MILLIS,
                easing = top.yukonga.miuix.kmp.anim.DecelerateEasing(1.5f),
            ),
            label = "sidebarWidth",
        )
        val sidebarModifier = Modifier.width(sidebarWidth)
            .fillMaxHeight().background(panelColor)
        if (expanded) {
            sidebarState.SaveableStateProvider("workspace-sidebar") {
                sidebarContent(sidebarModifier.padding(bottom = LocalBottomBarInset.current),
                    sidebarLaunch, { sidebarLaunch = null }, pinHeader)
            }
        } else {
            Column(sidebarModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    LandscapeIcon(ZhiIcons.menu, "展开侧栏", toggleSidebar)
                    // 顶部只留「新建」，插件已下移到「更多」。
                    LandscapeIcon(ZhiIcons.add, "新建工作区", { openSidebarAction(SidebarLaunch.AddWorkspace) })
                    LandscapeIcon(ZhiIcons.search, "搜索会话或工作区", { openSidebarAction(SidebarLaunch.Search) })
                }
                val bottomInset = LocalBottomBarInset.current
                // 收起态底部放新建对话。
                LandscapeIcon(
                    ZhiIcons.newSession,
                    "新建对话",
                    viewModel::newSession,
                    Modifier.padding(bottom = bottomInset),
                )
            }
        }
        ZhiVerticalDivider(thickness = 1.dp, color = divider)
        if (placement != WorkspacePanelPlacement.InPlace) {
            Column(Modifier.weight(1f)) {
                LandscapeHeader(state, state.activeSession?.title.orEmpty(), viewModel)
                CompositionLocalProvider(LocalCompactTopInsetOverride provides 0.dp) {
                    chatState.SaveableStateProvider("landscape-chat") {
                        pageSet.ChatContent(state, viewModel, true, Modifier.weight(1f), glass)
                    }
                }
            }
        }
        if (placement == WorkspacePanelPlacement.SideBySide) ZhiVerticalDivider(thickness = 1.dp, color = divider)
        if (placement != WorkspacePanelPlacement.Closed) {
            val panelModifier = geometry.panelWidth(expanded)?.let { Modifier.width(it.dp) } ?: Modifier.weight(1f)
            Column(panelModifier.fillMaxHeight()) {
                LandscapeHeader(state, state.tab.label, viewModel, toolPane = true,
                    showToolSwitches = placement == WorkspacePanelPlacement.InPlace)
                Column(Modifier.weight(1f)) {
                    when (state.tab) {
                        WorkspaceTab.FILES -> pageSet.FilesContent(state, viewModel, Modifier.weight(1f))
                        WorkspaceTab.TERMINAL -> pageSet.TerminalContent(state, viewModel, Modifier.fillMaxSize())
                        WorkspaceTab.CHAT -> Unit
                    }
                    if (state.tab == WorkspaceTab.FILES && (state.fileSelectionMode || state.fileSelection.isNotEmpty())) {
                        LandscapeFileTools(state, viewModel)
                    }
                }
                if (placement == WorkspacePanelPlacement.InPlace) {
                    PageFeedback(state.message, state.messageIsError, viewModel::clearMessage)
                }
            }
        }
    }
    if (!expanded) {
        ZhiSideDrawer(
            open = state.sidebarOpen,
            onClose = viewModel::closeSidebar,
            width = ExpandedSidebarDp.dp,
            overlayHost = drawerOverlay,
        ) {
            sidebarState.SaveableStateProvider("drawer-sidebar") {
                sidebarContent(Modifier.fillMaxSize(), sidebarLaunch, { sidebarLaunch = null }, drawerHeader)
            }
        }
    }
}

@Composable
private fun LandscapeHeader(
    state: WorkspaceUiState,
    title: String,
    viewModel: WorkspaceViewModel,
    toolPane: Boolean = false,
    showToolSwitches: Boolean = true,
) {
    val m3e = LocalZhiPageSet.current.isM3e
    val ink = if (m3e) MaterialTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface
    val secondary = if (m3e) MaterialTheme.colorScheme.onSurfaceVariant else MiuixTheme.colorScheme.onSurfaceVariantSummary
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (toolPane) {
            LandscapeIcon(ZhiIcons.back, "返回对话", { viewModel.selectTab(WorkspaceTab.CHAT) })
        }
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            if (title.isNotBlank()) Text(title, color = ink, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!toolPane && state.composerBusy) {
                Text("工作中", color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (showToolSwitches) {
            LandscapeIcon(ZhiIcons.files, if (state.tab == WorkspaceTab.FILES) "关闭文件面板" else "打开文件面板", {
                viewModel.selectTab(if (state.tab == WorkspaceTab.FILES) WorkspaceTab.CHAT else WorkspaceTab.FILES)
            })
            LandscapeIcon(ZhiIcons.terminal, if (state.tab == WorkspaceTab.TERMINAL) "关闭终端面板" else "打开终端面板", {
                viewModel.selectTab(if (state.tab == WorkspaceTab.TERMINAL) WorkspaceTab.CHAT else WorkspaceTab.TERMINAL)
            })
        }
    }
}

@Composable
private fun LandscapeGlyph(icon: Painter, ink: androidx.compose.ui.graphics.Color) {
    if (LocalZhiPageSet.current.isM3e) androidx.compose.material3.Icon(icon, null, Modifier.size(20.dp), tint = ink)
    else top.yukonga.miuix.kmp.basic.Icon(icon, null, Modifier.size(20.dp), tint = ink)
}

@Composable
private fun LandscapeIcon(icon: Painter, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (LocalZhiPageSet.current.isM3e) {
        androidx.compose.material3.IconButton(onClick, modifier.size(48.dp)) {
            androidx.compose.material3.Icon(icon, label, Modifier.size(20.dp))
        }
    } else {
        ZhiIconButton(icon, label, onClick, modifier)
    }
}

@Composable
private fun LandscapeFileTools(state: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    Box(Modifier.fillMaxWidth().padding(bottom = LocalBottomBarInset.current)) {
        if (LocalZhiPageSet.current.isM3e) {
            M3eFileSelectionToolbar(true, state.fileEntries, state.fileSelection,
                viewModel::attachSelectedEntries, viewModel::renameSelectedEntry, viewModel::deleteSelectedEntries,
                viewModel::copySelectedEntries, viewModel::moveSelectedEntries, state.fileClipboard.size, state.fileClipboardMove,
                viewModel::pasteFilesIntoCurrentDirectory, viewModel::toggleSelectAllFiles, viewModel::clearFileSelection)
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                FileSelectionToolbar(true, state.fileEntries, state.fileSelection, NoGlass,
                    viewModel::attachSelectedEntries, viewModel::renameSelectedEntry, viewModel::deleteSelectedEntries,
                    viewModel::copySelectedEntries, viewModel::moveSelectedEntries, state.fileClipboard.size, state.fileClipboardMove,
                    viewModel::pasteFilesIntoCurrentDirectory, viewModel::toggleSelectAllFiles, viewModel::clearFileSelection)
            }
        }
    }
}
