package com.zhizhu.zhicode.compose.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.ChoiceIntent
import com.zhizhu.zhicode.compose.model.ChoicePickerState
import com.zhizhu.zhicode.compose.model.PlanApproval
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.ui.FloatingBottomShell
import com.zhizhu.zhicode.compose.ui.Glass
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMarkdown
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens

/** 底部嵌入式计划审批卡：允许滚动上方对话并直接审阅/批准/附反馈退回。 */
@Composable
internal fun PlanApprovalDock(
    plan: PlanApproval,
    wide: Boolean,
    glass: Glass,
    onApprove: () -> Unit,
    onReviseWithFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSkinTokens.current
    var expanded by remember(plan.id, plan.revision) { mutableStateOf(false) }
    var feedback by remember(plan.id, plan.revision) { mutableStateOf("") }
    var editingFeedback by remember(plan.id, plan.revision) { mutableStateOf(false) }

    FloatingBottomShell(
        wide = wide,
        glass = glass,
        verticalPadding = 6.dp,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(tokens.primary, CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
                BasicText(
                    text = plan.title.ifBlank { "实现计划" },
                    style = TextStyle(
                        color = tokens.onSurface,
                        fontSize = tokens.titleSize,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                DockTagChip(text = "rev ${plan.revision}")
                Spacer(modifier = Modifier.weight(1f))
                val toggleShape = RoundedCornerShape(tokens.innerCorner)
                Row(
                    modifier = Modifier
                        .clip(toggleShape)
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = if (expanded) "收起" else "展开",
                        style = TextStyle(
                            color = tokens.primary,
                            fontSize = tokens.captionSize,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Image(
                        painter = if (expanded) ZhiIcons.collapse else ZhiIcons.expand,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(tokens.primary),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            if (plan.path.isNotBlank()) {
                BasicText(
                    text = plan.path,
                    style = TextStyle(
                        color = tokens.onSurfaceVariant,
                        fontSize = tokens.captionSize,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (plan.body.isNotBlank()) {
                val previewShape = RoundedCornerShape(tokens.innerCorner)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (expanded) 340.dp else 156.dp)
                        .clip(previewShape)
                        .background(tokens.containerHigh, previewShape)
                        .border(0.5.dp, tokens.divider, previewShape)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    SelectionContainer {
                        ZhiMarkdown(
                            source = plan.body,
                            bodyFontSize = tokens.labelSize,
                        )
                    }
                }
            }

            if (editingFeedback) {
                DockTextField(
                    value = feedback,
                    onValueChange = { feedback = it },
                    placeholder = "输入修改建议（留空直接继续规划）…",
                    singleLine = false,
                )
            }

            if (plan.permissionNote.isNotBlank()) {
                BasicText(
                    text = plan.permissionNote,
                    style = TextStyle(
                        color = ZhiColors.amber(),
                        fontSize = tokens.captionSize,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DockButton(
                    label = if (editingFeedback) "提交修改意见" else "继续规划",
                    primary = false,
                    enabled = true,
                    onClick = {
                        if (!editingFeedback) {
                            editingFeedback = true
                        } else {
                            onReviseWithFeedback(feedback)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                DockButton(
                    label = "批准并开始",
                    primary = true,
                    enabled = true,
                    onClick = onApprove,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 底部嵌入式问答 Dock：支持单选、多选、自定义输入与多步递进。 */
@Composable
internal fun QuestionDock(
    picker: ChoicePickerState,
    wide: Boolean,
    glass: Glass,
    onSubmitAnswer: (selectedIndices: List<Int>, freeFormText: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSkinTokens.current
    var freeForm by remember(picker) { mutableStateOf(picker.initialFreeForm) }
    var single by remember(picker) {
        mutableStateOf(picker.options.indexOfFirst { it.checked })
    }
    var multi by remember(picker) {
        mutableStateOf(picker.options.indices.filter { picker.options[it].checked }.toSet())
    }
    val selected = if (picker.multiSelect) multi else if (single >= 0) setOf(single) else emptySet()
    val usingFreeForm = freeForm.isNotBlank()
    val canSubmit = usingFreeForm || selected.isNotEmpty()

    FloatingBottomShell(
        wide = wide,
        glass = glass,
        verticalPadding = 6.dp,
        modifier = modifier,
    ) {
        AnimatedContent(
            targetState = "${picker.title}:${picker.questionStepIndex}:${picker.prompt}",
            transitionSpec = {
                expandVertically(animationSpec = ZhiMotion.sizeSpec, expandFrom = Alignment.Top) togetherWith
                    shrinkVertically(animationSpec = ZhiMotion.sizeSpec, shrinkTowards = Alignment.Top)
            },
            label = "question-dock-step",
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(tokens.primary, CircleShape),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicText(
                            text = picker.title.ifBlank { "问题" },
                            style = TextStyle(
                                color = tokens.onSurface,
                                fontSize = tokens.bodySize,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (picker.questionTotalSteps > 1) {
                            Spacer(modifier = Modifier.width(8.dp))
                            DockTagChip(text = "${picker.questionStepIndex + 1} / ${picker.questionTotalSteps}")
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    val skipLabel = if (picker.intent == ChoiceIntent.QUESTION) "跳过" else picker.cancelLabel
                    val skipShape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .clip(skipShape)
                            .background(tokens.containerHigh, skipShape)
                            .border(0.5.dp, tokens.divider, skipShape)
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = skipLabel,
                            style = TextStyle(
                                color = tokens.onSurfaceVariant,
                                fontSize = tokens.labelSize,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }

                if (picker.prompt.isNotBlank()) {
                    BasicText(
                        text = picker.prompt,
                        style = TextStyle(
                            color = tokens.onSurface,
                            fontSize = tokens.bodySize,
                            lineHeight = tokens.bodySize * 1.4f,
                        ),
                    )
                }

                if (picker.options.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 188.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        picker.options.forEachIndexed { index, option ->
                            val checked = index in selected && !usingFreeForm
                            val rowShape = RoundedCornerShape(tokens.innerCorner)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(
                                        color = if (checked) tokens.primary.copy(alpha = 0.12f) else tokens.containerHigh,
                                        shape = rowShape,
                                    )
                                    .border(
                                        width = if (checked) 1.dp else 0.5.dp,
                                        color = if (checked) tokens.primary else tokens.divider,
                                        shape = rowShape,
                                    )
                                    .clickable {
                                        freeForm = ""
                                        if (picker.multiSelect) {
                                            multi = if (index in multi) multi - index else multi + index
                                        } else {
                                            single = index
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SelectionIndicator(
                                    checked = checked,
                                    multiSelect = picker.multiSelect,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    BasicText(
                                        text = option.label,
                                        style = TextStyle(
                                            color = if (checked) tokens.primary else tokens.onSurface,
                                            fontSize = tokens.labelSize,
                                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                    )
                                    if (option.detail.isNotBlank()) {
                                        BasicText(
                                            text = option.detail,
                                            style = TextStyle(
                                                color = tokens.onSurfaceVariant,
                                                fontSize = tokens.captionSize,
                                            ),
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (picker.allowFreeForm) {
                    DockTextField(
                        value = freeForm,
                        onValueChange = { freeForm = it },
                        placeholder = picker.freeFormHint,
                        singleLine = picker.freeFormSingleLine,
                    )
                }

                DockButton(
                    label = picker.submitLabel,
                    primary = true,
                    enabled = canSubmit,
                    onClick = { onSubmitAnswer(selected.sorted(), freeForm) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DockTagChip(text: String) {
    val tokens = LocalSkinTokens.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .background(tokens.primary.copy(alpha = 0.12f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = tokens.primary,
                fontSize = tokens.captionSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun DockTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
) {
    val tokens = LocalSkinTokens.current
    val shape = RoundedCornerShape(tokens.innerCorner)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.containerHigh, shape)
            .border(0.5.dp, tokens.divider, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (value.isEmpty()) {
            BasicText(
                text = placeholder,
                style = TextStyle(
                    color = tokens.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = tokens.labelSize,
                ),
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 3,
            textStyle = TextStyle(
                color = tokens.onSurface,
                fontSize = tokens.labelSize,
            ),
            cursorBrush = SolidColor(tokens.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DockButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalSkinTokens.current
    val shape = RoundedCornerShape(tokens.innerCorner)
    val bg = when {
        primary && enabled -> tokens.primary
        primary -> tokens.primary.copy(alpha = 0.35f)
        else -> tokens.containerHigh
    }
    val fg = when {
        primary -> Color.White
        else -> tokens.onSurface
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg, shape)
            .then(if (!primary) Modifier.border(0.5.dp, tokens.divider, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = fg,
                fontSize = tokens.labelSize,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SelectionIndicator(checked: Boolean, multiSelect: Boolean) {
    val tokens = LocalSkinTokens.current
    val shape = if (multiSelect) RoundedCornerShape(4.dp) else CircleShape
    Box(
        modifier = Modifier
            .size(16.dp)
            .background(
                color = if (checked) tokens.primary else Color.Transparent,
                shape = shape,
            )
            .border(
                width = 1.5.dp,
                color = if (checked) tokens.primary else tokens.onSurfaceVariant.copy(alpha = 0.55f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            if (multiSelect) {
                Image(
                    painter = ZhiIcons.done,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.size(11.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(Color.White, CircleShape),
                )
            }
        }
    }
}
