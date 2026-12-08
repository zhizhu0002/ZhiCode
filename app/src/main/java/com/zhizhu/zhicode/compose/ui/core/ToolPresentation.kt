package com.zhizhu.zhicode.compose.ui.core

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.zhizhu.zhicode.compose.engine.ToolText
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ErrorSummary
import com.zhizhu.zhicode.compose.model.LiveOutput
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.model.ToolActions
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.ToolGrouping
import com.zhizhu.zhicode.compose.model.ToolKind
import kotlinx.coroutines.delay

/** 工具行/任务行的**判定逻辑**，两套 skin 共用一份 */

/** 超过这个长度的 Markdown 先只渲染前段，完整正文留在模型里。 */
internal const val MaxInitialMarkdownChars = 120_000

/** 界面模型 → 分组判据。字段一一对应，于是两边不会各判一次「算不算候选」。 */
internal fun ToolActivity.toGroupingEntry(): ToolGrouping.Entry = ToolGrouping.Entry(
    toolId = id,
    name = toolName,
    hint = hint,
    readRequests = readRequests,
    completed = completed,
    failed = failed,
)

/** 任务状态的无障碍文案。两套 skin 的状态指示器都读它。 */
internal fun TaskState.contentDescription(): String = when (this) {
    TaskState.DONE -> "已完成"
    TaskState.RUNNING -> "进行中"
    TaskState.PENDING -> "待开始"
}

/** 运行中的刷新时钟：每 [periodMs] 返回一个新的「现在」。 */
@Composable
internal fun rememberRunningClock(active: Boolean, periodMs: Long = 500L): Long {
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            delay(periodMs)
            // 与 `ToolActivity.startedAtMs` 同一个时钟：混用墙上时钟与单调时钟会让
            // 「现在 - 起点」在改过系统时间之后变成一个无意义的差值。
            now = SystemClock.elapsedRealtime()
        }
    }
    return now
}

/** 工具行状态区：运行中 / 折叠摘要 / 展开输出 / 无内容。 */
internal enum class ToolStatusRegion { RUNNING, COLLAPSED, EXPANDED, QUIET }

internal val ToolActivity.hasDetails: Boolean
    get() = output.isNotBlank() || diff.isNotBlank() || previews.isNotEmpty()

private val ToolActivity.failedResult: Boolean
    get() = failed || (kind == ToolKind.COMMAND && exitCode != null && exitCode != 0)

internal fun toolStatusRegion(activity: ToolActivity): ToolStatusRegion = when {
    !activity.completed -> ToolStatusRegion.RUNNING
    !activity.hasDetails -> if (activity.failedResult || activity.kind == ToolKind.COMMAND && activity.exitCode != null) {
        ToolStatusRegion.COLLAPSED
    } else {
        ToolStatusRegion.QUIET
    }
    activity.expanded -> ToolStatusRegion.EXPANDED
    else -> ToolStatusRegion.COLLAPSED
}

internal data class ToolOutputSections(val diff: String, val output: String)

internal fun toolOutputSections(activity: ToolActivity): ToolOutputSections {
    if (!activity.completed) return ToolOutputSections("", activity.output)
    val diff = activity.diff.ifBlank {
        if (!activity.failedResult && ToolText.isFileDiff(activity.toolName, activity.output)) activity.output else ""
    }
    val output = activity.output.takeUnless { diff.isNotEmpty() && it.trimEnd() == diff.trimEnd() }.orEmpty()
    return ToolOutputSections(diff, output)
}

/** 折叠态的紧凑结果摘要，复刻原版 `compactResult()`（`MainActivity.java:2764-2776`）。 */
internal fun compactToolSummary(activity: ToolActivity): String {
    val text = activity.output
    if (activity.failedResult) {
        val reason = ErrorSummary.firstUsefulLine(text)
        val code = activity.exitCode?.takeIf { activity.kind == ToolKind.COMMAND && it != 0 }
        return buildString {
            append(if (code != null) "退出码 $code" else "执行失败")
            if (reason.isNotEmpty()) append(" · ").append(reason.take(105))
            if ('\n' in text.trimEnd()) append(" · 点按展开")
        }
    }
    // 预览图**优先**说。
    if (activity.previews.isNotEmpty()) {
        return "${activity.previews.size} 张图 · 点按展开"
    }

    val changed = activity.additions + activity.deletions
    if (changed > 0) return "$changed 行已修改 · 点按展开"

    var lo = 0
    var hi = text.length
    while (lo < hi && text[lo].isWhitespace()) lo++
    while (hi > lo && text[hi - 1].isWhitespace()) hi--
    if (lo >= hi) {
        val exitCode = activity.exitCode?.takeIf { activity.kind == ToolKind.COMMAND }
        return if (exitCode != null) "退出码 $exitCode · 无输出" else "已完成"
    }

    var lineCount = 1
    for (i in lo until hi) {
        if (text[i] == '\n') lineCount++
    }

    if (lineCount == 1 && hi - lo <= 96) {
        val preview = text.substring(lo, hi)
        return if (activity.kind == ToolKind.COMMAND) "$preview · 点按展开" else preview
    }
    return "$lineCount 行 · 点按展开"
}

/** 运行中/等待授权的说明文字，对应原版 `runningToolLabel()`。 */
internal fun runningToolLabel(activity: ToolActivity, nowMs: Long): String {
    if (activity.awaitingPermission) return "等待授权…"
    if (activity.streamingArgs) return "正在生成调用参数…"
    val display = ToolActions.displayElapsedMs(activity.elapsedMs, activity.startedAtMs, nowMs)
    val clock = if (display > 0) ToolText.formatElapsed(display) else ""
    return when {
        activity.kind != ToolKind.COMMAND ->
            if (clock.isEmpty()) "正在执行…" else "正在执行 $clock…"
        clock.isEmpty() -> "实时 · ${LiveOutput.volume(activity.stdoutChars, activity.stderrChars)} · 进程运行中"
        else -> "实时 $clock · ${LiveOutput.volume(activity.stdoutChars, activity.stderrChars)} · 进程运行中"
    }
}

/** 运行中要在行内摊出来的实时输出。 */
internal fun liveOutputPreview(activity: ToolActivity): String {
    val text = activity.output
    if (text.isEmpty()) return ""
    return if (activity.kind == ToolKind.COMMAND) {
        LiveOutput.preview(text, maxChars = 7_000, maxLines = 7)
    } else {
        LiveOutput.tail(text, maxChars = 5_000)
    }
}

/** 把毫秒数格式化成「1.2s」/「3m 4s」这种人读的短串。 */
internal fun formatElapsed(ms: Long): String = when {
    ms < 1000 -> "${ms}ms"
    ms < 60_000 -> String.format(java.util.Locale.US, "%.1fs", ms / 1000.0)
    else -> {
        val totalSeconds = ms / 1000
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        "${m}m ${s}s"
    }
}

internal fun formatTurnMetrics(item: ChatItem): String = buildString {
    if (item.elapsedMs >= 0L) append(formatElapsed(item.elapsedMs))
    val totalTokens = item.turnInputTokens + item.turnOutputTokens
    if (totalTokens > 0L) {
        if (item.elapsedMs > 0L) {
            val speed = item.turnOutputTokens * 1000.0 / item.elapsedMs
            append(String.format(java.util.Locale.US, " · 平均 %.1f tok/s", speed))
        }
        if (isNotEmpty()) append(" · ")
        append(String.format(java.util.Locale.US, "%,d tokens", totalTokens))
    }
}
