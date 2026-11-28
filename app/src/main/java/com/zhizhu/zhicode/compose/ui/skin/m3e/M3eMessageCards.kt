@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.ChatFontLoader
import com.zhizhu.zhicode.compose.data.SessionReader
import com.zhizhu.zhicode.compose.engine.ToolText
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.model.ToolActions
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.ToolGrouping
import com.zhizhu.zhicode.compose.model.ToolKind
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.ZhiAttachmentRow
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiImageRow
import com.zhizhu.zhicode.compose.ui.ZhiImageViewer
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown
import com.zhizhu.zhicode.compose.ui.core.MaxInitialMarkdownChars
import com.zhizhu.zhicode.compose.ui.core.ToolStatusRegion
import com.zhizhu.zhicode.compose.ui.core.compactToolSummary
import com.zhizhu.zhicode.compose.ui.core.formatElapsed
import com.zhizhu.zhicode.compose.ui.core.isFileDiff
import com.zhizhu.zhicode.compose.ui.core.liveOutputPreview
import com.zhizhu.zhicode.compose.ui.core.rememberRunningClock
import com.zhizhu.zhicode.compose.ui.core.runningToolLabel
import com.zhizhu.zhicode.compose.ui.core.toGroupingEntry
import com.zhizhu.zhicode.compose.ui.core.toolStatusRegion
import com.zhizhu.zhicode.compose.ui.core.DiffLines
import com.zhizhu.zhicode.compose.ui.core.OutputLines

/**
 * M3E 对话流卡片。
 *
 * 与 `skin/miuix/chat/MessageCards.kt` 是**两套独立实现**，不是同一份代码换色：
 *
 * | 项 | Miuix | M3E（这里） |
 * | --- | --- | --- |
 * | 容器 | `Card(cornerRadius = token)` | `Surface(shape = shapes.*)` |
 * | 按压反馈 | `PressFeedbackType.Sink/None` | `Surface(onClick)` 状态层 |
 * | 字阶 | `MiuixTheme.textStyles.*` | `MaterialTheme.typography.*`（零覆盖） |
 * | 动效 | `ZhiMotion.*Spec` | `MaterialTheme.motionScheme.*Spec()` |
 * | 圆角 | `ZhiSquircle(ZhiRadius.*)` | `MaterialTheme.shapes.*` |
 * | 运行中转圈 | `InfiniteProgressIndicator` | `CircularWavyProgressIndicator` |
 * | 分隔线 | `ZhiHorizontalDivider` | `HorizontalDivider` |
 * | 工具菜单 | `ZhiIconDropdownMenu` | `DropdownMenu` |
 * | 通知条 | `ZhiNoticeBar` | [M3eNoticeBar] |
 *
 * 共用的是**判定逻辑**（`ui/core/ToolPresentation.kt`：状态区、折叠摘要、
 * 运行中标签、耗时格式）与**纯渲染器**（`ZhiMarkdown` / `ZhiImageRow` /
 * `ZhiAttachmentRow` / `ZhiImageViewer`，它们的取色与字号由
 * `ui/core/SkinTokens.kt` 注入，M3E 下拿到的是 M3 的色与字阶）。
 *
 * 数值纪律：间距只走 2/4/6/8/12/16(+24/32)，图标只走 16/18/20/24/28/32/36/40。
 */

// ---------------------------------------------------------------- 间距与尺寸档位

/** 消息卡片之间的垂直留白。 */
private val CardGap = 6.dp

/** 卡片内部水平/垂直内边距。 */
private val CardPaddingH = 12.dp
private val CardPaddingV = 12.dp

/** 工具行左侧的状态字形占位宽（字形 20 + 间距 8 → 28 让正文与摘要对齐）。 */
private val GlyphGutter = 28.dp

/** 状态字形边长。M3E 图标档最小一档是 20dp；工具行里用 18dp 与正文行高平衡。 */
private val GlyphSize = 18.dp

