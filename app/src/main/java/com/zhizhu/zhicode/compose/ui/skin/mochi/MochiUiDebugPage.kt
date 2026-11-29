package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun MochiUiDebugPage(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    onBack: () -> Unit,
    onExportSession: (String) -> Unit,
    onImportSession: () -> Unit,
) {
    var checked by remember(state.uiDebugResetToken) { mutableStateOf(true) }
    var text by remember(state.uiDebugResetToken) { mutableStateOf("") }
    var slider by remember(state.uiDebugResetToken) { mutableStateOf(0.5f) }
    val log = remember(state.uiDebugResetToken) { mutableStateListOf<String>() }

    MochiLazyCompactTitleScaffold(
        title = "UI 调试",
        navigationIcon = { MochiBackButton(onClick = onBack) },
        actions = {
            MochiBarButton(
                text = "重置",
                onClick = {
                    viewModel.requestUiDebugReset()
                    log.clear()
                },
            )
        },
    ) {
        item {
            MochiListSection(header = "组件") {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MochiButton(onClick = { log.add(0, "主要按钮") }) { Text("主要操作") }
                    MochiButton(onClick = { log.add(0, "次要按钮") }, style = MochiButtonStyle.Tonal) {
                        Text("次要操作")
                    }
                }
                MochiListRow(
                    title = "开关",
                    trailing = {
                        MochiSwitch(
                            checked = checked,
                            onCheckedChange = {
                                checked = it
                                log.add(0, "开关 $it")
                            },
                        )
                    },
                )
                MochiListRow(
                    title = "复选框",
                    trailing = {
                        MochiCheckbox(
                            checked = checked,
                            onCheckedChange = {
                                checked = it
                                log.add(0, "复选框 $it")
                            },
                        )
                    },
                )
                MochiListSliderRow(
                    value = slider,
                    onValueChange = {
                        slider = it
                        log.add(0, "滑块 ${it.toInt()}")
                    },
                    title = "滑块",
                    valueText = "${(slider * 100).toInt()}%",
                )
                MochiTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        log.add(0, "输入 ${it.length} 字")
                    },
                    placeholder = "输入框",
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
                MochiProgressBar(progress = slider, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }

        item {
            MochiListSection(header = "会话") {
                MochiListRow(
                    title = "导出当前会话",
                    subtitle = state.activeSession?.title.orEmpty(),
                    chevron = true,
                    onClick = {
                        val id = state.activeSessionId
                        if (id.isNotBlank()) onExportSession("session-${id.take(8)}.jsonl.gz")
                    },
                )
                MochiListRow(
                    title = "导入会话",
                    chevron = true,
                    onClick = onImportSession,
                )
            }
        }

        item {
            MochiListSection(header = "组件状态") {
                MochiListRow(title = "状态", value = state.message?.ifBlank { "就绪" } ?: "就绪")
                MochiListRow(title = "运行环境", value = if (state.runtimeReady) "已就绪" else "未安装")
                MochiListRow(title = "当前模型", value = state.modelLabel)
                MochiListRow(title = "上下文", value = "${state.contextTokens} / ${state.contextWindow}")
            }
        }

        if (log.isNotEmpty()) {
            item {
                MochiListSection(header = "交互日志") {
                    log.take(12).forEach { entry ->
                        MochiListRow(title = entry)
                    }
                }
            }
        }

        item {
            Text(
                text = "这些组件只在 debug 构建里出现，用来复现看起来不对的问题。",
                style = MochiTheme.textStyles.bodySmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
    }
}
