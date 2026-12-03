package com.zhizhu.zhicode.compose.ui.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.ContextStats
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.model.formatContextRatePercent
import com.zhizhu.zhicode.compose.model.formatContextTokensPerSec
import com.zhizhu.zhicode.compose.model.formatContextTtft
import com.zhizhu.zhicode.compose.model.formatTenthsPercent
import java.util.Locale

@Composable
internal fun ContextProgressRing(
    fraction: Float,
    ringSize: Dp,
    strokeWidth: Dp,
    accentColor: Color,
    trackColor: Color,
) {
    Canvas(modifier = Modifier.size(ringSize)) {
        val stroke = strokeWidth.toPx()
        val diameter = size.minDimension - stroke
        if (diameter <= 0f) return@Canvas

        val radius = diameter / 2f
        drawCircle(color = trackColor, radius = radius, style = Stroke(width = stroke))
        if (fraction > 0f) {
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                topLeft = center - Offset(radius, radius),
                size = Size(diameter, diameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/** 上下文内容构成占比分段条与图例（思维链 / 正文 / 工具）。 */
@Composable
internal fun ContextCompositionBreakdown(
    stats: ContextStats,
    thinkingColor: Color,
    textColor: Color,
    toolColor: Color,
    trackColor: Color,
    legendColor: Color,
    legendStyle: TextStyle,
) {
    val tenths = stats.compositionTenths() ?: return
    val segments = listOf(
        Triple("思维链", tenths.thinking, thinkingColor),
        Triple("正文", tenths.text, textColor),
        Triple("工具", tenths.tool, toolColor),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(trackColor),
        ) {
            for ((_, part, color) in segments) {
                if (part > 0) {
                    Box(
                        modifier = Modifier
                            .weight(part.toFloat())
                            .fillMaxHeight()
                            .background(color),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for ((label, part, color) in segments) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                    BasicText(
                        text = "$label ${formatTenthsPercent(part)}",
                        style = legendStyle.copy(color = legendColor, fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 构造上下文详情弹窗的指标摘要文本。 */
internal fun buildContextDetailsSummaryText(
    state: WorkspaceUiState,
    used: Int,
    remaining: Int,
    window: Int,
): String {
    val stats = state.contextStats
    return buildString {
        append("已用：").append("%,d".format(Locale.US, used)).append(" tokens\n")
        append("剩余：").append("%,d".format(Locale.US, remaining)).append(" tokens\n")
        append("窗口上限：").append("%,d".format(Locale.US, window)).append(" tokens\n")
        if (!stats.hasComposition) {
            append("内容构成：暂无\n")
        }
        append("缓存命中率：").append(formatContextRatePercent(stats.cacheHitRate)).append('\n')
        append("平均速率：").append(formatContextTokensPerSec(stats.avgTokensPerSec)).append('\n')
        append("平均首字延迟：").append(formatContextTtft(stats.avgTtftMs)).append('\n')
        append("当前模型：").append(state.profileName).append(" · ").append(state.modelLabel).append('\n')
        append("自动压缩：").append(
            if (state.settings.autoCompact) "开启（达到 ${state.settings.autoCompactPercent}% 触发）" else "关闭",
        )
    }
}
