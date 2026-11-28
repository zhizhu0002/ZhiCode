@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.FloatingBottomShell
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.LocalBottomBarInset
import com.zhizhu.zhicode.compose.ui.LocalFloatingNavInset
import com.zhizhu.zhicode.compose.ui.LocalImeMotion
import com.zhizhu.zhicode.compose.ui.LocalNavBarProgress
import com.zhizhu.zhicode.compose.ui.MessageBar
import com.zhizhu.zhicode.compose.ui.TopBarInsetCompact
import com.zhizhu.zhicode.compose.ui.ZhiAnchoredActionMenu
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import androidx.compose.ui.unit.DpOffset
import com.zhizhu.zhicode.compose.ui.skin.miuix.chat.ChatList
import com.zhizhu.zhicode.compose.ui.core.ComposerTextState

/** 悬浮层之上再留的余量。 */
private val M3eFloatingBottomGap = 8.dp

/** 实测值到手之前的兜底下限。 */
private val M3eMinFloatingInset = 72.dp

/**
 * M3E 对话区。
 *
 * 外壳（任务进度卡、反馈条与它们的定位）是 M3E 自己的。
 *
 * ⚠️ 消息列表 [com.zhizhu.zhicode.compose.ui.skin.miuix.chat.ChatList] 仍是共享的
 * **列表外壳**（分页、吸底、多选、拖动对选、下拉刷新、长按锚点），卡片层通过
 * [com.zhizhu.zhicode.compose.ui.core.ChatCards] 注入 M3E 的实现
 * （[M3eChatCards]）。这是有意的：外壳那 1200 行没有外观，复制它只会让两套 skin
 * 的分页行为慢慢走偏。
 *
 * 输入器同理 **[M3eComposer] 是独立实现**（`M3eComposer.kt`，约 900 行），
 * 不再复用 Miuix 的 `Composer`。两边共享的只有状态所有权
 * （[com.zhizhu.zhicode.compose.ui.core.ComposerTextState]）与选择器逻辑
 * （`ComposerPickers.kt` 本来就按 `LocalZhiPageSet` 分叉，M3E 分支用的是
 * `DropdownMenuPopup` + `MenuDefaults`）。
 */
