package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.PromptSlot
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun MochiPromptsPage(
    initPrompt: String,
    summaryPrompt: String,
    compactPromptHead: String,
    onDismiss: () -> Unit,
    onChange: (PromptSlot, String) -> Unit,
    onReset: (PromptSlot) -> Unit,
) {
    var editing by remember { mutableStateOf<PromptSlot?>(null) }
    val custom = mapOf(
        PromptSlot.INIT to initPrompt,
        PromptSlot.COMPACT_SYSTEM to summaryPrompt,
        PromptSlot.COMPACT_HEAD to compactPromptHead,
    )
    val open = editing

    MochiLazyCompactTitleScaffold(
        title = open?.title ?: "提示词",
        navigationIcon = { MochiBackButton(onClick = if (open == null) onDismiss else ({ editing = null })) },
    ) {
        if (open == null) {
            item {
                MochiListSectionFooter(
                    "这三项都只影响某一件事的措辞，不参与权限与安全判断。" +
                        "主系统提示不开放编辑——它规定了「不许声称做了没做的事」，那一条不能松。",
                )
            }
            item {
                MochiListSection(header = "可自定义") {
                    PromptSlot.entries.forEach { slot ->
                        val isCustom = custom[slot].orEmpty().trim().isNotEmpty()
                        MochiListRow(
                            title = slot.title,
                            subtitle = PromptSlot.preview(slot.resolve(custom[slot])),
                            value = if (isCustom) "已自定义" else "默认",
                            chevron = true,
                            onClick = { editing = slot },
                        )
                    }
                }
            }
        } else {
            item {
                MochiListSectionFooter(open.detail)
            }
            item {
                MochiListSection(header = "可用变量") {
                    Text(
                        text = open.variables,
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
            item {
                MochiListSection(header = "正文") {
                    MochiTextField(
                        value = open.resolve(custom[open]),
                        onValueChange = { onChange(open, it) },
                        singleLine = false,
                        maxLines = 12,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
            item {
                val isCustom = custom[open].orEmpty().trim().isNotEmpty()
                MochiListSection(header = "操作") {
                    MochiListRow(
                        title = "恢复默认",
                        subtitle = if (isCustom) {
                            "清空自定义内容，回到内置文案（${open.defaultValue.length} 字）"
                        } else {
                            "当前已经是内置文案，没有可恢复的内容"
                        },
                        enabled = isCustom,
                        onClick = { if (isCustom) onReset(open) },
                    )
                }
            }
            item {
                MochiListSectionFooter("改动立刻生效并落盘，不需要保存。")
            }
        }
    }
}
