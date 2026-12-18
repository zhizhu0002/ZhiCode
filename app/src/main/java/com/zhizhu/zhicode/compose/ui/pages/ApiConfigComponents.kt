package com.zhizhu.zhicode.compose.ui.pages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.ui.ZhiFieldError
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMenuItem
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eDialogShell
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eIconBadge
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSectionHeader
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSliderRow
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSubPageScaffold
import com.zhizhu.zhicode.compose.ui.settings.SettingsTextDraft
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eDialogShell
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eIconBadge
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSectionHeader
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSliderRow
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSubPageScaffold

internal data class ProviderColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val secondaryContainer: Color,
    val surfaceContainer: Color,
    val onBackground: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
)

@Composable
internal fun providerColors(): ProviderColors {
    val scheme = MaterialTheme.colorScheme
    return ProviderColors(
        scheme.primary, scheme.onPrimary, scheme.primaryContainer, scheme.secondaryContainer,
        scheme.surfaceContainerLow, scheme.onSurface, scheme.onSurfaceVariant, scheme.outline,
    )
}

@Composable
internal fun providerFontSize(small: Boolean = false): TextUnit =
    if (small) MaterialTheme.typography.bodySmall.fontSize else MaterialTheme.typography.bodyMedium.fontSize

@Composable
internal fun providerCheckIconSize(): Dp = 16.dp

/** 供应商卡片里的**一行**说明文字（域名、协议名这类） */
@Composable
internal fun ProviderSummaryLine(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = providerFontSize(small = true),
) {
    val scheme = MaterialTheme.colorScheme
    BasicText(
        text = text,
        modifier = modifier.basicMarquee(),
        style = TextStyle(
            color = if (color == Color.Unspecified) scheme.onSurfaceVariant else color,
            fontSize = fontSize,
        ),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
internal fun ProviderSubPage(
    title: String,
    onBack: () -> Unit,
    action: Pair<String, (() -> Unit)?>? = null,
    content: @Composable () -> Unit,
) {
    M3eSubPageScaffold(
        title = title,
        onBack = onBack,
        actions = {
            action?.let { (label, onClick) ->
                TextButton(onClick = { onClick?.invoke() }, enabled = onClick != null) { Text(label) }
            }
        },
    ) { padding, _ ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding()
                .verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        ) { content() }
    }
}

@Composable
internal fun ProviderGroup(title: String, content: @Composable () -> Unit) {
    M3eSectionHeader(title)
    ProviderCard(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        content = content,
    )
}

@Composable
internal fun ProviderCard(color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier = modifier, shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = color)) {
        content()
    }
}

@Composable
internal fun ProviderText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null,
) {
    Text(
        text,
        modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign,
    )
}

@Composable
internal fun ProviderIcon(painter: Painter, contentDescription: String?, tint: Color, modifier: Modifier = Modifier) {
    Icon(painter, contentDescription, modifier, tint)
}

@Composable
internal fun ProviderIconButton(icon: Painter, description: String, onClick: () -> Unit, iconSize: Dp) {
    IconButton(onClick = onClick) { Icon(icon, description, Modifier.size(iconSize)) }
}

@Composable
internal fun ProviderPlate(icon: Painter, color: Color) {
    M3eIconBadge(icon)
}

@Composable
internal fun ProviderDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier)
}

