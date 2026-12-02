@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.Attachment
import com.zhizhu.zhicode.compose.model.ChatImage
import com.zhizhu.zhicode.compose.model.EffortLevel
import com.zhizhu.zhicode.compose.model.PermissionMode
import com.zhizhu.zhicode.compose.model.QueuedPrompt
import com.zhizhu.zhicode.compose.model.SlashCommand
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.model.formatTokenCountShort
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown
import com.zhizhu.zhicode.compose.ui.ZhiMenuItem
import com.zhizhu.zhicode.compose.ui.ZhiPendingImageChip
import com.zhizhu.zhicode.compose.ui.core.ComposerTextState
import com.zhizhu.zhicode.compose.ui.core.ContextCompositionBreakdown
import com.zhizhu.zhicode.compose.ui.core.buildContextDetailsSummaryText
import com.zhizhu.zhicode.compose.ui.debug.ZhiFrameTrace
import com.zhizhu.zhicode.compose.ui.skin.miuix.composer.ComposerPickerAnchor
import com.zhizhu.zhicode.compose.ui.skin.miuix.composer.ModelThinkingPopupMenu
import com.zhizhu.zhicode.compose.ui.skin.miuix.composer.PermissionModePicker
import com.zhizhu.zhicode.compose.ui.skin.miuix.composer.ProviderPopupMenu
import com.zhizhu.zhicode.compose.ui.skin.miuix.composer.formatContextPercentLabel
import com.zhizhu.zhicode.compose.ui.expandIn
import com.zhizhu.zhicode.compose.ui.expandOut
import com.zhizhu.zhicode.compose.ui.rememberDialogOpenAfterIme
import com.zhizhu.zhicode.compose.ui.skinMotion
import com.zhizhu.zhicode.pi.PiModelConfig
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

/**
 * M3E 输入器。
 *
 * 与 `skin/miuix/composer/Composer.kt`（759 行）是**两套独立实现**，不是同一份
 * 代码换色：
 *
 * | 项 | Miuix | M3E（这里） |
 * | --- | --- | --- |
 * | 外壳 | `FloatingToolbar` + `ZhiSquircle` | `Surface(shape = shapes.extraLargeIncreased)` |
 * | 输入框 | `ZhiTextField` + `TextFieldDefaults.textFieldColors` | `OutlinedTextField` + `TextFieldDefaults.colors` |
 * | 动作键 | `ZhiFilledIconButton(square = true)` | `M3eIconActionButton`（圆角矩形，`shapes.large`） |
 * | 模型/供应商 chip | `ZhiSmallPill`（Miuix 胶囊） | `M3ePickerChip`（`AssistChip` 语义，`shapes.small`） |
 * | `+` 菜单 | `ZhiIconDropdownMenu` | `DropdownMenu` + `IconButton` |
 * | 附件卡 | `Card(cornerRadius = innerCorner)` | `Surface(shape = shapes.medium)` |
 * | 上下文对话框 | `OverlayDialog` + `DialogShell` | `AlertDialog` |
 * | 拖动/按压 | `SinkFeedback`（控件自带） | `Surface(onClick)` 状态层 |
 * | 字阶 | `MiuixTheme.textStyles` | `MaterialTheme.typography`（零覆盖） |
 * | 动效 | `ZhiMotion.*Spec` | `motionScheme.*SpatialSpec()`（尺寸）/ `*EffectsSpec()`（透明度） |
 *
 * **复用的是选择器**：`PermissionModePicker` / `ComposerPickerAnchor` /
 * `ModelThinkingPopupMenu` / `ProviderPopupMenu` / `formatContextPercentLabel`
 * 在 `ComposerPickers.kt` 里本来就按 `LocalZhiPageSet` 分叉，M3E 分支用的是
 * `DropdownMenuPopup` + `MenuDefaults`（M3 组件），所以直接调即可 ——
 * 它们已经是「一套逻辑、两个分支」，再抄一份会变成「四份」。
 *
 * 数值纪律：间距 2/4/6/8/12/16(+24/32/40/48)，图标 16/18/20/24/28/32/36/40。
 */

// ---------------------------------------------------------------- 尺寸档位

/** 底排动作键边长。M3E 的 `XSmallIconButtonTokens.ContainerHeight` 是 32dp。 */
private val ActionSize = 32.dp

