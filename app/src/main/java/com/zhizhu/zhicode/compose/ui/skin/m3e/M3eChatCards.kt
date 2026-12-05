package com.zhizhu.zhicode.compose.ui.skin.m3e

import com.zhizhu.zhicode.compose.ui.core.ChatCards

/** 对话流的 M3E 卡片集 */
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
