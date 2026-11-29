package com.zhizhu.zhicode.compose.ui.skin.mochi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.collections.immutable.persistentListOf
import com.zhizhu.zhicode.compose.BuildConfig
import com.zhizhu.zhicode.compose.model.ExtensionSummary
import com.zhizhu.zhicode.compose.model.MAX_CONCURRENT_SUBAGENTS
import com.zhizhu.zhicode.compose.model.MIN_CONCURRENT_SUBAGENTS
import com.zhizhu.zhicode.compose.model.SettingsDraft
import com.zhizhu.zhicode.compose.model.WEB_RESULTS_MAX
import com.zhizhu.zhicode.compose.model.WEB_RESULTS_MIN
import com.zhizhu.zhicode.compose.model.WEB_TIMEOUT_MAX_SEC
import com.zhizhu.zhicode.compose.model.WEB_TIMEOUT_MIN_SEC
import com.zhizhu.zhicode.compose.ui.settings.ShizukuAccessRow
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

@Composable
fun MochiSettingsPage(
    draft: SettingsDraft?,
    onChange: (SettingsDraft) -> Unit,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit,
    extensions: ExtensionSummary,
    brandSignature: String,
    onBrandSignatureChange: (String) -> Unit,
) {
    if (draft == null) return
    var brandDialogOpen by remember { mutableStateOf(false) }

    MochiLazyCompactTitleScaffold(
        title = "设置",
        navigationIcon = { MochiBackButton(onClick = onDismiss) },
    ) {
        item {
            MochiListSection(header = "通用") {
                MochiListRow(
                    title = "供应商管理",
                    subtitle = "多供应商、模型能力、思考档位与上下文压缩",
                    value = "${draft.profileName} · ${draft.modelLabel}",
                    chevron = true,
                    onClick = { onNavigate("apiProfiles") },
                )
                MochiListRow(
                    title = "顶栏签名",
                    value = brandSignature.trim().ifBlank { "ZhiCode（默认）" },
                    chevron = true,
                    onClick = { brandDialogOpen = true },
                )
                MochiListRow(
                    title = "主题设置",
                    value = draft.themeMode.label,
                    chevron = true,
                    onClick = { onNavigate("theme") },
                )
                MochiListRow(
                    title = "聊天显示",
                    subtitle = "自定义聊天正文字体与字号比例；不影响按钮与图标大小",
                    value = "字体 · 字号",
                    chevron = true,
                    onClick = { onNavigate("chatDisplay") },
                )
            }
        }

        item {
            MochiListSection(header = "网络") {
                MochiListRow(
                    title = "联网搜索",
                    trailing = {
                        MochiSwitch(
                            checked = draft.webSearchEnabled,
                            onCheckedChange = { on -> onChange(draft.copy(webSearchEnabled = on)) },
                        )
                    },
                )
                if (draft.webSearchEnabled) {
                    MochiListRow(
                        title = "搜索服务",
                        subtitle = "添加 Tavily / Exa / Brave / Perplexity / SearXNG 等",
                        chevron = true,
                        onClick = { onNavigate("searchServices") },
                    )
                    var results by remember(draft.webSearchMaxResults) {
                        mutableStateOf(draft.webSearchMaxResults.toFloat())
                    }
                    MochiListSliderRow(
                        value = results,
                        onValueChange = { results = it },
                        onValueChangeFinished = {
                            onChange(draft.copy(webSearchMaxResults = results.toInt()))
                        },
                        valueRange = WEB_RESULTS_MIN.toFloat()..WEB_RESULTS_MAX.toFloat(),
                        steps = WEB_RESULTS_MAX - WEB_RESULTS_MIN - 1,
                        title = "默认搜索结果数",
                        valueText = "${results.toInt()} 条",
                        supportingText = "服务未单独指定条数时用它（${WEB_RESULTS_MIN}-${WEB_RESULTS_MAX}）",
                    )
                    var timeout by remember(draft.webSearchTimeoutSec) {
                        mutableStateOf(draft.webSearchTimeoutSec.toFloat())
                    }
                    MochiListSliderRow(
                        value = timeout,
                        onValueChange = { timeout = it },
                        onValueChangeFinished = {
                            onChange(draft.copy(webSearchTimeoutSec = timeout.toInt()))
                        },
                        valueRange = WEB_TIMEOUT_MIN_SEC.toFloat()..WEB_TIMEOUT_MAX_SEC.toFloat(),
                        steps = WEB_TIMEOUT_MAX_SEC - WEB_TIMEOUT_MIN_SEC - 1,
                        title = "联网超时",
                        valueText = "${timeout.toInt()} 秒",
                        supportingText = "支持 ${WEB_TIMEOUT_MIN_SEC}-${WEB_TIMEOUT_MAX_SEC} 秒",
                    )
                }
            }
        }

        item {
            MochiListSection(header = "Agent 与安全") {
                var subagents by remember(draft.maxConcurrentSubagents) {
                    mutableStateOf(draft.maxConcurrentSubagents.toFloat())
                }
                MochiListSliderRow(
                    value = subagents,
                    onValueChange = { subagents = it },
                    onValueChangeFinished = {
                        onChange(draft.copy(maxConcurrentSubagents = subagents.toInt()))
                    },
                    valueRange = MIN_CONCURRENT_SUBAGENTS.toFloat()..MAX_CONCURRENT_SUBAGENTS.toFloat(),
                    steps = MAX_CONCURRENT_SUBAGENTS - MIN_CONCURRENT_SUBAGENTS - 1,
                    title = "子 Agent 最大并发数",
                    valueText = "${subagents.toInt()}",
                    supportingText = "同时运行的子 Agent 上限（$MIN_CONCURRENT_SUBAGENTS–$MAX_CONCURRENT_SUBAGENTS）",
                )
                MochiListRow(
                    title = "Agent Root 权限",
                    subtitle = "高风险：需要 Magisk/KernelSU 授权；普通模式仍逐次确认",
                    trailing = {
                        MochiSwitch(
                            checked = draft.rootExecutionEnabled,
                            onCheckedChange = { on -> onChange(draft.copy(rootExecutionEnabled = on)) },
                        )
                    },
                )
                MochiListRow(
                    title = "Agent Shizuku 权限",
                    subtitle = "无 Root 的 shell 身份：pm/am/settings/dumpsys/input 这类系统命令",
                    trailing = {
                        MochiSwitch(
                            checked = draft.shizukuExecutionEnabled,
                            onCheckedChange = { on -> onChange(draft.copy(shizukuExecutionEnabled = on)) },
                        )
                    },
                )
                ShizukuAccessRow()
                MochiListRow(
                    title = "强制后台保活",
                    subtitle = "开启前台服务 + WakeLock；Root 时还会强制系统后台策略",
                    trailing = {
                        MochiSwitch(
                            checked = draft.forcedKeepAliveEnabled,
                            onCheckedChange = { on -> onChange(draft.copy(forcedKeepAliveEnabled = on)) },
                        )
                    },
                )
                MochiListRow(
                    title = "终端字符模式输入",
                    subtitle = "若终端里调出的不是你常用的输入法，保持关闭；个别机型切换后状态残留再开启",
                    trailing = {
                        MochiSwitch(
                            checked = draft.terminalCharMode,
                            onCheckedChange = { on -> onChange(draft.copy(terminalCharMode = on)) },
                        )
                    },
                )
            }
        }

        item {
            MochiListSection(header = "扩展") {
                MochiListRow(
                    title = "Model Context Protocol（MCP）",
                    subtitle = if (!extensions.loaded) {
                        "正在统计…"
                    } else {
                        buildString {
                            append("${extensions.mcpTotal} 台服务器")
                            if (extensions.mcpTotal > 0) {
                                append(" · ${extensions.mcpEnabled} 台启用")
                                if (extensions.mcpConnected > 0) append(" · ${extensions.mcpConnected} 台已连接")
                            } else {
                                append(" · 还没有配置")
                            }
                        }
                    },
                    chevron = true,
                    onClick = { onNavigate("mcp") },
                )
                MochiListRow(
                    title = "Skill 管理器",
                    subtitle = if (!extensions.loaded) {
                        "正在统计…"
                    } else if (extensions.skillTotal == 0) {
                        "还没有技能 · 可按需加载的资料包"
                    } else {
                        "${extensions.skillTotal} 个技能 · 项目级 ${extensions.projectSkills} / 用户级 ${extensions.userSkills}"
                    },
                    chevron = true,
                    onClick = { onNavigate("skills") },
                )
                MochiListRow(
                    title = "自定义角色卡",
                    subtitle = when {
                        !extensions.loaded -> "正在统计…"
                        extensions.roleCardTotal == 0 -> "还没有角色卡 · 可切换的多份人设指令"
                        else -> "${extensions.roleCardTotal} 张角色卡 · 同一时刻只有一张生效"
                    },
                    chevron = true,
                    onClick = { onNavigate("roleCards") },
                )
                MochiListRow(
                    title = "记忆文件 · ZhiCode.md",
                    subtitle = "项目级与用户级说明文件",
                    chevron = true,
                    onClick = { onNavigate("memory") },
                )
                if (BuildConfig.DEBUG) {
                    MochiListRow(
                        title = "UI 调试",
                        subtitle = "铺开全部组件与状态（仅 debug 构建）",
                        chevron = true,
                        onClick = { onNavigate("uiDebug") },
                    )
                }
            }
        }

        item {
            MochiListSection(header = "关于") {
                MochiListRow(
                    title = "初始引导",
                    subtitle = "权限授权、运行环境与模型配置向导",
                    chevron = true,
                    onClick = { onNavigate("oobe") },
                )
                MochiListRow(
                    title = "关于 ZhiCode",
                    subtitle = "版本、源码、许可证与隐私政策",
                    chevron = true,
                    onClick = { onNavigate("about") },
                )
            }
        }

        item { MochiListSectionFooter("改动立刻生效并落盘。") }
    }

    if (brandDialogOpen) {
        BrandSignatureDialog(
            initial = brandSignature,
            onConfirm = { next ->
                brandDialogOpen = false
                onBrandSignatureChange(next)
            },
            onDismiss = { brandDialogOpen = false },
        )
    }
}

@Composable
private fun BrandSignatureDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember(initial) { mutableStateOf(initial) }
    MochiDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = "顶栏签名",
        message = "留空时显示默认的 ZhiCode。",
        actions = persistentListOf(
            MochiDialogAction("取消", MochiDialogActionRole.Cancel, onClick = onDismiss),
            MochiDialogAction("确定", MochiDialogActionRole.Primary, onClick = { onConfirm(text) }),
        ),
    ) {
        MochiTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = "ZhiCode",
        )
    }
}
