package com.zhizhu.zhicode.compose.ui

import com.zhizhu.zhicode.compose.data.BottomBarStyle
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.theme.ZhiSpacing
import com.zhizhu.zhicode.compose.theme.ZhiSpace

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.ui.effects.ZhiSquircle


/** 顶栏 chip 的固定高度；胶囊半径由它推出来。 */
private val ChipHeight = 26.dp

/** 输入器底部小 pill 的固定高度。 */
private val PillHeight = 24.dp

internal fun floatingHorizontalInset(wide: Boolean): Dp =
    if (wide) ZhiSpacing.pageMarginWide else ZhiSpacing.pageMargin

/** 底部悬浮层**共用的外壳**：任务卡、反馈条、输入器都从这一个组件出。 */
@Composable
internal fun FloatingBottomShell(
    wide: Boolean,
    glass: Glass,
    modifier: Modifier = Modifier,
    verticalPadding: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 「悬浮底栏」开关：关闭时贴满宽度、去圆角与阴影 —— 回到传统底部栏的观感。
    val floating = LocalThemeSettings.current.floatingBar
    // iOS 风格：悬浮时把圆角拉到全圆（胶囊）。
    val iosStyle = floating &&
        LocalThemeSettings.current.bottomBarStyleValue == BottomBarStyle.IOS
    // 圆角走 squircle（连续曲率），保持悬浮层之间的曲率一致。
    val shape = ZhiSquircle(
        when {
            iosStyle -> 28.dp
            floating -> ZhiRadius.floating
            else -> 0.dp
        },
    )
    val inset = if (floating) floatingHorizontalInset(wide) else 0.dp
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = verticalPadding)
            // 横向内缩在**布局层**，卡片贴住布局框 —— 与之前发送栏一致。
            .padding(horizontal = inset)
            .then(if (floating) glass.blur(Modifier, shape) else Modifier)
            // 玻璃边缘的高光 + 阴影共同给出悬浮层与背景的距离；浅色不能只靠
            // 白色底，因为那会回到"一块平白卡片"，也正是 blur 看不见的原因。
            .then(
                if (floating) {
                    Modifier.border(width = 1.dp, color = glass.edgeHighlight(), shape = shape)
                } else {
                    Modifier
                },
            ),
        shape = shape,
        color = glass.surfaceColor(if (ZhiColors.isDark()) scheme.surfaceContainer else ZhiColors.panelSurface()),
        shadowElevation = if (floating) 12.dp else 0.dp,
        content = content,
    )
}

/** 顶栏/侧栏/工具行使用的图标按钮。 */
@Composable
fun ZhiIconButton(
    icon: Painter,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    iconSize: Dp = 20.dp,
    background: Color = Color.Transparent,
    enabled: Boolean = true,
    compact: Dp? = null,
) {
    val scheme = MaterialTheme.colorScheme
    // 图标默认走 onSurface，语义色由调用方显式传入。
    val color = if (tint == Color.Unspecified) scheme.onSurface else tint
    val content: @Composable () -> Unit = {
        Icon(
            painter = icon,
            contentDescription = description,
            tint = color,
            modifier = Modifier.size(iconSize),
        )
    }
    if (compact == null) {
        IconButton(
            onClick = onClick,
            modifier = modifier.sizeIn(minWidth = ZhiSpacing.minTouchTarget, minHeight = ZhiSpacing.minTouchTarget),
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(containerColor = background),
            content = content,
        )
    } else {
        IconButton(
            onClick = onClick,
            modifier = modifier.sizeIn(
                minWidth = compact.coerceAtLeast(ZhiSpacing.minTouchTarget),
                minHeight = compact.coerceAtLeast(ZhiSpacing.minTouchTarget),
            ),
            enabled = enabled,
            colors = IconButtonDefaults.iconButtonColors(containerColor = background),
            content = content,
        )
    }
}