/** 发送/停止键内部的字形边长。 */
private val ActionIconSize = 18.dp

/** 附件卡的固定宽度（一行放两个半：文件名能显示 8~10 个汉字）。 */
private val AttachmentChipWidth = 160.dp

/** 附件卡里图标块边长。 */
private val AttachmentBadge = 32.dp

/** 底排高度。 */

@Composable
internal fun M3eComposer(
    state: WorkspaceUiState,
    wide: Boolean,
    glass: Glass,
    /** 输入框文字的所有权在这里（见 [ComposerTextState] 的说明）。 */
    textState: ComposerTextState,
    onSlashQueryChanged: (String?) -> Unit,
    onFileQueryChanged: (String?) -> Unit,
    onPickFile: (String) -> Unit,
    onRemoveQueued: (String) -> Unit = {},
    onEditQueued: (String) -> Unit = {},
    onSend: () -> Unit,
    /** 长按发送键：只把消息发进对话流，不触发模型回复。 */
    onSendWithoutReply: () -> Unit,
    onStop: () -> Unit,
    onPickSlash: (SlashCommand) -> Unit,
    onRemoveAttachment: (Attachment) -> Unit,
    onAttachFile: () -> Unit,
    onPickImage: () -> Unit,
    onPickSystemFiles: () -> Unit,
    onAttachmentImage: (String) -> ChatImage?,
    onPermissionSelected: (PermissionMode) -> Unit,
    onModelThinkingChip: () -> Unit,
    onEnterModelThinkingSubmenu: (PiModelConfig) -> Unit = {},
    onBackToModelThinkingList: () -> Unit = {},
    onSelectModelAndEffort: (String, EffortLevel) -> Unit = { _, _ -> },
    onDismissModelThinking: () -> Unit = {},
    onConfigureModels: () -> Unit = {},
    onModelChip: () -> Unit,
    onSelectProvider: (String) -> Unit = {},
    onDismissProvider: () -> Unit = {},
    onAddProvider: () -> Unit = {},
    onManageProviders: () -> Unit = {},
    onCompactContext: () -> Unit = {},
    onCancelEdit: () -> Unit = {},
    debugMode: Boolean = false,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit = {},
) {
    ZhiFrameTrace.countRecompose("M3eComposer")
    val scheme = MaterialTheme.colorScheme
    var contextDetailOpen by remember { mutableStateOf(false) }

    /* 发送键可用性：从输入框状态派生，只在「空/非空」翻转时让读它的地方失效。 */
    val hasSendText by remember(textState) {
        derivedStateOf { textState.field.text.isNotBlank() }
    }
    val sendBlock = state.sessionSendBlockReason
    val canSend = hasSendText && sendBlock == null

    /* 占位文字的显示条件，同样只在翻转时失效。 */
    val hasText by remember(textState) {
        derivedStateOf { textState.field.text.isNotEmpty() }
    }

    /* 输入触发：`/` 命令 与 `@` 文件引用。 */
    LaunchedEffectOnComposerText(textState, onSlashQueryChanged, onFileQueryChanged)

    /* 外部动作写入输入框：「编辑后发送」「恢复草稿」「设置目标」等。 */
    var lastAppliedEpoch by remember { mutableStateOf(state.composerTextEpoch) }
    androidx.compose.runtime.LaunchedEffect(state.composerTextEpoch) {
        if (state.composerTextEpoch == lastAppliedEpoch) return@LaunchedEffect
        lastAppliedEpoch = state.composerTextEpoch
        textState.setText(state.composerText)
    }

    val motion = skinMotion()
    Column(
        modifier = modifier
            .fillMaxWidth()
            // 横向内缩交给 M3eComposerShell 统一处理（与 Miuix 版同构）。
            .padding(top = 4.dp, bottom = 12.dp),
    ) {
        /* 排队中的预输入。 */
        AnimatedVisibility(
            visible = state.pendingInputs.isNotEmpty(),
            enter = motion.expandIn(),
            exit = motion.expandOut(),
        ) {
            M3eQueuedPromptPanel(
                items = state.pendingInputs,
                onRemove = onRemoveQueued,
                onEdit = onEditQueued,
            )
        }

        AnimatedVisibility(
            visible = state.slashQuery != null && state.slashMatches.isNotEmpty(),
            enter = motion.expandIn(),
            exit = motion.expandOut(),
        ) {
            M3eSlashPalette(matches = state.slashMatches, onPick = onPickSlash)
        }

        /* `@` 文件引用面板。 */
        AnimatedVisibility(
            visible = state.fileQuery != null,
            enter = motion.expandIn(),
            exit = motion.expandOut(),
        ) {
            M3eFilePalette(
                query = state.fileQuery.orEmpty(),
                matches = state.fileQueryMatches,
                onPick = onPickFile,
            )
        }

        // 编辑历史消息时，输入器上方挂一条「正在编辑」提示。
        AnimatedVisibility(
            visible = state.editingMessageId != null,
            enter = motion.expandIn(),
            exit = motion.expandOut(),
        ) {
            M3eEditingBanner(onCancel = onCancelEdit)
        }

        M3eComposerShell(wide = wide, glass = glass) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    )
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            ) {
                // 附件条随附件增减平滑展开/收起。
                AnimatedVisibility(
                    visible = state.attachments.isNotEmpty(),
                    enter = motion.expandIn(),
                    exit = motion.expandOut(),
                ) {
                    val pendingImages = state.attachments.filter { it.isImage }
                        .mapNotNull { attachment -> onAttachmentImage(attachment.id)?.let { attachment to it } }
                    val pendingFiles = state.attachments.filter { !it.isImage }

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // ── 文件：**横向**滚动，每个是固定宽的窄卡片 ──────────
                        if (pendingFiles.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pendingFiles.forEach { attachment ->
                                    M3eAttachmentChip(attachment) { onRemoveAttachment(attachment) }
                                }
                            }
                        }

                        // ── 图片：横向滚动的缩略图带（渲染器已按当前 skin 取色） ──
                        if (pendingImages.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pendingImages.forEach { (attachment, image) ->
                                    ZhiPendingImageChip(
                                        image = image,
                                        onRemove = { onRemoveAttachment(attachment) },
                                    )
                                }
                            }
                        }
                    }
                }

                // 输入行：输入框在左，停止/发送贴右，底边对齐。
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    // 输入框：状态与 Miuix 版共用，切换皮肤不丢草稿。
                    val inputFocus = remember { FocusRequester() }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { inputFocus.requestFocus() },
                        shape = MaterialTheme.shapes.largeIncreased,
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, m3eFieldBorder()),
                    ) {
                        BasicTextField(
                            state = textState.field,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(inputFocus)
                                .onFocusChanged { onFocusChanged(it.isFocused) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                            cursorBrush = SolidColor(scheme.primary),
                            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
                            enabled = !state.stopping,
                            decorator = TextFieldDecorator { innerTextField ->
                                Box {
                                    if (!hasText) {
                                        Text(
                                            text = "描述任务或向 ZhiCode 提问",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                        )
                    }

                    // 停止键：只在会话运行时出现，排在发送键左边。
                    AnimatedVisibility(
                        visible = state.composerBusy || state.stopping,
                        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) +
                            expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec()),
                    ) {
                        M3eIconActionButton(
                            painter = ZhiIcons.stop,
                            description = if (state.stopping) {
                                "停止指令已发出，再次点击会重发中断"
                            } else {
                                "立即停止当前任务"
                            },
                            onClick = onStop,
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer,
                            modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                        )
                    }

                    M3eIconActionButton(
                        painter = if (sendBlock == null) ZhiIcons.send else ZhiIcons.timeout,
                        description = sendBlock ?: "发送消息（长按：只发送不等待回复）",
                        onClick = onSend,
                        containerColor = if (canSend) scheme.primary else scheme.surfaceContainerHighest,
                        contentColor = if (canSend) scheme.onPrimary else scheme.onSurfaceVariant,
                        enabled = canSend,
                        // 点击与长按都由外层 combinedClickable 接管：
                        // Surface(onClick) 只给单击，长按发送不等待回复就收不到。
                        clickable = false,
                        modifier = Modifier
                            .padding(start = 8.dp, bottom = 2.dp)
                            .combinedClickable(
                                enabled = canSend,
                                onClick = onSend,
                                onLongClick = onSendWithoutReply,
                            ),
                    )
                }

                // ---- 主体调试模式：输入行下方的 Markdown 实时预览 ----
                if (debugMode) {
                    val debugText = textState.text()
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 8.dp),
                        color = scheme.outlineVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "M↓ 实时预览",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.primary,
                        )
                        Text(
                            text = "  ${debugText.length} 字 · ${state.attachments.size} 附件 · " +
                                (state.slashQuery?.let { "斜杠「$it」" } ?: "无斜杠"),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (debugText.isBlank()) {
                        Text(
                            text = "输入框为空；在上面写点 Markdown（# 标题 / - 列表 / **粗体** / `代码` / 表格）即会在此渲染。",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                        )
                    } else {
                        ZhiMarkdown(
                            source = debugText,
                            bodyFontSize = MaterialTheme.typography.bodySmall.fontSize,
                            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                        )
                    }
                }

                // 底排：+ | 权限 | 模型 pill | 供应商 pill | 上下文环
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val attachFileIcon = ZhiIcons.file
                    val photoIcon = ZhiIcons.image
                    // 「从系统文件管理器选」用**打开的文件夹**（`directory`）
                    val systemFileIcon = ZhiIcons.directory
                    M3eAttachMenu(
                        items = remember(
                            attachFileIcon, photoIcon, systemFileIcon,
                            onAttachFile, onPickImage, onPickSystemFiles,
                        ) {
                            listOf(
                                ZhiMenuItem(
                                    text = "附加项目文件",
                                    summary = "浏览项目目录",
                                    icon = attachFileIcon,
                                    onClick = onAttachFile,
                                ),
                                ZhiMenuItem(
                                    text = "文件管理器",
                                    summary = "从系统里挑，可多选",
                                    icon = systemFileIcon,
                                    onClick = onPickSystemFiles,
                                ),
                                ZhiMenuItem(
                                    text = "上传照片",
                                    summary = "作为视觉输入",
                                    icon = photoIcon,
                                    onClick = onPickImage,
                                ),
                            )
                        },
                    )

                    PermissionModePicker(mode = state.permissionMode, onSelect = onPermissionSelected)
                    val keyboard = LocalSoftwareKeyboardController.current
                    val focusManager = LocalFocusManager.current
                    val efforts = remember(state.availableEfforts) {
                        state.availableEfforts.ifEmpty { EffortLevel.DEFAULT_AVAILABLE }
                    }
                    val modelChipLabel = remember(state.modelLabel, state.effort, efforts) {
                        if (efforts.size > 1) "${state.modelLabel} · ${state.effort.label}" else state.modelLabel
                    }
                    ComposerPickerAnchor(modifier = Modifier.weight(1f)) { maxMenuHeight ->
                        M3ePickerChip(
                            label = modelChipLabel,
                            frosted = glass.supported,
                            onClick = {
                                keyboard?.hide()
                                onModelThinkingChip()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ModelThinkingPopupMenu(
                            picker = state.modelThinkingPicker,
                            maxMenuHeight = maxMenuHeight,
                            onDismiss = onDismissModelThinking,
                            onEnterSubmenu = onEnterModelThinkingSubmenu,
                            onBackToModels = onBackToModelThinkingList,
                            onSelectModelAndEffort = onSelectModelAndEffort,
                            onConfigureModels = onConfigureModels,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    ComposerPickerAnchor(modifier = Modifier.weight(1f)) { maxMenuHeight ->
                        M3ePickerChip(
                            label = state.profileName.ifBlank { "未配置" },
                            frosted = glass.supported,
                            onClick = {
                                keyboard?.hide()
                                onModelChip()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ProviderPopupMenu(
                            picker = state.modelPicker,
                            maxMenuHeight = maxMenuHeight,
                            configurationOpen = state.apiConfig != null,
                            onDismiss = onDismissProvider,
                            onSelectProfile = onSelectProvider,
                            onAddProvider = onAddProvider,
                            onManageProviders = onManageProviders,
                        )
                    }

                    M3eContextUsageRingBadge(
                        tokens = state.contextTokens,
                        window = state.contextWindow,
                        onClick = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            contextDetailOpen = true
                        },
                    )
                } // 底排 Row
            } // 内容 Column
        } // M3eComposerShell
    }

    M3eContextDetailsDialog(
        show = rememberDialogOpenAfterIme(contextDetailOpen),
        state = state,
        onCompact = {
            contextDetailOpen = false
            onCompactContext()
        },
        onDismiss = { contextDetailOpen = false },
    )
}


/**
 * `/` 与 `@` 的查询触发。
 *
 * 单独抽出来是因为它有 60ms 防抖 + `distinctUntilChanged`，与 Miuix 版逐字相同 ——
 * 复制一遍只会让两边的手感慢慢走偏。
 */
@Composable
private fun LaunchedEffectOnComposerText(
    textState: ComposerTextState,
    onSlashQueryChanged: (String?) -> Unit,
    onFileQueryChanged: (String?) -> Unit,
) {
    androidx.compose.runtime.LaunchedEffect(textState) {
        snapshotFlow { textState.field.text.toString() }
            .map { text ->
                val lastAt = text.lastIndexOf('@')
                val atQuery = if (lastAt >= 0) {
                    val tail = text.substring(lastAt + 1)
                    if (tail.contains(' ') || tail.contains('\n')) null else tail
                } else {
                    null
                }
                val slashQuery =
                    if (text.startsWith("/") && !text.contains(' ') && !text.contains('\n')) text
                    else null
                slashQuery to atQuery
            }
            .distinctUntilChanged()
            .debounce(60)
            .collect { (slashQuery, atQuery) ->
                onSlashQueryChanged(slashQuery)
                onFileQueryChanged(atQuery)
            }
    }
}

/**
 * 输入器外壳。
 *
 * 与 Miuix 的 `FloatingBottomShell` 同责（横向内缩 + 圆角 + 玻璃），但形状来源不同：
 * M3E 用 `shapes.extraLargeIncreased`（32dp）—— 它是 M3 里「全宽浮层」的档位。
 */
@Composable
private fun M3eComposerShell(
    wide: Boolean,
    glass: Glass,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val floating = com.zhizhu.zhicode.compose.theme.LocalThemeSettings.current.floatingBar
    val inset = if (floating) M3eFloatingHorizontalInset(wide) else 0.dp
    val shape = if (floating) MaterialTheme.shapes.extraLargeIncreased else RectangleShape
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = inset)
            .shadow(if (floating) 2.dp else 0.dp, shape, clip = false),
    ) {
        if (glass.supported) {
            Box(modifier = glass.blur(Modifier.matchParentSize(), shape))
        }
        Surface(
            shape = shape,
            color = glass.surfaceColor(if (floating) scheme.surfaceContainer else scheme.surfaceContainerLow),
            contentColor = scheme.onSurface,
            tonalElevation = if (floating) 3.dp else 0.dp,
            content = content,
        )
    }
}

