package com.zhizhu.zhicode.compose.ui.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhizhu.zhicode.compose.data.Clipboard
import com.zhizhu.zhicode.compose.model.WorkspaceTab
import com.zhizhu.zhicode.compose.model.ChatKind
import com.zhizhu.zhicode.compose.model.ToolActivity
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens
import com.zhizhu.zhicode.compose.ui.core.SkinTokens
import androidx.compose.foundation.layout.Box as FBox

/**
 * 调试浮层（开发者工具）。
 *
 * ### 为什么这里**不做**两套 skin
 *
 * 它和消息卡、输入器不一样：后者是产品界面，必须贴合当前主题的组件词汇；
 * 而这个浮层是**仪表**，它要回答「现在哪些状态是真的」，只需要
 * 「等宽、密集、对齐、可读」。把它按 skin 复制两份的代价是
 * 610 × 2 行，收益是零 —— 没人会因为它更像 M3E 而更容易找到 bug。
 *
 * 所以它放在 `ui/debug/`（与 `ZhiFrameTrace` 同级），取色与字号从
 * [LocalSkinTokens] 读，文本用 [BasicText]，容器用
 * `Modifier.background + RoundedCornerShape`。结果是：
 *
 * - **两套皮肤共用一份**，色/字阶跟着当前主题走（深色下不会变白底）；
 * - 不再有 `skin/miuix/overlays/DebugHud.kt` 这个跨 skin 依赖
 *   （M3E 的 `WorkspacePage` 以前必须 import 它）。
 *
 * 这条判断标准写在这里是为了以后不再反复：**如果一份 UI 在两种主题下的
 * 「正确答案」是同一份，就不该拆；如果正确答案不同，才拆。**
 */

/** 浮层里的一档固定字号。仪表不需要字阶 —— 它需要稳定。 */
private val HudLabelSize = 11.sp

private fun TextStyle.hud(size: androidx.compose.ui.unit.TextUnit = HudLabelSize): TextStyle =
    copy(fontSize = size)

private val HudMono = TextStyle(fontSize = HudLabelSize, fontFamily = FontFamily.Monospace)

/** 窄按钮的内边距。 */
private val ActionPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)

/** 收起态药丸的内边距。 */
private val PillPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)

// ================================================================ 入口

@Composable
fun ZhiDebugHud(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    glass: Glass,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val maxWidth = (configuration.screenWidthDp.dp * 0.86f).coerceAtMost(360.dp)

    Box(modifier = modifier.fillMaxSize()) {
        if (state.debugOverlayExpanded) {
            ExpandedHud(
                state = state,
                viewModel = viewModel,
                glass = glass,
                width = maxWidth,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = topInset, end = 8.dp),
            )
        } else {
            CollapsedPill(
                state = state,
                onExpand = { viewModel.setDebugOverlayExpanded(true) },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = topInset, end = 8.dp),
            )
        }
    }
}

// ================================================================ 外壳

/** 收起态：一个窄药丸，只显示最要紧的几个计数。 */
@Composable
private fun CollapsedPill(
    state: WorkspaceUiState,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSkinTokens.current
    val runningTools = state.toolsRunning()
    val label = buildString {
        append("调试")
        append(" · ").append(state.tab.label)
        append(" · 消息 ").append(state.transcript.size)
        if (state.composerText.isNotEmpty()) append(" · 输入 ").append(state.composerText.length)
        if (runningTools > 0) append(" · 运行 ").append(runningTools)
        if (state.composerBusy) append(" · 忙碌")
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(tokens.innerCorner))
            .background(tokens.containerHigh)
            .clickable(onClick = onExpand)
            .padding(PillPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Image(
            painter = ZhiIcons.info,
            contentDescription = null,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tokens.primary),
            modifier = Modifier.size(14.dp),
        )
        HudText(
            text = label,
            style = TextStyle(
                fontSize = tokens.captionSize,
                fontWeight = FontWeight.Medium,
                color = tokens.onSurface,
            ),
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** 展开态：可滚动的仪表盘面板。 */
@Composable
private fun ExpandedHud(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    glass: Glass,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSkinTokens.current
    val shape = RoundedCornerShape(tokens.floatingCorner)
    val panel = tokens.containerHigh

    Column(
        modifier = modifier
            .width(width)
            .heightIn(max = 520.dp)
            .clip(shape)
            .background(glass.surfaceColor(panel))
            .then(if (glass.supported) glass.blur(Modifier, shape, radius = 24f) else Modifier),
    ) {
        // ---- 标题条：收起 / 关掉 / 打开完整调试页 ----
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.Image(
                painter = ZhiIcons.info,
                contentDescription = null,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tokens.primary),
                modifier = Modifier.size(15.dp),
            )
            HudText(
                text = "调试仪表盘",
                style = TextStyle(
                    fontSize = tokens.bodySize,
                    fontWeight = FontWeight.Medium,
                    color = tokens.onSurface,
                ),
                modifier = Modifier.padding(start = 6.dp),
            )
            Spacer(modifier = Modifier.weight(1f))
            HudIconAction(ZhiIcons.expand, "打开完整 UI 调试页", viewModel::openUiDebug)
            HudIconAction(ZhiIcons.close, "关闭调试浮层", { viewModel.setDebugOverlayEnabled(false) })
            HudIconAction(ZhiIcons.collapse, "收起为药丸", { viewModel.setDebugOverlayExpanded(false) })
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            item { LiveStatusBlock(state) }
            item { ComposerBlock(state) }
            item { MarkdownPreviewBlock(state) }
            item { ToolsBlock(state) }
            item { TranscriptBlock(state) }
            item { EnvironmentBlock(state) }
            item { QuickActionsBlock(state, viewModel) }
        }
    }
}

