package com.zhizhu.zhicode.compose.ui.skin.m3e
import com.zhizhu.zhicode.compose.ui.rememberAppWindowInsets
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.lerp

import androidx.compose.foundation.background
import androidx.compose.foundation.LocalOverscrollFactory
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
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.RectangleShape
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
import com.zhizhu.zhicode.compose.ui.rememberGlass
import com.zhizhu.zhicode.compose.ui.settings.LocalSplitPaneSettings
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.ui.PageFeedbackSlot
import com.zhizhu.zhicode.compose.ui.LegacyVisualPolicy
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.legacyPageFade
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.utils.overScrollVertical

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

/** 二级页的层级转场 */
@Composable
internal fun M3ePageStack(
    page: M3ePage,
    content: @Composable (M3ePage) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val reducedVisuals = LegacyVisualPolicy.usesReducedVisuals()
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (reducedVisuals) {
                legacyPageFade()
            } else {
                val advancing = targetState.depth >= initialState.depth
                val inSpec = motion.defaultSpatialSpec<IntOffset>()
                val outSpec = motion.defaultSpatialSpec<IntOffset>()
                val enter = if (advancing) {
                    slideInHorizontally(inSpec) { width -> width }
                } else {
                    slideInHorizontally(inSpec) { width -> -width / 2 }
                }
                val exit = if (advancing) {
                    slideOutHorizontally(outSpec) { width -> -width / 2 }
                } else {
                    slideOutHorizontally(outSpec) { width -> width }
                }
                enter togetherWith exit
            }
        },
        label = "m3ePageStack",
    ) { shown -> content(shown) }
}

/** 二级页脚手架：可折叠大标题 + Tonal 返回圆钮 + 底部反馈位。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3eSubPageScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    /** 锚定在双栏左侧时不显示返回。 */
    showBack: Boolean = true,
    content: @Composable (PaddingValues, TopAppBarScrollBehavior) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val scheme = MaterialTheme.colorScheme
    val glass = rememberGlass()
    // 双栏时左栏是常驻目录，这一层不显示返回。
    val compactTopBar = LocalSplitPaneSettings.current
    val showNavigation = showBack && !compactTopBar
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            // 紧凑顶栏不会折叠，挂嵌套滚动会把子级垂直滚动事件吃掉。
            .then(if (compactTopBar) Modifier else Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)),
        containerColor = scheme.surface,
        contentWindowInsets = rememberAppWindowInsets(),
        topBar = {
            if (compactTopBar) {
                TopAppBar(
                    modifier = glass.blur(Modifier, RectangleShape),
                    title = { Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        if (showNavigation) {
                            IconButton(onClick = onBack) {
                                Icon(painter = ZhiIcons.back, contentDescription = "返回")
                            }
                        }
                    },
                    actions = { actions() },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = glass.surfaceColor(scheme.surface),
                        scrolledContainerColor = glass.surfaceColor(scheme.surfaceContainer),
                    ),
                )
            } else {
            LargeFlexibleTopAppBar(
                modifier = glass.blur(Modifier, RectangleShape),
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
                    if (showNavigation) {
                        FilledTonalIconButton(
                            onClick = onBack,
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            Icon(
                                painter = ZhiIcons.back,
                                contentDescription = "返回",
                            )
                        }
                    }
                },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = glass.surfaceColor(scheme.surface),
                    scrolledContainerColor = glass.surfaceColor(scheme.surfaceContainer),
                ),
                scrollBehavior = scrollBehavior,
            )
            }
        },
        bottomBar = bottomBar,
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = glass.capture(Modifier.fillMaxSize())
                    .background(scheme.surface)
                    .overScrollVertical(),
            ) {
                CompositionLocalProvider(LocalOverscrollFactory provides null) {
                    content(innerPadding, scrollBehavior)
                }
            }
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

    /** 图标尺寸档位，取自 `XSmall/Small/Medium/Large/XLargeIconButtonTokens.Icon… */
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
    modifier: Modifier = Modifier,
    size: Dp = M3eDimens.IconBadge,
    glyphSize: Dp = M3eDimens.IconSmall,
) {
    Surface(
        // 视觉 40dp（ItemLeadingAvatarSize），字形 20dp（ItemLeadingIconSize）。
        modifier = modifier.size(size),
        shape = CircleShape,
        color = containerColor,
        contentColor = tint,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.size(glyphSize),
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
    /** 精确输入弹窗里输入值换算回真值的倍数，百分数传 `100f`。 */
    dialogScale: Float = 1f,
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
    var dialogOpen by remember { mutableStateOf(false) }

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
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                    modifier = Modifier.clickable { dialogOpen = true },
                ) {
                    Text(
                        text = (valueTextFor?.invoke(shown) ?: valueText) + unit,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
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
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (dialogOpen) {
        M3eNumberDialog(
            title = title,
            initial = Math.round(value * dialogScale),
            range = Math.round(valueRange.start * dialogScale)..
                Math.round(valueRange.endInclusive * dialogScale),
            suffix = unit,
            summary = summary,
            onConfirm = { typed -> commit(typed / dialogScale) },
            onDismiss = { dialogOpen = false },
        )
    }
}

/** 整数输入弹窗：取值范围外的输入不提交。 */
@Composable
internal fun M3eNumberDialog(
    title: String,
    initial: Int,
    range: IntRange,
    suffix: String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    summary: String? = null,
) {
    var text by remember(initial) { mutableStateOf(initial.toString()) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in range
    M3eDialogShell(
        title = title,
        onDismissRequest = onDismiss,
        prompt = summary?.takeIf { it.isNotBlank() },
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
            Button(
                enabled = valid,
                onClick = { parsed?.let(onConfirm) },
            ) { Text("确定") }
        },
    ) {
        M3eDialogTextField(
            value = text,
            onValueChange = { text = it },
            hint = "${range.first} – ${range.last}",
            singleLine = true,
            isError = !valid,
            supportingText = "$suffix",
        )
    }
}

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
