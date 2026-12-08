@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import com.zhizhu.zhicode.compose.ui.LocalComposerCamera

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.ChoiceIntent
import com.zhizhu.zhicode.compose.model.PermissionMode
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.FloatingBottomShell
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.LocalBottomBarInset
import com.zhizhu.zhicode.compose.ui.LocalImeMotion
import com.zhizhu.zhicode.compose.ui.LandscapeChatWelcome
import com.zhizhu.zhicode.compose.ui.centerLandscapeComposer
import com.zhizhu.zhicode.compose.ui.MessageBar
import com.zhizhu.zhicode.compose.ui.TopBarInsetCompact
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import androidx.compose.ui.unit.DpOffset
import com.zhizhu.zhicode.compose.ui.ZhiAnchoredActionMenu
import com.zhizhu.zhicode.compose.ui.chat.ConversationList
import com.zhizhu.zhicode.compose.ui.chat.PlanApprovalDock
import com.zhizhu.zhicode.compose.ui.chat.QuestionDock
import com.zhizhu.zhicode.compose.ui.chat.SubagentMonitor
import com.zhizhu.zhicode.compose.ui.chat.SubagentMonitorInset
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.mascot.SpiderMascotSlot
import com.zhizhu.zhicode.compose.ui.mascot.SpiderSleepOverlay
import com.zhizhu.zhicode.compose.ui.mascot.observeSpiderActivity
import com.zhizhu.zhicode.compose.ui.mascot.rememberSpiderMascotController
import kotlinx.coroutines.flow.drop

/** 悬浮层之上再留的余量。 */
private val M3eFloatingBottomGap = 8.dp

/** 实测值到手之前的兜底下限。 */
private val M3eMinFloatingInset = 72.dp

