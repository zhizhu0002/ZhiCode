package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpOffset
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.ZhiAnchoredActionMenu
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull

@Composable
internal fun ZhiAnchoredMenuHost(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    anchorId: String,
    fingerOffset: DpOffset?,
) {
    val picker = state.choicePicker
    val shownPicker = rememberLastNonNull(picker) ?: return
    if (!shownPicker.isActionMenu || shownPicker.anchorId != anchorId) return
    ZhiAnchoredActionMenu(
        open = picker != null && picker.isActionMenu && picker.anchorId == anchorId,
        labels = shownPicker.options.map { it.label },
        onSelect = viewModel::onChoiceSelected,
        onDismiss = viewModel::dismissChoicePicker,
        fingerOffset = fingerOffset,
    )
}