@Composable
internal fun ProviderLabel(text: String, insideMargin: PaddingValues) {
    Text(text, Modifier.padding(insideMargin), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun ProviderLoading() {
    Text("正在读取…", Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun ProviderButton(text: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Text(text, maxLines = 1)
    }
}

@Composable
internal fun ProviderField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "",
    singleLine: Boolean = false,
    minLines: Int = 1,
    useLabelAsPlaceholder: Boolean = true,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    keyboardType: KeyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
) {
    val keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier,
        label = if (label.isNotEmpty() && !useLabelAsPlaceholder) ({ Text(label) }) else null,
        placeholder = if (label.isNotEmpty() && useLabelAsPlaceholder) ({ Text(label) }) else null,
        singleLine = singleLine, minLines = minLines,
        keyboardOptions = keyboardOptions,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
internal fun ProviderFieldError(message: String?, touched: Boolean) {
    if (touched && message != null) {
        Text(message, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun ProviderRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    titleColor: Color = Color.Unspecified,
    summaryColor: Color = Color.Unspecified,
    insideMargin: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    startAction: (@Composable () -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(insideMargin),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (startAction != null) {
                startAction()
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                summary?.let {
                    // 这里（全宽行）**保持换行**：两行说明是文档性内容，滚起来反而读不到。
                    // 只有两列网格里那种定高的卡片才走 ProviderSummaryLine。
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (summaryColor == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else summaryColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            endActions?.invoke(this)
        }
        bottomAction?.invoke()
    }
}

@Composable
internal fun ProviderToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    icon: Painter? = null,
    plate: Color? = null,
    enabled: Boolean = true,
) {
    ProviderRow(
        title = title,
        summary = summary,
        modifier = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        startAction = icon?.let { painter -> { M3eIconBadge(painter) } },
        endActions = { Switch(checked, onCheckedChange = null, enabled = enabled) },
    )
}

@Composable
internal fun ProviderSlider(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueText: String,
    summary: String,
    /** 单位后缀，"%" / "条" / "秒"。 */
    unit: String = "",
    /** 把滑杆值换成胶囊里的数值文字（不含单位）。 */
    valueTextFor: ((Float) -> String)? = null,
    /** 编辑弹窗里输入值换算回真值的倍数，百分数传 `100f`。 */
    dialogScale: Float = 1f,
) {
    M3eSliderRow(
        index = 0,
        count = 1,
        title = title,
        value = value,
        valueText = valueText,
        valueRange = valueRange,
        onValueChange = onValueChange,
        steps = steps,
        summary = summary,
        icon = ZhiIcons.tune,
        unit = unit,
        valueTextFor = valueTextFor,
        dialogScale = dialogScale,
    )
}

@Composable
internal fun ProviderPromptField(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    summary: String,
    singleLine: Boolean,
    minLines: Int,
    icon: Painter,
    plate: Color,
) {
    SettingsTextDraft(value, onValueChange) { shown, onEdit ->
        ProviderRow(title, summary = summary, startAction = { M3eIconBadge(icon) }, bottomAction = {
            ProviderField(shown, onEdit, singleLine = singleLine, minLines = minLines, modifier = Modifier.fillMaxWidth())
        })
    }
}

@Composable
internal fun ProviderPromptLink(title: String, valueText: String, onClick: () -> Unit, icon: Painter, plate: Color) {
    ProviderRow(
        title = title,
        summary = valueText,
        startAction = { M3eIconBadge(icon) },
        endActions = { Icon(ZhiIcons.expand, contentDescription = null) },
        onClick = onClick,
    )
}

@Composable
internal fun ProviderProtocolChoice(
    items: List<String>,
    selectedIndex: Int,
    title: String,
    onSelectedIndexChange: (Int) -> Unit,
) {
    val choices = items.mapIndexed { index, label ->
        ZhiMenuItem(text = label, selected = index == selectedIndex, onClick = { onSelectedIndexChange(index) })
    }
    ExpressiveProviderMenu(choices) { open ->
        ProviderRow(
            title = title,
            endActions = {
                Text(items.getOrElse(selectedIndex) { "" }, style = MaterialTheme.typography.bodyMedium)
                Icon(ZhiIcons.expand, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            onClick = open,
        )
    }
}

@Composable
internal fun ProviderDropdownMenu(
    items: List<ZhiMenuItem>,
    backgroundColor: Color,
    cornerRadius: Dp,
    minHeight: Dp,
    content: @Composable () -> Unit,
) {
    ExpressiveProviderMenu(items) { open -> FilledTonalButton(onClick = open) { content() } }
}

@Composable
private fun ExpressiveProviderMenu(items: List<ZhiMenuItem>, anchor: @Composable (() -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Box {
        anchor {
            keyboard?.hide()
            expanded = true
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.text)
                            item.summary?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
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
internal fun ProviderUnsavedChangesDialog(
    visible: Boolean,
    canSave: Boolean,
    onContinueEditing: () -> Unit,
    onDiscard: () -> Unit,
    onSaveAndLeave: () -> Unit,
) {
    val promptText = if (canSave) {
        "当前供应商设置已修改，返回前要保存吗？"
    } else {
        "当前供应商设置已修改，但必填项未填写完整，返回将放弃这些更改。"
    }
    if (!visible) return
    M3eDialogShell(
        title = "保存供应商更改",
        onDismissRequest = onContinueEditing,
        prompt = promptText,
        actions = {
            TextButton(onClick = onContinueEditing) { Text("继续编辑") }
            TextButton(onClick = onDiscard) { Text("不保存") }
            Button(onClick = onSaveAndLeave, enabled = canSave) { Text("保存") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProviderCustomDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    header: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    BasicAlertDialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 560.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
        ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            header()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                content = body,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
        }
    }
}

@Composable
internal fun ProviderDialogActionButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text) }
}


