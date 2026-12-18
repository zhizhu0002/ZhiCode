package com.zhizhu.zhicode.compose.ui.skin.m3e
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.TabBarPosition
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.model.ThemeMode
import com.zhizhu.zhicode.compose.theme.THEME_PRESETS
import com.zhizhu.zhicode.compose.theme.ThemePreset
import com.zhizhu.zhicode.compose.theme.UI_SCALE_MAX
import com.zhizhu.zhicode.compose.theme.UI_SCALE_MIN
import com.zhizhu.zhicode.compose.theme.clampUiScale
import com.zhizhu.zhicode.compose.theme.formatUiScale
import com.zhizhu.zhicode.compose.ui.LegacyVisualPolicy
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.settings.ThemeAssetError
import com.zhizhu.zhicode.compose.ui.settings.rememberAppFontActions
import kotlin.math.roundToInt

/** M3E 主题设置页，共享 ThemeSettings，可在三种页面组间切换。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M3eThemePage(
    theme: ThemeSettings,
    onDismiss: () -> Unit,
    onChange: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    M3eSubPageScaffold(
        title = "主题设置",
        subtitle = LocalZhiPageSet.current.name,
        onBack = onDismiss,
    ) { innerPadding, _ ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding(),
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            m3eThemeSettingsItems(theme, onChange)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
internal fun LazyListScope.m3eThemeSettingsItems(
    theme: ThemeSettings,
    onChange: ((ThemeSettings) -> ThemeSettings) -> Unit,
    forOobe: Boolean = false,
) {
    item(key = "preview") {
        Spacer(Modifier.height(16.dp))
        M3eThemePreviewPhone(
            theme = theme,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(20.dp))
    }

    if (!forOobe) settingsStyleItem(theme, onChange)

    item(key = "mode") {
        M3eSectionHeader("明暗外观")
        val modes = listOf("跟随系统" to ThemeMode.SYSTEM, "浅色" to ThemeMode.LIGHT, "深色" to ThemeMode.DARK)
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            modes.forEachIndexed { index, (label, mode) ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                    selected = theme.mode == mode,
                    onClick = { onChange { it.copy(mode = mode) } },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }

    item(key = "color") {
        M3eSectionHeader("颜色")
        M3eSegmentedColumn {
            val count = 2
            M3eSwitchRow(
                index = 0,
                count = count,
                title = "Monet 动态取色",
                summary = "从系统壁纸取色生成整套动态色板",
                checked = theme.dynamicColor,
                onCheckedChange = { on -> onChange { it.copy(dynamicColor = on) } },
                icon = ZhiIcons.layers,
            )
            M3ePresetPaletteCard(
                index = 1,
                count = count,
                selectedId = theme.presetId,
                enabled = !theme.dynamicColor,
                onSelect = { preset ->
                    onChange { it.copy(presetId = preset.id, customSeedArgb = null) }
                },
            )
        }
    }

    if (!forOobe) {
        item(key = "appFont") {
            val actions = rememberAppFontActions(theme, onChange)
            M3eSectionHeader("界面字体")
            M3eSegmentedColumn {
                val count = if (theme.appFontPath.isNotBlank()) 2 else 1
                M3eNavigationRow(
                    index = 0,
                    count = count,
                    title = "自定义字体",
                    valueText = theme.appFontName.ifBlank { "未设置" },
                    summary = "应用于整个界面，终端和代码块仍用等宽字体",
                    icon = ZhiIcons.link,
                    showChevron = false,
                    onClick = actions.import,
                )
                if (theme.appFontPath.isNotBlank()) {
                    M3eNavigationRow(
                        index = 1,
                        count = count,
                        title = "移除字体",
                        icon = ZhiIcons.delete,
                        showChevron = false,
                        onClick = actions.remove,
                    )
                }
            }
            ThemeAssetError(actions.error)
        }
    }

    item(key = "navigation") {
        val scheme = MaterialTheme.colorScheme
        M3eSectionHeader("导航栏")
        M3eSegmentedColumn {
            M3eSegmentedItem(index = 0, count = 1) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = M3eDimens.RowPaddingH, vertical = M3eDimens.RowSpaceV),
                ) {
                    Text(
                        text = "导航栏位置",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                    val positions = TabBarPosition.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        positions.forEachIndexed { idx, pos ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = positions.size),
                                selected = theme.tabBarPositionValue == pos,
                                onClick = { onChange { it.copy(tabBarPosition = pos.name) } },
                                label = { Text(pos.label) },
                            )
                        }
                    }
                }
            }
        }
    }

    item(key = "effects") {
        M3eSectionHeader("效果与缩放")
        M3eSegmentedColumn {
            M3eSwitchRow(
                index = 0,
                count = 2,
                title = "忽略刘海屏",
                summary = "横竖屏都不为挖孔让出安全区，内容铺到刘海下方",
                checked = theme.ignoreDisplayCutout,
                onCheckedChange = { on -> onChange { it.copy(ignoreDisplayCutout = on) } },
                icon = ZhiIcons.runtime,
            )
            M3eSliderRow(
                index = 1,
                count = 2,
                title = "页面缩放",
                summary = "调整全局界面密度，不影响系统字体设置",
                value = theme.uiScale,
                valueText = formatUiScale(theme.uiScale),
                valueTextFor = { (it * 100f).roundToInt().toString() },
                unit = "%",
                dialogScale = 100f,
                valueRange = UI_SCALE_MIN..UI_SCALE_MAX,
                commitValue = { scale -> onChange { it.copy(uiScale = clampUiScale(scale)) } },
                icon = ZhiIcons.tune,
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

private fun LazyListScope.settingsStyleItem(
    theme: ThemeSettings,
    onChange: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    item(key = "settingsStyle") {
        val scheme = MaterialTheme.colorScheme
        M3eSectionHeader("设置页版式")
        val styles = listOf(
            com.zhizhu.zhicode.compose.data.SETTINGS_STYLE_CLASSIC to
                ("分组卡片" to "工程原有样式：每组一张卡片，条目带摘要"),
            com.zhizhu.zhicode.compose.data.SETTINGS_STYLE_IOS to
                ("iOS 风格" to "搜索框 + 头像行 + 细列表，只有跳转没有控件"),
        )
        M3eSegmentedColumn {
            styles.forEachIndexed { idx, (id, texts) ->
                val selected = id == theme.settingsStyle
                M3eSegmentedItem(
                    index = idx,
                    count = styles.size,
                    containerColor = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
                    onClick = { onChange { it.copy(settingsStyle = id) } },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = M3eDimens.RowPaddingH, vertical = M3eDimens.RowSpaceV),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = texts.first,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                            )
                            Text(
                                text = texts.second,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) scheme.onSecondaryContainer.copy(alpha = 0.85f) else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val DISABLED_ALPHA = 0.38f

@Composable
private fun M3ePresetPaletteCard(
    index: Int,
    count: Int,
    selectedId: String,
    enabled: Boolean,
    onSelect: (ThemePreset) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    M3eSegmentedItem(index = index, count = count) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .padding(horizontal = M3eDimens.RowPaddingH, vertical = M3eDimens.RowSpaceV),
        ) {
            Text(
                text = "预设强调色",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            THEME_PRESETS.chunked(4).forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { preset ->
                        val picked = enabled && preset.id == selectedId
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val corner by animateDpAsState(
                            targetValue = if (pressed) M3eDimens.SegmentPressed else M3eDimens.SegmentInner,
                            animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                            label = "presetCorner",
                        )
                        val ringAlpha by animateFloatAsState(
                            targetValue = if (picked) 1f else 0f,
                            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                            label = "presetRing",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(corner))
                                .clickable(
                                    interactionSource = interaction,
                                    indication = ripple(),
                                    enabled = enabled,
                                    onClick = { onSelect(preset) },
                                )
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.seedArgb))
                                    .then(
                                        if (ringAlpha > 0f) {
                                            Modifier.border(
                                                2.5.dp,
                                                scheme.onSurface.copy(alpha = ringAlpha),
                                                CircleShape,
                                            )
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (picked) {
                                    Icon(
                                        painter = ZhiIcons.check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(M3eDimens.IconSmall),
                                    )
                                }
                            }
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                color = if (picked) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun M3eThemePreviewPhone(theme: ThemeSettings, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val pages = listOf("对话", "终端", "文件")

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.forEachIndexed { index, label ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.48f),
                        shape = RoundedCornerShape(20.dp),
                        color = scheme.background,
                        border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant),
                    ) {
                        Column(Modifier.padding(6.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = theme.resolvedTopBrand,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.primary))
                            }
                            if (theme.tabBarPositionValue == TabBarPosition.TOP) {
                                Text(pages.joinToString("   "), style = MaterialTheme.typography.labelSmall)
                            }
                            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                                when (index) {
                                    0 -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Box(Modifier.fillMaxWidth(0.7f).height(14.dp).align(Alignment.End).clip(CircleShape).background(scheme.primaryContainer))
                                        Box(Modifier.fillMaxWidth(0.92f).height(24.dp).clip(RoundedCornerShape(8.dp)).background(scheme.surfaceContainer))
                                    }
                                    1 -> Column(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(scheme.surfaceContainerHighest).padding(4.dp)) {
                                        Text("$ cd project", style = MaterialTheme.typography.labelSmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                                        Text("› build ok", style = MaterialTheme.typography.labelSmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                                    }
                                    else -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf("src", "build", "README").forEach { item ->
                                            Text("▰  $item", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                        }
                                    }
                                }
                            }
                            if (theme.tabBarPositionValue == TabBarPosition.BOTTOM) {
                                Text(pages.joinToString("   "), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        Text(theme.preset.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
        Text(
            "${if (theme.dynamicColor) "系统动态色" else "预设色"} · " +
                if (theme.tabBarPositionValue == TabBarPosition.BOTTOM) "底部导航" else "顶部标签",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
