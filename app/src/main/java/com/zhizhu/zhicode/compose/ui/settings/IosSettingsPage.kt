package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhizhu.zhicode.compose.BuildConfig
import com.zhizhu.zhicode.compose.data.SETTINGS_STYLE_IOS
import com.zhizhu.zhicode.compose.model.ExtensionSummary
import com.zhizhu.zhicode.compose.model.SettingsDraft
import com.zhizhu.zhicode.compose.model.WEB_RESULTS_MAX
import com.zhizhu.zhicode.compose.model.WEB_RESULTS_MIN
import com.zhizhu.zhicode.compose.model.WEB_TIMEOUT_MAX_SEC
import com.zhizhu.zhicode.compose.model.WEB_TIMEOUT_MIN_SEC
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.theme.LocalThemeSettings
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.core.LocalSkinTokens
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eIconBadge
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** iOS 风格设置页：搜索框、头像行、细分组，只放跳转不放控件。 */
@Composable
internal fun IosSettingsPage(
    state: WorkspaceUiState,
    viewModel: WorkspaceViewModel,
    draft: SettingsDraft?,
    extensions: ExtensionSummary,
    showBack: Boolean,
    onNavigate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val colors = LocalSkinTokens.current
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val groups = remember(state, draft, extensions) { iosSettingsGroups(state, draft, extensions) }
    val filtered = remember(groups, query) {
        val q = query.trim()
        if (q.isEmpty()) groups else groups.mapNotNull { group ->
            val hits = group.rows.filter { it.title.contains(q, ignoreCase = true) }
            if (hits.isEmpty()) null else group.copy(rows = hits)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset + 8.dp, bottom = 24.dp),
    ) {
        item(key = "title") {
            Text(
                text = "设置",
                color = scheme.onSurface,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 28.dp, end = 28.dp, bottom = 8.dp),
            )
        }
        item(key = "search") {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                InputField(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = {},
                    expanded = true,
                    onExpandedChange = {},
                    modifier = Modifier.fillMaxWidth(),
                    label = "搜索设置项",
                )
            }
        }
        filtered.forEach { group ->
            item(key = "h-${group.title}") {
                Text(
                    text = group.title,
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 18.dp, bottom = 6.dp),
                )
            }
            item(key = "g-${group.title}", contentType = "ios-settings-card") {
                IosSettingsCard {
                    group.rows.forEachIndexed { index, row ->
                        IosSettingsRow(
                            title = row.title,
                            summary = row.summary,
                            icon = row.icon(),
                            plate = row.plate,
                            badge = row.badge,
                            enabled = row.enabled,
                        ) { onNavigate(row.target) }
                        if (index != group.rows.lastIndex) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 56.dp)
                                    .height(1.dp)
                                    .background(colors.divider),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 数据

/** iOS 版式下附加在搜索服务页底部的默认搜索参数，其他版式不渲染。 */
@Composable
internal fun IosSearchDefaults(draft: SettingsDraft?, onChange: (SettingsDraft) -> Unit) {
    if (LocalThemeSettings.current.settingsStyle != SETTINGS_STYLE_IOS || draft == null) return
    SettingsGroup("默认搜索参数") {
        SettingsSliderRow(
            title = "默认搜索结果数（1-50）",
            value = draft.webSearchMaxResults.toFloat(),
            commitValue = { onChange(draft.copy(webSearchMaxResults = it.toInt())) },
            valueRange = WEB_RESULTS_MIN.toFloat()..WEB_RESULTS_MAX.toFloat(),
            steps = WEB_RESULTS_MAX - WEB_RESULTS_MIN - 1,
            valueText = "${draft.webSearchMaxResults} 条",
            summary = "服务未单独指定条数时用它",
            icon = ZhiIcons.listCount,
            plate = SettingsPlateColors.blue,
            unit = "条",
            valueTextFor = { it.toInt().toString() },
        )
        SettingsSliderRow(
            title = "联网超时（秒）",
            value = draft.webSearchTimeoutSec.toFloat(),
            commitValue = { onChange(draft.copy(webSearchTimeoutSec = it.toInt())) },
            valueRange = WEB_TIMEOUT_MIN_SEC.toFloat()..WEB_TIMEOUT_MAX_SEC.toFloat(),
            steps = WEB_TIMEOUT_MAX_SEC - WEB_TIMEOUT_MIN_SEC - 1,
            valueText = "${draft.webSearchTimeoutSec} 秒",
            summary = "支持 ${WEB_TIMEOUT_MIN_SEC}-${WEB_TIMEOUT_MAX_SEC} 秒",
            icon = ZhiIcons.timeout,
            plate = SettingsPlateColors.blue,
            unit = "秒",
            valueTextFor = { it.toInt().toString() },
        )
    }
}

private data class IosRow(
    val title: String,
    val target: String,
    val icon: @Composable () -> Painter,
    val plate: Color,
    val summary: String? = null,
    val badge: String? = null,
    val enabled: Boolean = true,
)

private data class IosGroup(val title: String, val rows: List<IosRow>)

/** 新版设置页的分组，只放跳转，开关与滑杆都在二级页。 */
private fun iosSettingsGroups(
    state: WorkspaceUiState,
    draft: SettingsDraft?,
    extensions: ExtensionSummary,
): List<IosGroup> {
    val extensionCount = when {
        !extensions.loaded -> null
        else -> "${extensions.mcpTotal + extensions.piPluginTotal + extensions.skillTotal + extensions.roleCardTotal} 项"
    }
    return listOf(
        IosGroup(
            title = "通用",
            rows = listOf(
                IosRow(
                    title = "供应商管理",
                    target = "apiProfiles",
                    icon = { ZhiIcons.link },
                    plate = SettingsPlateColors.blue,
                    summary = draft?.let { "${it.profileName} · ${it.modelLabel}" },
                ),
                IosRow(
                    title = "主题与外观",
                    target = "theme",
                    icon = { ZhiIcons.theme },
                    plate = SettingsPlateColors.orange,
                    summary = "深浅、调色板、模糊与界面缩放",
                ),
                IosRow(
                    title = "聊天与对话",
                    target = "chatDisplay",
                    icon = { ZhiIcons.chat },
                    plate = SettingsPlateColors.green,
                    summary = "正文字体与字号",
                ),
                IosRow(
                    title = "联网搜索",
                    // 关闭联网搜索时仍可进入（里面可以重新打开），所以不置灰。
                    target = "searchServices",
                    icon = { ZhiIcons.search },
                    plate = SettingsPlateColors.purple,
                    summary = if (state.settings.webSearchEnabled) "已启用" else "已关闭",
                    badge = if (state.settings.webSearchEnabled) null else "关",
                ),
            ),
        ),
        IosGroup(
            title = "子 Agent 与安全",
            rows = listOf(
                IosRow(
                    title = "子 Agent",
                    target = "subagents",
                    icon = { ZhiIcons.tune },
                    plate = SettingsPlateColors.purple,
                    summary = "子 Agent 开关与模型分配",
                ),
                IosRow(
                    title = "提示词",
                    target = "prompts",
                    icon = { ZhiIcons.list },
                    plate = SettingsPlateColors.green,
                ),
                IosRow(
                    title = "Pi 插件",
                    target = "piPlugins",
                    icon = { ZhiIcons.skill },
                    plate = SettingsPlateColors.blue,
                    summary = if (!extensions.loaded) "正在统计…" else "${extensions.piPluginTotal} 个插件",
                ),
                IosRow(
                    title = "MCP 服务",
                    target = "mcp",
                    icon = { ZhiIcons.mindMap },
                    plate = SettingsPlateColors.purple,
                    summary = if (!extensions.loaded) "正在统计…" else "${extensions.mcpTotal} 台服务器",
                ),
                IosRow(
                    title = "Skill 管理器",
                    target = "skills",
                    icon = { ZhiIcons.skill },
                    plate = SettingsPlateColors.green,
                    summary = if (!extensions.loaded) "正在统计…" else "${extensions.skillTotal} 个技能",
                    badge = extensionCount,
                ),
                IosRow(
                    title = "自定义角色卡",
                    target = "roleCards",
                    icon = { ZhiIcons.roleCard },
                    plate = SettingsPlateColors.orange,
                    summary = if (!extensions.loaded) "正在统计…" else "${extensions.roleCardTotal} 张角色卡",
                ),
                IosRow(
                    title = "指令文件 · AGENTS.md",
                    target = "memory",
                    icon = { ZhiIcons.file },
                    plate = SettingsPlateColors.gray,
                ),
            ),
        ),
        IosGroup(
            title = "关于",
            rows = listOf(
                IosRow(
                    title = "关于 ZhiCode",
                    target = "about",
                    icon = { ZhiIcons.info },
                    plate = SettingsPlateColors.gray,
                    summary = "版本 ${BuildConfig.VERSION_NAME} · 开发者 · 许可 · 隐私",
                ),
            ),
        ),
    )
}

// ------------------------------------------------------------------ 组件

/** 一张分组卡片：圆角、底色、内部分隔线由调用方给。 */
@Composable
private fun IosSettingsCard(content: @Composable () -> Unit) {
    val colors = LocalSkinTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.containerHigh),
    ) {
        content()
    }
}