/** 终端井的内边距。 */
private val WellPadding = 12.dp

/** 终端井里最多铺多少行。 */
private const val WellMaxLines = 12

/**
 * 「只响应长按」的可点区域。
 *
 * `Surface(onClick)` 只给单击；消息卡片长按才是操作菜单的唯一入口。
 * `combinedClickable` 要求两个回调都在，所以 [onClick] 传空实现 —— 单击**不做事**，
 * 这正是 Miuix 版 `Card(onLongPress = …)` 的既有行为，不是这里漏写了。
 */
private fun Modifier.cardLongPress(onLongPress: () -> Unit): Modifier =
    this.combinedClickable(onClick = {}, onLongClick = onLongPress)

// ---------------------------------------------------------------- 空态与占位

/** 空态。 */
@Composable
internal fun M3eEmptyState() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 40.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "想让 ZhiCode 做什么？",
            style = MaterialTheme.typography.headlineSmall,
            color = scheme.onSurface,
        )
        Text(
            text = "ZhiCode 可以读取项目、编辑文件、运行命令，并在内置 Debian 容器中验证修改。",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** 会话正在载入时的占位。 */
@Composable
internal fun M3eTranscriptLoadingState() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 40.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "正在载入会话…",
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Text(
            text = "内容较多时需要几秒。正在读取最近的若干条消息。",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** 列表顶部「上面还有更早的历史」的占位。 */
@Composable
internal fun M3eOlderLoader(loading: Boolean) {
    val scheme = MaterialTheme.colorScheme
    // 文案里写出**具体条数**：只说「更早的消息」时用户不知道一次补多少，
    // 也就无法判断「要不要为了找某一条一直往下拉」。
    val count = SessionReader.PAGE_MESSAGES
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = if (loading) "正在加载更早的 $count 条…" else "下拉或继续上滑，加载更早的 $count 条",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** 「已经到会话开头」的终点提示。 */
@Composable
internal fun M3eTranscriptStartHint() {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        // M3E 里「边界提示」的语义是 label 级 + outline 色，不用正文色抢注意力。
        Text(
            text = "已经到会话开头",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.outline,
        )
    }
}

/**
 * 下拉刷新容器（M3E 版）。
 *
 * 和 Miuix 的 `PullToRefresh` 是两套东西：M3E 用官方的 `PullToRefreshBox` +
 * expressive 的 `LoadingIndicator`（波浪环），没有「下拉加载更早的 N 条」这种
 * 三行文案 —— 指示器本身表达阈值，文案只在指示器下方给一句当前状态。
 *
 * 顶栏是悬浮层，所以指示器要整体让开 [topInset]，否则会被顶栏压住。
 */
// ---------------------------------------------------------------- 回到底部

/** 悬浮的「回到底部」按钮。 */
@Composable
internal fun M3eScrollToBottomButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
        shadowElevation = 3.dp,
    ) {
        Text(
            text = "回到底部",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3ePullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    topInset: Dp,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        // 指示器默认贴 TopCenter；顶栏是悬浮的，往下让开它。
        contentAlignment = Alignment.TopCenter,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullState,
                isRefreshing = refreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topInset),
                containerColor = scheme.surfaceContainerHigh,
                color = scheme.primary,
            )
        },
    ) {
        content()
    }
}

