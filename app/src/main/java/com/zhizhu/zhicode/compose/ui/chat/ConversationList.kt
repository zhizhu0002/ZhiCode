package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.AgentTask
import com.zhizhu.zhicode.compose.model.ChatBlock
import com.zhizhu.zhicode.compose.model.ChatItem
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.TaskState
import com.zhizhu.zhicode.compose.model.ToolGrouping
import com.zhizhu.zhicode.compose.model.modelWaitIndicator
import com.zhizhu.zhicode.compose.model.TurnLayout
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.LocalImeMotion
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.core.AutoFollowPolicy
import com.zhizhu.zhicode.compose.ui.core.ChatCards
import com.zhizhu.zhicode.compose.ui.core.ImeLazyListAutoScroller
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens
import com.zhizhu.zhicode.compose.ui.core.rememberAutoFollowHandle
import com.zhizhu.zhicode.compose.ui.debug.ZhiFrameTrace
import com.zhizhu.zhicode.compose.ui.rememberFingerTracker
import com.zhizhu.zhicode.compose.ui.skinMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.utils.overScrollVertical

private data class ContentStamp(
    val size: Int,
    val body: Int,
    val thinking: Int,
    val tools: Int,
    val blockCount: Int,
    val blockChars: Int,
    val session: String,
    val status: String?,
    val prepend: Int,
)

private fun requestScrollToBottom(listState: LazyListState) {
    val total = listState.layoutInfo.totalItemsCount
    if (total > 0) listState.requestScrollToItem(total - 1)
}

private fun LazyListState.hasHiddenContent(): Boolean = canScrollForward

