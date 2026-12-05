package com.zhizhu.zhicode.compose.ui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ToolActions

/** 对话流里**卡片层**的插槽契约 */
@Immutable
class ChatCards(
    /** 空态。 */
    val emptyState: @Composable () -> Unit,
    /** 会话正在载入时的占位。 */
    val loadingState: @Composable () -> Unit,
    /** 顶部「还有更早的历史」。 */
    val olderLoader: @Composable (loading: Boolean) -> Unit,
    /** 「已经到会话开头」。 */
    val startHint: @Composable () -> Unit,
    /** 末尾「回到最新」。 */
    val jumpToLatest: @Composable (onClick: () -> Unit) -> Unit,
    /** 悬浮的「回到底部」按钮；位置与出现时机由外壳管。 */
    val scrollToBottom: @Composable (onClick: () -> Unit) -> Unit,
    /** 用户气泡。 */
    val userBubble: @Composable (item: ChatItem, onLongPress: () -> Unit) -> Unit,
    /** 助手消息。 */
    val assistantCard: @Composable (
        item: ChatItem,
        onToggleThinking: () -> Unit,
        onLongPress: () -> Unit,
    ) -> Unit,
    /** 工具批（单条 + 折叠组）。 */
    val toolBatch: @Composable (
        item: ChatItem,
        onToggleTool: (String) -> Unit,
        onToggleGroup: (String) -> Unit,
        onToolAction: (String, String) -> Unit,
    ) -> Unit,
    /** 错误卡。 */
    val errorCard: @Composable (item: ChatItem) -> Unit,
    /** 提示卡。 */
    val infoCard: @Composable (item: ChatItem) -> Unit,
    /** 工具行右侧的皮肤原生操作菜单。 */
    val toolActionMenu: @Composable (
        flags: ToolActions.ToolActionFlags,
        onAction: (String) -> Unit,
    ) -> Unit = { _, _ -> },
    /**
     * 下拉刷新容器（**包住整个列表**，不是叶子）。
     *
     * 列表外壳自己不做下拉刷新：Miuix 的 `PullToRefresh` 和 Material3 的
     * `PullToRefreshBox` 在指示器形态、阈值、文案上完全不同，硬合成一个
     * 会两边都不像。外壳只负责把「刷新中 / 该刷新了 / 顶部留白」这三件事
     * 交出去，指示器由各 skin 画。
     *
     * @param refreshing 是否正在补更早的历史
     * @param onRefresh 触发补页
     * @param topInset 顶栏悬浮层占的高度，指示器要落在它下面
     */
    val pullToRefresh: @Composable (
        refreshing: Boolean,
        onRefresh: () -> Unit,
        topInset: Dp,
        content: @Composable () -> Unit,
    ) -> Unit,
)
