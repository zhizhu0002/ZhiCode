package com.zhizhu.zhicode.compose.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text as M3eText
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import com.zhizhu.zhicode.compose.data.ApiConfigStore
import com.zhizhu.zhicode.compose.model.ApiProfile
import com.zhizhu.zhicode.compose.model.ChoiceOption
import com.zhizhu.zhicode.compose.model.ChoicePickerState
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
import com.zhizhu.zhicode.compose.ui.skin.m3e.Material3ExpressivePageSet
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eChoiceOverlay
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eDialogShell
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eIntDialogRow
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eNavigationRow
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSegmentedColumn
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSubPageScaffold
import com.zhizhu.zhicode.compose.ui.skin.m3e.M3eSwitchRow
import com.zhizhu.zhicode.compose.ui.skin.miuix.overlays.ChoicePickerOverlay
import com.zhizhu.zhicode.pi.PiSubagentSettings
import com.zhizhu.zhicode.pi.PiThinkingLevel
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
    val totalCount = if (enabled == true) 5 else 1
    if (expressive) {
        M3eSwitchRow(0, totalCount, "启用子 Agent", enabled == true, toggle, summary, ZhiIcons.tune, enabled = enabled != null && !loading)
    } else {
        SettingsToggle("启用子 Agent", enabled == true, toggle, summary, enabled = enabled != null && !loading, icon = ZhiIcons.tune)
    }
    if (enabled == true) {
        SubagentModelRows(expressive, totalCount)
        val update = { value: Int -> onChange(draft.copy(maxConcurrentSubagents = value)) }
        if (expressive) {
            M3eIntDialogRow(
                index = 4,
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
private fun SubagentModelRows(expressive: Boolean, totalCount: Int) {
    val context = LocalContext.current
    val loaded by produceState<Pair<PiSubagentSettings.Selection, List<ApiProfile>>?>(null, context) {
        value = withContext(Dispatchers.IO) {
            PiSubagentSettings(context).read() to ApiConfigStore.read(context).profiles
        }
    }
    var edited by remember(context) { mutableStateOf<PiSubagentSettings.Selection?>(null) }
    var choice by remember { mutableStateOf<Pair<ChoicePickerState, List<PiSubagentSettings.Selection>>?>(null) }
    val (saved, profiles) = loaded ?: return
    val selection = edited ?: saved
    val provider = profiles.firstOrNull { it.id == selection.profileId }
    val model = provider?.resolveModel(selection.modelId)
    val inherit = "跟随当前会话"
    val defaultThinking = "使用默认"
    val levels = resolveMenuThinkingLevels(model)
    val thinking = selection.thinking?.takeIf { it in levels }

    fun open(title: String, options: List<Pair<ChoiceOption, PiSubagentSettings.Selection>>) {
        choice = ChoicePickerState(title, options.map { it.first }, submitLabel = "确定") to options.map { it.second }
    }

    fun selectModel(profileId: String, modelId: String, supported: List<PiThinkingLevel>): PiSubagentSettings.Selection {
        return PiSubagentSettings.Selection(profileId, modelId, selection.thinking?.takeIf { it in supported })
    }

    val providerLabel = provider?.name ?: if (selection.profileId.isEmpty()) inherit else "供应商已删除"
    SubagentChoiceRow(expressive, 1, totalCount, "供应商", providerLabel, ZhiIcons.cloud) {
        val options = profiles.mapNotNull { profile ->
            val candidate = profile.resolveModel(selection.modelId.takeIf { profile.id == selection.profileId })
                ?: profile.effectiveModels().firstOrNull() ?: return@mapNotNull null
            ChoiceOption(profile.name, checked = profile.id == selection.profileId) to
                selectModel(profile.id, candidate.id, resolveMenuThinkingLevels(candidate))
        }
        open("子 Agent 供应商", listOf(
            ChoiceOption(inherit, checked = selection.profileId.isEmpty()) to
                selectModel("", "", resolveMenuThinkingLevels(null)),
        ) + options)
    }

    val modelLabel = model?.name ?: if (selection.profileId.isEmpty()) inherit else "模型不可用"
    SubagentChoiceRow(expressive, 2, totalCount, "模型", modelLabel, ZhiIcons.memory) {
        val options = (provider?.let(::listOf) ?: profiles).flatMap { profile ->
            profile.effectiveModels().map { candidate ->
                val summary = if (provider == null) "${profile.name} · ${candidate.id}" else candidate.id
                ChoiceOption(candidate.name, summary, checked = profile.id == selection.profileId && candidate.id == selection.modelId) to
                    selectModel(profile.id, candidate.id, resolveMenuThinkingLevels(candidate))
            }
        }
        open("子 Agent 模型", listOf(
            ChoiceOption(inherit, checked = selection.profileId.isEmpty()) to
                selectModel("", "", resolveMenuThinkingLevels(null)),
        ) + options)
    }
    SubagentChoiceRow(expressive, 3, totalCount, "思考强度", thinking?.displayName() ?: defaultThinking, ZhiIcons.tune) {
        open("子 Agent 思考强度", listOf(
            ChoiceOption(defaultThinking, checked = thinking == null) to selection.copy(thinking = null),
        ) + levels.map { level ->
            ChoiceOption(level.displayName(), checked = level == thinking) to selection.copy(thinking = level)
        })
    }

    val submit: (List<Int>) -> Unit = { indices ->
        indices.firstOrNull()?.let { choice?.second?.getOrNull(it) }?.let {
            PiSubagentSettings(context).save(it)
            edited = it
            choice = null
        }
    }
    if (expressive) M3eChoiceOverlay(choice?.first, submit, { choice = null }, {})
    else ChoicePickerOverlay(choice?.first, submit, { choice = null })
}

@Composable
private fun SubagentChoiceRow(
    expressive: Boolean,
    index: Int,
    count: Int,
    title: String,
    label: String,
    icon: Painter,
    onClick: () -> Unit,
) {
    if (expressive) {
        M3eNavigationRow(index = index, count = count, title = title, summary = label, icon = icon, onClick = onClick)
    } else {
        SettingsEntry(title = title, valueText = label, icon = icon, plate = SettingsPlateColors.purple, onClick = onClick)
    }
}

private fun PiThinkingLevel.displayName(): String = when (this) {
    PiThinkingLevel.OFF -> "关闭"
    PiThinkingLevel.MINIMAL -> "极低"
    PiThinkingLevel.LOW -> "低"
    PiThinkingLevel.MEDIUM -> "中"
    PiThinkingLevel.HIGH -> "高"
    PiThinkingLevel.XHIGH -> "很高"
    PiThinkingLevel.MAX -> "最高"
}
