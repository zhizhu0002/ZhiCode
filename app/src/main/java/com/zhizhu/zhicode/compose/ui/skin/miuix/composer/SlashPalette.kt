package com.zhizhu.zhicode.compose.ui.skin.miuix.composer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.animatedItem
import com.zhizhu.zhicode.compose.ui.skinMotion
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.model.SlashCommand
import com.zhizhu.zhicode.compose.ui.chat.QueuedPromptList
import com.zhizhu.zhicode.compose.ui.chat.QueuedPromptSurface
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.effects.ZhiSquircle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/** "/" 命令面板，对应原版 updateSlashPalette()。 */
@Composable
fun SlashPalette(
    matches: List<SlashCommand>,
    onPick: (SlashCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    val visible = matches.take(5)
    Card(
        modifier = modifier.fillMaxWidth().padding(bottom = 6.dp),
        cornerRadius = LocalZhiPageSet.current.cardCorner,
        insideMargin = PaddingValues(vertical = 4.dp),
        colors = CardDefaults.defaultColors(
            color = if (ZhiColors.isDark()) scheme.surfaceContainerHigh else LocalZhiPageSet.current.cardSurface(),
            contentColor = scheme.onSurface,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "斜杠命令",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                fontWeight = FontWeight.Bold,
            )
            Box(modifier = Modifier.weight(1f))
            Text(
                text = "${matches.size} 条匹配",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            )
        }
        LazyColumn(
            // 用 heightIn 让内容决定高度，不再手算 `条数 × 42 + 4`：
            // 行高一旦变化，手算的公式就错了（而且 42 这个魔数在别处没有对应常量）。
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 168.dp),
        ) {
            items(
                items = visible,
                key = { it.name },
                contentType = { "slash-command" },
            ) { command ->
                Card(
                    onClick = { onPick(command) },
                    // 打字时命令集一直在收窄：命中的行要**滑上去**，落选的行淡出。
                    modifier = animatedItem(skinMotion()).fillMaxWidth().padding(horizontal = 4.dp),
                    cornerRadius = LocalZhiPageSet.current.innerCorner,
                    insideMargin = PaddingValues(horizontal = 8.dp, vertical = 9.dp),
                    colors = CardDefaults.defaultColors(
                        color = if (ZhiColors.isDark()) scheme.surfaceContainerHigh else LocalZhiPageSet.current.cardSurface(),
                        contentColor = scheme.onSurface,
                    ),
                    pressFeedbackType = PressFeedbackType.Sink,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = command.name,
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(112.dp),
                        )
                        Text(
                            text = command.hint,
                            color = scheme.onSurfaceVariantSummary,
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** "@" 文件引用面板。 */
@Composable
fun FilePalette(
    query: String,
    matches: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    val visible = matches.take(5)
    Card(
        modifier = modifier.fillMaxWidth().padding(bottom = 6.dp),
        cornerRadius = LocalZhiPageSet.current.cardCorner,
        insideMargin = PaddingValues(vertical = 4.dp),
        colors = CardDefaults.defaultColors(
            color = if (ZhiColors.isDark()) scheme.surfaceContainerHigh else LocalZhiPageSet.current.cardSurface(),
            contentColor = scheme.onSurface,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "引用文件",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                fontWeight = FontWeight.Bold,
            )
            Box(modifier = Modifier.weight(1f))
            Text(
                // 把查询串显示出来：用户需要确认"我 @ 的是不是这个"。
                text = if (query.isEmpty()) "${matches.size} 项" else "@$query · ${matches.size} 项",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            )
        }
        if (visible.isEmpty()) {
            Text(
                // 空结果也要说清楚：静默不显示面板会让人以为 @ 没生效。
                text = "当前目录里没有匹配的文件",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        visible.forEach { path ->
            Card(
                onClick = { onPick(path) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 1.dp),
                cornerRadius = LocalZhiPageSet.current.innerCorner,
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                colors = CardDefaults.defaultColors(
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    contentColor = scheme.onSurface,
                ),
            ) {
                Text(
                    text = path,
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 排队中的预输入列表。 */
@Composable
fun QueuedPromptPanel(
    items: List<com.zhizhu.zhicode.compose.model.QueuedPrompt>,
    glass: Glass,
    wide: Boolean,
    onRemove: (String) -> Unit,
    onEdit: (String) -> Unit,
    onFinishEdit: (String, String?) -> Unit,
    onSendNow: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MiuixTheme.colorScheme
    QueuedPromptSurface(
        glass = glass,
        wide = wide,
        shape = ZhiSquircle(LocalZhiPageSet.current.cardCorner),
        containerColor = if (ZhiColors.isDark()) scheme.surfaceContainerHigh else LocalZhiPageSet.current.cardSurface(),
        borderColor = scheme.onSurfaceVariantSummary.copy(alpha = 0.3f),
        modifier = modifier.padding(bottom = 2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "已排队",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                fontWeight = FontWeight.Bold,
            )
            Box(modifier = Modifier.weight(1f))
            Text(
                // 说清"为什么还没发出去"，否则用户会以为卡住了。
                text = "${items.size} 条 · 当前回复完成后发送",
                color = scheme.onSurfaceVariantSummary,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            )
        }
        QueuedPromptList(
            prompts = items,
            textStyle = MiuixTheme.textStyles.body2.copy(color = scheme.onSurface),
            actionColor = scheme.onSurfaceVariantSummary,
            onEdit = onEdit,
            onFinishEdit = onFinishEdit,
            onRemove = onRemove,
            onSendNow = onSendNow,
        )
    }
}
