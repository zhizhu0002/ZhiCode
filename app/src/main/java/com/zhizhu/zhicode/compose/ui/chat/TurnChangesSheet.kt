package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.TurnChangesSheetState
import com.zhizhu.zhicode.compose.model.TurnFileChange
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.core.DiffLines
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens

/** 轮次变更文件与彩色 Diff 审查面板主体（双皮肤底部抽屉共用）。 */
@Composable
internal fun TurnChangesSheetBody(
    sheet: TurnChangesSheetState,
    onSelectFile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSkinTokens.current
    val selected = sheet.selectedFile ?: return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (sheet.files.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sheet.files.forEach { file ->
                    FileChangeTab(
                        file = file,
                        selected = file.path == selected.path,
                        onClick = { onSelectFile(file.path) },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = ZhiIcons.changes,
                contentDescription = null,
                colorFilter = ColorFilter.tint(tokens.primary),
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            BasicText(
                text = selected.path,
                style = TextStyle(
                    color = tokens.onSurface,
                    fontSize = tokens.labelSize,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected.additions > 0 || selected.deletions > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                DiffStatTexts(additions = selected.additions, deletions = selected.deletions)
            }
        }

        val wellShape = RoundedCornerShape(tokens.innerCorner)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(wellShape)
                .background(tokens.terminalSurface, wellShape)
                .border(0.5.dp, tokens.divider, wellShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            when {
                selected.diff.isNotBlank() -> {
                    key(selected.path) {
                        DiffLines(selected.diff)
                    }
                }
                sheet.loadingFullDiff -> {
                    BasicText(
                        text = "正在加载完整 Diff…",
                        style = TextStyle(
                            color = tokens.onSurfaceVariant,
                            fontSize = tokens.labelSize,
                        ),
                        modifier = Modifier.padding(6.dp),
                    )
                }
                else -> {
                    BasicText(
                        text = "该文件暂无可展示的 Diff 正文",
                        style = TextStyle(
                            color = tokens.onSurfaceVariant,
                            fontSize = tokens.labelSize,
                        ),
                        modifier = Modifier.padding(6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FileChangeTab(
    file: TurnFileChange,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = LocalSkinTokens.current
    val shape = RoundedCornerShape(8.dp)
    val fileName = file.path.substringAfterLast('/').ifBlank { file.path }
    Row(
        modifier = Modifier
            .clip(shape)
            .background(
                color = if (selected) tokens.primary.copy(alpha = 0.12f) else tokens.containerHigh,
                shape = shape,
            )
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) tokens.primary else tokens.divider,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = fileName,
            style = TextStyle(
                color = if (selected) tokens.primary else tokens.onSurface,
                fontSize = tokens.labelSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
        )
        DiffStatTexts(additions = file.additions, deletions = file.deletions)
    }
}

@Composable
private fun DiffStatTexts(additions: Int, deletions: Int) {
    val tokens = LocalSkinTokens.current
    if (additions > 0) {
        BasicText(
            text = "+$additions",
            style = TextStyle(
                color = ZhiColors.green(),
                fontSize = tokens.captionSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
    if (deletions > 0) {
        BasicText(
            text = "-$deletions",
            style = TextStyle(
                color = ZhiColors.red(),
                fontSize = tokens.captionSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