@Composable
internal fun M3eChatContent(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    wide: Boolean,
    modifier: Modifier,
    glass: Glass,
) {
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focusManager.clearFocus(force = true) }
    val floating = state.tasks.isNotEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        var floatingContentHeightPx by remember { mutableStateOf(0) }
        var composerFocused by remember { mutableStateOf(false) }
        val imeMotion = LocalImeMotion.current
        val density = LocalDensity.current
        val liftByFullScreenOverlay = state.sidebarOpen || state.settingsOpen ||
            state.uiDebugOpen || state.environmentOpen
        val settleBar = LocalFloatingNavInset.current
        val navBarProgressState = LocalNavBarProgress.current

        val bottomBarPx = with(density) { LocalBottomBarInset.current.roundToPx() }
        val floatingBarPx = with(density) { settleBar.roundToPx() }
        val occupiedBottomPx = maxOf(bottomBarPx, floatingBarPx)

        val bottomInset = with(density) {
            (floatingContentHeightPx.toDp() + settleBar + M3eFloatingBottomGap)
                .coerceAtLeast(M3eMinFloatingInset)
        }

        ChatList(
            state = state,
            onToggleTool = viewModel::toggleToolExpanded,
            onToggleGroup = viewModel::toggleGroupExpanded,
            onToggleThinking = viewModel::toggleThinking,
            onMessageActions = viewModel::showMessageActions,
            onToolAction = { item, toolId, label ->
                viewModel.applyToolAction(item.id, toolId, label)
            },
            onToggleSelect = viewModel::toggleMultiSelect,
            onRangeSelect = viewModel::setMultiSelectRange,
            onCancelSelect = viewModel::cancelMultiSelect,
            onExportSelect = viewModel::openExportSheet,
            onToggleSelectAll = viewModel::toggleSelectAll,
            anchoredMenu = { anchorId, fingerOffset ->
                M3eAnchoredMenuHost(state, viewModel, anchorId, fingerOffset)
            },
            onLoadOlder = viewModel::loadOlderTranscript,
            onLoadLatest = viewModel::jumpToLatest,
            modifier = glass.capture(Modifier.fillMaxSize()),
            bottomInset = bottomInset,
            occupiedBottomPx = occupiedBottomPx,
            suppressImeResize = liftByFullScreenOverlay,
            imeOpenGeneration = if (liftByFullScreenOverlay) 0 else imeMotion.openGeneration,
            composerFocused = composerFocused,
            topInset = TopBarInsetCompact,
            debugMode = state.debugAppMode,
            debugTasks = if (state.debugAppMode) state.tasks else emptyList(),
            // 卡片层换成 M3E 自己的实现（见 M3eChatCards 的 KDoc）。
            cards = M3eChatCards,
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    val progress = navBarProgressState.value
                    if (progress > 0f) translationY = settleBar.toPx() * progress
                }
                .padding(bottom = settleBar)
                .offset {
                    val imeBottom = if (liftByFullScreenOverlay) 0 else imeMotion.imeBottomPx
                    IntOffset(0, -maxOf(0, imeBottom - occupiedBottomPx))
                }
                .onSizeChanged { floatingContentHeightPx = it.height },
        ) {
            val shellMotion = MaterialTheme.motionScheme
            AnimatedVisibility(
                visible = floating,
                enter = slideInVertically(shellMotion.fastSpatialSpec()) { it / 2 } +
                    fadeIn(shellMotion.defaultEffectsSpec()),
                exit = slideOutVertically(shellMotion.fastSpatialSpec()) { it / 2 } +
                    fadeOut(shellMotion.fastEffectsSpec()),
            ) {
                M3eAgentStatusCard(
                    status = state.workingStatus.orEmpty(),
                    tasks = state.tasks,
                    onExpand = viewModel::openTaskList,
                    wide = wide,
                    glass = glass,
                )
            }

            MessageBar(
                message = state.message,
                isError = state.messageIsError,
                onDismiss = { viewModel.clearMessage() },
                wide = wide,
                glass = glass,
            )

            M3eComposerHost(
                state = state,
                viewModel = viewModel,
                wide = wide,
                glass = glass,
                onFocusChanged = { composerFocused = it },
            )
        }
    }
}

/**
 * 悬浮的任务进度卡。
 *
 * 只负责「套外壳」：把外壳的圆角/模糊/内缩交给 [FloatingBottomShell]，
 * 内容交给 [M3eAgentProgressCard] —— 后者与 Miuix 版是**两套独立实现**，
 * 组件、字阶、圆角、动效来源全都不同（见它的 KDoc 对照表）。
 */
@Composable
private fun M3eAgentStatusCard(
    status: String,
    tasks: List<AgentTask>,
    onExpand: () -> Unit,
    wide: Boolean,
    glass: Glass,
) {
    FloatingBottomShell(
        wide = wide,
        glass = glass,
        verticalPadding = 8.dp,
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
            M3eAgentProgressCard(
                status = status,
                tasks = tasks,
                onExpand = onExpand,
                embedded = true,
            )
        }
    }
}