/** 悬浮层横向内缩，与 `floatingHorizontalInset` 同值。 */
@Composable
private fun M3eFloatingHorizontalInset(wide: Boolean): Dp =
    if (wide) 24.dp else 12.dp

// ---------------------------------------------------------------- 动作键

/**
 * 底排的图标动作键。
 *
 * M3E 的存在状态是「**圆角矩形** + tonal 容器」，不是 Miuix 的方角方块：
 * 形状走 `shapes.large`（16dp），按下时由 `Surface(onClick)` 的状态层表达。
 */
@Composable
private fun M3eIconActionButton(
    painter: androidx.compose.ui.graphics.painter.Painter,
    description: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** 为假时不挂点击（调用方已在外面套了 combinedClickable）。 */
    clickable: Boolean = true,
) {
    val shape = MaterialTheme.shapes.large
    val body: @Composable () -> Unit = {
        Box(
            modifier = Modifier.size(ActionSize),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painter,
                contentDescription = description,
                tint = contentColor,
                modifier = Modifier.size(ActionIconSize),
            )
        }
    }
    if (clickable) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Surface(
                onClick = onClick,
                modifier = modifier,
                shape = shape,
                color = containerColor,
                contentColor = contentColor,
                enabled = enabled,
                content = body,
            )
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
        ) {
            body()
        }
    }
}

