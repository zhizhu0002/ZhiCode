package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings

import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** 宽屏左栏顶栏。 */
@Composable
internal fun MochiWideTopBar(
    state: WorkspaceUiState,
    modifier: Modifier = Modifier,
    onOpenSidebar: () -> Unit,
    onSettings: () -> Unit,
) {
    val brandTitle = LocalThemeSettings.current.resolvedTopBrand
    val busy = state.composerBusy
    Column(modifier.fillMaxWidth().background(MochiDefaults.groupedBackground())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = brandTitle,
                style = MochiTheme.textStyles.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = if (busy) "工作中 · ${state.modelLabel}" else state.modelLabel,
                style = MochiTheme.textStyles.bodyMedium,
                color = if (busy) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = state.deviceStatus,
                style = MochiTheme.textStyles.labelMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            MochiIconButton(onClick = onSettings) {
                MochiIonicon("settings", contentDescription = "打开设置")
            }
        }
        if (busy) {
            MochiProgressBar(progress = 1f, modifier = Modifier.fillMaxWidth().height(3.dp))
        }
    }
}
