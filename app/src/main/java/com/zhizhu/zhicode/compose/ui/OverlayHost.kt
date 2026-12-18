package com.zhizhu.zhicode.compose.ui

import androidx.compose.runtime.Composable
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3ePermissionOverlay
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eOverlayHost

/** 弹窗挂载宿主：计划审批与问答已迁移到输入栏上方 Dock，这里只承担其余全局弹窗与抽屉。 */
@Composable
internal fun ZhiOverlayHost(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
) {
    M3ePermissionOverlay(request = state.permissionRequest, onDecision = viewModel::resolvePermission)
    M3eOverlayHost(state = state, viewModel = viewModel)
}