/** 列表末尾的「回到最新」。 */
@Composable
internal fun M3eJumpToLatest(onJumpToLatest: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        // M3E 的「回到最新」是一个 tonal 按钮：形状走 shapes.extraLarge（全圆胶囊）。
        Surface(
            onClick = onJumpToLatest,
            shape = MaterialTheme.shapes.extraLarge,
            color = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
        ) {
            Text(
                text = "回到最新",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- 用户气泡

/** 用户消息气泡，右对齐。长按触发操作菜单。 */
@Composable
internal fun M3eUserBubble(item: ChatItem, onLongPress: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var viewing by remember { mutableStateOf<ChatImage?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = CardGap),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            // 长按走 M3 的 combinedClickable 语义：Surface(onClick) 只给单击，
            // 长按菜单是这条消息唯一的入口，所以这里必须自己挂。
            modifier = Modifier
                .widthIn(max = 420.dp)
                .cardLongPress(onLongPress),
            shape = MaterialTheme.shapes.largeIncreased,
            color = scheme.primary,
            contentColor = scheme.onPrimary,
        ) {
            Column(modifier = Modifier.padding(horizontal = CardPaddingH, vertical = CardPaddingV)) {
                // 附件画在正文**上方**：一条「图 + 一句话」的消息，图是主体。
                ZhiAttachmentRow(
                    attachments = item.attachments,
                    images = item.images,
                    onOpenImage = { viewing = it },
                )
                if (item.body.isNotBlank()) {
                    Text(
                        text = item.body,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }

    ZhiImageViewer(image = viewing, onDismiss = { viewing = null })
}

// ---------------------------------------------------------------- 助手卡片

/** 助手消息：占满宽度、中性容器色。 */
@Composable
internal fun M3eAssistantCard(
    item: ChatItem,
    onToggleThinking: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val chatSettings = LocalThemeSettings.current
    val chatFontScale = chatSettings.chatFontScale
    val chatFontFamily = ChatFontLoader.rememberChatFontFamily(chatSettings)
    var showFullBody by remember(item.id) { mutableStateOf(false) }
    val bodyTooLong = item.body.length > MaxInitialMarkdownChars
    val markdownBody = if (bodyTooLong && !showFullBody) {
        item.body.take(MaxInitialMarkdownChars)
    } else {
        item.body
    }
    val sizeMotion = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = CardGap)
            .cardLongPress(onLongPress),
        shape = MaterialTheme.shapes.large,
        // 助手正文用比底板高一层的容器，保留阅读连续性，同时与用户气泡形成清晰层级。
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CardPaddingH, vertical = CardPaddingV)
                // clip 在 animateContentSize **外侧**：思考面板展开/收起时文字
                // 按自然高度绘制、被逐帧露出来。
                .clipToBounds()
                .then(
                    if (item.streaming) Modifier else Modifier.animateContentSize(animationSpec = sizeMotion),
                ),
        ) {
            if (item.thinking.isNotEmpty() || item.processSteps.isNotEmpty()) {
                M3eThinkingPanel(item = item, onToggle = onToggleThinking)
            }
            ZhiMarkdown(
                source = markdownBody,
                bodyFontSize = MaterialTheme.typography.bodyMedium.fontSize * chatFontScale,
                bodyFontFamily = chatFontFamily,
                streaming = item.streaming && !bodyTooLong,
            )
            if (bodyTooLong && !showFullBody) {
                Surface(
                    onClick = { showFullBody = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    color = Color.Transparent,
                    contentColor = scheme.primary,
                ) {
                    Text(
                        text = "正文较长，已显示前 ${MaxInitialMarkdownChars / 1000} KB · 点按展开全部",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.primary,
                    )
                }
            }
            if (item.streaming) {
                val cursor = rememberInfiniteTransition(label = "stream-cursor")
                val cursorAlpha = cursor.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.15f,
                    animationSpec = infiniteRepeatable(
                        animation = androidx.compose.animation.core.tween(
                            300,
                            easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "stream-cursor-alpha",
                )
                Text(
                    text = "▍",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .graphicsLayer { alpha = cursorAlpha.value },
                )
            }
            // 元信息行：耗时 · 改动文件。
            val hasMeta = !item.streaming && (item.elapsedMs >= 0 || item.editedFiles.isNotEmpty())
            if (hasMeta) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.elapsedMs >= 0) {
                        Text(
                            text = formatElapsed(item.elapsedMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (item.editedFiles.isNotEmpty()) {
                        Text(
                            text = if (item.elapsedMs >= 0) " · " else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            // 只列前几个 + 计数：一屏里改二十个文件时，
                            // 把它们全写出来会把卡片撑得很长。
                            text = "改了 " + item.editedFiles.take(2).joinToString("、") +
                                if (item.editedFiles.size > 2) " 等 ${item.editedFiles.size} 个文件" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // 上下文页脚随高度出现/收回，不让文字单独淡入淡出。
            AnimatedVisibility(
                visible = !item.streaming && item.contextTokens >= 0,
                enter = expandVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>(),
                    expandFrom = Alignment.Top,
                ),
                exit = shrinkVertically(
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>(),
                    shrinkTowards = Alignment.Top,
                ),
            ) {
                M3eContextFooter(tokens = item.contextTokens, window = item.contextWindow)
            }
        }
    }
}

/** 上下文页脚。 */
@Composable
private fun M3eContextFooter(tokens: Int, window: Int) {
    val scheme = MaterialTheme.colorScheme
    val safeWindow = if (window > 0) window else 200_000
    val usedPct = Math.round(tokens * 100.0 / safeWindow).toInt().coerceIn(0, 999)
    val remaining = (100 - usedPct.coerceAtMost(100)).coerceAtLeast(0)
    val color = when {
        usedPct >= 90 -> ZhiColors.red()
        usedPct >= 72 -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    val label = "上下文 " + WorkspaceViewModel.formatTokens(tokens) + " / " +
        WorkspaceViewModel.formatTokens(safeWindow) + " · 剩余 " + remaining + "%"
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** 思考过程折叠面板。 */
@Composable
private fun M3eThinkingPanel(item: ChatItem, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val sizeMotion = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    // 点击区域覆盖**整块**面板（表头 + 展开后的正文 + 折叠时的一行摘要）。
    Surface(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        color = Color.Transparent,
        contentColor = scheme.onSurface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = if (item.thinkingExpanded) ZhiIcons.collapse else ZhiIcons.expand,
                    contentDescription = if (item.thinkingExpanded) "折叠思考过程" else "展开思考过程",
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "思考过程" + (if (item.streaming) " · 进行中" else ""),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            // 展开/收起只改变内容高度，不再交叉淡化两份文本。
            AnimatedContent(
                targetState = item.thinkingExpanded,
                transitionSpec = {
                    expandVertically(animationSpec = sizeMotion, expandFrom = Alignment.Top) togetherWith
                        shrinkVertically(animationSpec = sizeMotion, shrinkTowards = Alignment.Top)
                },
                label = "thinking-panel",
            ) { expanded ->
                if (expanded) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (item.processSteps.isNotEmpty()) {
                            item.processSteps.forEach { step ->
                                Text(
                                    text = "· $step",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp, top = 2.dp),
                                )
                            }
                        }
                        if (item.thinking.isNotEmpty()) {
                            Text(
                                text = item.thinking,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 8.dp, top = 4.dp),
                            )
                        }
                    }
                } else if (item.thinking.isNotEmpty()) {
                    Text(
                        text = item.thinking,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 工具批

@Composable
internal fun M3eToolBatch(
    item: ChatItem,
    onToggleTool: (String) -> Unit,
    /** 参数是**那一组**的 groupKey（首成员 toolId）。 */
    onToggleGroup: (String) -> Unit,
    onToolAction: (String, String) -> Unit,
) {
    val toolById = remember(item.tools) { item.tools.associateBy { it.id } }
    val segments = remember(item.tools) {
        ToolGrouping.group(item.tools.map { it.toGroupingEntry() })
    }
    val runningClock = rememberRunningClock(item.tools.any { !it.completed })
    var viewing by remember { mutableStateOf<ChatImage?>(null) }

    // 段与段之间的间隔：单条卡与组卡各自带垂直留白，这里不再额外加 padding
    // （两边都加会让「两条命令之间」的缝比「命令与它的输出之间」还宽）。
    Column(modifier = Modifier.fillMaxWidth()) {
        segments.forEach { segment ->
            when (segment) {
                is ToolGrouping.Segment.Single -> {
                    val tool = toolById[segment.entry.toolId] ?: return@forEach
                    key(tool.id) {
                        M3eToolCard {
                            M3eToolRow(
                                activity = tool,
                                nowMs = runningClock,
                                onToggle = { onToggleTool(tool.id) },
                                // 传**这一行**的 id：菜单内容与动作都按它算。
                                onToolAction = { label -> onToolAction(tool.id, label) },
                                onImageOpen = { viewing = it },
                            )
                        }
                    }
                }
                is ToolGrouping.Segment.Group -> {
                    val members = segment.members.mapNotNull { member -> toolById[member.toolId] }
                    if (members.isEmpty()) return@forEach
                    key(segment.key) {
                        M3eToolGroupCard(
                            members = members,
                            expanded = segment.key in item.expandedGroups,
                            onToggle = { onToggleGroup(segment.key) },
                            nowMs = runningClock,
                            onToggleTool = onToggleTool,
                            onRowAction = onToolAction,
                            onImageOpen = { viewing = it },
                        )
                    }
                }
            }
        }
    }

    ZhiImageViewer(image = viewing, onDismiss = { viewing = null })
}

/** 一张工具卡的外壳。单条与组卡共用，保证两者的内边距与圆角不会各走各的。 */
@Composable
private fun M3eToolCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            content()
        }
    }
}

/** 折叠组卡片。 */
@Composable
private fun M3eToolGroupCard(
    members: List<ToolActivity>,
    expanded: Boolean,
    onToggle: () -> Unit,
    nowMs: Long,
    onToggleTool: (String) -> Unit,
    /** 传给每一行的回调（**带 toolId**）。 */
    onRowAction: (String, String) -> Unit,
    onImageOpen: (ChatImage) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 这张卡片只需要「这一组」自己的判据，所以在这里重建一份 Segment.Group —
    // 判据仍然出自 ToolGrouping，不在这里另写一套计数。
    val group = remember(members) {
        ToolGrouping.Segment.Group(
            key = members.first().id,
            members = members.map { it.toGroupingEntry() },
        )
    }
    val done = ToolGrouping.isDone(group)
    val failed = ToolGrouping.hasFailure(group)
    val sizeMotion = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()

    M3eToolCard {
        Surface(
            onClick = onToggle,
            modifier = Modifier.fillMaxWidth(),
            color = Color.Transparent,
            contentColor = scheme.onSurface,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 行首是**状态字形**，与单条工具行同一个口径：有失败 → 红，跑完 → 绿。
                Icon(
                    painter = when {
                        failed -> ZhiIcons.failed
                        done -> ZhiIcons.done
                        else -> ZhiIcons.pending
                    },
                    contentDescription = null,
                    tint = when {
                        failed -> ZhiColors.red()
                        done -> ZhiColors.green()
                        else -> scheme.primary
                    },
                    modifier = Modifier.size(GlyphSize),
                )
                Text(
                    text = ToolGrouping.label(group, batchDone = done),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp).weight(1f),
                )
            }
        }
        Text(
            text = ToolGrouping.subtitle(group, expanded = expanded, batchDone = done),
            style = MaterialTheme.typography.bodySmall,
            color = if (failed) ZhiColors.red() else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = GlyphGutter, top = 2.dp),
        )
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = sizeMotion, expandFrom = Alignment.Top),
            exit = shrinkVertically(animationSpec = sizeMotion, shrinkTowards = Alignment.Top),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                members.forEach { tool ->
                    key(tool.id) {
                        M3eToolRow(
                            activity = tool,
                            nowMs = nowMs,
                            onToggle = { onToggleTool(tool.id) },
                            onToolAction = { label -> onRowAction(tool.id, label) },
                            onImageOpen = onImageOpen,
                        )
                    }
                }
            }
        }
    }
}

