package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import com.zhizhu.zhicode.compose.ui.effects.ZhiSquircle
import com.zhizhu.zhicode.compose.ui.effects.pressSink
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.theme.ZhiColors
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.ui.ZhiTextField
import com.zhizhu.zhicode.compose.ui.dialogs.DialogShell
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideInsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideOutsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.PrimaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.SecondaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiDialogWidth
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.shape.RoundedCornerShape
import java.math.BigDecimal

/** 双栏时左栏是导航列表，摘要会把行挤成多行，统一不显示。 */
@Composable
internal fun splitAwareSummary(summary: String?): String? =
    if (LocalSplitPaneSettings.current) null else summary

/** 分组 = [SettingsGroupHeader] 标题 + 圆角 [Card] */
@Composable
internal fun SettingsGroup(
    /** 分组标题。 */
    title: String? = null,
    horizontalPadding: Dp = MiSettingsSpec.CardMargin,
    containerColor: Color? = null,
    content: @Composable () -> Unit,
) {
    if (title != null) {
        SettingsGroupHeader(title, modifier = Modifier.padding(horizontal = horizontalPadding))
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
        shape = RoundedCornerShape(if (LocalSplitPaneSettings.current) MiSettingsSpec.CardCorner else ZhiRadius.card),
        colors = CardDefaults.cardColors(containerColor = containerColor ?: MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column { content() }
    }
}

/** 分组标题。 */
@Composable
internal fun SettingsGroupHeader(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 8.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** 枚举 / 选项型设置项。 */
@Composable
internal fun SettingsChoice(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    summary: String? = null,
    warn: Boolean = false,
    icon: Painter? = null,
    plate: Color? = null,
) {
    SettingsSelectRow(
        title = title,
        options = options,
        selectedIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)),
        onSelect = onSelect,
        summary = summary,
        warn = warn,
        icon = icon,
        plate = plate,
    )
}

/** 数字型设置项。 */
@Composable
internal fun SettingsNumber(
    title: String,
    value: Int,
    options: List<Int>,
    onValueChange: (Int) -> Unit,
    summary: String? = null,
    icon: Painter? = null,
    plate: Color? = null,
) {
    SettingsSelectRow(
        title = title,
        options = options.map(Int::toString),
        selectedIndex = options.indexOf(value).coerceAtLeast(0),
        onSelect = { index -> options.getOrNull(index)?.let(onValueChange) },
        summary = summary,
        icon = icon,
        plate = plate,
    )
}

@Composable
internal fun SettingsIntField(
    title: String,
    value: Int,
    min: Int,
    max: Int,
    parse: (String) -> Int?,
    onValueChange: (Int) -> Unit,
    summary: String? = null,
    /** 显示用的写法。上下文窗口要显示成 `200k` 而不是 `200000`。 */
    format: (Int) -> String = { it.toString() },
    icon: Painter? = null,
    plate: Color? = null,
) {
    // 文本框自己持有一份文本：真实值是被 clamp 过的，而用户打进来的字可能还没成型。
    var text by remember { mutableStateOf(format(value)) }
    var focused by remember { mutableStateOf(false) }

    // 外部重置或程序改写 value 时，若当前未在编辑，同步刷新文本框显示。
    LaunchedEffect(value) {
        if (!focused) text = format(value)
    }

    SettingsTextField(
        title = title,
        value = text,
        // 失焦时收敛。`value` 在每次重组时重新捕获，所以这里拿到的是**最新**的真实值。
        modifier = Modifier.onFocusChanged { focus ->
            focused = focus.isFocused
            if (!focus.isFocused) text = format(value)
        },
        onValueChange = { raw ->
            // 一律先如实回显用户打的字；输入过程中**绝不**改写文本框（见上面的说明）。
            text = raw
            // 解析不出来（空串、`1.`、超 Int 范围）就是不提交：等用户打完，或失焦时收敛。
            parse(raw)?.let { onValueChange(it.coerceIn(min, max)) }
        },
        summary = splitAwareSummary(summary),
        icon = icon,
        plate = plate,
    )
}

@Composable
internal fun SettingsToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    warn: Boolean = false,
    /** 是否可用。 */
    enabled: Boolean = true,
    icon: Painter? = null,
    plate: Color? = null,
) {
    SettingsRow(
        title = title,
        summary = splitAwareSummary(summary),
        summaryColor = hintColors(warn),
        startAction = plateStartAction(icon, plate),
        onClick = { if (enabled) onCheckedChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled) },
    )
}

