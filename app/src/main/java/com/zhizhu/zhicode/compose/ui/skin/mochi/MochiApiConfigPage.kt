package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.zhizhu.zhicode.compose.BuildConfig
import com.zhizhu.zhicode.compose.model.ApiConfigState
import com.zhizhu.zhicode.compose.model.ApiProfile
import com.zhizhu.zhicode.compose.model.ApiProfileDraft
import com.zhizhu.zhicode.compose.model.ApiProtocol
import com.zhizhu.zhicode.compose.model.COMPACT_PERCENT_MAX
import com.zhizhu.zhicode.compose.model.COMPACT_PERCENT_MIN
import com.zhizhu.zhicode.compose.model.ModelOption
import com.zhizhu.zhicode.compose.ui.ProviderBrandIconBox
import com.zhizhu.zhicode.pi.PiCatalogAndPresets
import com.zhizhu.zhicode.pi.PiModelConfig
import com.zhizhu.zhicode.pi.PiProviderPreset
import com.zhizhu.zhicode.pi.PiThinkingLevel
import com.zhizhu.zhicode.pi.resolveSupportedThinkingLevels
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiSearchBar
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

private const val ZCODE_GATEWAY = "https://zcode.z.ai/api/v1/zcode-plan"
private const val ZCODE_HEADERS_JSON = """{"X-ZCode-App-Version":"3.14.3"}"""

@Composable
fun MochiApiConfigPage(
    config: ApiConfigState?,
    onDismiss: () -> Unit,
    onNew: () -> Unit,
    onEdit: (ApiProfile) -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDraftChange: ((ApiProfileDraft) -> ApiProfileDraft) -> Unit,
    onSave: () -> Unit,
    onCancelForm: () -> Unit,
    onApplyPreset: (PiProviderPreset) -> Unit,
    onFetchDraftModels: suspend (ApiProfileDraft) -> Result<List<ModelOption>>,
    onUpdateContextAndPrompt: (Boolean, Int, String) -> Unit,
    onOpenPrompts: () -> Unit,
) {
    if (config == null || (config.standalone && config.form == null)) return
    val form = config.form
    when {
        form == null -> ApiProfileListStage(
            config = config,
            onDismiss = onDismiss,
            onNew = onNew,
            onEdit = onEdit,
            onSelect = onSelect,
            onUpdateContextAndPrompt = onUpdateContextAndPrompt,
            onOpenPrompts = onOpenPrompts,
        )

        form.isEditing || !form.pickingPreset -> ApiProfileFormStage(
            draft = form,
            onBack = {
                if (form.isEditing) {
                    if (config.standalone) onDismiss() else onCancelForm()
                } else {
                    onDraftChange { it.copy(pickingPreset = true) }
                }
            },
            onChange = onDraftChange,
            onSave = onSave,
            onDelete = onDelete,
            onFetchDraftModels = onFetchDraftModels,
            onSwitchPreset = { onDraftChange { it.copy(pickingPreset = true) } },
        )

        else -> PresetStage(
            selectedPresetId = form.presetId,
            onBack = { if (config.standalone) onDismiss() else onCancelForm() },
            onPick = onApplyPreset,
        )
    }
}

