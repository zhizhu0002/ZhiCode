package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text as M3eText
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.data.ApiConfigStore
import com.zhizhu.zhicode.compose.model.ApiProfile
import com.zhizhu.zhicode.compose.model.MAX_CONCURRENT_SUBAGENTS
import com.zhizhu.zhicode.compose.model.MIN_CONCURRENT_SUBAGENTS
import com.zhizhu.zhicode.compose.model.SettingsDraft
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiIndeterminateBar
import com.zhizhu.zhicode.compose.ui.dialogs.DialogShell
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideInsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideOutsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.PrimaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.SecondaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiDialogWidth
import com.zhizhu.zhicode.compose.ui.pages.LocalZhiPageSet
import com.zhizhu.zhicode.compose.ui.pages.ProviderIcon
import com.zhizhu.zhicode.compose.ui.pages.ProviderRow
import com.zhizhu.zhicode.compose.ui.pages.providerColors
import com.zhizhu.zhicode.compose.ui.skinMotion
import com.zhizhu.zhicode.compose.ui.skin.m3e.Material3ExpressivePageSet
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eDialogShell
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eIntDialogRow
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eNavigationRow
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSegmentedColumn
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSubPageScaffold
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSwitchRow
import com.zhizhu.zhicode.pi.PiSubagentSettings
import com.zhizhu.zhicode.pi.resolveMenuThinkingLevels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import java.io.IOException

@Composable
internal fun SubagentSettingsPage(
    draft: SettingsDraft?,
    onChange: (SettingsDraft) -> Unit,
    onBack: () -> Unit,
) {
    if (draft == null) return
    if (LocalZhiPageSet.current === Material3ExpressivePageSet) {
        M3eSubPageScaffold(title = "子 Agent", onBack = onBack) { padding, _ ->
            LazyColumn(contentPadding = padding) {
                item {
                    M3eSegmentedColumn { SubagentSettingsRows(draft, onChange, expressive = true) }
                }
            }
        }
    } else {
        SettingsSubPage(title = "子 Agent", onBack = onBack) {
            SettingsGroup { SubagentSettingsRows(draft, onChange, expressive = false) }
        }
    }
}

@Composable
private fun SubagentSettingsRows(draft: SettingsDraft, onChange: (SettingsDraft) -> Unit, expressive: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showInstall by remember { mutableStateOf(false) }
    val progress = remember { MutableStateFlow("") }
    val enabled by produceState<Boolean?>(null, revision) {
        value = withContext(Dispatchers.IO) { PiSubagentSettings.isEnabled() }
    }
    val toggle: (Boolean) -> Unit = { next ->
        if (!loading) {
            loading = true
            error = ""
            showInstall = next
            progress.value = "正在检查安装状态…"
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        PiSubagentSettings.setEnabled(context, next) { progress.value = it.take(240) }
                    }
                    showInstall = false
                } catch (failure: IllegalStateException) {
                    error = failure.message.orEmpty().ifBlank { "子 Agent 设置未能保存" }
                } catch (failure: IOException) {
                    error = failure.message.orEmpty().ifBlank { "子 Agent 插件安装失败" }
                } finally {
                    loading = false
                    revision++
                }
            }
        }
    }
    val summary = when {
        loading -> "正在配置…"
        error.isNotBlank() -> error
        enabled == true -> "可查看和搜索文件，不能修改文件或执行命令"
        else -> "首次开启自动安装"
    }
    val totalCount = if (enabled == true) 3 else 1
    if (expressive) {
        M3eSwitchRow(0, totalCount, "启用子 Agent", enabled == true, toggle, summary, ZhiIcons.tune, enabled = enabled != null && !loading)
    } else {
        SettingsToggle("启用子 Agent", enabled == true, toggle, summary, enabled = enabled != null && !loading, icon = ZhiIcons.tune)
    }
    if (enabled == true) {
        SubagentModelRow(expressive, totalCount)
        val update = { value: Int -> onChange(draft.copy(maxConcurrentSubagents = value)) }
        if (expressive) {
            M3eIntDialogRow(
                index = 2,
                count = totalCount,
                title = "最大并发数",
                value = draft.maxConcurrentSubagents,
                min = MIN_CONCURRENT_SUBAGENTS,
                max = MAX_CONCURRENT_SUBAGENTS,
                parse = { it.trim().toIntOrNull() },
                onValueChange = update,
                icon = ZhiIcons.tune,
            )
        } else {
            SettingsIntField(
                title = "最大并发数",
                value = draft.maxConcurrentSubagents,
                min = MIN_CONCURRENT_SUBAGENTS,
                max = MAX_CONCURRENT_SUBAGENTS,
                parse = { it.trim().toIntOrNull() },
                onValueChange = update,
                icon = ZhiIcons.tune,
                plate = SettingsPlateColors.purple,
            )
        }
    }
    SubagentInstallDialog(
        expressive = expressive,
        show = showInstall,
        progress = progress,
        error = error,
        onDismiss = { if (!loading) showInstall = false },
        onRetry = { toggle(true) },
    )
}