/** 单个工具行。 */
@Composable
private fun M3eToolRow(
    activity: ToolActivity,
    nowMs: Long,
    onToggle: () -> Unit,
    /** 这一行的菜单里选中了一项（参数是菜单文案）。 */
    onToolAction: (String) -> Unit,
    /** 展开态里的预览图被点开。 */
    onImageOpen: (ChatImage) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isCommand = activity.kind == ToolKind.COMMAND
    // 引擎单独算好的统一 diff（写文件类工具才有）。它是**另一块井**，
    // 和 output 并列显示，不是二选一。
    val hasDiff = activity.diff.isNotBlank()
    // 预览也算「有详情」：一个只带截图、自述为空的工具同样应该能展开看那张图。
    val isFileDiff = remember(activity.toolName, activity.output) { activity.isFileDiff() }
    // 命令行的折叠/展开两副面孔：展开时看**原始**命令，折叠时才用被截短的摘要。
    val commandLine = if (activity.expanded && activity.command.isNotBlank()) {
        activity.command
    } else {
        activity.summary
    }
    val collapsedSummary = remember(
        activity.kind,
        activity.output,
        activity.additions,
        activity.deletions,
        activity.failed,
        activity.exitCode,
    ) {
        compactToolSummary(activity)
    }
    val menuFlags = ToolActions.flags(
        kind = activity.kind,
        summary = activity.summary,
        output = activity.output,
        isFileDiff = isFileDiff || hasDiff,
        completed = activity.completed,
        expanded = activity.expanded,
    )
    val sizeMotion = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()

    Surface(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent,
        contentColor = scheme.onSurface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                // 运行中不挂尺寸动画：这段时间里状态行每秒都在换文字（elapsed）。
                .clipToBounds()
                .then(
                    if (activity.completed) Modifier.animateContentSize(animationSpec = sizeMotion) else Modifier,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                M3eToolStatusGlyph(activity)

                Text(
                    text = activity.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                // 命令类工具的命令单独成行，这里留空占位。
                if (!isCommand && activity.summary.isNotEmpty()) {
                    Text(
                        text = "  " + activity.summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Box(modifier = Modifier.weight(1f))
                }

                if (activity.additions > 0) M3eDiffCount("+${activity.additions}", ZhiColors.green())
                if (activity.deletions > 0) M3eDiffCount("−${activity.deletions}", ZhiColors.red())

                M3eToolActionMenu(flags = menuFlags, onAction = onToolAction)
            }

            if (isCommand && commandLine.isNotEmpty()) {
                Text(
                    text = "  " + commandLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (activity.expanded) scheme.onSurface else scheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                    // 展开时**不限制行数**：完整命令是用户主动要求看的，再截就等于没展开。
                    maxLines = if (activity.expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = GlyphGutter),
                )
            }

            // 状态区只有尺寸过渡：旧内容从顶部收回，新内容从同一边缘展开。
            AnimatedContent(
                targetState = toolStatusRegion(activity),
                transitionSpec = {
                    expandVertically(animationSpec = sizeMotion, expandFrom = Alignment.Top) togetherWith
                        shrinkVertically(animationSpec = sizeMotion, shrinkTowards = Alignment.Top)
                },
                label = "tool-status",
            ) { region ->
                when (region) {
                    ToolStatusRegion.RUNNING -> M3eRunningPanel(
                        activity = activity,
                        nowMs = nowMs,
                        isCommand = isCommand,
                    )
                    ToolStatusRegion.COLLAPSED -> Text(
                        text = "  ⎿  " + collapsedSummary,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (activity.failed) ZhiColors.red() else scheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(start = GlyphGutter, bottom = 2.dp),
                    )
                    // 展开：**两块井**，与 Miuix 版同构。
                    ToolStatusRegion.EXPANDED -> Column(modifier = Modifier.fillMaxWidth()) {
                        if (activity.previews.isNotEmpty()) {
                            ZhiImageRow(
                                images = activity.previews,
                                onOpen = onImageOpen,
                                modifier = Modifier.padding(start = GlyphGutter),
                            )
                        }
                        val diffText = if (hasDiff) activity.diff else if (isFileDiff) activity.output else ""
                        if (diffText.isNotBlank()) {
                            M3eWell(modifier = Modifier.padding(start = GlyphGutter, top = 6.dp)) {
                                DiffLines(diffText)
                            }
                        }
                        if (activity.output.isNotBlank()) {
                            M3eWell(modifier = Modifier.padding(start = GlyphGutter, top = 6.dp)) {
                                // OutputLines 与 DiffLines 共用同一套「最多渲染 300 行 + 点按显示全部」
                                OutputLines(activity.output)
                            }
                        }
                    }
                    ToolStatusRegion.QUIET -> Unit
                }
            }
        }
    }
}

/** 终端井：工具输出与 diff 的共用外壳。 */
@Composable
private fun M3eWell(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val tokens = com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = tokens.terminalSurface,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Box(modifier = Modifier.padding(WellPadding)) { content() }
    }
}

