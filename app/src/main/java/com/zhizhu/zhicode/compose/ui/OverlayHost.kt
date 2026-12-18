package com.zhizhu.zhicode.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.AttachFileOverlay
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.ChoicePickerOverlay
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.CopySheetOverlay
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.EnvironmentOverlay
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.PermissionOverlay
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.TaskListOverlay
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.TurnChangesOverlay
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3ePermissionOverlay
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eOverlayHost
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings

/** 弹窗挂载宿主：计划审批与问答已迁移到输入栏上方 Dock，这里只承担其余全局弹窗与抽屉。 */
@Composable
internal fun ZhiOverlayHost(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    glassMain: Glass,
) {
    val dialogPicker = state.choicePicker?.takeUnless { it.isActionMenu || it.isInlineDock }

    if (LocalThemeSettings.current.pageSetId == com.zhizhu.zhicode.compose.ui.pages.M3E_PAGE_SET_ID) {
        M3ePermissionOverlay(request = state.permissionRequest, onDecision = viewModel::resolvePermission)
        M3eOverlayHost(state = state, viewModel = viewModel)
    } else {
        PermissionOverlay(request = state.permissionRequest, onDecision = viewModel::resolvePermission)
        ChoicePickerOverlay(
            picker = dialogPicker,
            onSubmit = viewModel::onSubmitSelection,
            onDismiss = viewModel::closeChoicePicker,
            onSubmitFreeForm = viewModel::onSubmitFreeForm,
        )
        // 「自由复制」底部抽屉：把一条消息的原文摊开让人划词。
        CopySheetOverlay(
            sheet = state.copySheet,
            onDismiss = viewModel::closeCopySheet,
            onCopyAll = viewModel::copySheetAll,
        )
        TurnChangesOverlay(
            sheet = state.turnChangesSheet,
            onSelectFile = viewModel::selectTurnChangeFile,
            onCopyDiff = viewModel::copyTurnChangeDiff,
            onDismiss = viewModel::closeTurnChangesSheet,
        )
        AttachFileOverlay(
            open = state.attachPickerOpen,
            browser = state.attachBrowser,
            onFilterChange = viewModel::updateAttachFilter,
            onNavigate = viewModel::attachNavigateTo,
            onSwitchRoot = viewModel::attachSwitchRoot,
            onPick = { entry -> viewModel.attachProjectFile(entry.path) },
            onDismiss = viewModel::closeAttachPicker,
        )
        TaskListOverlay(
            tasks = state.tasks,
            open = state.taskListOpen,
            onDismiss = viewModel::closeTaskList,
        )
        EnvironmentOverlay(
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
}