/** 双皮肤共享的对话列表外壳（分页、吸底、IME 跟随、前插锚点、Turn 时间线流）。 */
@Composable
internal fun ConversationList(
    state: WorkspaceUiState,
    cards: ChatCards,
    onToggleTool: (String) -> Unit,
    onToggleGroup: (String, String) -> Unit,
    onToggleThinking: (String) -> Unit,
    onToggleBlockThinking: (itemId: String, blockId: String) -> Unit = { itemId, _ -> onToggleThinking(itemId) },
    onMessageActions: (ChatItem) -> Unit,
    onToolAction: (ChatItem, String, String) -> Unit,
    anchoredMenu: @Composable (String, DpOffset?) -> Unit,
    onReviewTurnChanges: (List<ChatItem>) -> Unit = {},
    onLoadOlder: () -> Unit = {},
    onLoadLatest: () -> Unit = {},
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    occupiedBottomPx: Int = 0,
    suppressImeResize: Boolean = false,
    imeOpenGeneration: Int = 0,
    composerFocused: Boolean = false,
    topInset: Dp = 0.dp,
    debugMode: Boolean = false,
    debugTasks: List<AgentTask> = emptyList(),
    showEmptyState: Boolean = true,
) {
    ZhiFrameTrace.countRecompose("ConversationList")
    val listState = rememberLazyListState()
    val onLoadOlderState by rememberUpdatedState(onLoadOlder)
    val onLoadLatestState by rememberUpdatedState(onLoadLatest)
    val currentState by rememberUpdatedState(state)
    val autoFollowState = rememberAutoFollowHandle(listState, forceFollowToken = state.scrollToBottomToken)

    var lastScrollToken by remember { mutableStateOf(state.scrollToBottomToken) }
    LaunchedEffect(state.scrollToBottomToken) {
        if (state.scrollToBottomToken == lastScrollToken) return@LaunchedEffect
        lastScrollToken = state.scrollToBottomToken
        if (currentState.transcriptHasNewer) onLoadLatestState() else requestScrollToBottom(listState)
    }

    var lastSessionId by remember { mutableStateOf(state.activeSessionId) }
    var lastPrepend by remember { mutableStateOf(state.transcriptPrependRevision) }
    var lastAnchoredPrepend by remember { mutableStateOf(state.transcriptPrependRevision) }
    var prependAnchorId by remember { mutableStateOf<String?>(null) }
    var prependAnchorKey by remember { mutableStateOf<Any?>(null) }
    var prependAnchorOffset by remember { mutableStateOf(0) }

    val blockCache = remember { BlockCache() }
    var pendingBottom by remember { mutableStateOf(false) }
    var justRecomposed by remember { mutableStateOf(true) }

    var lastJump by remember { mutableStateOf(state.transcriptJumpRevision) }
    LaunchedEffect(state.transcriptJumpRevision) {
        if (state.transcriptJumpRevision == lastJump) return@LaunchedEffect
        lastJump = state.transcriptJumpRevision
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        withFrameNanos { }
        requestScrollToBottom(listState)
    }

    var loadedAtTop by remember { mutableStateOf(false) }
    var leftTop by remember(listState) { mutableStateOf(false) }
    val loadOlderWithAnchor: () -> Unit = remember(listState) {
        {
            val anchor = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index > 0 }
            val headerCount = if (currentState.transcript.isEmpty()) 0 else 1
            val blockIndex = (anchor?.index ?: -1) - headerCount
            val block = blockCache.previous.getOrNull(blockIndex)
            prependAnchorId = when (block) {
                is TurnLayout.Block.Standalone -> block.id
                is TurnLayout.Block.Turn -> block.ids.firstOrNull()
                null -> null
            }
            prependAnchorKey = anchor?.key
            prependAnchorOffset = anchor?.offset ?: 0
            onLoadOlderState()
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
            .distinctUntilChanged()
            .collect { atTop ->
                if (!AutoFollowPolicy.reachedTop(atTop, leftTop)) {
                    if (!atTop) {
                        loadedAtTop = false
                        leftTop = true
                    }
                    return@collect
                }
                if (loadedAtTop || !currentState.transcriptHasOlder || currentState.transcriptLoadingOlder) {
                    return@collect
                }
                loadedAtTop = true
                loadOlderWithAnchor()
            }
    }

    val imeMotion = LocalImeMotion.current
    val imeShrinkPx = {
        if (suppressImeResize) 0 else (imeMotion.imeBottomPx - occupiedBottomPx).coerceAtLeast(0)
    }
    ImeLazyListAutoScroller(
        listState = listState,
        enabled = composerFocused && !suppressImeResize,
        imeShrinkPx = imeShrinkPx,
    )

    LaunchedEffect(listState) {
        snapshotFlow {
            val s = currentState
            val last = s.transcript.lastOrNull()
            val blockChars = last?.blocks?.sumOf { block ->
                when (block) {
                    is ChatBlock.Thinking -> block.text.length
                    is ChatBlock.Text -> block.text.length
                    is ChatBlock.Tool -> block.activity.output.length + block.activity.diff.length
                }
            } ?: 0
            ContentStamp(
                size = s.transcript.size,
                body = last?.body?.length ?: -1,
                thinking = last?.thinking?.length ?: -1,
                tools = last?.tools?.size ?: -1,
                blockCount = last?.blocks?.size ?: -1,
                blockChars = blockChars,
                session = s.activeSessionId,
                status = s.workingStatus,
                prepend = s.transcriptPrependRevision,
            )
        }.collect { stamp ->
            val switched = stamp.session != lastSessionId
            lastSessionId = stamp.session
            val prepended = !switched && stamp.prepend != lastPrepend
            lastPrepend = stamp.prepend
            if (currentState.transcriptHasNewer) return@collect

            if (switched) pendingBottom = true
            if (pendingBottom) {
                if (listState.layoutInfo.totalItemsCount > 0) requestScrollToBottom(listState)
                return@collect
            }
            if (justRecomposed) {
                justRecomposed = false
                return@collect
            }
            if (autoFollowState.state.value && !prepended) requestScrollToBottom(listState)
        }
    }

    val atBottom by remember { derivedStateOf { !listState.hasHiddenContent() } }
    LaunchedEffect(listState) {
        snapshotFlow { listState.hasHiddenContent() to listState.isScrollInProgress }
            .collect { (hidden, scrolling) ->
                if (!hidden || scrolling) return@collect
                if (!autoFollowState.state.value) return@collect
                if (currentState.transcriptHasNewer) return@collect
                if (currentState.transcriptLoadingOlder) return@collect
                if (listState.layoutInfo.totalItemsCount <= 0) return@collect
                requestScrollToBottom(listState)
            }
    }

    LaunchedEffect(listState, bottomInset) {
        if (!autoFollowState.state.value) return@LaunchedEffect
        repeat(4) {
            withFrameNanos { }
            val total = listState.layoutInfo.totalItemsCount
            if (total <= 0) return@LaunchedEffect
            if (!listState.canScrollForward) return@LaunchedEffect
            listState.scrollToItem(total - 1)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && !listState.canScrollForward
        }
            .distinctUntilChanged()
            .collect { reachedBottom -> if (reachedBottom) pendingBottom = false }
    }

    LaunchedEffect(listState) {
        snapshotFlow { pendingBottom }
            .distinctUntilChanged()
            .collect { pending ->
                if (!pending) return@collect
                delay(PendingBottomTtlMillis)
                if (pendingBottom) pendingBottom = false
            }
    }

    val transcript = state.transcript
    val lastItem = transcript.lastOrNull()
    val transcriptStamp = TranscriptStamp(
        size = transcript.size,
        firstId = transcript.firstOrNull()?.id,
        lastItem = lastItem,
        prepend = state.transcriptPrependRevision,
        jump = state.transcriptJumpRevision,
        session = state.activeSessionId,
        revision = state.transcriptRevision,
    )
    val structureStamp = StructureStamp(
        size = transcript.size,
        firstId = transcript.firstOrNull()?.id,
        lastId = lastItem?.id,
        lastToolCount = lastItem?.tools?.size ?: -1,
        lastBlockCount = lastItem?.blocks?.size ?: -1,
        prepend = state.transcriptPrependRevision,
        jump = state.transcriptJumpRevision,
        session = state.activeSessionId,
        revision = state.transcriptRevision,
    )

    val blocks = remember(structureStamp) {
        val entries = transcript.map { TurnLayout.Entry(it.id, isUser = it.kind == ChatKind.USER) }
        val sessionChanged = state.activeSessionId != blockCache.lastSession
        val prependHappened = state.transcriptPrependRevision != blockCache.lastPrepend
        val next = if (prependHappened && !sessionChanged) {
            val unpinned = TurnLayout.blocks(entries)
            TurnLayout.blocks(entries, TurnLayout.pinForPrepend(blockCache.previous, unpinned))
        } else {
            TurnLayout.blocks(entries)
        }
        blockCache.previous = next
        blockCache.lastPrepend = state.transcriptPrependRevision
        blockCache.lastSession = state.activeSessionId
        next
    }

    LaunchedEffect(state.transcriptPrependRevision) {
        if (state.transcriptPrependRevision == lastAnchoredPrepend) return@LaunchedEffect
        lastAnchoredPrepend = state.transcriptPrependRevision
        val anchorId = prependAnchorId
        val key = prependAnchorKey
        if (anchorId == null && key == null) return@LaunchedEffect
        val desiredOffset = prependAnchorOffset
        val headerCount = if (state.transcript.isEmpty()) 0 else 1
        val blockIndex = anchorId?.let { id ->
            blocks.indexOfFirst { TurnLayout.containsMessage(it, id) }
        }?.takeIf { it >= 0 }
            ?: blocks.indexOfFirst { it.key == key }
        if (blockIndex < 0) return@LaunchedEffect

        val targetIndex = headerCount + blockIndex
        listState.requestScrollToItem(targetIndex, desiredOffset)
        var stableFrames = 0
        repeat(PrependAnchorMaxFrames) {
            if (listState.firstVisibleItemIndex == targetIndex &&
                listState.firstVisibleItemScrollOffset == desiredOffset
            ) {
                if (++stableFrames >= 2) return@LaunchedEffect
            } else {
                stableFrames = 0
                listState.requestScrollToItem(targetIndex, desiredOffset)
            }
            withFrameNanos { }
        }
    }

    val transcriptById = remember(transcriptStamp) { transcript.associateBy { it.id } }
    val seenIds = remember(state.activeSessionId) { seenIdsFor(state.activeSessionId, state.transcript) }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val maxH = (constraints.maxHeight - imeShrinkPx()).coerceAtLeast(0)
                    val placeable = measurable.measure(
                        constraints.copy(
                            minHeight = constraints.minHeight.coerceAtMost(maxH),
                            maxHeight = maxH,
                        ),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(0, 0)
                    }
                },
        ) {
            cards.pullToRefresh(state.transcriptLoadingOlder, loadOlderWithAnchor, topInset) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp)
                        .overScrollVertical()
                        .then(listModifier),
                    contentPadding = PaddingValues(top = topInset, bottom = bottomInset),
                    overscrollEffect = null,
                ) {
                    if (state.transcript.isEmpty() && (showEmptyState || state.transcriptLoading)) {
                        item(key = "empty-or-loading") {
                            if (state.transcriptLoading) cards.loadingState() else cards.emptyState()
                        }
                    }
                    if (state.transcriptHasOlder) {
                        item(key = "older-loader", contentType = "older-loader") {
                            cards.olderLoader(state.transcriptLoadingOlder)
                        }
                    } else if (state.transcript.isNotEmpty()) {
                        item(key = "transcript-start", contentType = "transcript-start") {
                            cards.startHint()
                        }
                    }

                    items(
                        items = blocks,
                        key = { it.key },
                        contentType = { block ->
                            when (block) {
                                is TurnLayout.Block.Standalone -> "message-user"
                                is TurnLayout.Block.Turn -> "message-turn"
                            }
                        },
                    ) { block ->
                        val memberIds = when (block) {
                            is TurnLayout.Block.Standalone -> listOf(block.id)
                            is TurnLayout.Block.Turn -> block.ids
                        }
                        val members = remember(memberIds, transcriptById) {
                            memberIds.mapNotNull { transcriptById[it] }
                        }
                        if (members.isEmpty()) return@items

                        Box(
                            modifier = Modifier
                                .animateItem(placementSpec = skinMotion().enterSpec, fadeOutSpec = null)
                                .then(
                                    if (block is TurnLayout.Block.Turn) {
                                        Modifier.padding(top = 8.dp, bottom = 14.dp)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            when (block) {
                                is TurnLayout.Block.Standalone -> {
                                    val item = members.first()
                                    val finger = rememberFingerTracker()
                                    var fingerOffset by remember { mutableStateOf<DpOffset?>(null) }
                                    AnimatedMember(
                                        animate = remember(item.id) { seenIds.add(item.id) && !item.streaming },
                                    ) {
                                        Box(modifier = Modifier.fillMaxWidth().then(finger.modifier)) {
                                            if (debugMode) MessageDebugStrip(item)
                                            val shown = if (debugMode) item.fullyExpanded() else item
                                            val longPress = {
                                                fingerOffset = finger.offset()
                                                onMessageActions(item)
                                            }
                                            when (shown.kind) {
                                                ChatKind.USER -> cards.userBubble(shown, longPress)
                                                ChatKind.ERROR -> cards.errorCard(shown)
                                                ChatKind.INFO -> cards.infoCard(shown)
                                                ChatKind.ASSISTANT -> cards.assistantCard(
                                                    shown,
                                                    { onToggleThinking(item.id) },
                                                    longPress,
                                                )
                                                ChatKind.TOOL_GROUP -> cards.toolBatch(
                                                    shown,
                                                    onToggleTool,
                                                    { groupKey -> onToggleGroup(item.id, groupKey) },
                                                    { toolId, label -> onToolAction(item, toolId, label) },
                                                )
                                            }
                                            anchoredMenu(item.id, fingerOffset)
                                        }
                                    }
                                }
                                is TurnLayout.Block.Turn -> {
                                    val firstMember = members.first()
                                    val finger = rememberFingerTracker()
                                    var fingerOffset by remember { mutableStateOf<DpOffset?>(null) }
                                    val anyStreaming = members.any { it.streaming }
                                    val shownMembers = if (debugMode) members.map { it.fullyExpanded() } else members
                                    val longPress: (ChatItem) -> Unit = { anchor ->
                                        fingerOffset = finger.offset()
                                        onMessageActions(anchor)
                                    }
                                    AnimatedMember(
                                        animate = remember(firstMember.id) {
                                            seenIds.add(firstMember.id) && !anyStreaming
                                        },
                                    ) {
                                        Box(modifier = Modifier.fillMaxWidth().then(finger.modifier)) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                if (debugMode) {
                                                    shownMembers.forEach { m -> MessageDebugStrip(m) }
                                                }
                                                ClaudeTurnStream(
                                                    members = shownMembers,
                                                    cards = cards,
                                                    onToggleThinking = onToggleBlockThinking,
                                                    onToggleTool = onToggleTool,
                                                    onToggleGroup = onToggleGroup,
                                                    onToolAction = { itemId, toolId, label ->
                                                        val targetItem = members.firstOrNull { it.id == itemId }
                                                            ?: members.first()
                                                        onToolAction(targetItem, toolId, label)
                                                    },
                                                    onLongPressTurn = longPress,
                                                    onReviewChanges = { onReviewTurnChanges(members) },
                                                )
                                            }
                                            members.forEach { member ->
                                                anchoredMenu(member.id, fingerOffset)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (debugMode && debugTasks.isNotEmpty()) {
                        item(key = "debug-tasks", contentType = "debug-task-list") {
                            InlineTaskList(debugTasks)
                        }
                    }
                    if (state.transcriptHasNewer) {
                        item(key = "jump-to-latest", contentType = "jump-to-latest") {
                            cards.jumpToLatest(onLoadLatestState)
                        }
                    } else {
                        state.modelWaitIndicator()?.let { label ->
                            item(key = "awaiting-model", contentType = "awaiting-model") {
                                ClaudeWorkingIndicator(label = label, stopping = state.stopping)
                            }
                        }
                    }
                    item(key = "chat-bottom-spacer", contentType = "chat-spacer") {
                        Box(modifier = Modifier.size(10.dp))
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !atBottom && state.transcript.isNotEmpty(),
            enter = fadeIn(ZhiMotion.fadeInSpec) + scaleIn(ZhiMotion.scaleEnterSpec, initialScale = 0.85f),
            exit = fadeOut(ZhiMotion.fadeOutSpec) + scaleOut(ZhiMotion.scaleExitSpec, targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset { IntOffset(0, -imeShrinkPx()) }
                .padding(end = 18.dp, bottom = bottomInset + 8.dp),
        ) {
            cards.scrollToBottom {
                if (currentState.transcriptHasNewer) {
                    onLoadLatestState()
                } else {
                    autoFollowState.rearm()
                    requestScrollToBottom(listState)
                }
            }
        }
    }
}

@Composable
private fun MessageDebugStrip(item: ChatItem) {
    val tokens = LocalSkinTokens.current
    var showSource by remember(item.id) { mutableStateOf(false) }
    val allTools = item.allTools()
    val running = allTools.count { !it.completed && !it.awaitingPermission }
    val failed = allTools.count { it.failed }
    val awaiting = allTools.count { it.awaitingPermission }

    Column(modifier = Modifier.fillMaxWidth().padding(start = 2.dp, bottom = 1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = item.kind.name,
                style = TextStyle(
                    fontSize = tokens.captionSize,
                    fontWeight = FontWeight.Bold,
                    color = when (item.kind) {
                        ChatKind.ERROR -> ZhiColors.red()
                        ChatKind.INFO -> ZhiColors.amber()
                        else -> tokens.primary
                    },
                ),
            )
            BasicText(
                text = buildString {
                    append("  ")
                    append(item.displayBody().length).append('/').append(item.displayThinking().length)
                    if (item.blocks.isNotEmpty()) append(" b").append(item.blocks.size)
                    if (allTools.isNotEmpty()) {
                        append(" t").append(allTools.size)
                        if (running > 0) append(" ▶").append(running)
                        if (failed > 0) append(" ✗").append(failed)
                        if (awaiting > 0) append(" ⧗").append(awaiting)
                    }
                    if (item.streaming) append(" …")
                    if (item.contextTokens >= 0) append(" ctx").append(item.contextTokens)
                    append("  ").append(item.id)
                },
                style = TextStyle(
                    fontSize = tokens.captionSize,
                    fontFamily = FontFamily.Monospace,
                    color = tokens.onSurfaceVariant,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            val pillShape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clip(pillShape)
                    .background(
                        if (showSource) tokens.primary.copy(alpha = 0.14f) else tokens.containerHigh,
                        pillShape,
                    )
                    .clickable { showSource = !showSource }
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                BasicText(
                    text = if (showSource) "收起源码" else "源码",
                    style = TextStyle(
                        fontSize = tokens.captionSize,
                        color = if (showSource) tokens.primary else tokens.onSurfaceVariant,
                    ),
                )
            }
        }
        if (showSource) {
            val shape = RoundedCornerShape(tokens.innerCorner)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .background(tokens.containerHigh, shape)
                    .border(0.5.dp, tokens.divider, shape)
                    .padding(8.dp),
            ) {
                BasicText(
                    text = item.displayBody(),
                    style = TextStyle(
                        color = tokens.onSurfaceVariant,
                        fontSize = tokens.labelSize,
                        fontFamily = FontFamily.Monospace,
                    ),
                )
            }
        }
    }
}

private fun ChatItem.fullyExpanded(): ChatItem = when (kind) {
    ChatKind.ASSISTANT -> copy(
        thinkingExpandedOverride = true,
        expandedGroups = ToolGrouping
            .group(allTools().map { ToolGrouping.Entry(it.id, it.toolName) })
            .filterIsInstance<ToolGrouping.Segment.Group>()
            .map { it.key }
            .toSet(),
        blocks = blocks.map { block ->
            when (block) {
                is ChatBlock.Thinking -> block.copy(expandedOverride = true)
                is ChatBlock.Tool -> {
                    val t = block.activity
                    if (t.completed && (t.output.isNotBlank() || t.diff.isNotBlank())) {
                        block.copy(activity = t.copy(expanded = true))
                    } else block
                }
                else -> block
            }
        },
    )
    ChatKind.TOOL_GROUP -> copy(
        groupCompleted = true,
        expandedGroups = ToolGrouping
            .group(tools.map { ToolGrouping.Entry(it.id, it.toolName) })
            .filterIsInstance<ToolGrouping.Segment.Group>()
            .map { it.key }
            .toSet(),
        tools = tools.map { tool ->
            if (tool.completed && (tool.output.isNotBlank() || tool.diff.isNotBlank())) {
                tool.copy(expanded = true)
            } else tool
        },
    )
    else -> this
}

@Composable
private fun InlineTaskList(tasks: List<AgentTask>) {
    val tokens = LocalSkinTokens.current
    val done = tasks.count { it.state == TaskState.DONE }
    val shape = RoundedCornerShape(tokens.cardCorner)
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
        BasicText(
            text = "TASK_LIST  $done/${tasks.size}  （调试模式 · 完整清单）",
            style = TextStyle(
                fontSize = tokens.captionSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = tokens.primary,
            ),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .background(tokens.containerHigh, shape)
                .border(0.5.dp, tokens.divider, shape)
                .padding(10.dp),
        ) {
            Column {
                tasks.forEachIndexed { index, task ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp)
                                .height(0.5.dp)
                                .background(tokens.divider),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = when (task.state) {
                                TaskState.DONE -> ZhiIcons.done
                                TaskState.RUNNING -> ZhiIcons.pending
                                TaskState.PENDING -> ZhiIcons.awaiting
                            },
                            contentDescription = task.state.name,
                            colorFilter = ColorFilter.tint(
                                when (task.state) {
                                    TaskState.DONE -> ZhiColors.green()
                                    TaskState.RUNNING -> tokens.primary
                                    TaskState.PENDING -> tokens.onSurfaceVariant
                                },
                            ),
                            modifier = Modifier.size(13.dp),
                        )
                        BasicText(
                            text = task.title,
                            style = TextStyle(
                                color = tokens.onSurface,
                                fontSize = tokens.bodySize,
                                fontWeight = if (task.state == TaskState.RUNNING) FontWeight.Medium else FontWeight.Normal,
                            ),
                            modifier = Modifier.padding(start = 7.dp).weight(1f),
                        )
                        BasicText(
                            text = task.state.name,
                            style = TextStyle(
                                fontSize = tokens.captionSize,
                                fontFamily = FontFamily.Monospace,
                                color = tokens.onSurfaceVariant,
                            ),
                        )
                    }
                    if (task.detail.isNotBlank()) {
                        ZhiMarkdown(
                            source = task.detail,
                            bodyFontSize = tokens.labelSize,
                            modifier = Modifier.padding(start = 20.dp, top = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

private var seenMessageIds = HashSet<String>()
private var seenSeededSession: String? = null

private fun seenIdsFor(
    sessionId: String?,
    transcript: List<ChatItem>,
): MutableSet<String> {
    if (seenSeededSession != sessionId) {
        seenSeededSession = sessionId
        seenMessageIds = HashSet()
        seenMessageIds.addAll(transcript.map { it.id })
    }
    return seenMessageIds
}

private val MemberEnterRise = 8.dp

@Composable
private fun AnimatedMember(
    animate: Boolean,
    content: @Composable () -> Unit,
) {
    if (!animate) {
        content()
        return
    }
    val progress = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = ZhiMotion.fadeInSpec)
        done = true
    }
    val rise = with(LocalDensity.current) { MemberEnterRise.toPx() }
    Box(
        modifier = if (done) Modifier else Modifier.graphicsLayer {
            val v = progress.value
            alpha = v
            translationY = (1f - v) * rise
        },
    ) {
        content()
    }
}

private data class StructureStamp(
    val size: Int,
    val firstId: String?,
    val lastId: String?,
    val lastToolCount: Int,
    val lastBlockCount: Int,
    val prepend: Int,
    val jump: Int,
    val session: String,
    val revision: Int,
)

private data class TranscriptStamp(
    val size: Int,
    val firstId: String?,
    val lastItem: ChatItem?,
    val prepend: Int,
    val jump: Int,
    val session: String,
    val revision: Int,
)

private const val PrependAnchorMaxFrames = 60

private class BlockCache {
    var previous: List<TurnLayout.Block> = emptyList()
    var lastPrepend: Int = Int.MIN_VALUE
    var lastSession: String = ""
}

private const val PendingBottomTtlMillis = 1200L