/** 运行中面板。 */
@Composable
private fun M3eRunningPanel(activity: ToolActivity, nowMs: Long, isCommand: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val tokens = com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens.current
    val live = remember(activity.kind, activity.output) { liveOutputPreview(activity) }
    val label = runningToolLabel(activity, nowMs)

    if (!isCommand) {
        // 非命令类：计时一行 + 井里的输出尾部。它们多数只吐一段文本（读到的片段、
        // 搜索结果），没有「行」结构，所以按字符取尾部。
        Column(modifier = Modifier.padding(start = GlyphGutter, top = 4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (activity.awaitingPermission) scheme.primary else scheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
            )
            if (live.isNotEmpty()) {
                Surface(
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp).fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = tokens.terminalSurface,
                    contentColor = scheme.onSurfaceVariant,
                ) {
                    Text(
                        text = live,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        maxLines = WellMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(WellPadding),
                    )
                }
            }
        }
        return
    }

    Surface(
        modifier = Modifier.padding(start = GlyphGutter, top = 4.dp, bottom = 4.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = tokens.terminalSurface,
        contentColor = scheme.onSurfaceVariant,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(WellPadding)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dotAlpha = if (activity.awaitingPermission) {
                    1f
                } else {
                    val breath = rememberInfiniteTransition(label = "runningDot")
                    val value by breath.animateFloat(
                        initialValue = 1f,
                        targetValue = 0.45f,
                        animationSpec = infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(
                                900,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing,
                            ),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "runningDotAlpha",
                    )
                    value
                }
                // 8dp 的状态点：M3E 不用 squircle，形状档位里最小是 extraSmall，
                // 但 8dp 圆点的圆角已经饱和（≥ 半径），直接用 50% 圆。
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .graphicsLayer { alpha = dotAlpha }
                        .background(
                            color = if (activity.awaitingPermission) scheme.onSurfaceVariant else scheme.primary,
                            shape = androidx.compose.foundation.shape.CircleShape,
                        ),
                )
                Text(
                    text = activity.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
                Box(modifier = Modifier.weight(1f))
                Text(
                    text = if (activity.awaitingPermission) "等待授权…" else label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (activity.awaitingPermission) scheme.primary else scheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
            // 命令行：未展开时截断，这样「跑的是什么」在这块井里也看得见，
            // 不必先去点一下 ⌄。
            if (activity.command.isNotBlank()) {
                Text(
                    text = ToolText.truncateCommand(activity.command),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurface,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
            }
            HorizontalDivider(color = scheme.outlineVariant)
            val body = if (live.isNotEmpty()) {
                live
            } else if (activity.awaitingPermission) {
                "等待授权…"
            } else {
                "等待程序输出…"
            }
            Text(
                text = body,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                maxLines = WellMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()),
            )
        }
    }
}

