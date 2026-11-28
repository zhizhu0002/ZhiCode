@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.ZhiIcons

/**
 * M3E 形态的 Agent 进度卡。
 *
 * 与 Miuix 版的差别不只是配色，而是**组件语义**：
 *
 * | 项 | Miuix 版 | M3E 版（这里） |
 * | --- | --- | --- |
 * | 容器 | `Card(cornerRadius = token)` | `Surface(shape = shapes.large)` |
 * | 按压反馈 | `PressFeedbackType.Sink` | `Surface(onClick)` 自带 `ripple` + 状态层 |
 * | 进度 | 自绘 `ZhiUsageBar` | `LinearWavyProgressIndicator`（M3E 的波形语义） |
 * | 运行中指示 | `InfiniteProgressIndicator` | `CircularWavyProgressIndicator` |
 * | 字阶 | `MiuixTheme.textStyles` | `MaterialTheme.typography`（零覆盖） |
 * | 圆角 | `ZhiRadius` / page-set token | `MaterialTheme.shapes` |
 * | 动效 | `ZhiMotion.progressSpec` | `MaterialTheme.motionScheme.slowEffectsSpec()` |
 *
 * 数值一律走 `M3eDimens` 档位（间距 2/4/6/8/12/16，图标 16/18/20/24/28/32/36/40），
 * 不再出现 Miuix 版里 13dp / 14dp 这类无来源的尺寸。
 */

// ---------------------------------------------------------------- 任务窗口

/**
 * 截取要显示的任务窗口。
 *
 * 从**第一条未完成**的任务开始取 [max] 条 —— 用户关心的是「现在做到哪了」，
 * 而不是「最开始两条」。全部完成时退化为最后 [max] 条。
 */
internal fun List<AgentTask>.currentWindow(max: Int): List<AgentTask> {
    if (max <= 0) return emptyList()
    if (size <= max) return this
    val firstUnfinished = indexOfFirst { it.state != TaskState.DONE }
    if (firstUnfinished < 0) return takeLast(max)
    return drop(firstUnfinished).take(max)
}

// ---------------------------------------------------------------- 卡片

/**
 * Agent 进度卡。
 *
 * [embedded] 为真时表示外层已经有悬浮外壳（`FloatingBottomShell` / `Surface`），
 * 本卡不再画自己的底板 —— 嵌套两层 `Surface` 会在按压时叠出两层状态层，视觉发灰。
 */
@Composable
internal fun M3eAgentProgressCard(
    status: String,
    tasks: List<AgentTask>,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    maxTasks: Int = 2,
    embedded: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val contentPadding = if (embedded) {
        Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    } else {
        Modifier.padding(vertical = 6.dp)
    }

    Surface(
        onClick = onExpand,
        modifier = modifier.fillMaxWidth().then(contentPadding),
        // 走 shapes.large（16dp）= M3E 的 Container 档；不写字面量。
        shape = MaterialTheme.shapes.large,
        color = if (embedded) {
            // 嵌在外壳里时外壳已经是 container 层，这里只保留按压反馈，不叠底色。
            androidx.compose.ui.graphics.Color.Transparent
        } else {
            scheme.surfaceContainerHigh
        },
        contentColor = scheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (embedded) M3eDimens.RowSpaceV else 12.dp,
                vertical = if (embedded) M3eDimens.RowSpaceV else 10.dp,
            ),
        ) {
            M3eAgentProgressBody(status = status, tasks = tasks, maxTasks = maxTasks, compact = embedded)
        }
    }
}

@Composable
private fun M3eAgentProgressBody(
    status: String,
    tasks: List<AgentTask>,
    maxTasks: Int,
    compact: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val done = tasks.count { it.state == TaskState.DONE }
    // 悬浮形态不是「只有总数的进度条」，而是「我现在做到哪一条」，
    // 所以 compact 只改条数与详略，不改「画不画」。
    val visibleTasks = remember(tasks, maxTasks) { tasks.currentWindow(maxTasks) }
    val progress = if (tasks.isEmpty()) 0f else done.toFloat() / tasks.size

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "任务进度",
            // 强调靠 style + fontWeight 在**调用点**给，不改主题的 Typography。
            style = MaterialTheme.typography.titleSmall,
            color = scheme.onSurface,
        )
        Box(modifier = Modifier.weight(1f))
        Text(
            text = "$done / ${tasks.size}",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
    }

    // M3E 的波形进度条：不用 animateFloatAsState 手推，让它自己收敛
    // （M3E 的进度指示器内部已按 motionScheme 做过渡）。
    LinearWavyProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        color = scheme.primary,
        trackColor = scheme.surfaceContainerHighest,
    )

    visibleTasks.forEach { task ->
        Row(
            // 紧凑形态行距收紧一档：同样露 2 条，少占约 8dp 高度。
            modifier = Modifier.padding(top = if (compact) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            M3eTaskStatusIndicator(state = task.state)
            Column(modifier = Modifier.padding(start = 8.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (task.state == TaskState.PENDING) scheme.onSurfaceVariant else scheme.onSurface,
                    // 运行中的那一行加粗；其余保持基线字重。
                    fontWeight = if (task.state == TaskState.RUNNING) {
                        androidx.compose.ui.text.font.FontWeight.SemiBold
                    } else {
                        null
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 悬浮形态不给详情：它是「贴一条注记」，全量在任务清单里看。
                if (!compact) {
                    // 卡片里只显示详情首行，完整 Markdown 在详情窗口里看。
                    val firstLine = task.detail.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                    if (firstLine.isNotBlank()) {
                        Text(
                            text = firstLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    // 被折叠掉的任务要提示，避免「以为只有这两条」。
    val hidden = tasks.size - visibleTasks.size
    if (hidden > 0) {
        Text(
            text = "还有 $hidden 条 · 点按查看全部",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.primary,
            modifier = Modifier.padding(top = 6.dp),
        )
    }

    // 状态行为空时整段不画：否则会留下一个「计划模式」空标签加一条分隔线。
    if (status.isNotBlank()) {
        HorizontalDivider(
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
            color = scheme.outlineVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "计划模式",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Box(modifier = Modifier.weight(1f))
            Text(
                text = status,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.primary,
            )
        }
    }
}

// ---------------------------------------------------------------- 状态指示器

internal fun TaskState.contentDescription(): String = when (this) {
    TaskState.DONE -> "已完成"
    TaskState.RUNNING -> "进行中"
    TaskState.PENDING -> "待开始"
}

/** 状态指示器的默认边长。落 16dp 档 —— M3E 图标档位里最小的一档，不再用 13dp。 */
private val TaskStatusSize = 16.dp

/**
 * 任务状态指示器，任务卡与任务详情面板共用。
 *
 * [size] 只在需要与相邻字形对齐时覆盖，且必须落在档位上（16/18/20/24/…）。
 */
@Composable
internal fun M3eTaskStatusIndicator(state: TaskState, size: Dp = TaskStatusSize) {
    val scheme = MaterialTheme.colorScheme
    when (state) {
        TaskState.DONE -> Icon(
            painter = ZhiIcons.done,
            contentDescription = state.contentDescription(),
            tint = ZhiColors.green(),
            modifier = Modifier.size(size),
        )
        // M3E 的「进行中」语义是波形转圈，不是匀速圆环。
        TaskState.RUNNING -> CircularWavyProgressIndicator(
            modifier = Modifier.size(size),
            color = scheme.primary,
        )
        TaskState.PENDING -> Icon(
            painter = ZhiIcons.pending,
            contentDescription = state.contentDescription(),
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(size),
        )
    }
}
