package com.zhizhu.zhicode.compose.ui.skin.miuix

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.zhizhu.zhicode.compose.data.TabBarPosition
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.effects.PageBlurBar
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration

import com.zhizhu.zhicode.compose.model.WorkspaceTab
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.CompactWorkspace
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.LocalBottomBarInset
import com.zhizhu.zhicode.compose.ui.PageFeedback
import com.zhizhu.zhicode.compose.ui.TopBarInsetCompact
import com.zhizhu.zhicode.compose.ui.TopBarState
import com.zhizhu.zhicode.compose.ui.WideWorkspace
import com.zhizhu.zhicode.compose.ui.ZhiOverlayHost
import com.zhizhu.zhicode.compose.ui.ZhiSideDrawer
import com.zhizhu.zhicode.compose.ui.ZhiSidebarHost
import com.zhizhu.zhicode.compose.ui.ZhiTopBar
import com.zhizhu.zhicode.compose.ui.debug.ZhiFrameTrace
import com.zhizhu.zhicode.compose.ui.debug.ZhiDebugHud
import top.yukonga.miuix.kmp.basic.Scaffold

@Composable
internal fun WorkspacePage(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    isDark: Boolean,
    wide: Boolean,
    glass: Glass,
    glassMain: Glass,
) {
    val configuration = LocalConfiguration.current
    val themeSettings = com.zhizhu.zhicode.compose.theme.LocalThemeSettings.current
    // 窄屏 Pager 状态提到这里：顶栏（标签高亮）与内容（页面滑动）必须共用同一个
    // `currentPage`，否则高亮只能等动画结束才更新。
    val compactTabs = remember { WorkspaceTab.entries.toList() }
    val compactPagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = state.tab.ordinal,
        pageCount = { compactTabs.size },
    )
    val showBottomNavigation = !wide && themeSettings.tabBarPositionValue == TabBarPosition.BOTTOM
    val fileSelectionActive = !wide &&
        (state.fileSelectionMode || state.fileSelection.isNotEmpty())
    val pageNavigationBackdrop = glassMain.backdrop
    val landscapeState = rememberSaveableStateHolder()

    // Edge-to-edge makes the transparent system navigation area part of the app window.
    Box(modifier = Modifier.fillMaxSize().background(ZhiColors.backdrop())) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (showBottomNavigation) {
                Box(
                    // 用来核对"导航栏实际位置与内容让位是否一致"。
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    /* 固定底栏 ↔ 选择工具栏的**形变**过渡。 */
                    val barMorph = updateTransition(
                        targetState = fileSelectionActive,
                        label = "bottomBarFileToolbarMorph",
                    )
                    val navAlpha by barMorph.animateFloat(
                        transitionSpec = { ZhiMotion.fadeOutSpec },
                        label = "bottomNavAlpha",
                    ) { selecting -> if (selecting) 0f else 1f }
                    val navSink by barMorph.animateFloat(
                        transitionSpec = { ZhiMotion.fadeOutSpec },
                        label = "bottomNavSink",
                    ) { selecting -> if (selecting) 1f else 0f }
                    val toolAlpha by barMorph.animateFloat(
                        transitionSpec = { ZhiMotion.fadeInSpec },
                        label = "bottomToolAlpha",
                    ) { selecting -> if (selecting) 1f else 0f }
                    val toolRise by barMorph.animateFloat(
                        transitionSpec = { ZhiMotion.fadeInSpec },
                        label = "bottomToolRise",
                    ) { selecting -> if (selecting) 0f else 1f }

                    if (navAlpha > 0f) {
                        PageBlurBar(
                            backdrop = pageNavigationBackdrop,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .graphicsLayer {
                                    alpha = navAlpha
                                    val shrink = 1f - 0.04f * navSink
                                    scaleX = shrink
                                    scaleY = shrink
                                    translationY = 10.dp.toPx() * navSink
                                },
                        ) {
                            NavigationBar(
                                // KSU 的做法：有可采样的背板时底栏底色必须是**透明**的
                                color = if (pageNavigationBackdrop != null) {
                                    Color.Transparent
                                } else {
                                    MiuixTheme.colorScheme.surface
                                },
                            ) {
                                WorkspaceTab.entries.forEach { tab ->
                                    val icon = when (tab) {
                                        WorkspaceTab.CHAT -> com.zhizhu.zhicode.compose.ui.ZhiMaterialIcons.ChatBubble
                                        WorkspaceTab.TERMINAL -> com.zhizhu.zhicode.compose.ui.ZhiMaterialIcons.Terminal
                                        WorkspaceTab.FILES -> com.zhizhu.zhicode.compose.ui.ZhiMaterialIcons.Folder
                                    }
                                    NavigationBarItem(
                                        modifier = Modifier.weight(1f),
                                        icon = icon,
                                        label = tab.label,
                                        selected = state.tab == tab,
                                        onClick = {
                                            ZhiFrameTrace.begin("tab:${tab.name}")
                                            viewModel.selectTab(tab)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (toolAlpha > 0f) {
                        FileSelectionToolbar(
                            visible = true,
                            entries = state.fileEntries,
                            selection = state.fileSelection,
                            glass = glassMain,
                            onAttach = viewModel::attachSelectedEntries,
                            onRename = viewModel::renameSelectedEntry,
                            onDelete = viewModel::deleteSelectedEntries,
                            onCopy = viewModel::copySelectedEntries,
                            onMove = viewModel::moveSelectedEntries,
                            clipboardCount = state.fileClipboard.size,
                            clipboardMove = state.fileClipboardMove,
                            onPaste = viewModel::pasteFilesIntoCurrentDirectory,
                            onSelectAll = viewModel::toggleSelectAllFiles,
                            onDismiss = viewModel::clearFileSelection,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .graphicsLayer {
                                    alpha = toolAlpha
                                    val grow = 0.96f + 0.04f * (1f - toolRise)
                                    scaleX = grow
                                    scaleY = grow
                                    translationY = 10.dp.toPx() * toolRise
                                },
                        )
                    }
                }
            }
        },
        // Miuix Scaffold defaults to `colorScheme.surface`. That opaque surface used to
        containerColor = ZhiColors.backdrop(),
        topBar = {
            if (wide) {
                // 宽屏：侧栏常驻，顶栏只覆盖右侧内容区 —— 由 WorkspaceLayouts
                // 里的 WideWorkspace 自己排侧栏 + 分隔线 + 顶栏，这里不重复挂。
            } else {
                ZhiTopBar(
                    state = TopBarState.from(state),
                    wide = false,
                    glass = glassMain,
                    onOpenSidebar = viewModel::openSidebar,
                    onSettings = {
                        ZhiFrameTrace.begin("settings:open")
                        viewModel.openSettings()
                    },
                    // 底栏模式下顶栏**不再画**标签行：同一组标签不能同时出现在两处，
                    // 那会让人分不清哪个是当前的。`null` 就是不渲染这个槽。
                    tabs = if (themeSettings.tabBarPositionValue == TabBarPosition.BOTTOM) {
                        null
                    } else {
                        WorkspaceTab.entries
                    },
                    selectedTab = state.tab,
                    // 标签高亮跟随 Pager，选中状态仍由 ViewModel 持有。
                    pagerPage = compactPagerState.currentPage,
                    onSelectTab = { tab ->
                        ZhiFrameTrace.begin("tab:${tab.name}")
                        // ViewModel 是唯一业务真源；Pager 由 state.tab 反向同步。
                        viewModel.selectTab(tab)
                    },
                )
            }
        },
    ) { padding ->
        val bottomInset = padding.calculateBottomPadding()
        Box(
            modifier = glassMain.capture(Modifier.fillMaxSize())
                .background(ZhiColors.backdrop()),
        ) {
            CompositionLocalProvider(LocalBottomBarInset provides bottomInset) {
                if (wide) {
                    landscapeState.SaveableStateProvider("landscape") {
                        WideWorkspace(
                            state = state,
                            viewModel = viewModel,
                            glass = glass,
                            drawerOverlay = { ZhiOverlayHost(state, viewModel, glassMain) },
                        )
                    }
                } else {
                    CompactWorkspace(
                        state = state,
                        viewModel = viewModel,
                        isDark = isDark,
                        glass = glass,
                        pagerState = compactPagerState,
                    )
                }
            }

            // ---- 非对话面板的反馈条 
            if (!wide && state.tab != WorkspaceTab.CHAT) {
                PageFeedback(
                    message = state.message,
                    isError = state.messageIsError,
                    onDismiss = viewModel::clearMessage,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = bottomInset + 8.dp),
                )
            }

            if (!state.sidebarOpen) {
                ZhiOverlayHost(state = state, viewModel = viewModel, glassMain = glassMain)
            }



            // ---- 全局调试浮层（debug 构建的 UI 调试页里打开）
            if (com.zhizhu.zhicode.compose.BuildConfig.DEBUG && state.debugOverlayEnabled) {
                ZhiDebugHud(
                    state = state,
                    viewModel = viewModel,
                    // 调试 HUD 在 glassMain.capture 子树内部，禁止它反向采样父背板。
                    glass = com.zhizhu.zhicode.compose.ui.NoGlass,
                    // 让出顶栏（含 Tab 行）的高度，否则药丸会被模糊顶栏压住。
                    topInset = TopBarInsetCompact,
                )
            }
        }
    }

    if (!wide && !showBottomNavigation) {
        val systemBottomInset = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
            .asPaddingValues().calculateBottomPadding()
        AnimatedVisibility(
            visible = fileSelectionActive,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = systemBottomInset + 8.dp),
            enter = fadeIn(ZhiMotion.fadeInSpec) + slideInVertically(ZhiMotion.enterSpec) { it / 4 },
            exit = fadeOut(ZhiMotion.fadeOutSpec) + slideOutVertically(ZhiMotion.exitSpec) { it / 4 },
        ) {
            FileSelectionToolbar(
                visible = true,
                entries = state.fileEntries,
                selection = state.fileSelection,
                glass = glassMain,
                onAttach = viewModel::attachSelectedEntries,
                onRename = viewModel::renameSelectedEntry,
                onDelete = viewModel::deleteSelectedEntries,
                onCopy = viewModel::copySelectedEntries,
                onMove = viewModel::moveSelectedEntries,
                clipboardCount = state.fileClipboard.size,
                clipboardMove = state.fileClipboardMove,
                onPaste = viewModel::pasteFilesIntoCurrentDirectory,
                onSelectAll = viewModel::toggleSelectAllFiles,
                onDismiss = viewModel::clearFileSelection,
            )
        }
    }
    if (!wide) {
        ZhiSideDrawer(
            open = state.sidebarOpen,
            onClose = viewModel::closeSidebar,
            // 宽度上限 300dp：抽屉是"导航"，不是工作区 —— 铺到 320dp/82% 时
            width = (configuration.screenWidthDp * 0.76f).dp.coerceAtMost(300.dp),
            overlayHost = {
                ZhiOverlayHost(state = state, viewModel = viewModel, glassMain = glassMain)
            },
        ) {
            ZhiSidebarHost(
                state = state,
                viewModel = viewModel,
                modifier = Modifier.fillMaxHeight(),
            )
        }
    }
}
}