/** 滑杆行右侧的数值胶囊 */
@Composable
internal fun SettingsValuePill(
    text: String,
    modifier: Modifier = Modifier,
    /** 非 null 时胶囊可点（打开精确输入弹窗）。 */
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier.then(
            if (onClick == null) {
                Modifier
            } else {
                Modifier
                    .clickable(interactionSource = source, indication = null, onClick = onClick)
                    .pressSink(source)
            }
        ),
        shape = CircleShape,
        color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
    ) {
        Text(
            text = text,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** 滑杆行：标题与数值胶囊在同一行，滑杆独占下一行并铺满宽度 */
@Composable
internal fun SettingsSliderRow(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit = {},
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    summary: String? = null,
    steps: Int = 0,
    showKeyPoints: Boolean = false,
    keyPoints: List<Float>? = null,
    magnetThreshold: Float = 0.02f,
    icon: Painter? = null,
    plate: Color? = null,
    commitValue: ((Float) -> Unit)? = null,
    /** 单位后缀，"%" / "条" / "秒"。 */
    unit: String = "",
    /** 把浮点值格式化成胶囊里的数值文字（不含单位）。 */
    valueTextFor: ((Float) -> String)? = null,
    /** 精确输入弹窗里输入值换算回真值的倍数，百分数传 `100f`。 */
    dialogScale: Float = 1f,
) {
    val scheme = MaterialTheme.colorScheme

    // 拖动中的临时值。null = 没有正在进行的拖动，此时显示外部真值。
    var draft by remember { mutableStateOf<Float?>(null) }
    // 外部值变了（比如弹窗精确输入）就丢掉草稿，否则草稿会一直压着真值。
    LaunchedEffect(value) { draft = null }

    val shown = draft ?: value
    fun change(next: Float) {
        if (commitValue != null) {
            draft = next
            onValueChange(next)
        } else {
            onValueChange(next)
        }
    }
    fun commit(next: Float) {
        if (commitValue != null) commitValue(next) else onValueChange(next)
        draft = null
    }
    var dialogOpen by remember { mutableStateOf(false) }

    val endActions: @Composable RowScope.() -> Unit = {
        SettingsValuePill(
            text = (valueTextFor?.invoke(shown) ?: valueText) + unit,
            onClick = { dialogOpen = true },
        )
    }
    val bottom: @Composable () -> Unit = {
        Slider(
            value = shown,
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

    SettingsRow(
        title = title,
        summary = splitAwareSummary(summary),
        summaryColor = hintColors(warn = false),
        startAction = plateStartAction(icon, plate),
        trailing = endActions,
        bottom = bottom,
    )

    if (dialogOpen) {
        SettingsNumberDialog(
            show = true,
            title = title,
            initial = Math.round(value * dialogScale),
            range = Math.round(valueRange.start * dialogScale)..Math.round(valueRange.endInclusive * dialogScale),
            onConfirm = { typed -> commit(typed / dialogScale) },
            onDismiss = { dialogOpen = false },
            suffix = unit,
            summary = splitAwareSummary(summary),
        )
    }
}

/** 整数输入弹窗：越界时「确定」不可按，并在框下说清合法区间。 */
@Composable
internal fun SettingsNumberDialog(
    show: Boolean,
    title: String,
    initial: Int,
    range: IntRange,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
    suffix: String = "%",
    summary: String? = null,
) {
    // 打开时按当前值重置输入：关掉再打开不该留着上一轮的半截输入。
    var text by remember(show, initial) { mutableStateOf(initial.toString()) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in range
    val scheme = MaterialTheme.colorScheme

    if (show) Dialog(onDismissRequest = onDismiss) {
        DialogShell(
            title = title,
            actions = {
                SecondaryButton(text = "取消", onClick = onDismiss)
                PrimaryButton(
                    text = "确定",
                    onClick = { parsed?.let { if (it in range) onConfirm(it) } },
                    enabled = valid,
                    modifier = Modifier.padding(start = 8.dp),
                )
            },
        ) {
            ZhiTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = suffix,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (summary != null) {
                Text(
                    text = summary,
                    color = scheme.onSurfaceVariant,
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (!valid) {
                // 只在非法时出现：合法时不重复一遍区间，省一行视觉噪音。
                Text(
                    text = "请输入 ${range.first}–${range.last} 之间的整数",
                    color = scheme.error,
                    fontSize = MaterialTheme.typography.bodySmall.fontSize,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** 入口型设置项（点后离开设置页去做别的事）。 */
@Composable
internal fun SettingsEntry(
    title: String,
    valueText: String,
    onClick: () -> Unit,
    summary: String? = null,
    icon: Painter? = null,
    plate: Color? = null,
) {
    SettingsRow(
        title = title,
        summary = splitAwareSummary(summary ?: valueText),
        startAction = plateStartAction(icon, plate),
        onClick = onClick,
        trailing = { Text(valueText, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
}

/** 只读展示行（外观分类里的色值）。 */
@Composable
internal fun SettingsReadOnly(
    title: String,
    valueText: String,
    swatch: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    SettingsRow(
        title = title,
        summary = valueText,
        summaryColor = hintColors(warn = false),
        startAction = swatch?.let {
            {
                Surface(
                    modifier = Modifier.size(24.dp),
                    shape = ZhiSquircle(ZhiRadius.inner),
                    color = it,
                    contentColor = scheme.onBackground,
                    content = {},
                )
            }
        },
    )
}

@Composable
internal fun SettingsTextField(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    summary: String? = null,
    modifier: Modifier = Modifier,
    /** 是否单行。 */
    singleLine: Boolean = true,
    minLines: Int = 1,
    icon: Painter? = null,
    plate: Color? = null,
) {
    SettingsTextDraft(value, onValueChange) { shown, onEdit ->
        SettingsRow(
            title = title,
            summary = splitAwareSummary(summary),
            summaryColor = hintColors(warn = false),
            startAction = plateStartAction(icon, plate),
            innerPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            bottom = {
                ZhiTextField(
                    value = shown,
                    onValueChange = onEdit,
                    modifier = modifier.fillMaxWidth(),
                    singleLine = singleLine,
                    minLines = minLines,
                )
            },
        )
    }
}

@Composable
internal fun SettingsTextDraft(
    value: String,
    onValueChange: (String) -> Unit,
    content: @Composable (String, (String) -> Unit) -> Unit,
) {
    // 行内草稿。null = 没有未提交的改动，此时显示外部真值。
    var local by remember { mutableStateOf<String?>(null) }
    val shown = local ?: value

    // 外部值变了（保存回滚、别处改了同一项）→ 丢掉草稿，否则草稿会一直压着真值。
    LaunchedEffect(value) { local = null }

    // 去抖提交：停手之后才写回一次。`local` 变 null（外部值到位）时就无事可做。
    LaunchedEffect(local) {
        val pending = local ?: return@LaunchedEffect
        kotlinx.coroutines.delay(CommitDebounceMillis)
        // 期间又改了（local 已被换掉）→ 这次不提交，让新一轮去抖负责。
        if (local == pending && pending != value) onValueChange(pending)
    }

    // 离开页面时若还处于 400ms 去抖窗口内，立即冲刷未提交的草稿，避免最后几个字丢失。
    val latestLocal by rememberUpdatedState(local)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    DisposableEffect(Unit) {
        onDispose {
            val pending = latestLocal
            if (pending != null && pending != latestValue) {
                latestOnValueChange(pending)
            }
        }
    }

    content(shown) { local = it }
}

/** 文本输入行的去抖窗口（毫秒）。 */
private const val CommitDebounceMillis = 400L

/** 行首图标块的 `startAction` 槽位。 */
@Composable
private fun plateStartAction(icon: Painter?, plate: Color?): (@Composable () -> Unit)? {
    if (icon == null || plate == null) return null
    return { SettingsIconPlate(icon = icon, color = plate) }
}

/** 说明文字的颜色。 */
@Composable
private fun hintColors(warn: Boolean) = if (warn) ZhiColors.amber() else MaterialTheme.colorScheme.onSurfaceVariant

/** 供外观页脚注使用的纯说明文本（不属于任何设置行）。 */
@Composable
internal fun SettingsFootnote(text: String, modifier: Modifier = Modifier) {
    SettingsRow(
        modifier = modifier,
        title = "",
        summary = text,
        summaryColor = hintColors(warn = false),
        startAction = null,
        innerPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun SettingsSelectRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    summary: String?,
    warn: Boolean = false,
    icon: Painter? = null,
    plate: Color? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        SettingsRow(
            title = title,
            summary = splitAwareSummary(summary),
            summaryColor = hintColors(warn),
            startAction = plateStartAction(icon, plate),
            onClick = { expanded = true },
            trailing = { Text(options.getOrNull(selectedIndex).orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 260.dp)) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = { expanded = false; onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(
    title: String,
    summary: String? = null,
    modifier: Modifier = Modifier,
    startAction: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    bottom: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    innerPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        modifier = modifier.fillMaxWidth().then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        ).padding(innerPadding),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            startAction?.invoke()
            if (startAction != null) Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.bodyLarge)
                if (!summary.isNullOrEmpty()) {
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = summaryColor)
                }
            }
            trailing?.invoke(this)
        }
        bottom?.let { Box(Modifier.fillMaxWidth().padding(top = 12.dp)) { it() } }
    }
}
