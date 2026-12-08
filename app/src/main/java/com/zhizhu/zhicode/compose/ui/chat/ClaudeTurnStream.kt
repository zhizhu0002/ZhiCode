package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import java.util.Locale
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.ChatFontLoader
import com.zhizhu.zhicode.compose.engine.ToolText
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ToolActions
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.ToolGrouping
import com.zhizhu.zhicode.compose.model.ToolKind
import com.zhizhu.zhicode.compose.model.TurnChangesSummary
import com.zhizhu.zhicode.compose.model.TurnLayout
import com.zhizhu.zhicode.compose.model.summarizeTurnChanges
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiImageRow
import com.zhizhu.zhicode.compose.ui.ZhiImageViewer
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.core.ChatCards
import com.zhizhu.zhicode.compose.ui.core.DiffLines
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens
import com.zhizhu.zhicode.compose.ui.core.MaxInitialMarkdownChars
import com.zhizhu.zhicode.compose.ui.core.OutputLines
import com.zhizhu.zhicode.compose.ui.core.ToolStatusRegion
import com.zhizhu.zhicode.compose.ui.core.compactToolSummary
import com.zhizhu.zhicode.compose.ui.core.formatElapsed
import com.zhizhu.zhicode.compose.ui.core.formatTurnMetrics
import com.zhizhu.zhicode.compose.ui.core.hasDetails
import com.zhizhu.zhicode.compose.ui.core.toolOutputSections
import com.zhizhu.zhicode.compose.ui.core.liveOutputPreview
import com.zhizhu.zhicode.compose.ui.core.rememberRunningClock
import com.zhizhu.zhicode.compose.ui.core.runningToolLabel
import com.zhizhu.zhicode.compose.ui.core.toGroupingEntry
import com.zhizhu.zhicode.compose.ui.core.toolStatusRegion

