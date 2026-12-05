package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.engine.ToolText
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.SubagentActivity
import com.zhizhu.zhicode.compose.model.SubagentView
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.ui.core.ChatCards
import com.zhizhu.zhicode.compose.ui.core.formatElapsed
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.settings.SettingsSubPage
import com.zhizhu.zhicode.compose.ui.skin.m3e.Material3ExpressivePageSet
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eChatCards
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSubPageScaffold
import com.zhizhu.zhicode.compose.ui.skin.miuix.chat.MiuixChatCards
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 子 Agent 的只读会话页，按普通对话的样式显示。 */
@Composable
internal fun SubagentSessionPage(activity: SubagentActivity?, view: SubagentView?, onBack: () -> Unit) {
    if (activity == null) return
    val expressive = LocalZhiPageSet.current === Material3ExpressivePageSet
    val title = activity.agent.ifBlank { "子 Agent" }
    val elapsed = if (activity.elapsedMs > 0) " · ${formatElapsed(activity.elapsedMs)}" else ""
    val subtitle = listOf(activity.statusLabel, activity.progress.ifBlank { activity.output })
        .filter { it.isNotBlank() }.joinToString(" · ") + elapsed
    val cards = if (expressive) M3eChatCards else MiuixChatCards
    val entries = view?.entries.orEmpty()
    if (expressive) {
        val scroll = rememberScrollState()
        LaunchedEffect(entries.size) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
        }
        M3eSubPageScaffold(title = title, subtitle = subtitle, onBack = onBack) { padding, behavior ->
            Column(
                Modifier.fillMaxSize()
                    .nestedScroll(behavior.nestedScrollConnection)
                    .verticalScroll(scroll)
                    .padding(padding),
            ) { SubagentSessionBody(activity, view, cards) }
        }
    } else {
        val listState = rememberLazyListState()
        // 正文是列表里的单个条目：把它底部超出视口的距离滚掉就是滚到底。
        LaunchedEffect(entries.size) {
            withFrameNanos { }
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull() ?: return@LaunchedEffect
            (last.offset + last.size - listState.layoutInfo.viewportEndOffset).takeIf { it > 0 }?.let {
                listState.animateScrollBy(it.toFloat())
            }
        }
        SettingsSubPage(title = title, onBack = onBack, subtitle = subtitle, listState = listState) {
            SubagentSessionBody(activity, view, cards)
        }
    }
}

/** 把子会话条目排成普通对话：任务一条用户消息，其余是一条助手消息。 */
internal fun SubagentView.toChatItems(
    expandedTools: Set<String>,
    thinkingOpen: Boolean,
    streaming: Boolean,
    expandedGroups: Set<String> = emptySet(),
): List<ChatItem> {
    val blocks = entries.mapIndexed { index, entry ->
        when (entry.kind) {
            "h" -> ChatBlock.Thinking("$index", entry.text, expandedOverride = thinkingOpen && entry.text.isNotBlank())
            "t" -> ChatBlock.Text("$index", entry.text)
            else -> {
                val id = "tool-$index"
                val input = runCatching { JSONObject(entry.args) }.getOrNull()
                ChatBlock.Tool(
                    id = id,
                    activity = ToolActivity(
                        id = id,
                        toolName = entry.name,
                        displayName = ToolText.userFacingName(entry.name),
                        summary = input?.let { ToolText.summary(entry.name, it) }.orEmpty().ifBlank { entry.args },
                        completed = entry.output.isNotBlank() || entry.error,
                        failed = entry.error,
                        output = entry.output,
                        expanded = id in expandedTools,
                        kind = ToolText.kindOf(entry.name),
                    ),
                )
            }
        }
    }.filterNot { it is ChatBlock.Text && it.text.isBlank() }
    return listOf(
        ChatItem(id = "task", kind = ChatKind.USER, body = task),
        ChatItem(id = "turn", kind = ChatKind.ASSISTANT, blocks = blocks, streaming = streaming, expandedGroups = expandedGroups),
    )
}

@Composable
private fun SubagentSessionBody(activity: SubagentActivity, view: SubagentView?, cards: ChatCards) {
    var expandedTools by remember(view?.runId) { mutableStateOf(emptySet<String>()) }
    var expandedGroups by remember(view?.runId) { mutableStateOf(emptySet<String>()) }
    var thinkingOpen by remember(view?.runId) { mutableStateOf(false) }
    val items = remember(view, expandedTools, expandedGroups, thinkingOpen, activity.running) {
        view?.toChatItems(expandedTools, thinkingOpen, activity.running, expandedGroups).orEmpty()
    }
    val muted = if (LocalZhiPageSet.current.isM3e) MaterialTheme.colorScheme.onSurfaceVariant else MiuixTheme.colorScheme.onSurfaceVariantSummary
    val streaming = activity.running
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items.firstOrNull { it.kind == ChatKind.USER }?.let { cards.userBubble(it, {}) }
        val turn = items.filter { it.kind == ChatKind.ASSISTANT }
        if (turn.singleOrNull()?.blocks.orEmpty().isEmpty()) {
            Text(if (streaming) "等待子 Agent 输出…" else "没有可显示的会话内容", color = muted, style = MaterialTheme.typography.bodySmall)
        }
        ClaudeTurnStream(
            members = turn,
            cards = cards,
            onToggleThinking = { _, _ -> thinkingOpen = !thinkingOpen },
            onToggleTool = { if (it in expandedTools) expandedTools = expandedTools - it else expandedTools = expandedTools + it },
            onToggleGroup = { _, key ->
                expandedGroups = if (key in expandedGroups) expandedGroups - key else expandedGroups + key
            },
            onToolAction = { _, _, _ -> },
            onLongPressTurn = {},
        )
        if (streaming) ClaudeWorkingIndicator(label = activity.progress.ifBlank { "子 Agent 工作中" }, stopping = false)
    }
}