/** 行首状态字形。 */
@Composable
private fun M3eToolStatusGlyph(activity: ToolActivity) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier = Modifier.width(GlyphGutter), contentAlignment = Alignment.Center) {
        when {
            activity.completed && activity.failed -> Icon(
                painter = ZhiIcons.failed,
                contentDescription = "失败",
                tint = ZhiColors.red(),
                modifier = Modifier.size(GlyphSize),
            )
            activity.completed -> Icon(
                painter = ZhiIcons.done,
                contentDescription = "完成",
                tint = ZhiColors.green(),
                modifier = Modifier.size(GlyphSize),
            )
            activity.awaitingPermission -> Icon(
                painter = ZhiIcons.awaiting,
                contentDescription = "等待授权",
                tint = scheme.primary,
                modifier = Modifier.size(GlyphSize),
            )
            // 运行中：M3E 的不确定态是波形转圈，不是匀速圆环。
            else -> CircularWavyProgressIndicator(
                modifier = Modifier.size(GlyphSize),
                color = scheme.primary,
            )
        }
    }
}

/** 工具行右侧的「更多操作」菜单。 */
@Composable
private fun M3eToolActionMenu(flags: ToolActions.ToolActionFlags, onAction: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val items = remember(flags, onAction) { ToolActions.options(flags) }

    Box {
        Surface(
            onClick = { open = true },
            shape = MaterialTheme.shapes.extraLarge,
            color = Color.Transparent,
            contentColor = scheme.onSurfaceVariant,
        ) {
            Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painter = ZhiIcons.more,
                    contentDescription = "工具操作",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = scheme.surfaceContainerHigh,
        ) {
            items.forEach { label ->
                DropdownMenuItem(
                    text = { Text(text = label, style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        open = false
                        onAction(label)
                    },
                )
            }
        }
    }
}

/** 行内 diff 计数：M3E 里也是纯文字着色，但走 label 档而不是自定字号。 */
@Composable
private fun M3eDiffCount(label: String, color: Color) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

// ---------------------------------------------------------------- 通知条

/**
 * M3E 通知条。
 *
 * Miuix 侧对应 `ZhiNoticeBar`。差异不只是颜色：M3E 的 **inline notice** 语义是
 * 「container 底 + 左侧 4dp 状态条」，而不是整块色底 —— 整块 errorContainer
 * 在深色下会把更长的一屏压得很重。
 */
@Composable
internal fun M3eNoticeBar(
    title: String? = null,
    modifier: Modifier = Modifier,
    tone: M3eNoticeTone = M3eNoticeTone.INFO,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = when (tone) {
        M3eNoticeTone.ERROR -> ZhiColors.red()
        M3eNoticeTone.WARN -> ZhiColors.amber()
        M3eNoticeTone.INFO -> scheme.primary
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainer,
        contentColor = scheme.onSurface,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            // 左侧状态条：4dp 宽，颜色承载语气，底色保持中性。
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .heightIn(min = 40.dp)
                    .background(accent),
            )
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                if (!title.isNullOrEmpty()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = accent,
                    )
                }
                content()
            }
        }
    }
}

internal enum class M3eNoticeTone { INFO, WARN, ERROR }

@Composable
internal fun M3eErrorCard(item: ChatItem) {
    M3eNoticeBar(
        title = item.title.ifEmpty { "错误" },
        tone = M3eNoticeTone.ERROR,
        modifier = Modifier.padding(vertical = CardGap),
    ) {
        // 正文用 Markdown 渲染：错误正文里有 `代码` 与列表，纯文本会把它压平。
        ZhiMarkdown(
            source = item.body,
            bodyFontSize = MaterialTheme.typography.bodyMedium.fontSize,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
internal fun M3eInfoCard(item: ChatItem) {
    M3eNoticeBar(
        title = item.title.ifEmpty { null },
        tone = M3eNoticeTone.INFO,
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        ZhiMarkdown(
            source = item.body,
            bodyFontSize = MaterialTheme.typography.bodySmall.fontSize,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
