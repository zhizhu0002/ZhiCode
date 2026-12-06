package com.zhizhu.zhicode.compose.ui.skin.miuix.chat

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.ui.chat.ConversationList
import com.zhizhu.zhicode.compose.ui.core.ChatCards
import com.zhizhu.zhicode.compose.ui.effects.ZhiSquircle
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun ChatList(
    state: WorkspaceUiState,
    onToggleTool: (String) -> Unit,
    onToggleGroup: (String, String) -> Unit,
    onToggleThinking: (String) -> Unit,
    onToggleBlockThinking: (String, String) -> Unit = { itemId, _ -> onToggleThinking(itemId) },
    onMessageActions: (ChatItem) -> Unit,
    onToolAction: (ChatItem, String, String) -> Unit,
    anchoredMenu: @Composable (String, DpOffset?) -> Unit,
    onReviewTurnChanges: (List<ChatItem>) -> Unit = {},
    onLoadOlder: () -> Unit = {},
    onLoadLatest: () -> Unit = {},
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    occupiedBottomPx: Int = 0,
    suppressImeResize: Boolean = false,
    imeOpenGeneration: Int = 0,
    composerFocused: Boolean = false,
    topInset: Dp = 0.dp,
    debugMode: Boolean = false,
    debugTasks: List<AgentTask> = emptyList(),
    cards: ChatCards = MiuixChatCards,
    showEmptyState: Boolean = true,
) {
    ConversationList(
        state = state,
        cards = cards,
        onToggleTool = onToggleTool,
        onToggleGroup = onToggleGroup,
        onToggleThinking = onToggleThinking,
        onToggleBlockThinking = onToggleBlockThinking,
        onMessageActions = onMessageActions,
        onToolAction = onToolAction,
        anchoredMenu = anchoredMenu,
        onReviewTurnChanges = onReviewTurnChanges,
        onLoadOlder = onLoadOlder,
        onLoadLatest = onLoadLatest,
        modifier = modifier,
        listModifier = Modifier.scrollEndHaptic(),
        bottomInset = bottomInset,
        occupiedBottomPx = occupiedBottomPx,
        suppressImeResize = suppressImeResize,
        imeOpenGeneration = imeOpenGeneration,
        composerFocused = composerFocused,
        topInset = topInset,
        debugMode = debugMode,
        debugTasks = debugTasks,
        showEmptyState = showEmptyState,
    )
}

/** 悬浮的「回到底部」胶囊。 */
@Composable
internal fun ScrollToBottomPill(onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Surface(
        onClick = onClick,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.primary,
        shape = ZhiSquircle(LocalZhiPageSet.current.innerCorner),
    ) {
        Text(
            text = "回到底部",
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