/** Claude Code 风格的有序对话时间流。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ClaudeTurnStream(
    members: List<ChatItem>,
    cards: ChatCards,
    onToggleThinking: (itemId: String, blockId: String) -> Unit,
    onToggleTool: (String) -> Unit,
    onToggleGroup: (hostItemId: String, groupKey: String) -> Unit,
    onToolAction: (itemId: String, toolId: String, label: String) -> Unit,
    onLongPressTurn: (ChatItem) -> Unit,
    onReviewChanges: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val nodes = remember(members) { TurnLayout.timeline(members) }
    val anyStreaming = remember(members) { members.any { it.streaming } }
    val turnChanges = remember(members, anyStreaming) {
        if (anyStreaming) null else summarizeTurnChanges(members)
    }
    val anyToolRunning = remember(members) {
        members.any { m -> m.allTools().any { !it.completed } }
    }
    val runningClock = rememberRunningClock(anyToolRunning)
    var viewingImage by remember { mutableStateOf<ChatImage?>(null) }

    val primaryAnchor = remember(members) {
        members.lastOrNull { it.kind == ChatKind.ASSISTANT && it.displayBody().isNotBlank() }
            ?: members.firstOrNull { it.kind == ChatKind.ASSISTANT }
            ?: members.firstOrNull()
    }
    val longPressModifier = if (primaryAnchor != null) {
        Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {},
            onLongClick = { onLongPressTurn(primaryAnchor) },
        )
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(longPressModifier)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        nodes.forEach { node ->
            key(node.key) {
                when (node) {
                    is TurnLayout.TimelineNode.Thinking -> {
                        ClaudeThinkingRow(
                            block = node.block,
                            onToggle = { onToggleThinking(node.itemId, node.block.id) },
                        )
                    }
                    is TurnLayout.TimelineNode.Text -> {
                        ClaudeTextBlock(block = node.block)
                    }
                    is TurnLayout.TimelineNode.SingleTool -> {
                        ClaudeToolRow(
                            activity = node.block.activity,
                            nowMs = runningClock,
                            cards = cards,
                            onToggle = { onToggleTool(node.block.activity.id) },
                            onToolAction = { label ->
                                onToolAction(node.itemId, node.block.activity.id, label)
                            },
                            onImageOpen = { viewingImage = it },
                        )
                    }
                    is TurnLayout.TimelineNode.ToolGroup -> {
                        val expanded = members.any { node.group.key in it.expandedGroups }
                        ClaudeToolGroupRow(
                            group = node.group,
                            memberPairs = node.tools,
                            expanded = expanded,
                            nowMs = runningClock,
                            cards = cards,
                            onToggleGroup = { onToggleGroup(node.itemId, node.group.key) },
                            onToggleTool = onToggleTool,
                            onToolAction = { itemId, toolId, label ->
                                onToolAction(itemId, toolId, label)
                            },
                            onImageOpen = { viewingImage = it },
                        )
                    }
                    is TurnLayout.TimelineNode.Notice -> {
                        when (node.item.kind) {
                            ChatKind.ERROR -> cards.errorCard(node.item)
                            ChatKind.INFO -> cards.infoCard(node.item)
                            else -> Unit
                        }
                    }
                }
            }
        }

        if (!anyStreaming) {
            ClaudeTurnFooter(members = members)
            turnChanges?.let { summary ->
                TurnChangesCard(summary = summary, onClick = onReviewChanges)
            }
        }
    }

    ZhiImageViewer(image = viewingImage, onDismiss = { viewingImage = null })
}

private fun formatThinkingElapsed(ms: Long): String =
    if (ms < 60_000L) String.format(Locale.US, "%.1fs", maxOf(0L, ms) / 1000.0)
    else formatElapsed(ms)

@Composable
private fun ClaudeThinkingRow(
    block: ChatBlock.Thinking,
    onToggle: () -> Unit,
) {
    val tokens = LocalSkinTokens.current
    val nowMs = rememberRunningClock(block.streaming && block.startedAtMs > 0L, periodMs = 100L)
    val shownElapsedMs = when {
        block.streaming && block.startedAtMs > 0L && nowMs > 0L -> maxOf(0L, nowMs - block.startedAtMs)
        block.elapsedMs >= 0L -> block.elapsedMs
        else -> -1L
    }
    val preview = remember(block.text) {
        block.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }
    val headerLabel = remember(block.redacted, block.streaming, shownElapsedMs) {
        buildString {
            when {
                block.redacted -> append("加密思考")
                block.streaming -> append("思考中")
                shownElapsedMs >= 0L -> append("已思考")
                else -> append("思考过程")
            }
            if (shownElapsedMs >= 0L) {
                append(" · ").append(formatThinkingElapsed(shownElapsedMs))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.innerCorner))
            .clickable(enabled = !block.redacted || block.text.isNotEmpty(), onClick = onToggle)
            .padding(vertical = 2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (block.streaming) {
                PulseDot(color = tokens.primary)
            } else {
                Image(
                    painter = if (block.expanded) ZhiIcons.collapse else ZhiIcons.expand,
                    contentDescription = if (block.expanded) "折叠思考过程" else "展开思考过程",
                    colorFilter = ColorFilter.tint(
                        if (block.expanded) tokens.primary else tokens.onSurfaceVariant,
                    ),
                    modifier = Modifier.size(14.dp),
                )
            }
            BasicText(
                text = headerLabel,
                style = TextStyle(
                    color = if (block.streaming || block.expanded) tokens.primary else tokens.onSurfaceVariant,
                    fontSize = tokens.labelSize,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.padding(start = 6.dp),
            )
            if (!block.expanded && preview.isNotEmpty() && !block.redacted) {
                BasicText(
                    text = "  $preview",
                    style = TextStyle(
                        color = tokens.onSurfaceVariant.copy(alpha = 0.72f),
                        fontSize = tokens.captionSize,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        AnimatedVisibility(
            visible = block.expanded,
            enter = expandVertically(animationSpec = ZhiMotion.sizeSpec, expandFrom = Alignment.Top) +
                fadeIn(ZhiMotion.fadeInSpec),
            exit = shrinkVertically(animationSpec = ZhiMotion.sizeSpec, shrinkTowards = Alignment.Top) +
                fadeOut(ZhiMotion.fadeOutSpec),
            label = "claude-thinking-body",
        ) {
            if (block.text.isEmpty()) return@AnimatedVisibility
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(start = 6.dp, top = 4.dp, bottom = 2.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(
                            tokens.primary.copy(alpha = if (block.streaming) 0.48f else 0.28f),
                            RoundedCornerShape(1.dp),
                        ),
                )
                BasicText(
                    text = block.text,
                    style = TextStyle(
                        color = tokens.onSurfaceVariant,
                        fontSize = tokens.labelSize,
                        lineHeight = tokens.labelSize * 1.45f,
                    ),
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun ClaudeTextBlock(block: ChatBlock.Text) {
    val tokens = LocalSkinTokens.current
    val chatSettings = LocalThemeSettings.current
    val chatFontScale = chatSettings.chatFontScale
    val chatFontFamily = ChatFontLoader.rememberChatFontFamily(chatSettings)
    var showFullBody by remember(block.id) { mutableStateOf(false) }
    val bodyTooLong = block.text.length > MaxInitialMarkdownChars
    val shownText = if (bodyTooLong && !showFullBody) {
        block.text.take(MaxInitialMarkdownChars)
    } else {
        block.text
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        ZhiMarkdown(
            source = shownText,
            bodyFontSize = tokens.bodySize * chatFontScale,
            bodyFontFamily = chatFontFamily,
            streaming = block.streaming && !bodyTooLong,
        )
        if (bodyTooLong && !showFullBody) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showFullBody = true }
                    .padding(top = 6.dp),
            ) {
                BasicText(
                    text = "正文较长，已显示前 ${MaxInitialMarkdownChars / 1000} KB · 点按展开全部",
                    style = TextStyle(
                        color = tokens.primary,
                        fontSize = tokens.labelSize,
                    ),
                )
            }
        }
        if (block.streaming) {
            val cursor = rememberInfiniteTransition(label = "claude-stream-cursor")
            val cursorAlpha by cursor.animateFloat(
                initialValue = 1f,
                targetValue = 0.18f,
                animationSpec = infiniteRepeatable(
                    animation = ZhiMotion.pulseSpec,
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "claude-stream-cursor-alpha",
            )
            BasicText(
                text = "▍",
                style = TextStyle(
                    color = tokens.primary,
                    fontSize = tokens.bodySize,
                ),
                modifier = Modifier
                    .padding(top = 1.dp)
                    .graphicsLayer { alpha = cursorAlpha },
            )
        }
    }
}

@Composable
private fun ClaudeToolRow(
    activity: ToolActivity,
    nowMs: Long,
    cards: ChatCards,
    onToggle: () -> Unit,
    onToolAction: (String) -> Unit,
    onImageOpen: (ChatImage) -> Unit,
) {
    val tokens = LocalSkinTokens.current
    val isCommand = activity.kind == ToolKind.COMMAND
    val sections = remember(activity) { toolOutputSections(activity) }
    val commandLine = if (activity.expanded && activity.command.isNotBlank()) activity.command else activity.summary
    val collapsedSummary = remember(
        activity.kind,
        activity.output,
        activity.additions,
        activity.deletions,
        activity.failed,
        activity.exitCode,
        activity.previews.size,
    ) {
        compactToolSummary(activity)
    }
    val menuFlags = ToolActions.flags(
        kind = activity.kind,
        command = activity.command.ifBlank { activity.summary },
        output = sections.output,
        diff = sections.diff,
        completed = activity.completed,
        expanded = activity.expanded,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.innerCorner))
            .clickable(enabled = activity.completed && activity.hasDetails, onClick = onToggle)
            .padding(vertical = 2.dp)
            .clipToBounds()
            .then(
                if (activity.completed && activity.subagent?.running != true) Modifier.animateContentSize(animationSpec = ZhiMotion.sizeSpec)
                else Modifier,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolDot(activity = activity.subagent?.let { activity.copy(completed = !it.running, failed = it.status == "failed") } ?: activity)
            Spacer(modifier = Modifier.width(8.dp))
            BasicText(
                text = activity.displayName,
                style = TextStyle(
                    color = tokens.onSurface,
                    fontSize = tokens.bodySize,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!isCommand && activity.summary.isNotEmpty()) {
                BasicText(
                    text = "  ${activity.summary}",
                    style = TextStyle(
                        color = tokens.onSurfaceVariant,
                        fontSize = tokens.labelSize,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            if (activity.additions > 0) {
                DiffStatChip(text = "+${activity.additions}", color = ZhiColors.green())
            }
            if (activity.deletions > 0) {
                DiffStatChip(text = "-${activity.deletions}", color = ZhiColors.red())
            }
            if (activity.completed && activity.elapsedMs > 0L) {
                BasicText(
                    text = formatElapsed(activity.elapsedMs),
                    style = TextStyle(
                        color = tokens.onSurfaceVariant.copy(alpha = 0.72f),
                        fontSize = tokens.captionSize,
                        fontFamily = FontFamily.Monospace,
                    ),
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            cards.toolActionMenu(menuFlags, onToolAction)
        }

        if (isCommand && commandLine.isNotEmpty()) {
            BasicText(
                text = "$ $commandLine",
                style = TextStyle(
                    color = if (activity.expanded) tokens.onSurface else tokens.onSurfaceVariant,
                    fontSize = tokens.labelSize,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = if (activity.expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 15.dp, end = 4.dp, bottom = 2.dp),
            )
        }

        activity.subagent?.let { child ->
            Column(modifier = Modifier.padding(start = 15.dp, top = 4.dp, bottom = 4.dp)) {
                BasicText(
                    text = "子 Agent · ${child.agent} · ${child.statusLabel} · ${formatElapsed(child.elapsedMs)}",
                    style = TextStyle(color = if (child.status == "failed") ZhiColors.red() else tokens.primary,
                        fontSize = tokens.labelSize, fontWeight = FontWeight.SemiBold),
                )
                if (child.model.isNotBlank()) BasicText(text = child.model,
                    style = TextStyle(color = tokens.onSurfaceVariant, fontSize = tokens.captionSize), maxLines = 2)
                if (child.task.isNotBlank()) BasicText(text = child.task,
                    style = TextStyle(color = tokens.onSurfaceVariant, fontSize = tokens.labelSize),
                    maxLines = if (activity.expanded) 8 else 2, overflow = TextOverflow.Ellipsis)
                val detail = if (activity.expanded) listOf(child.progress, child.output).filter { it.isNotBlank() }.joinToString("\n\n")
                    else child.progress.lineSequence().filter { it.isNotBlank() }.lastOrNull().orEmpty()
                if (detail.isNotBlank()) TerminalWell(modifier = Modifier.padding(top = 4.dp)) {
                    BasicText(text = detail, style = TextStyle(color = tokens.onSurfaceVariant,
                        fontSize = tokens.captionSize, fontFamily = FontFamily.Monospace),
                        maxLines = if (activity.expanded) 80 else 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        AnimatedContent(
            targetState = toolStatusRegion(activity),
            transitionSpec = {
                (expandVertically(animationSpec = ZhiMotion.sizeSpec, expandFrom = Alignment.Top) togetherWith
                    shrinkVertically(animationSpec = ZhiMotion.sizeSpec, shrinkTowards = Alignment.Top)
                    ).using(ZhiMotion.sizeTransform)
            },
            label = "claude-tool-status",
        ) { region ->
            when (region) {
                ToolStatusRegion.RUNNING -> {
                    val live = remember(activity.kind, activity.output) { liveOutputPreview(activity) }
                    val statusLabel = runningToolLabel(activity, nowMs)
                    Column(modifier = Modifier.padding(start = 15.dp, end = 2.dp, top = 2.dp)) {
                        BasicText(
                            text = "⎿  $statusLabel",
                            style = TextStyle(
                                color = if (activity.awaitingPermission) ZhiColors.amber() else tokens.primary,
                                fontSize = tokens.labelSize,
                                fontFamily = FontFamily.Monospace,
                            ),
                        )
                        if (live.isNotEmpty()) {
                            TerminalWell(modifier = Modifier.padding(top = 4.dp)) {
                                BasicText(
                                    text = live,
                                    style = TextStyle(
                                        color = tokens.onSurfaceVariant,
                                        fontSize = tokens.captionSize,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = tokens.captionSize * 1.4f,
                                    ),
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                ToolStatusRegion.COLLAPSED -> {
                    BasicText(
                        text = "⎿  $collapsedSummary",
                        style = TextStyle(
                            color = if (activity.failed) ZhiColors.red() else tokens.onSurfaceVariant,
                            fontSize = tokens.labelSize,
                            fontFamily = FontFamily.Monospace,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 15.dp, end = 4.dp, bottom = 2.dp),
                    )
                }
                ToolStatusRegion.EXPANDED -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 15.dp, end = 2.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (activity.previews.isNotEmpty()) {
                            ZhiImageRow(
                                images = activity.previews,
                                onOpen = onImageOpen,
                            )
                        }
                        if (sections.diff.isNotBlank()) {
                            TerminalWell(verticalPadding = 4.dp, horizontalPadding = 0.dp) {
                                DiffLines(sections.diff)
                            }
                        }
                        if (sections.output.isNotBlank()) {
                            TerminalWell {
                                OutputLines(sections.output)
                            }
                        }
                    }
                }
                ToolStatusRegion.QUIET -> Unit
            }
        }
    }
}

@Composable
private fun ClaudeToolGroupRow(
    group: ToolGrouping.Segment.Group,
    memberPairs: List<Pair<String, ChatBlock.Tool>>,
    expanded: Boolean,
    nowMs: Long,
    cards: ChatCards,
    onToggleGroup: () -> Unit,
    onToggleTool: (String) -> Unit,
    onToolAction: (itemId: String, toolId: String, label: String) -> Unit,
    onImageOpen: (ChatImage) -> Unit,
) {
    val tokens = LocalSkinTokens.current
    val done = ToolGrouping.isDone(group)
    val failed = ToolGrouping.hasFailure(group)
    val title = ToolGrouping.label(group, batchDone = done)
    val subtitle = ToolGrouping.subtitle(group, expanded = expanded, batchDone = done)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.innerCorner))
                .clickable(onClick = onToggleGroup)
                .padding(horizontal = 2.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!done) {
                PulseDot(color = tokens.primary)
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(
                            color = if (failed) ZhiColors.red() else ZhiColors.green(),
                            shape = CircleShape,
                        ),
                )
            }
            BasicText(
                text = title,
                style = TextStyle(
                    color = tokens.onSurface,
                    fontSize = tokens.bodySize,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            Image(
                painter = if (expanded) ZhiIcons.collapse else ZhiIcons.expand,
                contentDescription = if (expanded) "收起工具组" else "展开工具组",
                colorFilter = ColorFilter.tint(tokens.onSurfaceVariant),
                modifier = Modifier.size(16.dp),
            )
        }

        if (subtitle.isNotBlank() && !expanded) {
            BasicText(
                text = "⎿  $subtitle",
                style = TextStyle(
                    color = if (failed) ZhiColors.red() else tokens.onSurfaceVariant,
                    fontSize = tokens.labelSize,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 15.dp, bottom = 2.dp),
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = ZhiMotion.sizeSpec, expandFrom = Alignment.Top),
            exit = shrinkVertically(animationSpec = ZhiMotion.sizeSpec, shrinkTowards = Alignment.Top),
        ) {
            val lineColor = tokens.divider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 5.dp, top = 2.dp)
                    .drawBehind {
                        val radius = 1.dp.toPx()
                        drawRoundRect(
                            color = lineColor,
                            topLeft = Offset.Zero,
                            size = Size(1.5.dp.toPx(), size.height),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    }
                    .padding(start = 11.5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                memberPairs.forEach { (itemId, toolBlock) ->
                    key(toolBlock.activity.id) {
                        ClaudeToolRow(
                            activity = toolBlock.activity,
                            nowMs = nowMs,
                            cards = cards,
                            onToggle = { onToggleTool(toolBlock.activity.id) },
                            onToolAction = { label ->
                                onToolAction(itemId, toolBlock.activity.id, label)
                            },
                            onImageOpen = onImageOpen,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClaudeTurnFooter(members: List<ChatItem>) {
    val tokens = LocalSkinTokens.current
    val metrics = remember(members) {
        members.lastOrNull { it.elapsedMs >= 0L || it.turnInputTokens > 0L || it.turnOutputTokens > 0L }
            ?.let(::formatTurnMetrics).orEmpty()
    }
    val editedFiles = remember(members) {
        members.flatMap { it.editedFiles }.distinct()
    }
    if (metrics.isEmpty() && editedFiles.isEmpty()) return

    val text = buildString {
        append(metrics)
        if (editedFiles.isNotEmpty()) {
            if (isNotEmpty()) append(" · ")
            append("已修改 ").append(editedFiles.joinToString(", "))
        }
    }
    BasicText(
        text = text,
        style = TextStyle(
            color = tokens.onSurfaceVariant.copy(alpha = 0.72f),
            fontSize = tokens.captionSize,
            fontFamily = FontFamily.Monospace,
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp, start = 2.dp),
    )
}

@Composable
private fun TurnChangesCard(
    summary: TurnChangesSummary,
    onClick: () -> Unit,
) {
    val tokens = LocalSkinTokens.current
    val cardShape = RoundedCornerShape(tokens.innerCorner)
    val buttonShape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .clip(cardShape)
            .background(tokens.containerHigh, cardShape)
            .border(0.5.dp, tokens.divider, cardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "已修改 ${summary.fileCount} 个文件",
                style = TextStyle(
                    color = tokens.onSurface,
                    fontSize = tokens.labelSize,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (summary.totalAdditions > 0 || summary.totalDeletions > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                if (summary.totalAdditions > 0) {
                    BasicText(
                        text = "+${summary.totalAdditions}",
                        style = TextStyle(
                            color = ZhiColors.green(),
                            fontSize = tokens.labelSize,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    if (summary.totalDeletions > 0) Spacer(modifier = Modifier.width(6.dp))
                }
                if (summary.totalDeletions > 0) {
                    BasicText(
                        text = "-${summary.totalDeletions}",
                        style = TextStyle(
                            color = ZhiColors.red(),
                            fontSize = tokens.labelSize,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .background(tokens.containerHighest, buttonShape)
                .border(0.5.dp, tokens.divider, buttonShape)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Image(
                painter = ZhiIcons.changes,
                contentDescription = null,
                colorFilter = ColorFilter.tint(tokens.onSurface),
                modifier = Modifier.size(14.dp),
            )
            BasicText(
                text = "查看 Diff",
                style = TextStyle(
                    color = tokens.onSurface,
                    fontSize = tokens.captionSize,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TerminalWell(
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 8.dp,
    verticalPadding: androidx.compose.ui.unit.Dp = 6.dp,
    content: @Composable () -> Unit,
) {
    val tokens = LocalSkinTokens.current
    val shape = RoundedCornerShape(tokens.innerCorner)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.terminalSurface, shape)
            .border(0.5.dp, tokens.divider, shape)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
    ) {
        content()
    }
}

@Composable
private fun ToolDot(activity: ToolActivity) {
    val tokens = LocalSkinTokens.current
    when {
        !activity.completed -> PulseDot(
            color = if (activity.awaitingPermission) ZhiColors.amber() else tokens.primary,
        )
        activity.failed -> Box(
            modifier = Modifier
                .size(7.dp)
                .background(ZhiColors.red(), CircleShape),
        )
        else -> Box(
            modifier = Modifier
                .size(7.dp)
                .background(ZhiColors.green(), CircleShape),
        )
    }
}

@Composable
private fun PulseDot(color: Color) {
    val pulse = rememberInfiniteTransition(label = "claude-pulse-dot")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = ZhiMotion.pulseSpec,
            repeatMode = RepeatMode.Reverse,
        ),
        label = "claude-pulse-dot-alpha",
    )
    Box(
        modifier = Modifier
            .size(7.dp)
            .graphicsLayer { this.alpha = alpha }
            .background(color = color, shape = CircleShape),
    )
}

@Composable
private fun DiffStatChip(text: String, color: Color) {
    val tokens = LocalSkinTokens.current
    BasicText(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = tokens.captionSize,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        ),
        modifier = Modifier.padding(end = 6.dp),
    )
}

@Composable
internal fun ClaudeWorkingIndicator(label: String, stopping: Boolean) {
    val tokens = LocalSkinTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PulseDot(color = if (stopping) ZhiColors.amber() else tokens.primary)
        BasicText(
            text = label,
            style = TextStyle(
                color = tokens.onSurfaceVariant,
                fontSize = tokens.labelSize,
            ),
        )
    }
}
