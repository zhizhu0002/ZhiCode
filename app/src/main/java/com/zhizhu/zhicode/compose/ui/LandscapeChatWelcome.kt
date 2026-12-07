package com.zhizhu.zhicode.compose.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import top.yukonga.miuix.kmp.basic.Text

@Composable
internal fun LandscapeChatWelcome(state: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    val colors = LocalSkinTokens.current
    val current = state.workspaces.firstOrNull { it.path == state.projectPath }
    val name = current?.label?.ifBlank { state.projectName } ?: state.projectName
    val choices = state.workspaces.filter { it.path != state.projectPath }
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "想让 ZhiCode 做什么？",
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp, vertical = 10.dp),
            color = colors.onSurface,
            fontSize = 24.sp,
            fontWeight = FontWeight.Medium,
        )
        val chip = Modifier.padding(start = 16.dp, top = 6.dp).widthIn(max = 280.dp)
        if (choices.isEmpty()) {
            Text(name, modifier = chip.padding(start = 8.dp, bottom = 8.dp), color = colors.onSurfaceVariant,
                fontSize = colors.labelSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else if (LocalZhiPageSet.current.isM3e) {
            var menuOpen by remember { mutableStateOf(false) }
            androidx.compose.foundation.layout.Box(chip) {
                TextButton(onClick = { menuOpen = true }) {
                    androidx.compose.material3.Icon(ZhiIcons.files, contentDescription = "切换工作区")
                    androidx.compose.material3.Text(name, Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    choices.forEach { workspace ->
                        DropdownMenuItem(
                            text = { androidx.compose.material3.Text(workspace.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = { menuOpen = false; viewModel.updateProjectDirectory(workspace.path) },
                        )
                    }
                }
            }
        } else {
            ZhiTextDropdownChip(
                label = name,
                items = choices.map { workspace ->
                    ZhiMenuItem(workspace.label, onClick = { viewModel.updateProjectDirectory(workspace.path) })
                },
                modifier = chip,
            )
        }
    }
}
