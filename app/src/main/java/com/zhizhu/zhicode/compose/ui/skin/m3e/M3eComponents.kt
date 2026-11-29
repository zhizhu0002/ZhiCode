package com.zhizhu.zhicode.compose.ui.skin.m3e
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.ui.PageFeedbackSlot
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import kotlin.math.roundToInt

/** 为 M3E 页面内的 Miuix 浮层提供透明 popupHost，使两套 UI 共存于同一窗口。 */
@Composable
internal fun M3eMiuixPopupBridge(content: @Composable () -> Unit) {
    top.yukonga.miuix.kmp.basic.Scaffold(
        containerColor = Color.Transparent,
        popupHost = {
            top.yukonga.miuix.kmp.utils.MiuixPopupUtils.MiuixPopupHost()
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        content()
    }
}

/** 二级页里的一层。 */
internal data class M3ePage(val id: String, val depth: Int)

/**
 * 二级页的层级转场。
 *
 * 进深一层时新页从右侧滑入、旧页向左轻移并淡出；退回时方向相反。
 * [page] 本身只描述「现在是哪一层」，[content] 要能按传进来的层画出内容。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3ePageStack(
    page: M3ePage,
    content: @Composable (M3ePage) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val advancing = targetState.depth >= initialState.depth
            val inSpec = motion.defaultSpatialSpec<IntOffset>()
            val outSpec = motion.defaultSpatialSpec<IntOffset>()
            val inScale = motion.defaultSpatialSpec<Float>()
            val outScale = motion.defaultSpatialSpec<Float>()
            val enter = if (advancing) {
                slideInHorizontally(inSpec) { width -> width } + fadeIn(motion.defaultEffectsSpec())
            } else {
                slideInHorizontally(inSpec) { width -> -width / 2 } +
                    scaleIn(inScale, initialScale = M3eStackCoveredScale) +
                    fadeIn(motion.defaultEffectsSpec())
            }
            val exit = if (advancing) {
                slideOutHorizontally(outSpec) { width -> -width / 2 } +
                    scaleOut(outScale, targetScale = M3eStackCoveredScale) +
                    fadeOut(motion.fastEffectsSpec())
            } else {
                slideOutHorizontally(outSpec) { width -> width } + fadeOut(motion.fastEffectsSpec())
            }
            enter togetherWith exit
        },
        label = "m3ePageStack",
    ) { shown -> content(shown) }
}

/** 被覆盖页缩小到的比例。 */
private const val M3eStackCoveredScale = 0.7f

/** 二级页脚手架：可折叠大标题 + Tonal 返回圆钮 + 底部反馈位。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3eSubPageScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues, TopAppBarScrollBehavior) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                subtitle = subtitle?.let { sub ->
                    {
                        Text(
                            text = sub,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        Icon(
                            painter = ZhiIcons.back,
                            contentDescription = "返回",
                        )
                    }
                },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surface,
                    scrolledContainerColor = scheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = bottomBar,
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            content(innerPadding, scrollBehavior)
            PageFeedbackSlot(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = innerPadding.calculateBottomPadding()),
            )
        }
    }
}

/** M3E 尺寸档位，数值取自 material3 tokens。 */
internal object M3eDimens {

    /** 行尾数字输入框宽度。 */
    val NumberFieldWidth = 88.dp

    /** 单行列表项高度。 */
    val RowSingle = 56.dp

    /** 双行（标题 + 说明）列表项高度。 */
    val RowDouble = 72.dp

    /** 三行列表项高度。 */
    val RowTriple = 88.dp

    /** 控件默认高度（M3E Medium 档）。**不是 48dp** —— 那是旧的无障碍基准。 */
    val ControlHeight = 56.dp

    /** 行内水平内边距。 */
    val RowPaddingH = 16.dp

    /** 图标块边长（视觉尺寸）。 */
    val IconBadge = 40.dp


    /** 列表项上下留白。 */
    val RowSpaceV = 12.dp

    /** 图标与文字的间距。 */
    val LeadingSpace = 16.dp

    /** 内容与尾随元素的间距。 */
    val TrailingSpace = 16.dp

    /** 分段列表项之间的缝。 */
    val SegmentGap = 2.dp

    /** 分段列表外角。走 `shapes.largeIncreased`（20dp），不是 `large`（16dp）。 */
    val SegmentOuter = 20.dp

    /** 分段列表内角。 */
    val SegmentInner = 4.dp

    /** 分段列表项按下时的圆角。与 [SegmentOuter] 同档，按压时不「收角」。 */
    val SegmentPressed = 20.dp

    /**
     * 图标尺寸档位，取自 `XSmall/Small/Medium/Large/XLargeIconButtonTokens.IconSize`。
     *
     * M3E 只有这五档（20 / 24 / 24 / 32 / 40），**没有 14、16、18**。
     */
    val IconSmall = 20.dp

    val IconDefault = 24.dp

    val IconLarge = 32.dp

    val IconXLarge = 40.dp

    /** 图标按钮的容器档位，取自 `*IconButtonTokens.ContainerHeight`。 */
    val IconButtonXSmall = 32.dp

    val IconButtonSmall = 40.dp
}

/** 分组小标题，与分段卡片的左边界对齐。 */
@Composable
internal fun M3eSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(
            start = M3eDimens.RowPaddingH,
            end = M3eDimens.RowPaddingH,
            top = 16.dp,
            bottom = 8.dp,
        ),
    )
}