@Composable
private fun SubagentInstallDialog(
    expressive: Boolean,
    show: Boolean,
    progress: MutableStateFlow<String>,
    error: String,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    if (!show) return
    val message by progress.collectAsState()
    val installing = error.isEmpty()
    val title = if (installing) "正在启用子 Agent" else "启用子 Agent 失败"
    val detail = if (installing) message else error
    if (expressive) {
        M3eDialogShell(
            title = title,
            prompt = detail,
            onDismissRequest = onDismiss,
            actions = {
                if (!installing) {
                    TextButton(onClick = onDismiss) { M3eText("关闭") }
                    TextButton(onClick = onRetry) { M3eText("重试") }
                }
            },
            body = if (installing) ({ LinearProgressIndicator(Modifier.fillMaxWidth()) }) else null,
        )
    } else {
        OverlayDialog(
            show = show,
            onDismissRequest = onDismiss,
            largeScreen = true,
            maxWidth = ZhiDialogWidth.Compact,
            outsideMargin = DialogWideOutsideMargin,
            insideMargin = DialogWideInsideMargin,
            renderInRootScaffold = false,
        ) {
            DialogShell(
                title = title,
                prompt = { Text(detail) },
                actions = {
                    if (!installing) {
                        SecondaryButton(text = "关闭", onClick = onDismiss)
                        PrimaryButton(text = "重试", onClick = onRetry)
                    }
                },
            ) {
                if (installing) ZhiIndeterminateBar()
            }
        }
    }
}

