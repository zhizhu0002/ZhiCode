package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import com.zhizhu.zhicode.compose.model.SearchField
import com.zhizhu.zhicode.compose.model.SearchFieldName
import com.zhizhu.zhicode.compose.model.SearchService
import com.zhizhu.zhicode.compose.model.SearchServiceDraft
import com.zhizhu.zhicode.compose.model.SearchServiceType
import com.zhizhu.zhicode.compose.model.SearchServicesState
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun MochiSearchServicesPage(
    state: SearchServicesState?,
    onDismiss: () -> Unit,
    onNew: () -> Unit,
    onEdit: (SearchService) -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDraftChange: ((SearchServiceDraft) -> SearchServiceDraft) -> Unit,
    onSave: () -> Unit,
    onCancelForm: () -> Unit,
) {
    if (state == null) return
    val form = state.form

    MochiLazyCompactTitleScaffold(
        title = when {
            form == null -> "搜索服务"
            form.isEditing -> "编辑搜索服务"
            else -> "新增搜索服务"
        },
        navigationIcon = { MochiBackButton(onClick = if (form == null) onDismiss else onCancelForm) },
        actions = {
            if (form == null) {
                MochiBarButton(text = "新增", onClick = onNew)
            } else {
                MochiBarButton(text = "保存", onClick = onSave, enabled = form.saveable)
            }
        },
    ) {
        if (form == null) {
            item {
                MochiListSection(header = "已添加的服务") {
                    if (state.loading) {
                        Text(
                            text = "正在读取…",
                            style = MochiTheme.textStyles.body,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    } else if (state.services.isEmpty()) {
                        Text(
                            text = "服务列表是空的，搜索会回落到内置的免费后端。点右上角「新增」可以接回 DuckDuckGo / Bing，" +
                                "或接入 Tavily、Exa、Brave、Perplexity、SearXNG 等。",
                            style = MochiTheme.textStyles.bodySmall,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    } else {
                        MochiListPickerRow(
                            title = "当前使用",
                            options = state.services.map { it.name }.toImmutableList(),
                            selectedIndex = state.services.indexOfFirst { it.id == state.activeId }.coerceAtLeast(0),
                            onSelect = { index ->
                                state.services.getOrNull(index)?.let { service -> onSelect(service.id) }
                            },
                        )
                        state.services.forEach { service ->
                            MochiListRow(
                                title = service.name,
                                subtitle = service.subtitle,
                                value = if (service.id == state.activeId) "使用中" else null,
                                chevron = true,
                                onClick = { onEdit(service) },
                            )
                        }
                    }
                }
            }
            item { MochiListSectionFooter("点一行进入编辑；「当前使用」决定搜索走哪一家。") }
        } else {
            item {
                MochiListSection(header = "基本信息") {
                    var nameTouched by remember(form.id) { mutableStateOf(false) }
                    MochiTextField(
                        value = form.name,
                        onValueChange = { value ->
                            nameTouched = true
                            onDraftChange { it.copy(name = value) }
                        },
                        placeholder = "名称",
                        error = if (nameTouched) form.nameError else null,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                    MochiListPickerRow(
                        title = "服务类型",
                        options = SearchServiceType.entries.map { it.label }.toImmutableList(),
                        selectedIndex = SearchServiceType.entries.indexOf(form.type).coerceAtLeast(0),
                        onSelect = { index ->
                            SearchServiceType.entries.getOrNull(index)?.let { type ->
                                onDraftChange {
                                    it.copy(
                                        type = type,
                                        config = it.config.filterKeys { key -> type.fields.any { f -> f.name == key } },
                                        apiKey = "",
                                    )
                                }
                            }
                        },
                    )
                    MochiListRow(
                        title = "启用",
                        subtitle = "停用后不会被选为当前服务；配置仍然保留",
                        trailing = {
                            MochiSwitch(
                                checked = form.enabled,
                                onCheckedChange = { value -> onDraftChange { it.copy(enabled = value) } },
                            )
                        },
                    )
                }
            }

            item {
                MochiListSection(header = "连接与选项") {
                    val url = form.type.keyUrl
                    if (url != null) {
                        Text(
                            text = "申请地址：$url",
                            style = MochiTheme.textStyles.bodySmall,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    var fieldTouched by remember(form.id, form.type) { mutableStateOf(false) }
                    var keyTouched by remember(form.id, form.type) { mutableStateOf(false) }
                    form.type.fields.forEach { field ->
                        SearchServiceField(
                            field = field,
                            draft = form,
                            onChange = onDraftChange,
                            onTouch = {
                                if (field.name == SearchFieldName.API_KEY) keyTouched = true else fieldTouched = true
                            },
                        )
                    }
                    val error = when {
                        fieldTouched && form.fieldError != null -> form.fieldError
                        keyTouched && form.keyError != null -> form.keyError
                        else -> null
                    }
                    if (error != null) {
                        Text(
                            text = error,
                            style = MochiTheme.textStyles.bodySmall,
                            color = MochiTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (form.isEditing) {
                item {
                    MochiListSection(header = "危险操作") {
                        MochiListRow(
                            title = "删除这条服务",
                            subtitle = "配置与已保存的密钥一并删除",
                            destructive = true,
                            onClick = { form.id?.let(onDelete) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchServiceField(
    field: SearchField,
    draft: SearchServiceDraft,
    onChange: ((SearchServiceDraft) -> SearchServiceDraft) -> Unit,
    onTouch: () -> Unit,
) {
    val value = if (field.name == SearchFieldName.API_KEY) draft.apiKey else draft.config[field.name].orEmpty()

    if (field.options.isNotEmpty()) {
        MochiListPickerRow(
            title = field.label,
            options = field.options.toImmutableList(),
            selectedIndex = field.options.indexOf(value).let { if (it < 0) 0 else it },
            onSelect = { picked ->
                onTouch()
                field.options.getOrNull(picked)?.let { option ->
                    onChange { it.copy(config = it.config + (field.name to option)) }
                }
            },
        )
        return
    }

    MochiTextField(
        value = value,
        onValueChange = { text ->
            onTouch()
            if (field.name == SearchFieldName.API_KEY) {
                onChange { it.copy(apiKey = text) }
            } else {
                onChange { it.copy(config = it.config + (field.name to text)) }
            }
        },
        placeholder = field.label,
        singleLine = field.name != SearchFieldName.HEADERS,
        maxLines = if (field.name == SearchFieldName.HEADERS) 3 else 1,
        supportingText = field.hint.ifBlank { null },
        clearButton = false,
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    )
}