@Composable
private fun ApiProfileListStage(
    config: ApiConfigState,
    onDismiss: () -> Unit,
    onNew: () -> Unit,
    onEdit: (ApiProfile) -> Unit,
    onSelect: (String) -> Unit,
    onUpdateContextAndPrompt: (Boolean, Int, String) -> Unit,
    onOpenPrompts: () -> Unit,
) {
    MochiLazyCompactTitleScaffold(
        title = "供应商与模型",
        navigationIcon = { MochiBackButton(onClick = onDismiss) },
        actions = { MochiBarButton(text = "新增", onClick = onNew) },
    ) {
        item {
            MochiListSection(header = "已配置供应商") {
                when {
                    config.loading -> MochiListRow(title = "正在读取配置…", loading = true)
                    config.profiles.isEmpty() -> Text(
                        text = "还没有供应商配置。点右上角「新增」选择自定义供应商或主流预设，API Key 会存进系统加密存储。",
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )

                    else -> {
                        MochiListPickerRow(
                            title = "当前使用",
                            options = config.profiles.map { it.name }.toImmutableList(),
                            selectedIndex = config.profiles.indexOfFirst { it.id == config.activeId }
                                .coerceAtLeast(0),
                            onSelect = { index ->
                                config.profiles.getOrNull(index)?.let { profile -> onSelect(profile.id) }
                            },
                        )
                        config.profiles.forEach { profile ->
                            MochiListRow(
                                title = profile.name,
                                subtitle = "${profile.summary} · 已配 ${profile.effectiveModels().size} 个模型",
                                value = if (profile.id == config.activeId) "使用中" else null,
                                chevron = true,
                                leading = {
                                    ProviderBrandIconBox(
                                        icon = PiCatalogAndPresets.resolveIconKey(
                                            profile.providerKey,
                                            profile.name,
                                        ),
                                        name = profile.name,
                                        size = 28.dp,
                                    )
                                },
                                onClick = { onEdit(profile) },
                            )
                        }
                    }
                }
            }
        }

        item {
            MochiListSection(header = "上下文与提示词") {
                MochiListRow(
                    title = "上下文压缩",
                    subtitle = "对话接近窗口上限时摘要历史",
                    trailing = {
                        MochiSwitch(
                            checked = config.autoCompact,
                            onCheckedChange = { enabled ->
                                onUpdateContextAndPrompt(
                                    enabled,
                                    config.autoCompactPercent,
                                    config.customSystemPrompt,
                                )
                            },
                        )
                    },
                )
                if (config.autoCompact) {
                    var percent by remember(config.autoCompactPercent) {
                        mutableStateOf(config.autoCompactPercent.toFloat())
                    }
                    MochiListSliderRow(
                        value = percent,
                        onValueChange = { percent = it },
                        onValueChangeFinished = {
                            onUpdateContextAndPrompt(
                                config.autoCompact,
                                percent.toInt(),
                                config.customSystemPrompt,
                            )
                        },
                        valueRange = COMPACT_PERCENT_MIN.toFloat()..COMPACT_PERCENT_MAX.toFloat(),
                        steps = COMPACT_PERCENT_MAX - COMPACT_PERCENT_MIN - 1,
                        title = "自动压缩上限",
                        valueText = "${percent.toInt()}%",
                        supportingText = "达到当前模型上下文窗口的 ${percent.toInt()}% 时触发压缩",
                    )
                }
                MochiListRow(
                    title = "提示词模板",
                    subtitle = "自定义 /init、压缩摘要与开场段；留空即用默认",
                    chevron = true,
                    leading = { MochiIonicon("document-text", style = MochiIconStyle.Filled) },
                    onClick = onOpenPrompts,
                )
            }
        }

        item {
            MochiListSection(header = "自定义头部提示词") {
                MochiTextField(
                    value = config.customSystemPrompt,
                    onValueChange = { text ->
                        onUpdateContextAndPrompt(config.autoCompact, config.autoCompactPercent, text)
                    },
                    placeholder = "随请求发送，下一任务生效；不能覆盖安全规则，勿填密钥。",
                    singleLine = false,
                    maxLines = 6,
                    clearButton = false,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }
    }
}

private enum class PresetTab(val label: String) {
    ALL("全部"),
    OFFICIAL("官方"),
    CLOUD("云厂商"),
    LOCAL("本地"),
    AGGREGATOR("聚合 / 三方");

    fun matches(category: String): Boolean = when (this) {
        ALL -> true
        OFFICIAL -> category == "official" || category == "cn_official"
        CLOUD -> category == "cloud_provider"
        LOCAL -> category == "local"
        AGGREGATOR -> category == "aggregator" || category == "third_party"
    }
}

@Composable
private fun PresetStage(
    selectedPresetId: String,
    onBack: () -> Unit,
    onPick: (PiProviderPreset) -> Unit,
) {
    val customPreset = remember {
        PiCatalogAndPresets.presets.firstOrNull { it.isCustom } ?: PiCatalogAndPresets.presets.first()
    }
    val builtIn = remember { PiCatalogAndPresets.presets.filter { !it.isCustom } }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(PresetTab.ALL) }

    val filtered = remember(builtIn, query, tab) {
        val needle = query.trim().lowercase()
        builtIn.filter { preset ->
            tab.matches(preset.category) && (
                needle.isEmpty() ||
                    preset.name.lowercase().contains(needle) ||
                    preset.providerKey.lowercase().contains(needle) ||
                    preset.baseUrl.lowercase().contains(needle) ||
                    preset.api.label.lowercase().contains(needle)
                )
        }
    }
    val rows = remember(filtered) { filtered.chunked(2) }

    MochiLazyCompactTitleScaffold(
        title = "选择供应商模板",
        navigationIcon = { MochiBackButton(onClick = onBack) },
    ) {
        item {
            MochiListSection {
                MochiListRow(
                    title = "自定义供应商",
                    subtitle = "手动配置接口协议、Base URL、API Key 与模型及思考档位",
                    leading = { MochiIonicon("options", style = MochiIconStyle.Filled) },
                    chevron = true,
                    onClick = { onPick(customPreset) },
                )
            }
        }

        item {
            MochiSearchBar(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = "搜索名称、域名或协议",
            )
        }

        item {
            MochiChipGroup {
                PresetTab.entries.forEach { entry ->
                    MochiChip(entry.label, selected = entry == tab, onClick = { tab = entry })
                }
            }
        }

        item { MochiListSectionFooter("内置供应商预设共 ${builtIn.size} 个，按分类筛选。") }

        if (rows.isEmpty()) {
            item { MochiListSectionFooter("未找到匹配的预设，可点顶部「自定义供应商」手动创建。") }
        } else {
            items(rows) { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        PresetCard(
                            preset = preset,
                            selected = preset.id == selectedPresetId,
                            onClick = { onPick(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowPresets.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: PiProviderPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val domain = remember(preset.baseUrl) {
        preset.baseUrl.removePrefix("https://").removePrefix("http://")
            .substringBefore('/').ifBlank { preset.api.label }
    }
    MochiListCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderBrandIconBox(icon = preset.icon, name = preset.name, size = 30.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = preset.name,
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = domain,
                    style = MochiTheme.textStyles.bodySmall,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                MochiIonicon("checkmark", tint = MochiTheme.colorScheme.primary, size = 18.dp)
            }
        }
    }
}

@Composable
private fun ApiProfileFormStage(
    draft: ApiProfileDraft,
    onBack: () -> Unit,
    onChange: ((ApiProfileDraft) -> ApiProfileDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: (String) -> Unit,
    onFetchDraftModels: suspend (ApiProfileDraft) -> Result<List<ModelOption>>,
    onSwitchPreset: () -> Unit,
) {
    var allowCleartext by remember(draft.id) {
        mutableStateOf(draft.baseUrl.startsWith("http://", ignoreCase = true))
    }
    var nameTouched by remember(draft.id) { mutableStateOf(false) }
    var baseUrlTouched by remember(draft.id) { mutableStateOf(false) }
    var expandedModels by remember(draft.id) {
        mutableStateOf(draft.models.firstOrNull()?.let { setOf(it.id) } ?: emptySet())
    }
    var advancedExpanded by remember(draft.id) { mutableStateOf(false) }
    var fetching by remember(draft.id) { mutableStateOf(false) }
    var fetchStatus by remember(draft.id) { mutableStateOf("") }
    var fetchedModels by remember(draft.id) { mutableStateOf<List<ModelOption>>(emptyList()) }
    var showAllFetched by remember(draft.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val protocols = remember {
        ApiProtocol.entries.filter { !it.debugOnly || BuildConfig.DEBUG }
    }

    LaunchedEffect(draft.baseUrl) {
        val url = draft.baseUrl
        if (url.startsWith("http://", ignoreCase = true)) {
            allowCleartext = true
        } else if (url.startsWith("https://", ignoreCase = true)) {
            allowCleartext = false
        }
    }

    MochiLazyCompactTitleScaffold(
        title = if (draft.isEditing) "编辑供应商" else "新增供应商",
        navigationIcon = { MochiBackButton(onClick = onBack) },
        actions = {
            MochiBarButton(text = "保存", enabled = draft.saveable, onClick = onSave)
        },
    ) {
        if (!draft.isEditing) {
            item {
                val activePreset = PiCatalogAndPresets.presets.firstOrNull { it.id == draft.presetId }
                MochiListSection(header = "当前模板") {
                    MochiListRow(
                        title = activePreset?.name ?: "自定义供应商",
                        subtitle = activePreset?.takeIf { !it.isCustom }?.api?.label,
                        leading = {
                            ProviderBrandIconBox(
                                icon = activePreset?.icon.orEmpty(),
                                name = activePreset?.name ?: "自定义",
                                size = 28.dp,
                            )
                        },
                        value = "更换",
                        chevron = true,
                        onClick = onSwitchPreset,
                    )
                }
            }
        }

        item {
            MochiListSection(header = "基本连接") {
                MochiTextField(
                    value = draft.providerKey,
                    onValueChange = { value ->
                        val cleaned = value.lowercase().replace(Regex("[^a-z0-9-]"), "")
                        onChange { it.copy(providerKey = cleaned) }
                    },
                    placeholder = "Pi Provider Key（小写字母/数字/连字符，留空自动派生）",
                    singleLine = true,
                    clearButton = false,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
                MochiTextField(
                    value = draft.name,
                    onValueChange = { value ->
                        nameTouched = true
                        onChange { it.copy(name = value) }
                    },
                    placeholder = "供应商显示名称",
                    singleLine = true,
                    error = if (nameTouched) draft.nameError else null,
                    clearButton = false,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
                MochiListPickerRow(
                    title = "接口格式",
                    options = protocols.map { it.label }.toImmutableList(),
                    selectedIndex = protocols.indexOf(draft.protocol).coerceAtLeast(0),
                    onSelect = { index ->
                        protocols.getOrNull(index)?.let { protocol ->
                            onChange { current ->
                                if (protocol == ApiProtocol.ZCODE && current.baseUrl.isBlank()) {
                                    baseUrlTouched = true
                                    current.copy(
                                        protocol = protocol,
                                        baseUrl = ZCODE_GATEWAY,
                                        extraHeaders = ZCODE_HEADERS_JSON,
                                    )
                                } else {
                                    current.copy(protocol = protocol)
                                }
                            }
                        }
                    },
                )
                MochiTextField(
                    value = draft.apiKey,
                    onValueChange = { value -> onChange { it.copy(apiKey = value) } },
                    placeholder = when {
                        draft.isEditing -> "API Key（留空 = 沿用原密钥）"
                        draft.protocol == ApiProtocol.ZCODE -> "ZCode 授权码"
                        else -> "API Key"
                    },
                    secure = true,
                    singleLine = true,
                    clearButton = false,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
                MochiTextField(
                    value = draft.baseUrl,
                    onValueChange = { value ->
                        baseUrlTouched = true
                        onChange { it.copy(baseUrl = value) }
                    },
                    placeholder = if (draft.protocol == ApiProtocol.BEDROCK_CONVERSE_STREAM) {
                        "Base URL（Bedrock 可留空）"
                    } else {
                        "Base URL"
                    },
                    singleLine = true,
                    error = if (baseUrlTouched) draft.baseUrlError else null,
                    clearButton = false,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
                if (draft.protocol == ApiProtocol.ZCODE) {
                    MochiListRow(
                        title = "重置为 ZCode 默认值",
                        subtitle = "恢复默认网关地址与版本请求头",
                        onClick = {
                            baseUrlTouched = true
                            onChange {
                                it.copy(baseUrl = ZCODE_GATEWAY, extraHeaders = ZCODE_HEADERS_JSON)
                            }
                        },
                    )
                }
                MochiListRow(
                    title = "允许明文 HTTP",
                    subtitle = if (allowCleartext) "当前地址走 http（不加密）" else "仅使用 https",
                    trailing = {
                        MochiSwitch(
                            checked = allowCleartext,
                            onCheckedChange = { checked ->
                                allowCleartext = checked
                                onChange { current ->
                                    val url = current.baseUrl
                                    when {
                                        checked && url.startsWith("https://", ignoreCase = true) ->
                                            current.copy(baseUrl = "http://" + url.drop(8))

                                        !checked && url.startsWith("http://", ignoreCase = true) ->
                                            current.copy(baseUrl = "https://" + url.drop(7))

                                        else -> current
                                    }
                                }
                            },
                        )
                    },
                )
            }
        }

        item {
            MochiListSection(header = "模型配置") {
                MochiListRow(
                    title = "获取模型",
                    subtitle = if (fetching) "正在从端点请求模型列表…" else "按当前 Base URL 与密钥拉取可用模型",
                    value = if (fetching) "拉取中" else null,
                    onClick = {
                        if (!fetching) {
                            fetching = true
                            fetchStatus = "正在从端点请求模型列表…"
                            scope.launch {
                                val result = onFetchDraftModels(draft)
                                val models = result.getOrNull()
                                fetching = false
                                if (models == null) {
                                    fetchStatus = result.exceptionOrNull()?.message ?: "拉取失败"
                                } else {
                                    fetchedModels = models
                                    showAllFetched = false
                                    fetchStatus = if (models.isEmpty()) {
                                        "端点未返回可用模型，请手动添加"
                                    } else {
                                        "从端点获取到 ${models.size} 个模型"
                                    }
                                }
                            }
                        }
                    },
                )
                MochiListRow(
                    title = "添加模型",
                    subtitle = if (draft.models.isEmpty()) "尚未添加模型" else "已添加 ${draft.models.size} 个",
                    onClick = {
                        val suffix = draft.models.size + 1
                        val freshId = if (draft.models.none { it.id == "new-model-$suffix" }) {
                            "new-model-$suffix"
                        } else {
                            "model-${System.currentTimeMillis() % 10000}"
                        }
                        val fresh = PiModelConfig(
                            id = freshId,
                            name = "",
                            reasoning = true,
                            supportsImage = true,
                        )
                        onChange { current ->
                            current.copy(
                                models = current.models + fresh,
                                model = current.model.ifBlank { fresh.id },
                            )
                        }
                        expandedModels = expandedModels + fresh.id
                    },
                )

                draft.models.forEachIndexed { index, model ->
                    val isExpanded = model.id in expandedModels
                    val isDefault = model.id == draft.model.trim()
                    val levels = resolveSupportedThinkingLevels(model)
                    MochiListRow(
                        title = model.name.ifBlank { model.id } + if (isDefault) "（默认）" else "",
                        subtitle = buildString {
                            append(model.id).append(" · ")
                            append(if (model.reasoning) "推理(${levels.joinToString("/") { it.id }})" else "非推理")
                            append(" · ")
                            append(if (model.supportsImage) "视觉" else "纯文本")
                            append(" · ")
                            append("${model.contextWindow / 1000}K/${model.maxTokens / 1000}K")
                        },
                        value = if (isDefault) "默认" else "设为默认",
                        chevron = !isExpanded,
                        onClick = {
                            expandedModels = if (isExpanded) {
                                expandedModels - model.id
                            } else {
                                expandedModels + model.id
                            }
                        },
                    )
                    if (isExpanded) {
                        ModelEditor(
                            model = model,
                            isDefault = isDefault,
                            onSetDefault = { onChange { it.copy(model = model.id) } },
                            onDelete = {
                                expandedModels = expandedModels - model.id
                                onChange { current ->
                                    val next = current.models.filterIndexed { i, _ -> i != index }
                                    val nextDefault = if (current.model.trim() == model.id) {
                                        next.firstOrNull()?.id.orEmpty()
                                    } else {
                                        current.model
                                    }
                                    current.copy(models = next, model = nextDefault)
                                }
                            },
                            onUpdate = { updated ->
                                if (updated.id != model.id) {
                                    expandedModels = expandedModels - model.id + updated.id
                                }
                                val wasDefault = draft.model.trim() == model.id
                                onChange { current ->
                                    current.copy(
                                        models = current.models.mapIndexed { i, existing ->
                                            if (i == index) updated else existing
                                        },
                                        model = if (wasDefault) updated.id else current.model,
                                    )
                                }
                            },
                        )
                    }
                }

                if (fetchStatus.isNotBlank()) {
                    Text(
                        text = fetchStatus,
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (fetchedModels.isNotEmpty()) {
                    val configuredIds = draft.models.mapTo(HashSet()) { it.id }
                    val visibleFetched = if (showAllFetched) fetchedModels else fetchedModels.take(15)
                    visibleFetched.forEach { option ->
                        val added = option.id in configuredIds
                        MochiListRow(
                            title = option.displayName,
                            subtitle = if (added) "${option.id} · 已在列表里" else option.id,
                            value = if (added) "已添加" else "添加",
                            onClick = {
                                if (!added) {
                                    val inferred = PiCatalogAndPresets.inferModelConfig(
                                        id = option.id,
                                        displayName = option.displayName,
                                        api = draft.protocol.toPiFormat(),
                                    )
                                    onChange { current ->
                                        if (current.models.any { it.id == option.id }) {
                                            current
                                        } else {
                                            current.copy(
                                                models = current.models + inferred,
                                                model = current.model.ifBlank { option.id },
                                            )
                                        }
                                    }
                                    expandedModels = expandedModels + option.id
                                }
                            },
                        )
                    }
                    if (!showAllFetched && fetchedModels.size > 15) {
                        MochiListRow(
                            title = "展开剩余 ${fetchedModels.size - 15} 个模型",
                            onClick = { showAllFetched = true },
                        )
                    }
                }
            }
        }

        item {
            MochiListSection(header = "高级选项") {
                MochiListRow(
                    title = "自定义请求头与兼容性参数",
                    subtitle = if (advancedExpanded) "headers 键值对与 compat JSON" else "点击展开",
                    chevron = !advancedExpanded,
                    onClick = { advancedExpanded = !advancedExpanded },
                )
                if (advancedExpanded) {
                    Text(
                        text = "请求头 (headers)",
                        style = MochiTheme.textStyles.bodySmall,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    val headers = remember(draft.extraHeaders) { parseHeaders(draft.extraHeaders) }
                    headers.forEachIndexed { index, (key, value) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MochiTextField(
                                value = key,
                                onValueChange = { nextKey ->
                                    val next = headers.toMutableList()
                                    next[index] = nextKey to value
                                    onChange { it.copy(extraHeaders = serializeHeaders(next)) }
                                },
                                placeholder = "Header 名",
                                singleLine = true,
                                clearButton = false,
                                modifier = Modifier.weight(1f),
                            )
                            MochiTextField(
                                value = value,
                                onValueChange = { nextValue ->
                                    val next = headers.toMutableList()
                                    next[index] = key to nextValue
                                    onChange { it.copy(extraHeaders = serializeHeaders(next)) }
                                },
                                placeholder = "值",
                                singleLine = true,
                                clearButton = false,
                                modifier = Modifier.weight(1f),
                            )
                            MochiBarButton(
                                text = "删除",
                                onClick = {
                                    val next = headers.filterIndexed { i, _ -> i != index }
                                    onChange { it.copy(extraHeaders = serializeHeaders(next)) }
                                },
                            )
                        }
                    }
                    MochiListRow(
                        title = "添加请求头",
                        onClick = {
                            val next = headers + ("X-Custom-Header" to "")
                            onChange { it.copy(extraHeaders = serializeHeaders(next)) }
                        },
                    )
                    MochiTextField(
                        value = draft.compatJson,
                        onValueChange = { value -> onChange { it.copy(compatJson = value) } },
                        placeholder = "兼容性 compat (JSON，如 {\"thinkingFormat\":\"deepseek\"})",
                        singleLine = false,
                        maxLines = 4,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }
        }

        if (draft.isEditing) {
            item {
                MochiListSection(header = "危险操作") {
                    MochiListRow(
                        title = "删除这个供应商",
                        subtitle = "配置与已保存的密钥一并删除",
                        destructive = true,
                        onClick = { draft.id?.let(onDelete) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelEditor(
    model: PiModelConfig,
    isDefault: Boolean,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (PiModelConfig) -> Unit,
) {
    var contextInput by remember(model.id, model.contextWindow) {
        mutableStateOf(model.contextWindow.toString())
    }
    var maxTokensInput by remember(model.id, model.maxTokens) {
        mutableStateOf(model.maxTokens.toString())
    }
    var openedLevel by remember(model.id) { mutableStateOf<PiThinkingLevel?>(null) }
    var addingLevel by remember(model.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MochiTextField(
            value = model.id,
            onValueChange = { raw -> onUpdate(model.copy(id = raw.trim())) },
            placeholder = "模型 ID（如 deepseek-chat / claude-sonnet-4-6）",
            singleLine = true,
            clearButton = false,
            modifier = Modifier.fillMaxWidth(),
        )
        MochiTextField(
            value = model.name,
            onValueChange = { onUpdate(model.copy(name = it)) },
            placeholder = "显示名称（可留空同 ID）",
            singleLine = true,
            clearButton = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MochiTextField(
                value = contextInput,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    contextInput = digits
                    digits.toIntOrNull()?.takeIf { it >= PiModelConfig.MIN_CONTEXT_WINDOW }?.let {
                        onUpdate(model.copy(contextWindow = it))
                    }
                },
                placeholder = "上下文窗口",
                singleLine = true,
                clearButton = false,
                modifier = Modifier.weight(1f),
            )
            MochiTextField(
                value = maxTokensInput,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    maxTokensInput = digits
                    digits.toIntOrNull()?.takeIf { it >= PiModelConfig.MIN_MAX_TOKENS }?.let {
                        onUpdate(model.copy(maxTokens = it))
                    }
                },
                placeholder = "最大输出",
                singleLine = true,
                clearButton = false,
                modifier = Modifier.weight(1f),
            )
        }
    }

    MochiListRow(
        title = "支持推理",
        trailing = {
            MochiSwitch(
                checked = model.reasoning,
                onCheckedChange = { on -> onUpdate(model.copy(reasoning = on)) },
            )
        },
    )
    MochiListRow(
        title = "支持图片输入",
        trailing = {
            MochiSwitch(
                checked = model.supportsImage,
                onCheckedChange = { on -> onUpdate(model.copy(supportsImage = on)) },
            )
        },
    )

    if (model.reasoning) {
        val configured = PiThinkingLevel.entries.filter { it in model.thinkingLevelMap }
        val remaining = PiThinkingLevel.entries.filter { it !in model.thinkingLevelMap }
        MochiListRow(
            title = "推理档位映射",
            subtitle = if (configured.isEmpty()) "默认支持 off / minimal / low / medium / high" else "已自定义 ${configured.size} 项",
            value = if (addingLevel) "收起" else "添加",
            onClick = { addingLevel = !addingLevel },
        )
        if (addingLevel) {
            remaining.forEach { level ->
                MochiListRow(
                    title = "添加 ${level.id}",
                    onClick = {
                        addingLevel = false
                        onUpdate(
                            model.copy(
                                thinkingLevelMap = model.thinkingLevelMap +
                                    (level to if (level == PiThinkingLevel.OFF) null else level.id),
                            ),
                        )
                    },
                )
            }
        }
        configured.forEach { level ->
            val mapped = model.thinkingLevelMap[level]
            val opened = openedLevel == level
            MochiListRow(
                title = level.id,
                subtitle = mapped ?: "已禁用（不发这个档位）",
                value = if (opened) "收起" else "编辑",
                onClick = { openedLevel = if (opened) null else level },
            )
            if (opened) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MochiTextField(
                        value = mapped.orEmpty(),
                        onValueChange = { value ->
                            onUpdate(
                                model.copy(thinkingLevelMap = model.thinkingLevelMap + (level to value)),
                            )
                        },
                        placeholder = "映射发送值（如 none / high / HIGH）",
                        singleLine = true,
                        clearButton = false,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MochiListRow(
                        title = if (mapped == null) "改为发送值" else "改为禁用（null）",
                        onClick = {
                            onUpdate(
                                model.copy(
                                    thinkingLevelMap = model.thinkingLevelMap +
                                        (level to if (mapped == null) level.id else null),
                                ),
                            )
                        },
                    )
                    MochiListRow(
                        title = "移除这一档",
                        destructive = true,
                        onClick = {
                            openedLevel = null
                            onUpdate(model.copy(thinkingLevelMap = model.thinkingLevelMap - level))
                        },
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        MochiTextField(
            value = model.compatJson,
            onValueChange = { onUpdate(model.copy(compatJson = it)) },
            placeholder = "模型兼容性 compat (JSON，可留空)",
            singleLine = false,
            maxLines = 3,
            clearButton = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (!isDefault) {
        MochiListRow(title = "设为默认模型", onClick = onSetDefault)
    }
    MochiListRow(title = "删除这个模型", destructive = true, onClick = onDelete)
}

private fun parseHeaders(rawJson: String): List<Pair<String, String>> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return emptyList()
    val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
    return buildList {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            add(key to obj.optString(key, ""))
        }
    }
}

private fun serializeHeaders(items: List<Pair<String, String>>): String {
    val nonEmpty = items.filter { it.first.isNotBlank() }
    if (nonEmpty.isEmpty()) return ""
    val obj = JSONObject()
    for ((key, value) in nonEmpty) {
        obj.put(key.trim(), value)
    }
    return obj.toString()
}