@Composable
private fun SubagentModelRow(expressive: Boolean, totalCount: Int) {
    val context = LocalContext.current
    val loaded by produceState<Pair<PiSubagentSettings.Selection, List<ApiProfile>>?>(null, context) {
        value = withContext(Dispatchers.IO) {
            PiSubagentSettings(context).read() to ApiConfigStore.read(context).profiles
        }
    }
    var edited by remember(context) { mutableStateOf<PiSubagentSettings.Selection?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    val (saved, profiles) = loaded ?: return
    val selection = edited ?: saved
    val provider = profiles.firstOrNull { it.id == selection.profileId }
    val model = provider?.resolveModel(selection.modelId)
    val inherit = "跟随当前会话"
    val label = when {
        selection.profileId.isEmpty() -> inherit
        provider == null || model == null -> "所选模型不可用"
        else -> listOfNotNull(
            provider.name,
            model.name,
            selection.thinking?.takeIf { it in resolveMenuThinkingLevels(model) }?.let {
                model.thinkingLevelMap[it] ?: it.id
            },
        ).joinToString(" · ")
    }
    val open = { showPicker = true }
    if (expressive) {
        M3eNavigationRow(1, totalCount, "子 Agent 模型", summary = label, icon = ZhiIcons.memory, onClick = open)
    } else {
        SettingsEntry("子 Agent 模型", label, open, icon = ZhiIcons.memory, plate = SettingsPlateColors.purple)
    }

    if (showPicker) {
        SubagentModelPicker(
            expressive = expressive,
            profiles = profiles,
            selection = selection,
            onDismiss = { showPicker = false },
            onSelect = {
                PiSubagentSettings(context).save(it)
                edited = it
                showPicker = false
            },
        )
    }
}

@Composable
private fun SubagentModelPicker(
    expressive: Boolean,
    profiles: List<ApiProfile>,
    selection: PiSubagentSettings.Selection,
    onDismiss: () -> Unit,
    onSelect: (PiSubagentSettings.Selection) -> Unit,
) {
    var expandedProviderId by remember { mutableStateOf<String?>(null) }
    val content: @Composable () -> Unit = {
        SubagentPickerRow(
            title = "跟随当前会话",
            checked = selection.profileId.isEmpty(),
            onClick = { onSelect(PiSubagentSettings.Selection()) },
        )
        profiles.forEach { profile ->
            key(profile.id) {
                SubagentProviderSection(
                    profile = profile,
                    selection = selection,
                    providerOpen = expandedProviderId == profile.id,
                    onToggle = { expandedProviderId = profile.id.takeUnless { it == expandedProviderId } },
                    onSelect = onSelect,
                )
            }
        }
    }
    if (expressive) {
        M3eDialogShell(
            title = "子 Agent 模型",
            onDismissRequest = onDismiss,
            actions = { TextButton(onClick = onDismiss) { M3eText("关闭") } },
            body = content,
        )
    } else {
        OverlayDialog(
            show = true,
            onDismissRequest = onDismiss,
            largeScreen = true,
            maxWidth = ZhiDialogWidth.Regular,
            outsideMargin = DialogWideOutsideMargin,
            insideMargin = DialogWideInsideMargin,
            renderInRootScaffold = false,
        ) {
            DialogShell(
                title = "子 Agent 模型",
                actions = { SecondaryButton(text = "关闭", onClick = onDismiss) },
                bodyMaxHeight = 440.dp,
                body = content,
            )
        }
    }
}

@Composable
private fun SubagentProviderSection(
    profile: ApiProfile,
    selection: PiSubagentSettings.Selection,
    providerOpen: Boolean,
    onToggle: () -> Unit,
    onSelect: (PiSubagentSettings.Selection) -> Unit,
) {
    var expandedModel by remember { mutableStateOf<String?>(null) }
    val models = profile.effectiveModels()
    val providerSelected = selection.profileId == profile.id
    SubagentPickerRow(
        title = profile.name,
        summary = "暂无模型".takeIf { models.isEmpty() },
        checked = providerSelected,
        expanded = providerOpen.takeIf { models.isNotEmpty() },
        onClick = onToggle.takeIf { models.isNotEmpty() },
    )
    if (providerOpen) {
        SubagentPickerChildren {
            models.forEach { model ->
                val levels = resolveMenuThinkingLevels(model)
                val canExpand = model.reasoning && levels.isNotEmpty()
                val modelOpen = expandedModel == model.id
                val modelSelected = providerSelected && selection.modelId == model.id
                SubagentPickerRow(
                    title = model.name,
                    summary = model.id.takeIf { it != model.name },
                    indent = 16.dp,
                    checked = modelSelected,
                    expanded = modelOpen.takeIf { canExpand },
                    onClick = {
                        if (canExpand) {
                            expandedModel = if (modelOpen) null else model.id
                        } else {
                            onSelect(PiSubagentSettings.Selection(profile.id, model.id))
                        }
                    },
                )
                if (canExpand && modelOpen) {
                    SubagentPickerChildren {
                        SubagentPickerRow(
                            title = "使用默认",
                            indent = 32.dp,
                            checked = modelSelected && selection.thinking !in levels,
                            onClick = { onSelect(PiSubagentSettings.Selection(profile.id, model.id)) },
                        )
                        levels.forEach { level ->
                            val name = model.thinkingLevelMap[level] ?: level.id
                            SubagentPickerRow(
                                title = name,
                                summary = level.id.takeIf { it != name },
                                indent = 32.dp,
                                checked = modelSelected && selection.thinking == level,
                                onClick = { onSelect(PiSubagentSettings.Selection(profile.id, model.id, level)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubagentPickerChildren(content: @Composable () -> Unit) {
    val opacity = remember { Animatable(0f) }
    val motion = skinMotion()
    LaunchedEffect(opacity) { opacity.animateTo(1f, motion.fadeInSpec) }
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = opacity.value }) { content() }
}

@Composable
private fun SubagentPickerRow(
    title: String,
    summary: String? = null,
    indent: Dp = 0.dp,
    checked: Boolean = false,
    expanded: Boolean? = null,
    onClick: (() -> Unit)?,
) {
    val colors = providerColors()
    ProviderRow(
        title = title,
        summary = summary,
        titleColor = if (checked) colors.primary else colors.onBackground,
        modifier = Modifier.semantics {
            selected = checked
            if (expanded != null) stateDescription = if (expanded) "已展开" else "已折叠"
        },
        insideMargin = PaddingValues(start = 8.dp + indent, end = 8.dp, top = 12.dp, bottom = 12.dp),
        endActions = {
            if (expanded != null) {
                val rotation = animateFloatAsState(
                    targetValue = if (expanded) 90f else 0f,
                    animationSpec = skinMotion().fadeInSpec,
                    label = "subagentPickerChevron",
                )
                ProviderIcon(
                    ZhiIcons.expand,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation.value },
                )
            } else if (checked) {
                ProviderIcon(ZhiIcons.check, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        },
        onClick = onClick,
    )
}
