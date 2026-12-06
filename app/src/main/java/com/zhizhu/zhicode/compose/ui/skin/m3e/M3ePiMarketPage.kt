@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.zhizhu.zhicode.compose.ui.skin.m3e

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.model.PiMarketCategory
import com.zhizhu.zhicode.compose.model.PiMarketEntry
import com.zhizhu.zhicode.compose.model.PiMarketState
import com.zhizhu.zhicode.compose.model.PiPluginScope
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.pi.PiMarketClient

/** Pi 插件市场：数据来自 npm registry 的 `keywords:pi-package`，安装仍交给 `pi install`。 */
@Composable
internal fun M3ePiMarketPage(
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

    val page = if (state.detail == null) M3ePage("piMarket.list", 0) else M3ePage("piMarket.detail", 1)
    M3ePageStack(page) { shown ->
        val detail = if (shown.id == "piMarket.detail") shownDetail else null
        if (detail == null) {
            M3eSubPageScaffold(title = "插件市场", onBack = onDismiss) { padding, _ ->
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                ) {
                    M3ePiMarketListBody(
                        state = state,
                        onQueryChange = onQueryChange,
                        onSelectCategory = onSelectCategory,
                        onOpenDetail = onOpenDetail,
                        onLoadMore = onLoadMore,
                    )
                }
            }
        } else {
            M3eSubPageScaffold(title = detail.name, subtitle = detail.version, onBack = onCloseDetail) { padding, _ ->
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                ) {
                    M3ePiMarketDetailBody(
                        entry = detail,
                        scope = scope,
                        onScopeChange = { scope = it },
                        onInstall = { onInstall(detail, scope) },
                        onOpenUrl = onOpenUrl,
                    )
                }
            }
        }
    }
}

@Composable
private fun M3ePiMarketListBody(
    state: PiMarketState,
    onQueryChange: (String) -> Unit,
    onSelectCategory: (PiMarketCategory) -> Unit,
    onOpenDetail: (PiMarketEntry) -> Unit,
    onLoadMore: () -> Unit,
) {
    // 横屏双栏时右栏很宽，限一个阅读宽度，卡片不会横着拉散。
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
    OutlinedTextField(
        value = state.query,
        onValueChange = onQueryChange,
        label = { Text("搜索插件（名称 / 关键词）") },
        singleLine = true,
        leadingIcon = { Icon(ZhiIcons.search, contentDescription = null, Modifier.size(18.dp)) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PiMarketCategory.entries.forEach { category ->
            FilterChip(
                selected = category == state.category,
                onClick = { onSelectCategory(category) },
                label = { Text(category.label) },
            )
        }
    }

    when {
        state.loading -> M3ePiMarketHint(loading = true)
        state.error != null -> M3ePiMarketHint(text = state.error)
        state.entries.isEmpty() -> M3ePiMarketHint(text = "没有找到匹配的插件")
        else -> {
            state.entries.forEach { entry ->
                M3ePiMarketCard(entry = entry, onOpenDetail = { onOpenDetail(entry) })
            }
            if (state.hasMore) {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    if (state.loadingMore) {
                        LoadingIndicator()
                    } else {
                        TextButton(onClick = onLoadMore) { Text("加载更多") }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun M3ePiMarketCard(entry: PiMarketEntry, onOpenDetail: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onOpenDetail,
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.description.isNotBlank()) {
                Text(
                    text = entry.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = buildList {
                    if (entry.publisher.isNotBlank()) add(entry.publisher)
                    if (entry.weeklyDownloads > 0) add("周下载 ${PiMarketClient.formatDownloads(entry.weeklyDownloads)}")
                    if (entry.version.isNotBlank()) add("v${entry.version}")
                }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun M3ePiMarketDetailBody(
    entry: PiMarketEntry,
    scope: PiPluginScope,
    onScopeChange: (PiPluginScope) -> Unit,
    onInstall: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (entry.description.isNotBlank()) {
        M3eSectionHeader("说明")
        Text(
            text = entry.description,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    M3eSectionHeader("信息")
    M3ePiMarketInfoRow("包名", entry.name)
    if (entry.version.isNotBlank()) M3ePiMarketInfoRow("版本", entry.version)
    if (entry.publisher.isNotBlank()) M3ePiMarketInfoRow("作者", entry.publisher)
    if (entry.license.isNotBlank()) M3ePiMarketInfoRow("许可证", entry.license)
    if (entry.weeklyDownloads > 0) {
        M3ePiMarketInfoRow("周下载", PiMarketClient.formatDownloads(entry.weeklyDownloads))
    }
    if (entry.projectUrl.isNotBlank()) {
        M3ePiMarketInfoRow("仓库", entry.projectUrl, onOpen = { onOpenUrl(entry.projectUrl) })
    }

    M3eSectionHeader("安装到")
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PiPluginScope.entries.forEach { item ->
            FilterChip(
                selected = item == scope,
                onClick = { onScopeChange(item) },
                label = { Text(if (item == PiPluginScope.PROJECT) "项目级" else "用户级") },
            )
        }
    }
    // 插件会在容器内执行代码，安装前必须让用户看到来源。
    Text(
        text = "该包会在运行环境中执行代码，安装前请确认作者与仓库可信。",
        style = MaterialTheme.typography.bodySmall,
        color = scheme.error,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
    M3eSectionHeader("操作")
    Button(
        onClick = onInstall,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text("安装 ${entry.name}")
    }
}

@Composable
private fun M3ePiMarketInfoRow(label: String, value: String, onOpen: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (onOpen != null) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (onOpen != null) TextButton(onClick = onOpen) { Text("打开") }
    }
}

@Composable
private fun M3ePiMarketHint(text: String? = null, loading: Boolean = false) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            LoadingIndicator()
        } else {
            Text(
                text = text.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
