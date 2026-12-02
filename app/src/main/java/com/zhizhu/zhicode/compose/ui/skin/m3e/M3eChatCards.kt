package com.zhizhu.zhicode.compose.ui.skin.m3e

import com.zhizhu.zhicode.compose.ui.core.ChatCards

/**
 * 对话流的 M3E 卡片集。
 *
 * 每个槽位都指向 `M3eMessageCards.kt` 里的独立实现，与 Miuix 侧
 * （`skin/miuix/chat/MiuixChatCards.kt`）是**两份实现**，不是同一份代码换色。
 *
 * 列表外壳（分页、吸底、多选、下拉刷新、长按锚点）仍只有一份，在
 * `skin/miuix/chat/ChatList.kt`：那部分没有外观，重复它只会让两套 skin
 * 的分页行为慢慢走偏。见 [ChatCards] 的 KDoc。
 */
internal val M3eChatCards: ChatCards = ChatCards(
    emptyState = { M3eEmptyState() },
    loadingState = { M3eTranscriptLoadingState() },
    olderLoader = { loading -> M3eOlderLoader(loading = loading) },
    startHint = { M3eTranscriptStartHint() },
    jumpToLatest = { onClick -> M3eJumpToLatest(onJumpToLatest = onClick) },
    scrollToBottom = { onClick -> M3eScrollToBottomButton(onClick = onClick) },
    userBubble = { item, onLongPress -> M3eUserBubble(item, onLongPress) },
    assistantCard = { item, onToggleThinking, onLongPress ->
        M3eAssistantCard(
            item = item,
            onToggleThinking = onToggleThinking,
            onLongPress = onLongPress,
        )
    },
    toolBatch = { item, onToggleTool, onToggleGroup, onToolAction ->
        M3eToolBatch(
            item = item,
            onToggleTool = onToggleTool,
            onToggleGroup = onToggleGroup,
            onToolAction = onToolAction,
        )
    },
    errorCard = { item -> M3eErrorCard(item) },
    infoCard = { item -> M3eInfoCard(item) },
    toolActionMenu = { flags, onAction -> M3eToolActionMenu(flags = flags, onAction = onAction) },
    pullToRefresh = { refreshing, onRefresh, topInset, content ->
        M3ePullToRefresh(
            refreshing = refreshing,
            onRefresh = onRefresh,
            topInset = topInset,
            content = content,
        )
    },
)