/** 一行跳转：图标块 + 标题（+ 摘要/徽标） + chevron。 */
@Composable
private fun IosSettingsRow(
    title: String,
    summary: String?,
    icon: Painter,
    plate: Color,
    badge: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    val alpha = if (enabled) 1f else 0.38f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, onClickLabel = title, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        M3eIconBadge(
            painter = icon,
            tint = Color.White,
            containerColor = plate,
        )
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(
                text = title,
                color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = alpha),
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        if (badge != null) {
            Text(
                text = badge,
                color = scheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
        Icon(
            painter = ZhiIcons.arrowRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariantSummary,
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * 设置页版式切换的交叉淡入淡出。
 *
 * 两种版式的结构差别很大（分组卡片 vs 细列表），用位移转场会显得很乱，
 * 所以只做淡入 + 轻微上移，长度取工程既有的 `ZhiMotion.fadeInSpec`。
 */
@Composable
internal fun SettingsStyleCrossfade(style: String, content: @Composable (String) -> Unit) {
    AnimatedContent(
        targetState = style,
        transitionSpec = {
            (fadeIn(ZhiMotion.fadeInSpec) + expandVertically(ZhiMotion.sizeSpec))
                .togetherWith(fadeOut(ZhiMotion.fadeOutSpec) + shrinkVertically(ZhiMotion.sizeSpec))
        },
        label = "settingsStyle",
    ) { current -> content(current) }
}