/** 分段列表项形状：外角取 ContainerShape，内部角取 ItemContainerExpressiveShape。 */
internal fun m3eSegmentShape(index: Int, count: Int): Shape {
    val outer = M3eDimens.SegmentOuter
    val inner = M3eDimens.SegmentInner
    return when {
        count <= 1 -> RoundedCornerShape(outer)
        index == 0 -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
        index == count - 1 -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
        else -> RoundedCornerShape(inner)
    }
}

/** 与 [m3eSegmentShape] 对应的四角值，供按压形变插值。 */
private fun m3eSegmentCorners(index: Int, count: Int): List<Dp> {
    val outer = M3eDimens.SegmentOuter
    val inner = M3eDimens.SegmentInner
    return when {
        count <= 1 -> listOf(outer, outer, outer, outer)
        index == 0 -> listOf(outer, outer, inner, inner)
        index == count - 1 -> listOf(inner, inner, outer, outer)
        else -> listOf(inner, inner, inner, inner)
    }
}

/** 一组间距 `2.dp` 的 MD3 Expressive 分段卡片容器。 */
@Composable
internal fun M3eSegmentedColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
internal fun M3eSegmentedItem(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    val baseCorners = m3eSegmentCorners(index, count)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 按下时四角一起收到 CornerLarge，这是 M3E 列表项的按压形变。
    val cornerProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "segmentCorner",
    )
    val pressedCorner = M3eDimens.SegmentPressed
    val shape: Shape = if (cornerProgress == 0f) {
        m3eSegmentShape(index, count)
    } else {
        RoundedCornerShape(
            topStart = lerp(baseCorners[0], pressedCorner, cornerProgress),
            topEnd = lerp(baseCorners[1], pressedCorner, cornerProgress),
            bottomStart = lerp(baseCorners[2], pressedCorner, cornerProgress),
            bottomEnd = lerp(baseCorners[3], pressedCorner, cornerProgress),
        )
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = ripple(),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        content()
    }
}

@Composable
internal fun M3eIconBadge(
    painter: Painter,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
) {
    Surface(
        // 视觉 40dp（ItemLeadingAvatarSize），字形 20dp（ItemLeadingIconSize）。
        modifier = Modifier.size(M3eDimens.IconBadge),
        shape = CircleShape,
        color = containerColor,
        contentColor = tint,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.size(M3eDimens.IconSmall),
            )
        }
    }
}

@Composable
internal fun M3eNavigationRow(
    index: Int,
    count: Int,
    title: String,
    summary: String? = null,
    valueText: String? = null,
    icon: Painter? = null,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    iconContainer: Color = MaterialTheme.colorScheme.primaryContainer,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val desc = valueText ?: summary
    M3eSegmentedItem(index = index, count = count, onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(
                    min = if (desc.isNullOrBlank()) M3eDimens.RowSingle else M3eDimens.RowDouble,
                )
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = M3eDimens.RowSpaceV),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                M3eIconBadge(icon, tint = iconTint, containerColor = iconContainer)
                Spacer(Modifier.width(M3eDimens.LeadingSpace))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                )
                if (!desc.isNullOrBlank()) {
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (valueText != null && !summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (showChevron) {
                Spacer(Modifier.width(M3eDimens.TrailingSpace))
                Icon(
                    painter = ZhiIcons.arrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(M3eDimens.IconSmall),
                )
            }
        }
    }
}