/** 实心图标按钮（发送 / 停止）。 */
@Composable
fun ZhiFilledIconButton(
    icon: Painter? = null,
    description: String,
    onClick: () -> Unit,
    containerColor: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp,
    enabled: Boolean = true,
    size: Dp = 34.dp,
    square: Boolean = false,
    glyph: String? = null,
    glyphSize: TextUnit = MaterialTheme.typography.titleLarge.fontSize,
    /** 前景色。默认 `onPrimary`（配 `primary` 容器）；配 `error` 容器时要传 `onError`。 */
    contentColor: Color = Color.Unspecified,
) {
    val foreground = if (contentColor == Color.Unspecified) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        contentColor
    }
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(size).clip(if (square) RoundedCornerShape(ZhiRadius.actionKey) else CircleShape),
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = containerColor, contentColor = foreground),
    ) {
        if (glyph != null) {
            Text(
                text = glyph,
                color = foreground,
                fontSize = glyphSize,
                fontWeight = FontWeight.Medium,
            )
        } else if (icon != null) {
            Icon(
                painter = icon,
                contentDescription = description,
                tint = foreground,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** 右下角的悬浮操作按钮。 */
@Composable
fun ZhiFloatingActionButton(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    icon: Painter = ZhiIcons.attach,
    containerColor: Color = Color.Unspecified,
) {
    val scheme = MaterialTheme.colorScheme
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        containerColor = if (containerColor == Color.Unspecified) scheme.primary else containerColor,
    ) {
        Icon(
            painter = icon,
            contentDescription = description,
            tint = scheme.onPrimary,
        )
    }
}

/** 顶栏里的胶囊 chip（上下文用量、模型名、设备时间）。 */
@Composable
fun ZhiChip(
    label: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    maxLines: Int = 1,
    fontSize: TextUnit = MaterialTheme.typography.bodyMedium.fontSize,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
) {
    val scheme = MaterialTheme.colorScheme
    // 显式传入的颜色优先，用于上下文用量这类需要按阈值变色的 chip
    val targetBackground = when {
        containerColor != Color.Unspecified -> containerColor
        active -> scheme.primary
        else -> scheme.surfaceContainer
    }
    val background by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = ZhiMotion.colorSpec,
        label = "chipBackground",
    )
    val foreground = when {
        contentColor != Color.Unspecified -> contentColor
        active -> scheme.onPrimary
        else -> scheme.onSurface
    }
    ZhiPillSurface(
        onClick = onClick,
        modifier = modifier.height(ChipHeight),
        color = background,
        contentColor = foreground,
        // 胶囊半径 = 高度的一半，不写进 ZhiRadius：高度一改，写死的半径就不再是胶囊
        cornerRadius = ChipHeight / 2,
    ) {
        Text(
            text = label,
            fontSize = fontSize,
            maxLines = maxLines,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

/** 输入器底部的小 pill（权限 / 推理 / 模型）。同样是 [Surface] 的薄封装。 */
@Composable
fun ZhiSmallPill(
    label: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    marquee: Boolean = false,
    outlined: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val foreground by animateColorAsState(
        targetValue = if (highlighted) scheme.primary else scheme.onSurface,
        animationSpec = ZhiMotion.colorSpec,
        label = "pillForeground",
    )
    val pillModifier = modifier.height(PillHeight)
    ZhiPillSurface(
        onClick = onClick,
        modifier = if (outlined) {
            pillModifier.border(1.dp, scheme.onSurface.copy(alpha = 0.38f), ZhiSquircle(PillHeight / 2))
        } else {
            pillModifier
        },
        color = if (highlighted) scheme.primary.copy(alpha = 0.12f) else Color.Transparent,
        contentColor = foreground,
        cornerRadius = PillHeight / 2,
    ) {
        Text(
            text = label,
            fontSize = MaterialTheme.typography.bodySmall.fontSize,
            maxLines = 1,
            overflow = if (marquee) TextOverflow.Clip else TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(horizontal = if (marquee) 2.dp else 8.dp)
                .then(
                    if (marquee) {
                        Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 800,
                            repeatDelayMillis = 1000,
                            velocity = 36.dp,
                        )
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

@Composable
private fun ZhiPillSurface(
    onClick: (() -> Unit)?,
    modifier: Modifier,
    color: Color,
    contentColor: Color,
    cornerRadius: Dp,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val body: @Composable () -> Unit = {
        // 用 fillMaxHeight 而不是 fillMaxSize：高度由调用方固定，
        // 宽度应随文字内容走。否则配合 widthIn 时会被撑满整行剩余宽度。
        Box(
            modifier = Modifier.fillMaxHeight().padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
            content = body,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            contentColor = contentColor,
            content = body,
        )
    }
}

@Composable
fun ZhiLoadingIndicator(modifier: Modifier = Modifier, size: Dp = LoadingIndicatorSize) {
    CircularProgressIndicator(
        modifier = modifier.size(size),
        color = MaterialTheme.colorScheme.primary,
        strokeWidth = size / 10,
    )
}

/** 加载指示器的直径。 */
private val LoadingIndicatorSize = 40.dp

/** 分组小标题（"项目历史 · xxx"、"工作区"）。 */
@Composable
fun ZhiSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    insideMargin: PaddingValues? = null,
) {
    Text(
        text = text,
        modifier = modifier.padding(insideMargin ?: PaddingValues(horizontal = 16.dp, vertical = 8.dp)),
        color = textColor,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
fun ZhiSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    matchWidth: Boolean = false,
) {
    if (tabs.isEmpty()) return
    val safeSelectedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)
    // 调用方若在列表更新后暂时拿到旧下标，不应把越界值传入组件或触发无效回调。
    val selectTab = rememberUpdatedState(onSelect)
    Box(modifier = modifier) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = index == safeSelectedIndex,
                    onClick = { if (index != safeSelectedIndex) selectTab.value(index) },
                    shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** 下拉菜单里的一项。 */
data class ZhiMenuItem(
    val text: String,
    /** 条目下方的说明文字。 */
    val summary: String? = null,
    /** 条目左侧的图标。传 null 就不显示。 */
    val icon: Painter? = null,
    /** 单选场景：当前项会在弹出列表里打勾。 */
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun ZhiIconDropdownMenu(
    items: List<ZhiMenuItem>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = 34.dp,
    minWidth: Dp = 34.dp,
    cornerRadius: Dp = minHeight / 2,
    backgroundColor: Color = Color.Unspecified,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Box(modifier) {
        Box(
            Modifier
                .sizeIn(minWidth = minWidth, minHeight = minHeight)
                .clip(RoundedCornerShape(cornerRadius))
                .background(if (backgroundColor == Color.Unspecified) Color.Transparent else backgroundColor)
                .clickable(enabled = enabled) {
                    keyboard?.hide()
                    expanded = true
                },
            contentAlignment = Alignment.Center,
        ) { content() }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(item.text)
                            item.summary?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    },
                    leadingIcon = item.icon?.let { painter ->
                        { Icon(painter, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    },
                    trailingIcon = if (item.selected) ({ Icon(ZhiIcons.check, contentDescription = null) }) else null,
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                )
            }
        }
    }
}

@Composable
fun ZhiTextDropdownChip(
    label: String,
    items: List<ZhiMenuItem>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    ZhiIconDropdownMenu(
        items = items,
        modifier = modifier,
        enabled = enabled,
        minHeight = PillHeight,
        // 宽度交给外层的 weight(1f)。
        minWidth = 0.dp,
        cornerRadius = PillHeight / 2,
        // 透明底：底色是输入器那块 FloatingToolbar，chip 自己不该再画一层
        backgroundColor = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = scheme.onSurfaceVariant,
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                painter = ZhiIcons.collapse,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp).size(11.dp),
            )
        }
    }
}


@Composable
fun ZhiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    useLabelAsPlaceholder: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    /** 默认不限制为单行。 */
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    colors: TextFieldColors = TextFieldDefaults.colors(),
    /** 传 null 用主题的正文样式（只补一个可见的文字色）。 */
    textStyle: TextStyle? = null,
    /** 光标颜色。 */
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    interactionSource: MutableInteractionSource? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    outputTransformation: androidx.compose.foundation.text.input.OutputTransformation? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val fieldState = remember { TextFieldState(value) }
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    // 外部改值：只在真不一致时写回，并把光标放到末尾。
    LaunchedEffect(value) {
        if (fieldState.text.toString() != value) fieldState.setTextAndPlaceCursorAtEnd(value)
    }

    // 内部改值回传给状态层：跳过首次订阅发射与和外部值一致的回声，
    // 避免表单一打开就触发 onValueChange("") 把 touched 全部置真（满屏误飘红）。
    LaunchedEffect(fieldState) {
        snapshotFlow { fieldState.text.toString() }
            .collect { text ->
                if (text != latestValue) latestOnValueChange(text)
            }
    }

    val base = textStyle ?: MaterialTheme.typography.bodyLarge
    TextField(
        state = fieldState,
        modifier = modifier,
        colors = colors,
        shape = RoundedCornerShape(ZhiRadius.inner),
        label = if (label.isNotEmpty() && !useLabelAsPlaceholder) ({ Text(label) }) else null,
        placeholder = if (label.isNotEmpty() && useLabelAsPlaceholder) ({ Text(label) }) else null,
        enabled = enabled,
        readOnly = readOnly,
        // takeOrElse：调用点若显式指定了颜色就尊重它，否则补一个在深浅两套里
        // 都看得清的文字色。
        textStyle = base.copy(color = base.color.takeOrElse { scheme.onSurface }),
        keyboardOptions = keyboardOptions,
        lineLimits = if (singleLine) {
            TextFieldLineLimits.SingleLine
        } else {
            TextFieldLineLimits.MultiLine(minHeightInLines = minLines, maxHeightInLines = maxLines)
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        interactionSource = interactionSource,
        outputTransformation = outputTransformation,
    )
}

@Composable
fun ZhiTextField(
    state: androidx.compose.foundation.text.input.TextFieldState,
    modifier: Modifier = Modifier,
    label: String = "",
    useLabelAsPlaceholder: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    colors: TextFieldColors = TextFieldDefaults.colors(),
    textStyle: TextStyle? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    interactionSource: MutableInteractionSource? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val base = textStyle ?: MaterialTheme.typography.bodyLarge
    TextField(
        state = state,
        modifier = modifier,
        colors = colors,
        shape = RoundedCornerShape(ZhiRadius.inner),
        label = if (label.isNotEmpty() && !useLabelAsPlaceholder) ({ Text(label) }) else null,
        placeholder = if (label.isNotEmpty() && useLabelAsPlaceholder) ({ Text(label) }) else null,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = base.copy(color = base.color.takeOrElse { scheme.onSurface }),
        keyboardOptions = keyboardOptions,
        lineLimits = if (singleLine) {
            TextFieldLineLimits.SingleLine
        } else {
            TextFieldLineLimits.MultiLine(minHeightInLines = minLines, maxHeightInLines = maxLines)
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        interactionSource = interactionSource,
    )
}

/** 复选设置行。 */
@Composable
fun ZhiCheckboxPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth().clickable(enabled = enabled) { onCheckedChange(!checked) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        startAction?.invoke()
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** 表单校验提示（表单里唯一该用的错误行）。 */
@Composable
fun ZhiFieldError(message: String?, touched: Boolean = true) {
    if (message == null || !touched) return
    Text(
        text = message,
        color = MaterialTheme.colorScheme.error,
        fontSize = MaterialTheme.typography.bodySmall.fontSize,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
    )
}

fun Modifier.zhiObservePointer(onPosition: (Offset) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                // Initial：先于子组件拿到事件；不消费，于是子组件照常处理。
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.lastOrNull() ?: continue
                onPosition(change.position)
            }
        }
    }

/** 手指位置的**普通**持有对象（不是 `State`，理由见 [zhiObservePointer]）。 */
class FingerPosition {
    /** 最近一次指针事件的位置；从未收到事件时为 `Offset.Unspecified`。 */
    var value: Offset = Offset.Unspecified
        internal set

    internal fun record(position: Offset) {
        value = position
    }
}

/** 长按动作菜单用的**手指位置追踪器**：[modifier] 挂到条目上，[offset] 在长按 */
class FingerTracker internal constructor(
    private val holder: FingerPosition,
    private val density: Density,
    /** 观察者修饰符，由调用点挂到被长按的那一项上。 */
    val modifier: Modifier,
) {
    /** 手指位置（相对挂载的那一项）；从未收到指针事件时为 null。 */
    fun offset(): DpOffset? {
        val position = holder.value
        if (position == Offset.Unspecified) return null
        return with(density) { DpOffset(position.x.toDp(), position.y.toDp()) }
    }
}

/** 记住一个 [FingerTracker]。把它的 [FingerTracker.modifier] 挂到条目上即可。 */
@Composable
fun rememberFingerTracker(): FingerTracker {
    val density = LocalDensity.current
    val holder = remember { FingerPosition() }
    val observer = remember {
        Modifier.zhiObservePointer { position -> holder.record(position) }
    }
    return remember(density, observer) { FingerTracker(holder, density, observer) }
}

@Composable
fun ZhiAnchoredActionMenu(
    /** 亮着就弹、灭掉就退。**不要**用 `if` 包住整个组件，见上面的说明。 */
    open: Boolean,
    labels: List<String>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** 手指位置（相对被长按的那一项）。为空则退回「贴条目锚定」。 */
    fingerOffset: DpOffset? = null,
    renderInRootScaffold: Boolean = true,
) {
    if (labels.isEmpty()) return

    Box(modifier) {
        DropdownMenu(expanded = open, onDismissRequest = onDismiss, offset = fingerOffset ?: DpOffset.Zero) {
            labels.forEachIndexed { index, label ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onSelect(index)
                        onDismiss()
                    },
                )
            }
        }
    }
}

/** 人类可读的字节数 —— **已经搬走了**。 */

/** 横向分隔线。 */
@Composable
fun ZhiHorizontalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = DividerDefaults.Thickness,
    color: Color = Color.Unspecified,
) {
    if (color == Color.Unspecified) {
        HorizontalDivider(modifier = modifier, thickness = thickness)
    } else {
        HorizontalDivider(modifier = modifier, thickness = thickness, color = color)
    }
}

/** 纵向分隔线。 */
@Composable
fun ZhiVerticalDivider(
    modifier: Modifier = Modifier,
    thickness: Dp = DividerDefaults.Thickness,
    color: Color = Color.Unspecified,
) {
    Box(
        modifier = modifier
            .width(thickness)
            .fillMaxHeight()
            .background(if (color == Color.Unspecified) MaterialTheme.colorScheme.outlineVariant else color),
    )
}

/** 通知条的语义档。 */
enum class ZhiNoticeTone { INFO, WARN, ERROR }

@Composable
fun ZhiNoticeBar(
    text: String = "",
    modifier: Modifier = Modifier,
    title: String? = null,
    tone: ZhiNoticeTone = ZhiNoticeTone.INFO,
    content: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val titleColor = when (tone) {
        ZhiNoticeTone.ERROR -> ZhiColors.red()
        ZhiNoticeTone.WARN -> ZhiColors.warnText()
        ZhiNoticeTone.INFO -> scheme.onSurface
    }
    val bodyColor = when (tone) {
        ZhiNoticeTone.ERROR -> ZhiColors.red()
        ZhiNoticeTone.WARN -> ZhiColors.warnText()
        ZhiNoticeTone.INFO -> scheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        // 见上面「几何」那段：通知条比卡片矮，圆角跟着小一档。
        shape = ZhiSquircle(ZhiRadius.inner),
        color = when (tone) {
            ZhiNoticeTone.ERROR -> scheme.errorContainer
            ZhiNoticeTone.WARN -> ZhiColors.warnFill()
            ZhiNoticeTone.INFO -> scheme.surfaceContainer
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = ZhiSpace.m, vertical = ZhiSpace.s)) {
            if (!title.isNullOrEmpty()) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (content != null) {
                content()
            } else if (text.isNotEmpty()) {
                Text(
                    text = text,
                    color = bodyColor,
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                )
            }
        }
    }
}

/** 上下文用量细条。 */
@Composable
fun ZhiUsageBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    trackColor: Color = Color.Unspecified,
    height: Dp = Dp.Unspecified,
) {
    val scheme = MaterialTheme.colorScheme
    val barColor = if (color == Color.Unspecified) scheme.primary else color
    val background = if (trackColor == Color.Unspecified) scheme.surfaceContainerHighest else trackColor
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().then(if (height == Dp.Unspecified) Modifier else Modifier.height(height)),
        color = barColor,
        trackColor = background,
    )
}

/** 不确定态进度条（顶栏忙碌扫动条）。 */
@Composable
fun ZhiIndeterminateBar(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val scheme = MaterialTheme.colorScheme
    LinearProgressIndicator(
        modifier = modifier.fillMaxWidth().height(2.dp),
        color = if (color == Color.Unspecified) scheme.primary else color,
        trackColor = Color.Transparent,
    )
}
