package com.zhizhu.zhicode.compose.ui.skin.miuix

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.PiMarketCategory
import com.zhizhu.zhicode.compose.model.PiMarketEntry
import com.zhizhu.zhicode.compose.model.PiMarketState
import com.zhizhu.zhicode.compose.model.PiPluginScope
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiLoadingIndicator
import com.zhizhu.zhicode.compose.ui.ZhiSegmentedTabs
import com.zhizhu.zhicode.compose.ui.ZhiSmallPill
import com.zhizhu.zhicode.compose.ui.ZhiTextField
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.compose.ui.dialogs.PrimaryButton
import com.zhizhu.zhicode.compose.ui.settings.SettingsGroup
import com.zhizhu.zhicode.compose.ui.settings.SettingsLoadingHint
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageKey
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageStack
import com.zhizhu.zhicode.compose.ui.settings.SettingsSubPage
import com.zhizhu.zhicode.pi.PiMarketClient
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Pi 插件市场：数据来自 npm registry 的 `keywords:pi-package`，安装仍交给 `pi install`。 */
@Composable
internal fun PiMarketPage(
    state: PiMarketState?,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (PiMarketCategory) -> Unit,
    onOpenDetail: (PiMarketEntry) -> Unit,
    onCloseDetail: () -> Unit,
    onLoadMore: () -> Unit,
    onInstall: (PiMarketEntry, PiPluginScope) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    if (state == null) return
    val shownDetail = rememberLastNonNull(state.detail)
    var scope by remember { mutableStateOf(PiPluginScope.USER) }

    val path = buildList {
        add(SettingsPageKey("piMarket.list", 0))
        if (state.detail != null) add(SettingsPageKey("piMarket.detail", 1))
    }
    SettingsPageStack(path = path, onBack = if (state.detail != null) onCloseDetail else onDismiss) { key ->
        if (key.id == "piMarket.detail") {
            val detail = shownDetail ?: return@SettingsPageStack
            SettingsSubPage(title = detail.name, subtitle = detail.version, onBack = onCloseDetail) {
                PiMarketDetailBody(
                    entry = detail,
                    scope = scope,
                    onScopeChange = { scope = it },
                    onInstall = { onInstall(detail, scope) },
                    onOpenUrl = onOpenUrl,
                )
            }
        } else {
            SettingsSubPage(title = "插件市场", onBack = onDismiss) {
                PiMarketListBody(
                    state = state,
                    onQueryChange = onQueryChange,
                    onSelectCategory = onSelectCategory,
                    onOpenDetail = onOpenDetail,
                    onLoadMore = onLoadMore,
                )
            }
        }
    }
}

@Composable
private fun PiMarketListBody(
    state: PiMarketState,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (PiMarketCategory) -> Unit,
    onOpenDetail: (PiMarketEntry) -> Unit,
    onLoadMore: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    // 横屏双栏时右栏很宽，限一个阅读宽度，卡片不会横着拉散。
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
        ZhiTextField(
            value = state.query,
            onValueChange = onQueryChange,
            label = "搜索插件（名称 / 关键词）",
            useLabelAsPlaceholder = true,
            singleLine = true,
            leadingIcon = {
                Icon(
                    painter = ZhiIcons.search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PiMarketCategory.entries.forEach { category ->
                val selected = category == state.category
                TextButton(
                    text = category.label,
                    onClick = { onSelectCategory(category) },
                    enabled = !selected,
                )
            }
        }

        when {
            state.loading -> SettingsLoadingHint()
            state.error != null -> PiMarketHint(state.error)
            state.entries.isEmpty() -> PiMarketHint("没有找到匹配的插件")
            else -> {
                state.entries.forEach { entry ->
                    PiMarketCard(entry = entry, onOpenDetail = { onOpenDetail(entry) })
                }
                if (state.hasMore) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        if (state.loadingMore) {
                            ZhiLoadingIndicator(size = 18.dp)
                        } else {
                            TextButton(text = "加载更多", onClick = onLoadMore)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PiMarketCard(entry: PiMarketEntry, onOpenDetail: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    Card(
        onClick = onOpenDetail,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.defaultColors(color = scheme.surfaceContainerHighest),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = entry.name,
                color = scheme.onBackground,
                fontSize = MiuixTheme.textStyles.main.fontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.description.isNotBlank()) {
                Text(
                    text = entry.description,
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (entry.publisher.isNotBlank()) ZhiSmallPill(label = entry.publisher)
                if (entry.weeklyDownloads > 0) {
                    ZhiSmallPill(label = "周下载 ${PiMarketClient.formatDownloads(entry.weeklyDownloads)}")
                }
                if (entry.version.isNotBlank()) ZhiSmallPill(label = "v${entry.version}")
            }
        }
    }
}

@Composable
private fun PiMarketDetailBody(
    entry: PiMarketEntry,
    scope: PiPluginScope,
    onScopeChange: (PiPluginScope) -> Unit,
    onInstall: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    Column {
        if (entry.description.isNotBlank()) {
            SettingsGroup("说明") {
                Text(
                    text = entry.description,
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.body1.fontSize,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        SettingsGroup("信息") {
            PiMarketInfoRow("包名", entry.name)
            if (entry.version.isNotBlank()) PiMarketInfoRow("版本", entry.version)
            if (entry.publisher.isNotBlank()) PiMarketInfoRow("作者", entry.publisher)
            if (entry.license.isNotBlank()) PiMarketInfoRow("许可证", entry.license)
            if (entry.weeklyDownloads > 0) {
                PiMarketInfoRow("周下载", PiMarketClient.formatDownloads(entry.weeklyDownloads))
            }
            if (entry.projectUrl.isNotBlank()) {
                PiMarketInfoRow("仓库", entry.projectUrl, onClick = { onOpenUrl(entry.projectUrl) })
            }
        }
        SettingsGroup("安装") {
            val labels = PiPluginScope.entries.map { if (it == PiPluginScope.PROJECT) "项目级" else "用户级" }
            ZhiSegmentedTabs(
                tabs = labels,
                selectedIndex = PiPluginScope.entries.indexOf(scope).coerceAtLeast(0),
                onSelect = { idx -> PiPluginScope.entries.getOrNull(idx)?.let(onScopeChange) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                matchWidth = true,
            )
            // 插件会在容器内执行代码，安装前必须让用户看到来源。
            Text(
                text = "该包会在运行环境中执行代码，安装前请确认作者与仓库可信。",
                color = scheme.error,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            PrimaryButton(
                text = "安装 ${entry.name}",
                onClick = onInstall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun PiMarketInfoRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = scheme.onBackground,
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = value,
            color = if (onClick != null) scheme.primary else scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onClick != null) {
            TextButton(text = "打开", onClick = onClick)
        }
    }
}

@Composable
private fun PiMarketHint(text: String) {
    val scheme = MiuixTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = scheme.onSurfaceVariantSummary,
            fontSize = MiuixTheme.textStyles.body1.fontSize,
        )
    }
}