/** 输入器宿主：草稿存取与图片/文件选择器的接线，渲染交给共享 Composer。 */
@Composable
private fun M3eComposerHost(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    wide: Boolean,
    glass: Glass,
    onFocusChanged: (Boolean) -> Unit,
) {
    val textState = remember { ComposerTextState() }

    var lastSessionId by remember { mutableStateOf(state.activeSessionId) }
    LaunchedEffect(state.activeSessionId) {
        if (state.activeSessionId == lastSessionId) return@LaunchedEffect
        textState.saveDraft(lastSessionId)
        lastSessionId = state.activeSessionId
        textState.restoreDraft(state.activeSessionId)
    }
    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { uris -> viewModel.attachImages(uris) }
    val pickSystemFiles = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> uris?.forEach { viewModel.attachDocument(it) } }

    M3eComposer(
        state = state,
        wide = wide,
        glass = glass,
        textState = textState,
        onSlashQueryChanged = viewModel::onSlashQueryChanged,
        onFileQueryChanged = viewModel::onFileQueryChanged,
        onPickFile = { path ->
            textState.replaceLastAtToken(path)
            viewModel.onFileQueryChanged(null)
        },
        onSend = { viewModel.sendFromComposerText(textState) },
        onSendWithoutReply = { viewModel.sendWithoutReplyFromComposerText(textState) },
        onStop = viewModel::stop,
        onRemoveAttachment = { viewModel.removeAttachment(it.id) },
        onAttachFile = viewModel::openAttachPicker,
        onPickImage = { pickImage.launch(M3eImageMimeTypes.single()) },
        onPickSystemFiles = { pickSystemFiles.launch(M3eSystemFileMimeTypes) },
        onAttachmentImage = viewModel::currentAttachmentImage,
        onPermissionSelected = viewModel::setPermissionMode,
        onModelThinkingChip = viewModel::openModelThinkingPicker,
        onEnterModelThinkingSubmenu = viewModel::enterModelThinkingSubmenu,
        onBackToModelThinkingList = viewModel::backToModelThinkingList,
        onSelectModelAndEffort = viewModel::selectModelAndEffort,
        onDismissModelThinking = viewModel::closeModelThinkingPicker,
        onConfigureModels = viewModel::openApiConfigEditActiveProvider,
        onModelChip = viewModel::showModelPicker,
        onSelectProvider = viewModel::selectModelPickerProfile,
        onDismissProvider = viewModel::closeModelPicker,
        onAddProvider = viewModel::openApiProfileFormFromModelPicker,
        onManageProviders = viewModel::openApiConfigManageFromPicker,
        onCompactContext = {
            viewModel.requestComposerText("/compact")
            viewModel.send()
        },
        onPickSlash = viewModel::pickSlashCommand,
        onRemoveQueued = viewModel::removeQueuedPrompt,
        onEditQueued = viewModel::editQueuedPrompt,
        debugMode = state.debugAppMode,
        onFocusChanged = onFocusChanged,
    )
}

private val M3eImageMimeTypes = arrayOf(listOf("image", "*").joinToString("/"))
private val M3eSystemFileMimeTypes = arrayOf(listOf("*", "*").joinToString("/"))

/**
 * 长按动作菜单的宿主。
 *
 * 与 `skin/miuix/ChatPage.kt` 的 `ZhiAnchoredMenuHost` 是同一份判据，但那里不能
 * 直接用 —— 它在 miuix 包里，会让 M3E 反向依赖 Miuix。菜单本体
 * `ZhiAnchoredActionMenu` 本来就在 `ui/Common.kt`（两套皮肤共用），
 * 这里只需要那段「什么时候开、锚在哪」的接线。
 */
@Composable
private fun M3eAnchoredMenuHost(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    anchorId: String,
    fingerOffset: DpOffset?,
) {
    val picker = state.choicePicker
    // 菜单从手指位置长出来，而退场动画期间 choicePicker 已经是 null —— 不兜住的话，
    // 面板会在退场那几帧里弹回条目左上角再消失。
    val shownPicker = rememberLastNonNull(picker) ?: return
    val open = picker != null && picker.isActionMenu && picker.anchorId == anchorId
    if (!shownPicker.isActionMenu || shownPicker.anchorId != anchorId) return
    ZhiAnchoredActionMenu(
        // 不套 `if`：退出动画需要浮层常驻组合（见 ZhiAnchoredActionMenu 的说明）。
        open = open,
        labels = shownPicker.options.map { it.label },
        onSelect = viewModel::onChoiceSelected,
        onDismiss = viewModel::dismissChoicePicker,
        // 非空时面板从**手指那一点**长出来；为空则退回贴条目锚定。
        fingerOffset = fingerOffset,
    )
}