/** M3E 对话区：共享列表外壳 + M3eChatCards + M3eComposer */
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
    val themeSettings = LocalThemeSettings.current
    val mascotEnabled = themeSettings.mascotEnabled
    val mascotController = rememberSpiderMascotController()
    val mascotEndInset = if (themeSettings.floatingBar) (if (wide) 24.dp else 12.dp) else 0.dp
    val mascotTopInset = if (wide) 0.dp else TopBarInsetCompact
    val subagentsActive = state.subagents.values.any { it.running }
    val mascotDark = ZhiColors.isDark()

    BoxWithConstraints(modifier = modifier.fillMaxSize().observeSpiderActivity(mascotController, mascotEnabled)) {
        var floatingContentHeightPx by remember { mutableStateOf(0) }
        var composerFocused by remember { mutableStateOf(false) }
        val imeMotion = LocalImeMotion.current
        val density = LocalDensity.current
        val blank = wide && state.transcript.isEmpty() && !state.transcriptLoading && !state.restoringSession &&
            !state.sessionRestoreFailed && !state.composerBusy && !state.transcriptHasOlder && !state.transcriptHasNewer &&
            !floating && !subagentsActive && state.planApproval == null && state.dockQuestion == null
        val centered = centerLandscapeComposer(wide, blank, maxHeight.value, imeMotion.imeVisible)
        val liftByFullScreenOverlay = state.sidebarOpen || state.settingsOpen ||
            state.uiDebugOpen || state.environmentOpen
        val bottomBarInset = LocalBottomBarInset.current
        val occupiedBottomPx = with(density) { bottomBarInset.roundToPx() }
        val bottomInset = with(density) {
            bottomBarInset + (floatingContentHeightPx.toDp() + M3eFloatingBottomGap)
                .coerceAtLeast(M3eMinFloatingInset)
        }

        ConversationList(
            state = state,
            cards = M3eChatCards,
            onToggleTool = viewModel::toggleToolExpanded,
            onToggleGroup = viewModel::toggleGroupExpanded,
            onToggleThinking = viewModel::toggleThinking,
            onToggleBlockThinking = viewModel::toggleBlockThinking,
            onMessageActions = viewModel::showMessageActions,
            onToolAction = { item, toolId, label ->
                viewModel.applyToolAction(item.id, toolId, label)
            },
            anchoredMenu = { anchorId, fingerOffset ->
                M3eAnchoredMenuHost(state, viewModel, anchorId, fingerOffset)
            },
            onReviewTurnChanges = viewModel::openTurnChangesSheet,
            onLoadOlder = viewModel::loadOlderTranscript,
            onLoadLatest = viewModel::jumpToLatest,
            modifier = glass.capture(Modifier.fillMaxSize()),
            bottomInset = bottomInset,
            occupiedBottomPx = occupiedBottomPx,
            suppressImeResize = liftByFullScreenOverlay,
            imeOpenGeneration = if (liftByFullScreenOverlay) 0 else imeMotion.openGeneration,
            composerFocused = composerFocused,
            topInset = TopBarInsetCompact + (if (!wide && subagentsActive) SubagentMonitorInset else 0.dp),
            debugMode = state.debugAppMode,
            debugTasks = if (state.debugAppMode) state.tasks else emptyList(),
            showEmptyState = !blank,
        )

        if (mascotEnabled) {
            SpiderSleepOverlay(
                controller = mascotController,
                topInset = mascotTopInset,
                endCardInset = mascotEndInset,
                dark = mascotDark,
                accentColor = MaterialTheme.colorScheme.primary,
                inkColor = MaterialTheme.colorScheme.onSurfaceVariant,
                errorColor = MaterialTheme.colorScheme.error,
                wide = wide,
            )
        }

        if (subagentsActive) SubagentMonitor(state.subagents, wide, glass, viewModel::openSubagent, Modifier.align(Alignment.TopCenter).padding(top = mascotTopInset))

        Column(
            modifier = Modifier
                .align(if (centered) Alignment.Center else Alignment.BottomCenter)
                .then(if (wide) Modifier.widthIn(max = 880.dp) else Modifier)
                .fillMaxWidth()
                .offset {
                    val imeBottom = if (liftByFullScreenOverlay) 0 else imeMotion.imeBottomPx
                    IntOffset(0, -maxOf(0, imeBottom - occupiedBottomPx))
                }
                .padding(bottom = bottomBarInset)
                .onSizeChanged { floatingContentHeightPx = it.height },
        ) {
            if (centered) LandscapeChatWelcome(state, viewModel)
            if (mascotEnabled) {
                SpiderMascotSlot(
                    state = state,
                    controller = mascotController,
                    endCardInset = mascotEndInset,
                    dark = mascotDark,
                    accentColor = MaterialTheme.colorScheme.primary,
                    inkColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    errorColor = MaterialTheme.colorScheme.error,
                    gyroEnabled = themeSettings.mascotGyroEnabled,
                    wide = wide,
                )
            }
            val shellMotion = MaterialTheme.motionScheme
            AnimatedVisibility(
                visible = floating,
                enter = slideInVertically(shellMotion.defaultSpatialSpec()) { it / 2 } +
                    fadeIn(shellMotion.defaultEffectsSpec()),
                exit = slideOutVertically(shellMotion.fastSpatialSpec()) { it / 2 } +
                    fadeOut(shellMotion.fastEffectsSpec()),
            ) {
                M3eAgentStatusCard(
                    status = state.workingStatus.orEmpty(),
                    tasks = state.tasks,
                    isPlanMode = state.permissionMode == PermissionMode.PLAN,
                    onExpand = viewModel::openTaskList,
                    wide = wide,
                    glass = glass,
                )
            }

            AnimatedVisibility(
                visible = state.planApproval != null,
                enter = slideInVertically(shellMotion.defaultSpatialSpec()) { it / 2 } +
                    fadeIn(shellMotion.defaultEffectsSpec()),
                exit = slideOutVertically(shellMotion.fastSpatialSpec()) { it / 2 } +
                    fadeOut(shellMotion.fastEffectsSpec()),
            ) {
                rememberLastNonNull(state.planApproval)?.let { plan ->
                    PlanApprovalDock(
                        plan = plan,
                        wide = wide,
                        glass = glass,
                        onApprove = { viewModel.resolvePlan(true) },
                        onReviseWithFeedback = viewModel::resolvePlanWithFeedback,
                    )
                }
            }

            AnimatedVisibility(
                visible = state.dockQuestion != null,
                enter = slideInVertically(shellMotion.defaultSpatialSpec()) { it / 2 } +
                    fadeIn(shellMotion.defaultEffectsSpec()),
                exit = slideOutVertically(shellMotion.fastSpatialSpec()) { it / 2 } +
                    fadeOut(shellMotion.fastEffectsSpec()),
            ) {
                rememberLastNonNull(state.dockQuestion)?.let { question ->
                    QuestionDock(
                        picker = question,
                        wide = wide,
                        glass = glass,
                        onSubmitAnswer = { indices, freeForm ->
                            if (question.intent == ChoiceIntent.QUESTION) {
                                viewModel.submitQuestionDockAnswer(indices, freeForm)
                            } else if (freeForm.isNotBlank()) {
                                viewModel.onSubmitFreeForm(freeForm)
                            } else {
                                viewModel.onSubmitSelection(indices)
                            }
                        },
                        onDismiss = viewModel::closeChoicePicker,
                    )
                }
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
                onFocusChanged = {
                    composerFocused = it
                    mascotController.notifyActivity()
                },
                onUserTypingActivity = { mascotController.notifyActivity() },
            )
        }
    }
}