/** 编辑态提示条。 */
@Composable
private fun M3eEditingBanner(onCancel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "正在编辑消息",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onCancel) {
                Icon(
                    painter = ZhiIcons.close,
                    contentDescription = "取消编辑",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- chip
/** 模型 / 供应商选择 chip。M3E 里是 `shapes.small` 的 tonal 小块，不是胶囊。 */
@Composable
private fun M3ePickerChip(
    label: String,
    frosted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(32.dp),
        shape = MaterialTheme.shapes.small,
        color = if (frosted) scheme.onSurface.copy(alpha = 0.07f) else scheme.surfaceContainerHigh,
        border = if (frosted) BorderStroke(1.dp, scheme.outline.copy(alpha = 0.55f)) else null,
        contentColor = scheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f, fill = false).basicMarquee(iterations = Int.MAX_VALUE),
            )
            Icon(
                painter = ZhiIcons.collapse,
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(16.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- 附件

/** 待发文件卡片。 */
@Composable
private fun M3eAttachmentChip(attachment: Attachment, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        // 横向排布所以是**定宽**：文件名能显示 8~10 个汉字，再窄就只剩图标；
        // 超过就横滑（见调用点）。
        modifier = Modifier.width(AttachmentChipWidth),
        shape = MaterialTheme.shapes.medium,
        color = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(AttachmentBadge)
                    .clip(MaterialTheme.shapes.small)
                    .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = if (attachment.isImage) ZhiIcons.image else ZhiIcons.file,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f).padding(start = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = attachment.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // 体积：技能那条路一直是空的（`sizeLabel` 在技能 Store 里才有），
                // 空串就不画第二行，免得留一条没有内容的空行高。
                if (attachment.sizeLabel.isNotBlank()) {
                    Text(
                        text = attachment.sizeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 24dp 触控位：M3E 的 `XSmallIconButton` 档。
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = ZhiIcons.close,
                    contentDescription = "移除附件",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- `+` 菜单

@Composable
private fun M3eAttachMenu(items: List<ZhiMenuItem>) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(ActionSize)
                .clip(MaterialTheme.shapes.small)
                .clickable { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = ZhiIcons.attach,
                contentDescription = "添加附件",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(ActionIconSize),
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = scheme.surfaceContainerHigh,
        ) {
            items.forEach { item ->
                DropdownMenuItem(
                    // 标题 + 说明放在同一个 slot 里：非 expressive 的 DropdownMenuItem
                    // 没有 supportingText 参数，而 expressive 重载要求显式给 shape ——
                    // 这里只有三行菜单，没必要为此引入 MenuDefaults 的分组形状。
                    text = {
                        Column {
                            Text(item.text, style = MaterialTheme.typography.bodyMedium)
                            item.summary?.let { summary ->
                                Text(
                                    text = summary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    onClick = {
                        open = false
                        item.onClick()
                    },
                    leadingIcon = item.icon?.let { painter ->
                        {
                            Icon(
                                painter = painter,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 上下文

/** 上下文占用环。 */
@Composable
private fun M3eContextProgressRing(
    fraction: Float,
    ringSize: Dp,
    strokeWidth: Dp,
    accentColor: Color,
    trackColor: Color,
) {
    Canvas(modifier = Modifier.size(ringSize)) {
        val stroke = strokeWidth.toPx()
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = stroke),
        )
        if (fraction > 0f) {
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = 360f * fraction,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun M3eContextUsageRingBadge(
    tokens: Int,
    window: Int,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val fraction = if (window > 0) (tokens.toFloat() / window).coerceIn(0f, 1f) else 0f
    val pct = (fraction * 100f).roundToInt().coerceIn(0, 100)
    val pctLabel = formatContextPercentLabel(tokens, window)
    val accent = when {
        pct >= 90 -> scheme.error
        pct >= 72 -> ZhiColors.amber()
        else -> scheme.primary
    }
    val textColor = when {
        pct >= 90 -> scheme.error
        pct >= 72 -> ZhiColors.amber()
        else -> scheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        M3eContextProgressRing(
            fraction = fraction,
            ringSize = 16.dp,
            strokeWidth = 2.dp,
            accentColor = accent,
            trackColor = scheme.onSurface.copy(alpha = 0.14f),
        )
        Text(
            text = pctLabel,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * 上下文占用对话框。M3E 用 `AlertDialog` + 线性进度条，不用环 ——
 * 对话框里有足够宽度表达比例，环在 16dp 之外没有额外信息量。
 */
@Composable
private fun M3eContextDetailsDialog(
    show: Boolean,
    state: WorkspaceUiState,
    onCompact: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!show) return
    val scheme = MaterialTheme.colorScheme
    val used = state.contextTokens.coerceAtLeast(0)
    val window = state.contextWindow.coerceAtLeast(0)
    val remaining = if (window > 0) (window - used).coerceAtLeast(0) else 0
    val fraction = if (window > 0) (used.toFloat() / window).coerceIn(0f, 1f) else 0f
    val pct = (fraction * 100f).roundToInt().coerceIn(0, 100)
    val pctLabel = formatContextPercentLabel(used, window)
    val accent = when {
        pct >= 90 -> scheme.error
        pct >= 72 -> ZhiColors.amber()
        else -> scheme.primary
    }

    M3eDialogShell(
        title = "上下文占用",
        onDismissRequest = onDismiss,
        actions = {
            if (!state.composerBusy && used > 0) {
                TextButton(onClick = onCompact) { Text("压缩上下文") }
            }
            Button(onClick = onDismiss) { Text("关闭") }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                M3eContextProgressRing(
                    fraction = fraction,
                    ringSize = 24.dp,
                    strokeWidth = 3.dp,
                    accentColor = accent,
                    trackColor = scheme.onSurface.copy(alpha = 0.14f),
                )
                Text(
                    text = "$pctLabel  ·  ${formatTokenCountShort(used)} / ${formatTokenCountShort(window)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                color = accent,
                trackColor = scheme.surfaceContainerHighest,
            )
            ContextCompositionBreakdown(
                stats = state.contextStats,
                thinkingColor = ZhiColors.amber(),
                textColor = scheme.primary,
                toolColor = ZhiColors.green(),
                trackColor = scheme.surfaceContainerHighest,
                legendColor = scheme.onSurfaceVariant,
                legendStyle = MaterialTheme.typography.labelSmall,
            )
            Text(
                text = buildContextDetailsSummaryText(state, used, remaining, window),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------- 面板

/** 排队中的预输入列表。 */
@Composable
private fun M3eQueuedPromptPanel(
    items: List<QueuedPrompt>,
    onRemove: (String) -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    M3ePanelSurface(modifier = modifier.padding(bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "已排队",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )
            Box(modifier = Modifier.weight(1f))
            Text(
                // 说清「为什么还没发出去」，否则用户会以为卡住了。
                text = "${items.size} 条 · 当前回复完成后发送",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        items.forEach { queued ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = queued.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                // 两个动作都用文字而不是图标：这一行很窄，图标在中文语境里
                // 靠猜（编辑是笔、取消是叉），文字没有歧义。
                Text(
                    text = "取回",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onEdit(queued.chatItemId) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Text(
                    text = "取消",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onRemove(queued.chatItemId) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** `/` 命令面板。 */
@Composable
private fun M3eSlashPalette(
    matches: List<SlashCommand>,
    onPick: (SlashCommand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val visible = matches.take(5)
    M3ePanelSurface(modifier = modifier.padding(bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "斜杠命令",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )
            Box(modifier = Modifier.weight(1f))
            Text(
                text = "${matches.size} 条匹配",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 168.dp)) {
            visible.forEach { command ->
                Surface(
                    onClick = { onPick(command) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                    shape = MaterialTheme.shapes.small,
                    color = Color.Transparent,
                    contentColor = scheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = command.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(112.dp),
                        )
                        Text(
                            text = command.hint,
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** `@` 文件引用面板。 */
@Composable
private fun M3eFilePalette(
    query: String,
    matches: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val visible = matches.take(5)
    M3ePanelSurface(modifier = modifier.padding(bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "引用文件",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )
            Box(modifier = Modifier.weight(1f))
            Text(
                // 把查询串显示出来：用户需要确认「我 @ 的是不是这个」。
                text = if (query.isEmpty()) "${matches.size} 项" else "@$query · ${matches.size} 项",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        if (visible.isEmpty()) {
            Text(
                // 空结果也要说清楚：静默不显示面板会让人以为 @ 没生效。
                text = "当前目录里没有匹配的文件",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        visible.forEach { path ->
            Surface(
                onClick = { onPick(path) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                shape = MaterialTheme.shapes.small,
                color = Color.Transparent,
                contentColor = scheme.onSurface,
            ) {
                Text(
                    text = path,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/**
 * 输入器上方那三块面板（排队 / 斜杠 / 文件引用）的共用外壳。
 *
 * 抽出来是为了让三者的圆角、底色、内边距不会各走各的 ——
 * 它们在同一个位置上轮换出现，观感必须一致。
 */
@Composable
private fun M3ePanelSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) { content() }
    }
}