@Composable
internal fun M3eSwitchRow(
    index: Int,
    count: Int,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    icon: Painter? = null,
    warn: Boolean = false,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    M3eSegmentedItem(
        index = index,
        count = count,
        onClick = if (enabled) ({ onCheckedChange(!checked) }) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (summary.isNullOrBlank()) M3eDimens.RowSingle else M3eDimens.RowDouble)
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = M3eDimens.RowSpaceV),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                M3eIconBadge(
                    painter = icon,
                    tint = if (warn) scheme.onErrorContainer else scheme.onPrimaryContainer,
                    containerColor = if (warn) scheme.errorContainer else scheme.primaryContainer,
                )
                Spacer(Modifier.width(M3eDimens.LeadingSpace))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
                )
                if (!summary.isNullOrBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (warn) scheme.error else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Spacer(Modifier.width(M3eDimens.TrailingSpace))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun M3eChoiceRow(
    index: Int,
    count: Int,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    summary: String? = null,
    icon: Painter? = null,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    val selectedLabel = options.getOrNull(selectedIndex).orEmpty()
    M3eNavigationRow(
        index = index,
        count = count,
        title = title,
        valueText = selectedLabel,
        summary = summary,
        icon = icon,
        onClick = { sheetOpen = true },
    )
    if (sheetOpen) {
        ModalBottomSheet(onDismissRequest = { sheetOpen = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                M3eSegmentedColumn(modifier = Modifier.padding(horizontal = 0.dp)) {
                    options.forEachIndexed { idx, label ->
                        val picked = idx == selectedIndex
                        M3eSegmentedItem(
                            index = idx,
                            count = options.size,
                            containerColor = if (picked) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            onClick = {
                                sheetOpen = false
                                onSelect(idx)
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = M3eDimens.RowPaddingH, vertical = M3eDimens.RowSpaceV),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = picked, onClick = null)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun M3eSliderRow(
    index: Int,
    count: Int,
    title: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit = {},
    steps: Int = 0,
    summary: String? = null,
    icon: Painter? = null,
    /** 拖动结束时才回调；为 null 时每次移动都走 [onValueChange]。 */
    commitValue: ((Float) -> Unit)? = null,
    /** 单位后缀，"%" / "条" / "秒"。 */
    unit: String = "",
    /** 把浮点值格式化成胶囊里的数值文字（不含单位）。 */
    valueTextFor: ((Float) -> String)? = null,
    /** ± 的步长；<= 0 时不画 ± 按钮。 */
    step: Float = 1f,
) {
    val scheme = MaterialTheme.colorScheme
    // 拖动中的草稿。null = 没在拖动，显示外部真值。
    var draft by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(value) { draft = null }
    val shown = draft ?: value
    fun change(next: Float) {
        if (commitValue != null) draft = next
        onValueChange(next)
    }
    fun commit(next: Float) {
        if (commitValue != null) commitValue(next) else onValueChange(next)
        draft = null
    }
    // ± 到边界就停在边界，并立即落盘。
    val decrease: (() -> Unit)? = if (step > 0f && shown > valueRange.start) {
        { commit((shown - step).coerceAtLeast(valueRange.start)) }
    } else {
        null
    }
    val increase: (() -> Unit)? = if (step > 0f && shown < valueRange.endInclusive) {
        { commit((shown + step).coerceAtMost(valueRange.endInclusive)) }
    } else {
        null
    }

    M3eSegmentedItem(index = index, count = count) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = M3eDimens.RowSpaceV),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    M3eIconBadge(icon)
                    Spacer(Modifier.width(14.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                    )
                    if (!summary.isNullOrBlank()) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            // 按格触发触感：跳过挂载时的首次发射。
            val haptics = LocalHapticFeedback.current
            LaunchedEffect(steps) {
                snapshotFlow { shown.roundToInt() }
                    .drop(1)
                    .collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = shown.coerceIn(valueRange.start, valueRange.endInclusive),
                    onValueChange = ::change,
                    onValueChangeFinished = {
                        val pending = draft
                        if (commitValue != null && pending != null) commitValue(pending)
                        draft = null
                    },
                    valueRange = valueRange,
                    steps = steps,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                M3eValueChip(
                    text = valueTextFor?.invoke(shown) ?: valueText,
                    unit = unit,
                    onDecrease = decrease,
                    onIncrease = increase,
                )
            }
        }
    }
}

/** 滑杆右侧的数值胶囊：± 直接改值，到边界即停在边界。 */
@Composable
internal fun M3eValueChip(
    text: String,
    modifier: Modifier = Modifier,
    unit: String = "",
    onDecrease: (() -> Unit)? = null,
    onIncrease: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = scheme.primary,
        contentColor = scheme.onPrimary,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
            if (onDecrease != null && onIncrease != null) {
                M3eChipStepButton(mirrored = true, onClick = onDecrease)
                M3eChipStepButton(mirrored = false, onClick = onIncrease)
            }
        }
    }
}

@Composable
private fun M3eChipStepButton(mirrored: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .size(M3eChipStepSize)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = ZhiIcons.arrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .size(M3eChipStepIconSize)
                .graphicsLayer { if (mirrored) scaleX = -1f },
        )
    }
}

/** 胶囊内 ± 按钮的触达框。 */
private val M3eChipStepSize = 26.dp

/** 胶囊内 ± 箭头的大小。 */
private val M3eChipStepIconSize = 16.dp

@Composable
internal fun M3eTextFieldDialogRow(
    index: Int,
    count: Int,
    title: String,
    value: String,
    onCommit: (String) -> Unit,
    displayValue: String = value.ifBlank { "未设置" },
    summary: String? = null,
    icon: Painter? = null,
    singleLine: Boolean = true,
    /** 输入框空值时的提示，默认沿用标题。 */
    hint: String = title,
) {
    var open by remember { mutableStateOf(false) }
    M3eNavigationRow(
        index = index,
        count = count,
        title = title,
        valueText = displayValue,
        summary = summary,
        icon = icon,
        onClick = { open = true },
    )
    if (open) {
        var draft by remember(value) { mutableStateOf(value) }
        M3eDialogShell(
            title = title,
            onDismissRequest = { open = false },
            prompt = summary?.takeIf { it.isNotBlank() },
            actions = {
                TextButton(onClick = { open = false }) { Text("取消") }
                Button(
                    onClick = {
                        open = false
                        onCommit(draft)
                    },
                ) { Text("确定") }
            },
        ) {
            M3eDialogTextField(
                value = draft,
                onValueChange = { draft = it },
                hint = hint,
                singleLine = singleLine,
            )
        }
    }
}

@Composable
internal fun M3eIntDialogRow(
    index: Int,
    count: Int,
    title: String,
    value: Int,
    min: Int,
    max: Int,
    parse: (String) -> Int?,
    format: (Int) -> String = { it.toString() },
    onValueChange: (Int) -> Unit,
    summary: String? = null,
    icon: Painter? = null,
) {
    var open by remember { mutableStateOf(false) }
    M3eNavigationRow(
        index = index,
        count = count,
        title = title,
        valueText = format(value),
        summary = summary,
        icon = icon,
        onClick = { open = true },
    )
    if (open) {
        var draft by remember(value) { mutableStateOf(format(value)) }
        val parsed = parse(draft)
        val valid = parsed != null && parsed in min..max
        M3eDialogShell(
            title = title,
            onDismissRequest = { open = false },
            prompt = summary?.takeIf { it.isNotBlank() },
            actions = {
                TextButton(onClick = { open = false }) { Text("取消") }
                Button(
                    enabled = valid,
                    onClick = {
                        parsed?.let {
                            open = false
                            onValueChange(it.coerceIn(min, max))
                        }
                    },
                ) { Text("确定") }
            },
        ) {
            M3eDialogTextField(
                value = draft,
                onValueChange = { draft = it },
                hint = "$min – $max",
                singleLine = true,
                isError = !valid,
                supportingText = if (valid) null else "请输入 $min 到 $max 之间的整数",
            )
        }
    }
}
