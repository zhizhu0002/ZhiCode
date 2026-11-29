package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import com.zhizhu.zhicode.compose.data.MochiAppearance
import com.zhizhu.zhicode.compose.data.TabBarPosition
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.model.ThemeMode
import com.zhizhu.zhicode.compose.theme.THEME_PRESETS
import com.zhizhu.zhicode.compose.theme.UI_SCALE_MAX
import com.zhizhu.zhicode.compose.theme.UI_SCALE_MIN
import com.zhizhu.zhicode.compose.theme.formatUiScale
import com.zhizhu.zhicode.compose.ui.pages.ZhiPageSets
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme

@Composable
fun MochiThemePage(
    theme: ThemeSettings,
    onDismiss: () -> Unit,
    onChange: ((ThemeSettings) -> ThemeSettings) -> Unit,
) {
    MochiLazyCompactTitleScaffold(
        title = "主题设置",
        navigationIcon = { MochiBackButton(onClick = onDismiss) },
    ) {
        item {
            MochiListSection(header = "深浅") {
                MochiListPickerRow(
                    title = "模式",
                    options = ThemeMode.entries.map { it.label }.toImmutableList(),
                    selectedIndex = ThemeMode.entries.indexOf(theme.mode),
                    onSelect = { index ->
                        ThemeMode.entries.getOrNull(index)?.let { mode -> onChange { it.copy(mode = mode) } }
                    },
                )
            }
        }

        item {
            MochiListSection(header = "颜色") {
                MochiListRow(
                    title = "Monet 动态取色",
                    subtitle = "根据强调色生成整套动态色板",
                    trailing = {
                        MochiSwitch(
                            checked = theme.dynamicColor,
                            onCheckedChange = { on -> onChange { it.copy(dynamicColor = on) } },
                        )
                    },
                )
                PresetGrid(
                    selectedId = theme.presetId,
                    onSelect = { preset ->
                        onChange { it.copy(presetId = preset.id, customSeedArgb = null) }
                    },
                )
                val palettes = top.yukonga.miuix.kmp.theme.ThemePaletteStyle.entries
                MochiListPickerRow(
                    title = "调色板风格",
                    options = palettes.map { it.name }.toImmutableList(),
                    selectedIndex = palettes.indexOfFirst { it.name == theme.paletteStyle }.coerceAtLeast(0),
                    onSelect = { index ->
                        palettes.getOrNull(index)?.let { style -> onChange { it.copy(paletteStyle = style.name) } }
                    },
                    enabled = theme.dynamicColor,
                )
                val specs = top.yukonga.miuix.kmp.theme.ThemeColorSpec.entries
                MochiListPickerRow(
                    title = "颜色规范",
                    options = specs.map { it.name }.toImmutableList(),
                    selectedIndex = specs.indexOfFirst { it.name == theme.colorSpec }.coerceAtLeast(0),
                    onSelect = { index ->
                        specs.getOrNull(index)?.let { spec -> onChange { it.copy(colorSpec = spec.name) } }
                    },
                    enabled = theme.dynamicColor,
                )
            }
        }

        item {
            MochiListSection(header = "界面风格") {
                val sets = ZhiPageSets.all
                MochiListPickerRow(
                    title = "UI 体系",
                    options = sets.map { it.name }.toImmutableList(),
                    selectedIndex = sets.indexOfFirst { it.id == theme.pageSetId }.coerceAtLeast(0),
                    onSelect = { index ->
                        sets.getOrNull(index)?.let { set -> onChange { it.copy(pageSetId = set.id) } }
                    },
                )
                if (theme.pageSetId == com.zhizhu.zhicode.compose.ui.pages.MOCHI_PAGE_SET_ID) {
                    MochiListPickerRow(
                        title = "外观",
                        options = MochiAppearance.entries.map { it.label }.toImmutableList(),
                        selectedIndex = theme.mochiAppearanceValue.ordinal,
                        onSelect = { index ->
                            MochiAppearance.entries.getOrNull(index)?.let { picked ->
                                if (picked != theme.mochiAppearanceValue) {
                                    onChange { it.copy(mochiAppearance = picked.name) }
                                }
                            }
                        },
                    )
                    MochiListRow(
                        title = "液态玻璃",
                        subtitle = "麻薯页面专用的折射玻璃，更耗电",
                        trailing = {
                            MochiSwitch(
                                checked = theme.mochiGlass,
                                onCheckedChange = { on -> onChange { it.copy(mochiGlass = on) } },
                            )
                        },
                    )
                }
            }
        }

        item {
            MochiListSection(header = "NavigationBar") {
                MochiListPickerRow(
                    title = "位置",
                    options = TabBarPosition.entries.map { it.label }.toImmutableList(),
                    selectedIndex = TabBarPosition.entries.indexOf(theme.tabBarPositionValue),
                    onSelect = { index ->
                        TabBarPosition.entries.getOrNull(index)?.let { pos ->
                            onChange { it.copy(tabBarPosition = pos.name) }
                        }
                    },
                )
                if (theme.tabBarPositionValue == TabBarPosition.BOTTOM) {
                    MochiListRow(
                        title = "悬浮 NavigationBar",
                        subtitle = "开：液态玻璃悬浮胶囊；关：固定 NavigationBar",
                        trailing = {
                            MochiSwitch(
                                checked = theme.tabBarFloating,
                                onCheckedChange = { on -> onChange { it.copy(tabBarFloating = on) } },
                            )
                        },
                    )
                    if (theme.tabBarFloating) {
                        MochiListRow(
                            title = "悬浮栏背景模糊",
                            subtitle = "关闭后保留胶囊形态，改用纯色底",
                            trailing = {
                                MochiSwitch(
                                    checked = theme.floatingNavBlur,
                                    onCheckedChange = { on -> onChange { it.copy(floatingNavBlur = on) } },
                                )
                            },
                        )
                    }
                }
            }
        }

        item {
            MochiListSection(header = "效果") {
                MochiListRow(
                    title = "顶部与底部模糊",
                    subtitle = "为导航栏和悬浮层启用背景模糊",
                    trailing = {
                        MochiSwitch(
                            checked = theme.blurEnabled,
                            onCheckedChange = { on -> onChange { it.copy(blurEnabled = on) } },
                        )
                    },
                )
            }
        }

        item {
            MochiListSection(header = "界面缩放") {
                var scale by remember(theme.uiScale) { mutableStateOf(theme.uiScale) }
                MochiListSliderRow(
                    value = scale,
                    onValueChange = { scale = it },
                    onValueChangeFinished = { onChange { it.copy(uiScale = scale) } },
                    valueRange = UI_SCALE_MIN..UI_SCALE_MAX,
                    title = "页面缩放",
                    valueText = formatUiScale(scale),
                    supportingText = "调整全局界面密度，不影响系统字体设置",
                )
            }
        }

        item { MochiListSectionFooter("这里的改动立刻生效并落盘。") }
    }
}

@Composable
private fun PresetGrid(selectedId: String, onSelect: (com.zhizhu.zhicode.compose.theme.ThemePreset) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            text = "预设强调色",
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        THEME_PRESETS.chunked(4).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { preset ->
                    val selected = preset.id == selectedId
                    Column(
                        Modifier
                            .weight(1f)
                            .clickable { onSelect(preset) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .background(Color(preset.seedArgb), MochiRoundedRectangle(10.dp))
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, MochiTheme.colorScheme.onSurface, MochiRoundedRectangle(10.dp))
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                        Text(
                            text = preset.name,
                            style = MochiTheme.textStyles.labelMedium,
                            color = if (selected) MochiTheme.colorScheme.primary else MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