/** 悬浮的任务进度卡 */
@Composable
private fun M3eAgentStatusCard(
    status: String,
    tasks: List<AgentTask>,
    isPlanMode: Boolean,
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
                isPlanMode = isPlanMode,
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
    onUserTypingActivity: () -> Unit = {},
) {
    val textState = viewModel.composerTextState
    LaunchedEffect(textState) {
        snapshotFlow { textState.field.text.toString() }
            .drop(1)
            .collect { onUserTypingActivity() }
    }

    var imageTarget by remember(viewModel) { mutableStateOf<com.zhizhu.zhicode.compose.state.ComposerAttachmentDrafts.Draft?>(null) }
    var documentTarget by remember(viewModel) { mutableStateOf<com.zhizhu.zhicode.compose.state.ComposerAttachmentDrafts.Draft?>(null) }
    val pickImage = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        imageTarget?.let { viewModel.attachImages(uris, it) }
        imageTarget = null
    }
    val pickSystemFiles = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        documentTarget?.let { target -> uris.forEach { viewModel.attachDocument(it, target) } }
        documentTarget = null
    }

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
        onCancelEdit = viewModel::cancelEditMessage,
        onRemoveAttachment = { viewModel.removeAttachment(it.id) },
        onAttachFile = viewModel::openAttachPicker,
        onTakePhoto = LocalComposerCamera.current,
        onPickImage = {
            imageTarget = viewModel.attachmentPickerTarget()
            pickImage.launch(M3eImageMimeTypes.single())
        },
        onPickSystemFiles = {
            documentTarget = viewModel.attachmentPickerTarget()
            pickSystemFiles.launch(M3eSystemFileMimeTypes)
        },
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
        onFinishQueuedEdit = viewModel::finishQueuedEdit,
        onSendQueuedNow = viewModel::sendQueuedNow,
        debugMode = state.debugAppMode,
        onFocusChanged = onFocusChanged,
    )
}

private val M3eImageMimeTypes = arrayOf(listOf("image", "*").joinToString("/"))
private val M3eSystemFileMimeTypes = arrayOf(listOf("*", "*").joinToString("/"))

/** 长按动作菜单宿主。 */
@Composable
private fun M3eAnchoredMenuHost(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    anchorId: String,
    fingerOffset: DpOffset?,
) {
    val picker = state.choicePicker
    // 退场期间 choicePicker 已为 null，内容仍需保留。
    val shownPicker = rememberLastNonNull(picker) ?: return
    val open = picker != null && picker.isActionMenu && picker.anchorId == anchorId
    if (!shownPicker.isActionMenu || shownPicker.anchorId != anchorId) return
    ZhiAnchoredActionMenu(
        open = open,
        labels = shownPicker.options.map { it.label },
        onSelect = viewModel::onChoiceSelected,
        onDismiss = viewModel::dismissChoicePicker,
        fingerOffset = fingerOffset,
    )
}
