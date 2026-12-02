package com.zhizhu.zhicode.compose.ui.skin.miuix.chat

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.SessionReader
import com.zhizhu.zhicode.compose.model.ToolActions
import com.zhizhu.zhicode.compose.ui.ZhiIconDropdownMenu
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMenuItem
import com.zhizhu.zhicode.compose.ui.core.ChatCards
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 对话流的 Miuix 卡片集。
 *
 * 每个槽位都指向 `MessageCards.kt` 里那个同名函数 —— 那些函数本身就是 Miuix 的
 * 实现（`Card(cornerRadius = token)` + `MiuixTheme.textStyles` + `ZhiSquircle`）。
 * 这里只是把它们包成 [ChatCards]，让列表外壳能在不关心 skin 的前提下调用。
 *
 * 与 M3E 的对应物 `skin/m3e/M3eChatCards` 是两份独立实现：组件词汇、字阶、
 * 圆角来源、动效来源全都不同，不是同一份代码换色。
 */
internal val MiuixChatCards: ChatCards = ChatCards(
    emptyState = { EmptyState() },
    loadingState = { TranscriptLoadingState() },
    olderLoader = { loading -> OlderLoader(loading = loading) },
    startHint = { TranscriptStartHint() },
    jumpToLatest = { onClick -> JumpToLatest(onJumpToLatest = onClick) },
    scrollToBottom = { onClick -> ScrollToBottomPill(onClick = onClick) },
    userBubble = { item, onLongPress -> UserBubble(item, onLongPress) },
    assistantCard = { item, onToggleThinking, onLongPress ->
        AssistantCard(
            item = item,
            onToggleThinking = onToggleThinking,
            onLongPress = onLongPress,
        )
    },
    toolBatch = { item, onToggleTool, onToggleGroup, onToolAction ->
        ToolBatch(
            item = item,
            onToggleTool = onToggleTool,
            onToggleGroup = onToggleGroup,
            onToolAction = onToolAction,
        )
    },
    errorCard = { item -> ErrorCard(item) },
    infoCard = { item -> InfoCard(item) },
    toolActionMenu = { flags, onAction ->
        val scheme = MiuixTheme.colorScheme
        val menuItems = remember(flags, onAction) {
            ToolActions.options(flags).map { label ->
                ZhiMenuItem(text = label, onClick = { onAction(label) })
            }
        }
        ZhiIconDropdownMenu(
            items = menuItems,
            minHeight = 25.dp,
            minWidth = 25.dp,
            cornerRadius = 12.5.dp,
            backgroundColor = Color.Transparent,
        ) {
            Icon(
                painter = ZhiIcons.more,
                contentDescription = "工具操作",
                tint = scheme.onSurfaceVariantSummary,
                modifier = Modifier.size(18.dp),
            )
        }
    },
    pullToRefresh = { refreshing, onRefresh, topInset, content ->
        // 文案里带具体条数：只说"更早的消息"时用户不知道一次补多少。
        PullToRefresh(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            // 状态必须由这里 remember：外壳已经不再持有它了。
            pullToRefreshState = rememberPullToRefreshState(),
            refreshTexts = listOf(
                "下拉加载更早的 ${SessionReader.PAGE_MESSAGES} 条",
                "松开加载",
                "正在加载…",
            ),
            contentPadding = PaddingValues(top = topInset),
            content = content,
        )
    },
)