// ================================================================ 基元

/**
 * 仪表里唯一的文本基元。
 *
 * 用 [BasicText] 而不是任一皮肤提供的 `Text`：它只做排版、不读主题，
 * 于是这个文件在 `ui/debug/` 里零皮肤依赖。字体默认走平台，
 * 需要等宽的地方显式传 [FontFamily.Monospace]。
 */
@Composable
private fun HudText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = text,
        style = style,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 浮层内的窄图标动作。 */
@Composable
private fun HudIconAction(
    painter: androidx.compose.ui.graphics.painter.Painter,
    description: String,
    onClick: () -> Unit,
) {
    val tokens = LocalSkinTokens.current
    FBox(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(tokens.innerCorner))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            painter = painter,
            contentDescription = description,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tokens.onSurfaceVariant),
            modifier = Modifier.size(14.dp),
        )
    }
}

/** 浮层内的小节标题。 */
@Composable
private fun HudLabel(text: String) {
    val tokens = LocalSkinTokens.current
    HudText(
        text = text,
        style = TextStyle(
            fontSize = tokens.captionSize,
            fontWeight = FontWeight.SemiBold,
            color = tokens.primary,
        ),
        modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp),
    )
}

/** 浮层内的一行「名 → 值」。 */
@Composable
private fun HudRow(name: String, value: String, valueColor: Color = Color.Unspecified) {
    val tokens = LocalSkinTokens.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        HudText(
            text = name,
            style = TextStyle(fontSize = tokens.captionSize, color = tokens.onSurfaceVariant),
            maxLines = 1,
            modifier = Modifier.width(74.dp),
        )
        HudText(
            text = value,
            style = HudMono.copy(
                color = if (valueColor == Color.Unspecified) tokens.onSurface else valueColor,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

/** 浮层内的窄按钮（比常规按钮更省横向空间）。 */
@Composable
private fun CompactAction(label: String, onClick: () -> Unit) {
    val tokens = LocalSkinTokens.current
    HudText(
        text = label,
        style = TextStyle(
            fontSize = tokens.captionSize,
            fontWeight = FontWeight.Medium,
            color = tokens.onSurface,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(tokens.innerCorner))
            .background(tokens.containerHighest)
            .clickable(onClick = onClick)
            .padding(ActionPadding),
    )
}

/** 区块里的一块内嵌容器（预览、输出井）。 */
@Composable
private fun HudInset(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val tokens = LocalSkinTokens.current
    FBox(
        modifier = modifier
            .clip(RoundedCornerShape(tokens.innerCorner))
            .background(tokens.containerHighest)
            .padding(10.dp),
    ) { content() }
}

// ================================================================ 各区块

/** 区块 1：实时状态。 */
@Composable
private fun LiveStatusBlock(state: WorkspaceUiState) {
    val tokens = LocalSkinTokens.current
    HudLabel("状态")
    HudRow("面板", state.tab.label)
    HudRow("会话", state.activeSessionId.ifBlank { "（未开始）" })
    HudRow("消息", "${state.transcript.size} 条 · 工具组 ${state.transcript.count { it.kind == ChatKind.TOOL_GROUP }}")
    HudRow("工作", state.workingStatus ?: "空闲")
    HudRow(
        name = "工具",
        value = "运行 ${state.toolsRunning()} · 完成 ${state.toolsCompleted()} · 失败 ${state.toolsFailed()} · 待授权 ${state.toolsAwaiting()}",
        valueColor = if (state.toolsFailed() > 0) ZhiColors.red() else tokens.onSurface,
    )
    HudRow("Agent", "${state.tasks.size} 任务 · 清单${if (state.taskListOpen) "开" else "关"}")
    HudRow("浮层", state.openOverlays().ifEmpty { listOf("无") }.joinToString("/"))
}

/** 区块 2：输入器 —— 「我打的字到哪去了」。 */
@Composable
private fun ComposerBlock(state: WorkspaceUiState) {
    val tokens = LocalSkinTokens.current
    HudLabel("输入器")
    HudRow("文本", "${state.composerText.length} 字 · ${state.composerText.lineCount()} 行")
    HudRow(
        name = "状态",
        value = if (state.composerBusy) "任务运行中（发送=预输入排队 ${state.pendingInputs.size} 条）" else "空闲（发送=立即执行）",
        valueColor = if (state.composerBusy) tokens.primary else tokens.onSurface,
    )
    HudRow("附件", if (state.attachments.isEmpty()) "无" else state.attachments.joinToString("/") { it.label })
    HudRow(
        name = "斜杠",
        value = state.slashQuery?.let { "「$it」→ ${state.slashMatches.size} 项" } ?: "未触发",
        valueColor = if (state.slashQuery != null) tokens.primary else tokens.onSurface,
    )
    HudRow("发送目标", "${state.profileName} · ${state.modelLabel}")
    if (state.pendingInputs.isNotEmpty()) {
        HudRow("预输入队列", state.pendingInputs.joinToString(" | ") { it.text.take(18) })
    }
}

/** 区块 3：**Markdown 实时预览** —— 输入的东西用对话流的渲染器画一遍。 */
@Composable
private fun MarkdownPreviewBlock(state: WorkspaceUiState) {
    val tokens = LocalSkinTokens.current
    val source = state.composerText
    HudLabel("Markdown 实时预览（对话流渲染器）")
    HudInset(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (source.isBlank()) {
            HudText(
                text = "输入框为空。在输入框里写 Markdown（# 标题、- 列表、**粗体**、`代码`、表格…），" +
                    "这里会立刻显示它在对话流里的样子。",
                style = TextStyle(fontSize = tokens.captionSize, color = tokens.onSurfaceVariant),
            )
        } else {
            // 用的就是对话流的渲染器：所以这里的排版问题就是消息里会有的问题。
            ZhiMarkdown(source = source, bodyFontSize = tokens.captionSize)
        }
    }
}

/** 区块 4：工具调用 —— 每个工具的完整状态机。 */
@Composable
private fun ToolsBlock(state: WorkspaceUiState) {
    val tokens = LocalSkinTokens.current
    val tools = state.allTools()
    HudLabel("工具调用（${tools.size}）")
    if (tools.isEmpty()) {
        HudText(
            text = "本次会话还没有工具调用。发一条需要工具的任务，这里会逐条列出来。",
            style = TextStyle(fontSize = tokens.captionSize, color = tokens.onSurfaceVariant),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        return
    }
    tools.forEach { tool ->
        val status = tool.statusLabel()
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.Image(
                    painter = when {
                        tool.awaitingPermission -> ZhiIcons.awaiting
                        !tool.completed -> ZhiIcons.pending
                        tool.failed -> ZhiIcons.failed
                        else -> ZhiIcons.done
                    },
                    contentDescription = null,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
                        when {
                            tool.awaitingPermission -> tokens.primary
                            !tool.completed -> tokens.primary
                            tool.failed -> ZhiColors.red()
                            else -> ZhiColors.green()
                        },
                    ),
                    modifier = Modifier.size(12.dp),
                )
                HudText(
                    text = tool.displayName,
                    style = TextStyle(
                        fontSize = tokens.captionSize,
                        fontWeight = FontWeight.Medium,
                        color = tokens.onSurface,
                    ),
                    maxLines = 1,
                    modifier = Modifier.padding(start = 5.dp),
                )
                HudText(
                    text = " " + tool.summary,
                    style = HudMono.copy(color = tokens.onSurfaceVariant),
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.padding(start = 17.dp)) {
                HudText(
                    text = status,
                    style = TextStyle(
                        fontSize = tokens.captionSize,
                        color = when {
                            tool.failed -> ZhiColors.red()
                            tool.awaitingPermission -> tokens.primary
                            !tool.completed -> tokens.primary
                            else -> tokens.onSurfaceVariant
                        },
                    ),
                )
                if (tool.additions > 0 || tool.deletions > 0) {
                    HudText(
                        text = "  +${tool.additions} −${tool.deletions}",
                        style = TextStyle(fontSize = tokens.captionSize, color = tokens.onSurfaceVariant),
                    )
                }
                HudText(
                    text = "  cid=${tool.id}",
                    style = TextStyle(fontSize = tokens.captionSize, color = tokens.onSurfaceVariant),
                )
            }
            if (tool.output.isNotBlank()) {
                HudText(
                    text = tool.output.take(160).let { if (tool.output.length > 160) "$it…" else it },
                    style = HudMono.copy(color = tokens.onSurfaceVariant),
                    modifier = Modifier.padding(start = 17.dp, top = 1.dp),
                )
            }
        }
    }
}

/** 区块 5：对话条目 —— 每条消息的类型与长度。 */
@Composable
private fun TranscriptBlock(state: WorkspaceUiState) {
    val tokens = LocalSkinTokens.current
    HudLabel("对话条目（最近 ${minOf(state.transcript.size, 8)}/${state.transcript.size}）")
    if (state.transcript.isEmpty()) {
        HudText(
            text = "对话流为空（界面上此时显示的是空状态）。",
            style = TextStyle(fontSize = tokens.captionSize, color = tokens.onSurfaceVariant),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        return
    }
    state.transcript.takeLast(8).reversed().forEach { item ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HudText(
                text = item.kind.name,
                style = TextStyle(
                    fontSize = tokens.captionSize,
                    fontWeight = FontWeight.Medium,
                    color = when (item.kind) {
                        ChatKind.ERROR -> ZhiColors.red()
                        ChatKind.INFO -> ZhiColors.amber()
                        else -> tokens.onSurface
                    },
                ),
                maxLines = 1,
                modifier = Modifier.width(72.dp),
            )
            HudText(
                text = item.digest(),
                style = HudMono.copy(color = tokens.onSurfaceVariant),
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 区块 6：环境 —— 排版问题先看这几个数。 */
@Composable
private fun EnvironmentBlock(state: WorkspaceUiState) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val tokens = LocalSkinTokens.current
    HudLabel("环境")
    HudRow("屏幕", "${configuration.screenWidthDp}×${configuration.screenHeightDp} dp · ${configuration.screenWidthDp >= 600}（宽屏）")
    HudRow("密度", "${density.density} · fontScale ${density.fontScale}")
    HudRow("主题", "深色 ${ZhiColors.isDark()} · primary ${hex(tokens.primary)}")
    HudRow("背景", "backdrop ${hex(ZhiColors.backdrop())} · panel ${hex(ZhiColors.panelSurface())}")
    HudRow("工程", state.projectName)
    HudRow("路径", state.projectPath)
    HudRow("环境", if (state.runtimeReady) "Termux 就绪" else "未就绪 ${state.runtimeProgress}% ${state.runtimeMessage}")
}

/** 区块 7：快捷动作 —— 不必退出去就能改状态。 */
@Composable
private fun QuickActionsBlock(state: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    val context = LocalContext.current
    val tokens = LocalSkinTokens.current
    var lastAction by remember { mutableStateOf("（还没点过）") }
    HudLabel("快捷动作")
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactAction("对话") { viewModel.selectTab(WorkspaceTab.CHAT); lastAction = "切到对话" }
            CompactAction("终端") { viewModel.selectTab(WorkspaceTab.TERMINAL); lastAction = "切到终端" }
            CompactAction("文件") { viewModel.selectTab(WorkspaceTab.FILES); lastAction = "切到文件" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactAction("侧栏") { viewModel.openSidebar(); lastAction = "打开侧栏" }
            CompactAction("设置") { viewModel.openSettings(); lastAction = "打开设置" }
            CompactAction("调试页") { viewModel.openUiDebug(); lastAction = "打开 UI 调试页" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // 主体调试模式的开关也放在这里：它在真实界面上生效，所以最顺手的做法是
            // 边看着界面边开关，而不是先退回调试页。
            CompactAction(if (state.debugAppMode) "主体调试：开" else "主体调试：关") {
                viewModel.setDebugAppMode(!state.debugAppMode)
                lastAction = if (state.debugAppMode) "关闭主体调试模式" else "打开主体调试模式"
            }
            CompactAction("收起") { viewModel.setDebugOverlayExpanded(false); lastAction = "收起浮层" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactAction("复制快照") {
                val text = state.snapshotText()
                val ok = Clipboard.copy(context, "ZhiCode 调试快照", text)
                // 不用 Toast：浮层底部那行「最近动作」就是它自己的反馈通道
                // （UI-SPEC.md 也明确禁止 Toast —— 它会盖住正在观察的界面）。
                lastAction = if (ok) {
                    "已复制快照（${text.length} 字）"
                } else {
                    "复制失败：剪贴板不可用（快照 ${text.length} 字）"
                }
            }
            CompactAction("收起") { viewModel.setDebugOverlayExpanded(false); lastAction = "收起浮层" }
        }
        HudText(
            text = "最近动作：$lastAction",
            style = TextStyle(fontSize = tokens.captionSize, color = tokens.onSurfaceVariant),
        )
    }
}

// ================================================================ 取值助手

private fun WorkspaceUiState.allTools(): List<ToolActivity> = transcript.flatMap { it.tools }

private fun WorkspaceUiState.toolsRunning(): Int =
    allTools().count { !it.completed }

private fun WorkspaceUiState.toolsCompleted(): Int =
    allTools().count { it.completed && !it.failed }

private fun WorkspaceUiState.toolsFailed(): Int = allTools().count { it.failed }

private fun WorkspaceUiState.toolsAwaiting(): Int = allTools().count { it.awaitingPermission }

private fun WorkspaceUiState.openOverlays(): List<String> = buildList {
    if (permissionRequest != null) add("授权")
    if (planApproval != null) add("计划批准")
    if (choicePicker != null) add("选择")
    if (environmentOpen) add("环境")
    if (attachPickerOpen) add("附件")
    if (taskListOpen) add("任务清单")
    if (sidebarOpen) add("侧栏")
    if (settingsOpen) add("设置")
    if (uiDebugOpen) add("UI 调试")
    if (exportSheet != null) add("导出")
    if (copySheet != null) add("复制")
}

private fun ToolActivity.statusLabel(): String = when {
    awaitingPermission -> "待授权"
    !completed -> "运行中"
    failed -> "失败"
    else -> "完成"
}

private fun com.zhizhu.zhicode.compose.model.ChatItem.digest(): String = buildString {
    append(kind.name)
    append(" · ").append(body.length).append(" 字")
    if (thinking.isNotEmpty()) append(" · 思考 ").append(thinking.length)
    if (tools.isNotEmpty()) append(" · 工具 ").append(tools.size)
    if (attachments.isNotEmpty()) append(" · 附件 ").append(attachments.size)
    if (images.isNotEmpty()) append(" · 图 ").append(images.size)
}

private fun String.lineCount(): Int = if (isEmpty()) 0 else count { it == '\n' } + 1

private fun hex(color: Color): String = String.format(
    "#%08X",
    (color.alpha * 255).toInt().shl(24) or
        (color.red * 255).toInt().shl(16) or
        (color.green * 255).toInt().shl(8) or
        (color.blue * 255).toInt(),
)

/** 完整快照：可复制给外部看的一屏纯文本。 */
private fun WorkspaceUiState.snapshotText(): String = buildString {
    appendLine("== ZhiCode 调试快照 ==")
    appendLine("面板：${tab.label}")
    appendLine("会话：${activeSessionId.ifBlank { "（未开始）" }}")
    appendLine("工程：$projectName · $projectPath")
    appendLine("消息：${transcript.size} 条")
    appendLine("工具：运行 ${toolsRunning()} · 完成 ${toolsCompleted()} · 失败 ${toolsFailed()}")
    appendLine("输入：${composerText.length} 字 · 附件 ${attachments.size} · 预输入 ${pendingInputs.size}")
    appendLine("模型：$profileName · $modelLabel")
    appendLine("环境：${if (runtimeReady) "Termux 就绪" else "未就绪 ${runtimeProgress}%"}")
    appendLine("浮层：${openOverlays().ifEmpty { listOf("无") }.joinToString("/")}")
    appendLine("---- 最近 10 条 ----")
    transcript.takeLast(10).forEach { item ->
        appendLine("${item.kind.name} · ${item.digest()}")
    }
}
