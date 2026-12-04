package com.zhizhu.zhicode.compose.ui.pages

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import com.zhizhu.zhicode.compose.ui.ProviderBrandIconBox
import com.zhizhu.zhicode.compose.ui.ZhiMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.termux.app.zhicode.api.trae.TraeWire
import com.termux.app.zhicode.api.workbuddy.WorkBuddyWire
import com.zhizhu.zhicode.compose.model.ApiConfigState
import com.zhizhu.zhicode.compose.model.ApiProfile
import com.zhizhu.zhicode.compose.model.ApiProfileDraft
import com.zhizhu.zhicode.compose.model.ApiProtocol
import com.zhizhu.zhicode.compose.model.COMPACT_PERCENT_MAX
import com.zhizhu.zhicode.compose.model.COMPACT_PERCENT_MIN
import com.zhizhu.zhicode.compose.model.ModelOption
import com.zhizhu.zhicode.compose.model.TraeAccountUiState
import com.zhizhu.zhicode.compose.model.TraeLoginState
import com.zhizhu.zhicode.compose.model.WorkBuddyAccountUiState
import com.zhizhu.zhicode.compose.model.WorkBuddyLoginState
import java.util.Locale
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.expandIn
import com.zhizhu.zhicode.compose.ui.expandOut
import com.zhizhu.zhicode.compose.ui.skinMotion
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageKey
import com.zhizhu.zhicode.compose.ui.settings.SettingsPageStack
import com.zhizhu.zhicode.compose.ui.settings.SettingsPlateColors
import com.zhizhu.zhicode.compose.ui.core.rememberLastNonNull
import com.zhizhu.zhicode.pi.PiCatalogAndPresets
import com.zhizhu.zhicode.pi.PiModelConfig
import com.zhizhu.zhicode.pi.PiProviderPreset
import com.zhizhu.zhicode.pi.PiSubscription
import com.zhizhu.zhicode.pi.PiSubscriptionLogin
import com.zhizhu.zhicode.pi.PiThinkingLevel
import com.zhizhu.zhicode.pi.resolveSupportedThinkingLevels
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val ZCODE_GATEWAY = "https://zcode.z.ai/api/v1/zcode-plan"
private const val ZCODE_HEADERS_JSON = """{"X-ZCode-App-Version":"3.14.3"}"""

@Composable
internal fun ApiConfigPage(
    config: ApiConfigState?,
    onDismiss: () -> Unit,
    onNew: () -> Unit,
    onEdit: (ApiProfile) -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDraftChange: ((ApiProfileDraft) -> ApiProfileDraft) -> Unit,
    onSave: () -> Unit,
    onCancelForm: () -> Unit,
    onApplyPreset: (PiProviderPreset) -> Unit = {},
    onFetchDraftModels: suspend (ApiProfileDraft) -> Result<List<ModelOption>> = {
        Result.failure(IllegalStateException("未接入模型拉取"))
    },
    onUpdateContextAndPrompt: (Boolean, Int, String) -> Unit = { _, _, _ -> },
    onOpenPrompts: () -> Unit = {},
    onUpdateFreeModels: (Boolean) -> Unit,
    onStartSubscription: (PiSubscription) -> Unit,
    onCancelSubscription: () -> Unit,
    onOpenSubscriptionBrowser: () -> Unit,
    onSubmitSubscriptionCode: (String) -> Unit,
    onLogoutSubscription: (ApiProfile) -> Unit,
    onOpenWorkBuddyRealm: (String?) -> Unit = {},
    onStartWorkBuddyLogin: (WorkBuddyWire.Region, String?) -> Unit = { _, _ -> },
    onCancelWorkBuddy: () -> Unit = {},
    onOpenWorkBuddyBrowser: () -> Unit = {},
    onRefreshWorkBuddyBalance: (String) -> Unit = {},
    onCheckinWorkBuddy: (String) -> Unit = {},
    onOpenTraeRealm: (String?) -> Unit = {},
    onStartTraeLogin: (TraeWire.Region, String?) -> Unit = { _, _ -> },
    onCancelTrae: () -> Unit = {},
    onOpenTraeBrowser: () -> Unit = {},
    onRefreshTraeBalance: (String) -> Unit = {},
    onCheckinTrae: (String) -> Unit = {},
) {
    if (config == null || (config.standalone && config.form == null)) return
    val form = config.form
    val shownForm = rememberLastNonNull(form)
    val standalone = config.standalone
    val isFormDirty = form != null && !form.pickingPreset && form.dirty
    var discardDialogOpen by remember { mutableStateOf(false) }
    var subscriptionPickerOpen by remember(form?.pickingPreset) { mutableStateOf(false) }

    val workBuddyLogin = config.workBuddyLogin
    val shownWorkBuddyRealm = rememberLastNonNull(workBuddyLogin)
    val shownWorkBuddyAuth = rememberLastNonNull(workBuddyLogin?.takeIf { !it.pickingRealm })
    val wbRealmTrack = remember { object { var viaRealm = false } }
    val wbViaRealmNow = when {
        workBuddyLogin == null -> false
        workBuddyLogin.pickingRealm -> true
        else -> wbRealmTrack.viaRealm
    }
    SideEffect { wbRealmTrack.viaRealm = wbViaRealmNow }

    val traeLogin = config.traeLogin
    val shownTraeRealm = rememberLastNonNull(traeLogin)
    val shownTraeAuth = rememberLastNonNull(traeLogin?.takeIf { !it.pickingRealm })
    val traeRealmTrack = remember { object { var viaRealm = false } }
    val traeViaRealmNow = when {
        traeLogin == null -> false
        traeLogin.pickingRealm -> true
        else -> traeRealmTrack.viaRealm
    }
    SideEffect { traeRealmTrack.viaRealm = traeViaRealmNow }

    val closeSubscription: () -> Unit = {
        subscriptionPickerOpen = false
        onCancelSubscription()
        onCancelWorkBuddy()
        onCancelTrae()
    }
    val backFromWorkBuddyAuth: () -> Unit = {
        if (wbViaRealmNow) {
            onOpenWorkBuddyRealm(workBuddyLogin?.reloginProfileId ?: shownWorkBuddyAuth?.reloginProfileId)
        } else {
            onCancelWorkBuddy()
        }
    }
    val backFromTraeAuth: () -> Unit = {
        if (traeViaRealmNow) {
            onOpenTraeRealm(traeLogin?.reloginProfileId ?: shownTraeAuth?.reloginProfileId)
        } else {
            onCancelTrae()
        }
    }

    LaunchedEffect(isFormDirty) {
        if (!isFormDirty) discardDialogOpen = false
    }

    val performLeaveForm: () -> Unit = {
        val current = form ?: shownForm
        if (current != null && !current.isEditing) {
            onDraftChange { it.copy(pickingPreset = true) }
        } else if (standalone) {
            onDismiss()
        } else {
            onCancelForm()
        }
    }
    val requestLeaveForm: () -> Unit = {
        if (isFormDirty) {
            discardDialogOpen = true
        } else {
            performLeaveForm()
        }
    }

    val path = buildList {
        if (!standalone) add(SettingsPageKey("api.list", 0))
        if (form != null) {
            if (!form.isEditing) {
                add(SettingsPageKey("api.preset", if (standalone) 0 else 1))
            }
            if (subscriptionPickerOpen) {
                val subDepth = if (standalone) 1 else 2
                add(SettingsPageKey("api.subscription", subDepth))
                if (workBuddyLogin != null) {
                    add(SettingsPageKey("api.workbuddy.realm", subDepth + 1))
                    if (!workBuddyLogin.pickingRealm) {
                        add(SettingsPageKey("api.workbuddy.auth", subDepth + 2))
                    }
                } else if (traeLogin != null) {
                    add(SettingsPageKey("api.trae.realm", subDepth + 1))
                    if (!traeLogin.pickingRealm) {
                        add(SettingsPageKey("api.trae.auth", subDepth + 2))
                    }
                }
            } else if (form.isEditing || !form.pickingPreset) {
                val formDepth = when {
                    standalone && form.isEditing -> 0
                    standalone -> 1
                    form.isEditing -> 1
                    else -> 2
                }
                add(SettingsPageKey("api.form", formDepth))
                if (workBuddyLogin != null) {
                    if (wbViaRealmNow) {
                        add(SettingsPageKey("api.workbuddy.realm", formDepth + 1))
                        if (!workBuddyLogin.pickingRealm) {
                            add(SettingsPageKey("api.workbuddy.auth", formDepth + 2))
                        }
                    } else {
                        add(SettingsPageKey("api.workbuddy.auth", formDepth + 1))
                    }
                } else if (traeLogin != null) {
                    if (traeViaRealmNow) {
                        add(SettingsPageKey("api.trae.realm", formDepth + 1))
                        if (!traeLogin.pickingRealm) {
                            add(SettingsPageKey("api.trae.auth", formDepth + 2))
                        }
                    } else {
                        add(SettingsPageKey("api.trae.auth", formDepth + 1))
                    }
                }
            }
        }
    }
    val handleBack: () -> Unit = when (path.lastOrNull()?.id) {
        "api.workbuddy.auth" -> backFromWorkBuddyAuth
        "api.workbuddy.realm" -> onCancelWorkBuddy
        "api.trae.auth" -> backFromTraeAuth
        "api.trae.realm" -> onCancelTrae
        "api.subscription" -> closeSubscription
        else -> when {
            form == null -> onDismiss
            !form.pickingPreset -> requestLeaveForm
            standalone -> onDismiss
            else -> onCancelForm
        }
    }
    SettingsPageStack(
        path = path,
        onBack = handleBack,
        canSwipeBack = !isFormDirty,
    ) { key ->
        when (key.id) {
            "api.list" -> ProviderSubPage(
                title = "供应商与模型管理",
                onBack = onDismiss,
                action = "新增" to onNew,
            ) {
                ApiProfileList(
                    config = config,
                    onEdit = onEdit,
                    onSelect = onSelect,
                    onDelete = onDelete,
                    onUpdateContextAndPrompt = onUpdateContextAndPrompt,
                    onOpenPrompts = onOpenPrompts,
                    onUpdateFreeModels = onUpdateFreeModels,
                    onLogoutSubscription = onLogoutSubscription,
                )
            }
            "api.subscription" -> ProviderSubPage(
                title = "使用订阅账号登录",
                onBack = closeSubscription,
            ) {
                SubscriptionPicker(
                    login = config.subscriptionLogin,
                    onStart = onStartSubscription,
                    onOpenBrowser = onOpenSubscriptionBrowser,
                    onSubmitCode = onSubmitSubscriptionCode,
                    onCancel = closeSubscription,
                    onOpenWorkBuddy = { onOpenWorkBuddyRealm(null) },
                    onOpenTrae = { onOpenTraeRealm(null) },
                )
            }
            "api.workbuddy.realm" -> {
                val wb = workBuddyLogin ?: shownWorkBuddyRealm
                ProviderSubPage(
                    title = if (wb?.reloginProfileId != null) "重新登录 WorkBuddy" else "选择 WorkBuddy 版本",
                    onBack = onCancelWorkBuddy,
                ) {
                    OAuthRealmPicker(
                        groupTitle = "选择 WorkBuddy 版本",
                        options = listOf(
                            OAuthRealmOption(
                                title = "国内版",
                                summary = "copilot.tencent.com · codebuddy.cn",
                                iconKey = "tencent",
                                iconName = "WorkBuddy",
                                onClick = { onStartWorkBuddyLogin(WorkBuddyWire.Region.CN, wb?.reloginProfileId) },
                            ),
                            OAuthRealmOption(
                                title = "国际版",
                                summary = "www.workbuddy.ai",
                                iconKey = "tencent",
                                iconName = "WorkBuddy",
                                onClick = { onStartWorkBuddyLogin(WorkBuddyWire.Region.GLOBAL, wb?.reloginProfileId) },
                            ),
                        ),
                        onBack = onCancelWorkBuddy,
                    )
                }
            }
            "api.workbuddy.auth" -> {
                val wb = workBuddyLogin?.takeIf { !it.pickingRealm } ?: shownWorkBuddyAuth
                val title = wb?.region?.label?.let { "WorkBuddy（$it）" } ?: "WorkBuddy 登录"
                ProviderSubPage(
                    title = title,
                    onBack = backFromWorkBuddyAuth,
                ) {
                    if (wb != null) {
                        OAuthBrowserAuthStep(
                            groupTitle = title,
                            url = wb.url,
                            error = wb.error,
                            onOpenBrowser = onOpenWorkBuddyBrowser,
                            onRetry = wb.region?.let { r -> { onStartWorkBuddyLogin(r, wb.reloginProfileId) } },
                            onBack = backFromWorkBuddyAuth,
                        )
                    }
                }
            }
            "api.trae.realm" -> {
                val tr = traeLogin ?: shownTraeRealm
                ProviderSubPage(
                    title = if (tr?.reloginProfileId != null) "重新登录 Trae" else "选择 Trae 版本",
                    onBack = onCancelTrae,
                ) {
                    OAuthRealmPicker(
                        groupTitle = "选择 Trae 版本",
                        options = listOf(
                            OAuthRealmOption(
                                title = "国内版",
                                summary = "trae.cn",
                                iconKey = "trae",
                                iconName = "Trae",
                                onClick = { onStartTraeLogin(TraeWire.Region.CN, tr?.reloginProfileId) },
                            ),
                            OAuthRealmOption(
                                title = "国际版",
                                summary = "trae.ai",
                                iconKey = "trae",
                                iconName = "Trae",
                                onClick = { onStartTraeLogin(TraeWire.Region.GLOBAL, tr?.reloginProfileId) },
                            ),
                        ),
                        onBack = onCancelTrae,
                    )
                }
            }
            "api.trae.auth" -> {
                val tr = traeLogin?.takeIf { !it.pickingRealm } ?: shownTraeAuth
                val title = tr?.region?.label?.let { "Trae（$it）" } ?: "Trae 登录"
                ProviderSubPage(
                    title = title,
                    onBack = backFromTraeAuth,
                ) {
                    if (tr != null) {
                        OAuthBrowserAuthStep(
                            groupTitle = title,
                            url = tr.url,
                            error = tr.error,
                            onOpenBrowser = onOpenTraeBrowser,
                            onRetry = tr.region?.let { r -> { onStartTraeLogin(r, tr.reloginProfileId) } },
                            onBack = backFromTraeAuth,
                        )
                    }
                }
            }
            "api.preset" -> {
                val presetDraft = shownForm ?: ApiProfileDraft.blank()
                ProviderSubPage(
                    title = "选择供应商模板",
                    onBack = if (standalone) onDismiss else onCancelForm,
                ) {
                    PresetPickerStep(
                        selectedPresetId = presetDraft.presetId,
                        onPick = { preset -> onApplyPreset(preset) },
                        onOpenSubscription = { subscriptionPickerOpen = true },
                    )
                }
            }
            else -> {
                val draft = shownForm ?: return@SettingsPageStack
                BackHandler(enabled = isFormDirty && !discardDialogOpen) {
                    discardDialogOpen = true
                }
                ProviderSubPage(
                    title = if (draft.isEditing) "编辑供应商" else "新增供应商",
                    onBack = requestLeaveForm,
                    action = "保存" to (if (draft.saveable) onSave else null),
                ) {
                    ApiProfileForm(
                        draft = draft,
                        workBuddyAccount = config.workBuddyAccount?.takeIf { it.profileId == draft.id },
                        traeAccount = config.traeAccount?.takeIf { it.profileId == draft.id },
                        onChange = onDraftChange,
                        onSwitchPresetStep = requestLeaveForm,
                        onFetchDraftModels = onFetchDraftModels,
                        onRefreshWorkBuddyBalance = onRefreshWorkBuddyBalance,
                        onCheckinWorkBuddy = onCheckinWorkBuddy,
                        onReloginWorkBuddy = { profileId, region ->
                            if (region != null) onStartWorkBuddyLogin(region, profileId)
                            else onOpenWorkBuddyRealm(profileId)
                        },
                        onRefreshTraeBalance = onRefreshTraeBalance,
                        onCheckinTrae = onCheckinTrae,
                        onReloginTrae = { profileId, region ->
                            if (region != null) onStartTraeLogin(region, profileId)
                            else onOpenTraeRealm(profileId)
                        },
                    )
                }
            }
        }
    }
    ProviderUnsavedChangesDialog(
        visible = discardDialogOpen && isFormDirty,
        canSave = (form ?: shownForm)?.saveable == true,
        onContinueEditing = { discardDialogOpen = false },
        onDiscard = {
            discardDialogOpen = false
            performLeaveForm()
        },
        onSaveAndLeave = {
            discardDialogOpen = false
            onSave()
        },
    )
}

@Composable
private fun ApiProfileList(
    config: ApiConfigState,
    onEdit: (ApiProfile) -> Unit,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onUpdateContextAndPrompt: (Boolean, Int, String) -> Unit,
    onOpenPrompts: () -> Unit,
    onUpdateFreeModels: (Boolean) -> Unit,
    onLogoutSubscription: (ApiProfile) -> Unit,
) {
    val scheme = providerColors()
    var confirmFreeModels by remember { mutableStateOf(false) }
    Column {
        ProviderGroup("已配置供应商") {
            if (config.loading) {
                ProviderLoading()
            } else if (config.profiles.isEmpty()) {
                ProviderText(
                    text = "还没有供应商配置。点右上角「新增」选择自定义供应商或主流预设，API Key 会存进系统加密存储。",
                    color = scheme.onSurfaceVariant,
                    fontSize = providerFontSize(small = true),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            config.profiles.forEach { profile ->
                val active = profile.id == config.activeId
                val titleColor by animateColorAsState(
                    targetValue = if (active) scheme.primary else scheme.onBackground,
                    animationSpec = skinMotion().colorSpec,
                    label = "apiProfileTitle",
                )
                ProviderRow(
                    title = profile.name,
                    titleColor = titleColor,
                    summary = if (profile.protocol == ApiProtocol.KILO_FREE) null
                        else "${profile.summary} · 已配 ${profile.effectiveModels().size} 个模型",
                    summaryColor = scheme.onSurfaceVariant,
                    startAction = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProviderBrandIconBox(
                                icon = profile.subscription?.icon ?: PiCatalogAndPresets.resolveIconKey(profile.providerKey, profile.name),
                                name = profile.name,
                                size = 30.dp,
                            )
                            if (active) {
                                ProviderIcon(
                                    painter = ZhiIcons.check,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                modifier = Modifier.size(providerCheckIconSize()),
                                )
                            }
                        }
                    },
                    endActions = {
                        if (profile.protocol == ApiProtocol.KILO_FREE) {
                            ProviderIconButton(
                                icon = ZhiIcons.refresh,
                                description = "刷新免费模型",
                                onClick = { if (!config.freeModelsBusy) onUpdateFreeModels(true) },
                                iconSize = 17.dp,
                            )
                        } else if (profile.subscription != null) {
                            ProviderIconButton(
                                icon = ZhiIcons.close,
                                description = "退出登录",
                                onClick = { onLogoutSubscription(profile) },
                                iconSize = 15.dp,
                            )
                        } else {
                            ProviderIconButton(
                                icon = ZhiIcons.edit,
                                description = "编辑",
                                onClick = { onEdit(profile) },
                                iconSize = 15.dp,
                            )
                            ProviderIconButton(
                                icon = ZhiIcons.close,
                                description = "删除",
                                onClick = { onDelete(profile.id) },
                                iconSize = 15.dp,
                            )
                        }
                    },
                    onClick = { if (!active) onSelect(profile.id) },
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        ProviderGroup("实验性功能") {
            ProviderToggle(
                title = "免费模型",
                checked = config.freeModelsEnabled,
                summary = if (config.freeModelsBusy) "正在更新模型…" else null,
                onCheckedChange = { enabled ->
                    if (enabled) confirmFreeModels = true else onUpdateFreeModels(false)
                },
                icon = ZhiIcons.cloud,
                plate = SettingsPlateColors.blue,
                enabled = !config.loading && !config.freeModelsBusy,
            )
        }

        ProviderGroup("上下文与提示词") {
            ProviderToggle(
                title = "上下文压缩",
                checked = config.autoCompact,
                onCheckedChange = { enabled ->
                    onUpdateContextAndPrompt(enabled, config.autoCompactPercent, config.customSystemPrompt)
                },
                icon = ZhiIcons.compress,
                plate = SettingsPlateColors.green,
            )
            AnimatedVisibility(
                visible = config.autoCompact,
                enter = skinMotion().expandIn(),
                exit = skinMotion().expandOut(),
            ) {
                ProviderSlider(
                    title = "自动压缩上限（50-100%）",
                    value = config.autoCompactPercent.toFloat(),
                    onValueChange = { value ->
                        onUpdateContextAndPrompt(config.autoCompact, value.toInt(), config.customSystemPrompt)
                    },
                    valueRange = COMPACT_PERCENT_MIN.toFloat()..COMPACT_PERCENT_MAX.toFloat(),
                    steps = COMPACT_PERCENT_MAX - COMPACT_PERCENT_MIN - 1,
                    valueText = "${config.autoCompactPercent}%",
                    summary = "达到当前模型上下文窗口的 ${config.autoCompactPercent}% 时触发压缩",
                    unit = "%",
                    valueTextFor = { it.toInt().toString() },
                )
            }
            ProviderPromptField(
                title = "自定义头部提示词",
                value = config.customSystemPrompt,
                onValueChange = { text ->
                    onUpdateContextAndPrompt(config.autoCompact, config.autoCompactPercent, text)
                },
                summary = "随请求发送，下一任务生效；不能覆盖安全规则，勿填密钥。",
                singleLine = false,
                minLines = 4,
                icon = ZhiIcons.edit,
                plate = SettingsPlateColors.orange,
            )
            ProviderPromptLink(
                title = "提示词模板",
                valueText = "自定义 /init、压缩摘要与开场段；留空即用默认",
                onClick = onOpenPrompts,
                icon = ZhiIcons.edit,
                plate = SettingsPlateColors.purple,
            )
        }
    }

    ProviderCustomDialog(
        visible = confirmFreeModels,
        onDismissRequest = { confirmFreeModels = false },
        header = { ProviderText("启用免费模型", fontWeight = FontWeight.Bold) },
        actions = {
            ProviderDialogActionButton("取消") { confirmFreeModels = false }
            ProviderButton("确认启用") {
                confirmFreeModels = false
                onUpdateFreeModels(true)
            }
        },
    ) {
        ProviderText("免费额度由上游单方面提供，可能限流、收费或下线。Kilo 免费池在其模型卡中声明 prompt 可能被上游记录并用于改进服务，请勿发送敏感内容。并且使用此功能可能导致IP被风控，甚至被封禁请谨慎使用。")
    }
}

@Composable
private fun SubscriptionPicker(
    login: PiSubscriptionLogin?,
    onStart: (PiSubscription) -> Unit,
    onOpenBrowser: () -> Unit,
    onSubmitCode: (String) -> Unit,
    onCancel: () -> Unit,
    onOpenWorkBuddy: () -> Unit,
    onOpenTrae: () -> Unit,
) {
    if (login == null) {
        ProviderGroup("选择供应商") {
            PiSubscription.entries.forEach { provider ->
                ProviderRow(
                    title = provider.title,
                    startAction = { ProviderBrandIconBox(icon = provider.icon, name = provider.title, size = 30.dp) },
                    onClick = { onStart(provider) },
                )
            }
            ProviderRow(
                title = "WorkBuddy",
                summary = "国内版 / 国际版",
                startAction = { ProviderBrandIconBox(icon = "tencent", name = "WorkBuddy", size = 30.dp) },
                onClick = onOpenWorkBuddy,
            )
            ProviderRow(
                title = "Trae",
                summary = "国内版 / 国际版",
                startAction = { ProviderBrandIconBox(icon = "trae", name = "Trae", size = 30.dp) },
                onClick = onOpenTrae,
            )
        }
        return
    }

    var code by remember(login.provider, login.promptId, login.error) { mutableStateOf("") }
    val scheme = providerColors()
    ProviderGroup(login.provider.title) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (login.error != null) {
                ProviderFieldError(login.error, touched = true)
            } else {
                ProviderText(
                    text = when {
                        login.authorized -> "正在获取模型…"
                        login.deviceCode.isNotEmpty() -> "设备授权码  ${login.deviceCode}"
                        login.url.isNotEmpty() -> "请在浏览器完成授权"
                        else -> "正在准备授权…"
                    },
                    color = scheme.onSurfaceVariant,
                    fontSize = providerFontSize(small = true),
                )
            }
            if (login.needsCode && login.promptOptions.isNotEmpty()) {
                ProviderText(text = login.promptMessage, color = scheme.onSurfaceVariant)
                login.promptOptions.forEach { option ->
                    ProviderRow(title = option.label, onClick = { onSubmitCode(option.id) })
                }
            } else if (login.needsCode) {
                ProviderField(
                    value = code,
                    onValueChange = { code = it },
                    label = login.promptMessage.ifBlank { "授权码或回调地址" },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (code.isNotBlank() || login.allowEmpty) {
                    ProviderButton("提交授权") {
                        onSubmitCode(code)
                        code = ""
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (login.url.isNotBlank()) ProviderButton("打开浏览器", onOpenBrowser)
                if (login.error != null) ProviderButton("重试") { onStart(login.provider) }
                ProviderButton(if (login.error != null) "返回" else "取消", onCancel)
            }
        }
    }
}

private enum class PresetCategoryTab(val id: String, val label: String) {
    ALL("all", "全部"),
    OFFICIAL("official", "官方"),
    CLOUD("cloud", "云厂商"),
    LOCAL("local", "本地"),
    AGGREGATOR("aggregator", "聚合 / 三方"),
}

@Composable
private fun PresetPickerStep(
    selectedPresetId: String,
    onPick: (PiProviderPreset) -> Unit,
    onOpenSubscription: () -> Unit,
) {
    val scheme = providerColors()
    val customPreset = remember {
        PiCatalogAndPresets.presets.firstOrNull { it.isCustom } ?: PiCatalogAndPresets.presets.first()
    }
    val builtInPresets = remember {
        PiCatalogAndPresets.presets.filter { !it.isCustom }
    }
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(PresetCategoryTab.ALL) }

    val filteredPresets = remember(builtInPresets, query, selectedTab) {
        val needle = query.trim().lowercase()
        builtInPresets.filter { preset ->
            val catOk = when (selectedTab) {
                PresetCategoryTab.ALL -> true
                PresetCategoryTab.OFFICIAL -> preset.category == "official" || preset.category == "cn_official"
                PresetCategoryTab.CLOUD -> preset.category == "cloud_provider"
                PresetCategoryTab.LOCAL -> preset.category == "local"
                PresetCategoryTab.AGGREGATOR -> preset.category == "aggregator" || preset.category == "third_party"
            }
            if (!catOk) return@filter false
            if (needle.isEmpty()) return@filter true
            preset.name.lowercase().contains(needle) ||
                preset.providerKey.lowercase().contains(needle) ||
                preset.baseUrl.lowercase().contains(needle) ||
                preset.api.label.lowercase().contains(needle)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .animateContentSize(animationSpec = skinMotion().sizeSpec),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PresetActionCard(
            title = "自定义供应商",
            summary = "Base URL · API Key",
            icon = ZhiIcons.tune,
            selected = selectedPresetId == customPreset.id,
            onClick = { onPick(customPreset) },
        )
        PresetActionCard(
            title = "使用订阅账号登录",
            summary = "Claude、ChatGPT、GitHub Copilot、WorkBuddy",
            icon = ZhiIcons.roleCard,
            onClick = onOpenSubscription,
        )

        ProviderDivider(modifier = Modifier.padding(vertical = 2.dp))

        ProviderLabel(
            text = "内置供应商",
            insideMargin = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ProviderField(
                value = query,
                onValueChange = { query = it },
                label = "搜索名称、域名或协议…",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(skinMotion().fadeInSpec),
                exit = fadeOut(skinMotion().fadeOutSpec),
            ) {
                ProviderIconButton(
                    icon = ZhiIcons.close,
                    description = "清空搜索",
                    onClick = { query = "" },
                    iconSize = 15.dp,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PresetCategoryTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val chipBg by animateColorAsState(
                    targetValue = if (isSelected) scheme.primary else scheme.surfaceContainer,
                    animationSpec = skinMotion().colorSpec,
                    label = "presetCatBg",
                )
                val chipFg by animateColorAsState(
                    targetValue = if (isSelected) scheme.onPrimary else scheme.onBackground,
                    animationSpec = skinMotion().colorSpec,
                    label = "presetCatFg",
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(chipBg)
                        .border(
                            width = 0.75.dp,
                            color = if (isSelected) Color.Transparent else scheme.outline.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(16.dp),
                        )
                        .clickable { selectedTab = tab }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    ProviderText(
                        text = tab.label,
                        color = chipFg,
                        fontSize = providerFontSize(small = true),
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }

        if (filteredPresets.isEmpty()) {
            ProviderText(
                text = "未找到匹配的供应商",
                color = scheme.onSurfaceVariant,
                fontSize = providerFontSize(small = true),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
            )
        } else {
            filteredPresets.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        PresetGridCard(
                            preset = preset,
                            selected = preset.id == selectedPresetId,
                            onClick = { onPick(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowPresets.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetActionCard(
    title: String,
    summary: String,
    icon: Painter,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = providerColors()
    ProviderCard(
        modifier = Modifier.fillMaxWidth(),
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainer,
    ) {
        ProviderRow(
            title = title,
            summary = summary,
            startAction = { ProviderPlate(icon = icon, color = SettingsPlateColors.blue) },
            endActions = {
                ProviderIcon(
                    painter = ZhiIcons.expand,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 供应商模板网格里的一张卡。
 *
 * **不用 `ProviderRow`**：那条路径在 Miuix 分支会把 summary 交给
 * `BasicComponent(summary: String)`，只能截断成一行、读不全；而 M3E 分支
 * 又因为没给 `maxLines` 让长域名折成两三行，把两列网格撑得高低不齐。
 * 这一页是网格，高度必须稳，所以两个分支都走同一种显式布局：
 * 图标 + 标题 + **一行可横向滚动的域名**。
 */
@Composable
private fun PresetGridCard(
    preset: PiProviderPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = providerColors()
    val domain = remember(preset.baseUrl) {
        preset.baseUrl.removePrefix("https://").removePrefix("http://").substringBefore('/').ifBlank { preset.api.label }
    }
    ProviderCard(
        modifier = modifier,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 卡片自己不做点击，整行可点 —— 与 ProviderRow 的 M3E 分支一致。
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderBrandIconBox(
                icon = preset.icon,
                name = preset.name,
                size = 32.dp,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                ProviderText(
                    text = preset.name,
                    color = scheme.onBackground,
                    fontSize = providerFontSize(),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ProviderSummaryLine(
                    text = domain,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private data class OAuthRealmOption(
    val title: String,
    val summary: String,
    val iconKey: String,
    val iconName: String,
    val onClick: () -> Unit,
)

@Composable
private fun OAuthRealmPicker(
    groupTitle: String,
    options: List<OAuthRealmOption>,
    onBack: () -> Unit,
) {
    ProviderGroup(groupTitle) {
        options.forEach { opt ->
            ProviderRow(
                title = opt.title,
                summary = opt.summary,
                startAction = { ProviderBrandIconBox(icon = opt.iconKey, name = opt.iconName, size = 30.dp) },
                onClick = opt.onClick,
            )
        }
    }
    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        ProviderButton("返回", onBack)
    }
}

@Composable
private fun OAuthBrowserAuthStep(
    groupTitle: String,
    url: String,
    error: String?,
    onOpenBrowser: () -> Unit,
    onRetry: (() -> Unit)?,
    onBack: () -> Unit,
) {
    val scheme = providerColors()
    ProviderGroup(groupTitle) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (error != null) {
                ProviderFieldError(error, touched = true)
            } else {
                ProviderText(
                    text = if (url.isNotEmpty()) "请在浏览器完成登录授权" else "正在准备授权…",
                    color = scheme.onSurfaceVariant,
                    fontSize = providerFontSize(small = true),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (url.isNotBlank()) ProviderButton("打开浏览器", onOpenBrowser)
                if (error != null && onRetry != null) {
                    ProviderButton("重试", onRetry)
                }
                ProviderButton(if (error != null) "返回" else "取消", onBack)
            }
        }
    }
}

@Composable
private fun ApiProfileForm(
    draft: ApiProfileDraft,
    workBuddyAccount: WorkBuddyAccountUiState?,
    traeAccount: TraeAccountUiState?,
    onChange: ((ApiProfileDraft) -> ApiProfileDraft) -> Unit,
    onSwitchPresetStep: () -> Unit,
    onFetchDraftModels: suspend (ApiProfileDraft) -> Result<List<ModelOption>>,
    onRefreshWorkBuddyBalance: (String) -> Unit,
    onCheckinWorkBuddy: (String) -> Unit,
    onReloginWorkBuddy: (String, WorkBuddyWire.Region?) -> Unit,
    onRefreshTraeBalance: (String) -> Unit,
    onCheckinTrae: (String) -> Unit,
    onReloginTrae: (String, TraeWire.Region?) -> Unit,
) {
    val scheme = providerColors()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var allowCleartext by remember(draft.id) {
        mutableStateOf(draft.baseUrl.startsWith("http://", ignoreCase = true))
    }
    var nameTouched by remember(draft.id) { mutableStateOf(false) }
    var baseUrlTouched by remember(draft.id) { mutableStateOf(false) }
    var expandedModelKeys by remember(draft.id) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var expandedThinkingKeys by remember(draft.id) { mutableStateOf<Set<String>>(emptySet()) }
    var advancedExpanded by remember(draft.id) { mutableStateOf(false) }
    val connection = listOf(draft.id, draft.protocol, draft.baseUrl, draft.apiKey, draft.extraHeaders)
    var fetchingCatalog by remember(connection) { mutableStateOf(false) }
    var fetchStatus by remember(connection) { mutableStateOf("") }
    var fetchedModels by remember(connection) { mutableStateOf<List<ModelOption>>(emptyList()) }
    var modelQuery by remember(fetchedModels) { mutableStateOf("") }
    var fetchedLimit by remember(fetchedModels, modelQuery) { mutableStateOf(15) }

    LaunchedEffect(draft.baseUrl) {
        val url = draft.baseUrl
        if (url.startsWith("http://", ignoreCase = true)) {
            allowCleartext = true
        } else if (url.startsWith("https://", ignoreCase = true)) {
            allowCleartext = false
        }
    }

    Column {
        if (!draft.isEditing) {
            val activePreset = PiCatalogAndPresets.presets.firstOrNull { it.id == draft.presetId }
            ProviderCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                color = scheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ProviderBrandIconBox(
                        icon = activePreset?.icon.orEmpty(),
                        name = activePreset?.name ?: "自定义",
                        size = 32.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        ProviderText(
                            text = "当前模板：${activePreset?.name ?: "自定义供应商"}",
                            color = scheme.onBackground,
                            fontSize = providerFontSize(),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (activePreset != null && !activePreset.isCustom) {
                            ProviderSummaryLine(
                                text = activePreset.api.label,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 1.dp),
                            )
                        }
                    }
                    ProviderButton(text = "更换模板", onClick = onSwitchPresetStep)
                }
            }
        }

        ProviderGroup("基本连接") {
            ProviderField(
                value = draft.name,
                onValueChange = { value ->
                    nameTouched = true
                    onChange { it.copy(name = value) }
                },
                label = "供应商显示名称",
                useLabelAsPlaceholder = false,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            )
            ProviderFieldError(message = draft.nameError, touched = nameTouched)

            val isOAuthBridge = draft.protocol == ApiProtocol.WORKBUDDY || draft.protocol == ApiProtocol.TRAE
            if (!isOAuthBridge) {
                val protocols = remember {
                    ApiProtocol.entries.filter {
                        it.userSelectable && (!it.debugOnly || com.zhizhu.zhicode.compose.BuildConfig.DEBUG)
                    }
                }
                ProviderProtocolChoice(
                    items = protocols.map { it.label },
                    selectedIndex = protocols.indexOf(draft.protocol).coerceAtLeast(0),
                    title = "接口格式",
                    onSelectedIndexChange = { index ->
                        protocols.getOrNull(index)?.let { protocol ->
                            onChange { draftNow ->
                                val autoFill = protocol == ApiProtocol.ZCODE && draftNow.baseUrl.isBlank()
                                if (autoFill) {
                                    baseUrlTouched = true
                                    draftNow.copy(
                                        protocol = protocol,
                                        baseUrl = ZCODE_GATEWAY,
                                        extraHeaders = ZCODE_HEADERS_JSON,
                                    )
                                } else {
                                    draftNow.copy(protocol = protocol)
                                }
                            }
                        }
                    },
                )

                ProviderField(
                    value = draft.baseUrl,
                    onValueChange = { value ->
                        baseUrlTouched = true
                        onChange { it.copy(baseUrl = value) }
                    },
                    label = if (draft.protocol == ApiProtocol.BEDROCK_CONVERSE_STREAM) "Base URL（Bedrock 可留空）" else "Base URL",
                    useLabelAsPlaceholder = false,
                    keyboardType = KeyboardType.Uri,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
                ProviderFieldError(message = draft.baseUrlError, touched = baseUrlTouched)

                ProviderField(
                    value = draft.apiKey,
                    onValueChange = { value -> onChange { it.copy(apiKey = value) } },
                    label = when {
                        draft.isEditing -> "API Key（留空沿用原密钥）"
                        draft.protocol == ApiProtocol.ZCODE -> "ZCode 授权码"
                        else -> "API Key"
                    },
                    secret = true,
                    useLabelAsPlaceholder = false,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )

                if (draft.protocol == ApiProtocol.ZCODE) {
                    ProviderRow(
                        title = "重置为 ZCode 默认值",
                        summary = "恢复默认网关地址与版本请求头",
                        onClick = {
                            baseUrlTouched = true
                            onChange { it.copy(baseUrl = ZCODE_GATEWAY, extraHeaders = ZCODE_HEADERS_JSON) }
                        },
                    )
                }
            }
        }

        if (draft.protocol == ApiProtocol.WORKBUDDY && !draft.id.isNullOrBlank()) {
            WorkBuddyAccountSection(
                profileId = draft.id,
                account = workBuddyAccount,
                onRefreshBalance = { onRefreshWorkBuddyBalance(draft.id) },
                onCheckin = { onCheckinWorkBuddy(draft.id) },
                onRelogin = { onReloginWorkBuddy(draft.id, workBuddyAccount?.region) },
            )
        } else if (draft.protocol == ApiProtocol.TRAE && !draft.id.isNullOrBlank()) {
            TraeAccountSection(
                profileId = draft.id,
                account = traeAccount,
                onRefreshBalance = { onRefreshTraeBalance(draft.id) },
                onCheckin = { onCheckinTrae(draft.id) },
                onRelogin = { onReloginTrae(draft.id, traeAccount?.region) },
            )
        }

        ProviderGroup("模型配置") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProviderText(
                    text = "已配置 ${draft.models.size} 个",
                    color = scheme.onSurfaceVariant,
                    fontSize = providerFontSize(small = true),
                    modifier = Modifier.weight(1f),
                )
                ProviderButton(
                    text = if (fetchingCatalog) "拉取中…" else "获取模型",
                    onClick = {
                        if (!fetchingCatalog) {
                            baseUrlTouched = true
                            focusManager.clearFocus()
                            if (draft.baseUrlError == null) {
                                fetchingCatalog = true
                                fetchedModels = emptyList()
                                fetchStatus = ""
                                scope.launch {
                                    val result = onFetchDraftModels(draft)
                                    fetchingCatalog = false
                                    fetchedModels = result.getOrDefault(emptyList())
                                    fetchStatus = when {
                                        result.isFailure -> result.exceptionOrNull()?.message ?: "获取模型失败"
                                        fetchedModels.isEmpty() -> "端点未返回可用模型"
                                        else -> ""
                                    }
                                }
                            }
                        }
                    },
                )
                ProviderButton(
                    text = "手动添加",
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
                        expandedModelKeys = expandedModelKeys + fresh.id
                    },
                )
            }

            if (fetchStatus.isNotBlank()) {
                ProviderText(
                    text = fetchStatus,
                    color = scheme.onSurfaceVariant,
                    fontSize = providerFontSize(small = true),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (fetchedModels.isNotEmpty()) {
                if (fetchedModels.size > 15) {
                    ProviderField(
                        value = modelQuery,
                        onValueChange = { modelQuery = it },
                        label = "搜索模型",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                val matches = remember(fetchedModels, modelQuery) {
                    val query = modelQuery.trim()
                    fetchedModels.filter {
                        it.id.contains(query, ignoreCase = true) || it.displayName.contains(query, ignoreCase = true)
                    }
                }
                if (matches.isEmpty()) {
                    ProviderText(
                        text = "未找到匹配的模型",
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                val configuredIds = draft.models.mapTo(HashSet()) { it.id }
                matches.take(fetchedLimit).forEach { option ->
                    val added = option.id in configuredIds
                    ProviderRow(
                        title = option.displayName,
                        summary = option.summary ?: option.id.takeUnless { it == option.displayName },
                        endActions = {
                            ProviderIcon(
                                painter = if (added) ZhiIcons.check else ZhiIcons.add,
                                contentDescription = if (added) "已添加" else "添加模型",
                                tint = if (added) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        onClick = if (added) null else {
                            {
                                focusManager.clearFocus()
                                val model = option.presetConfig ?: PiCatalogAndPresets.inferModelConfig(
                                    id = option.id,
                                    displayName = option.displayName,
                                    api = draft.protocol.toPiFormat(),
                                )
                                onChange { current ->
                                    if (current.models.any { it.id == model.id }) current
                                    else current.copy(
                                        models = current.models + model,
                                        model = current.model.ifBlank { model.id },
                                    )
                                }
                            }
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (matches.size > fetchedLimit) {
                    ProviderRow(
                        title = "显示更多模型",
                        onClick = { fetchedLimit += 15 },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (draft.models.isNotEmpty()) {
                    ProviderDivider(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                }
            }

            draft.models.forEachIndexed { index, modelCfg ->
                val itemKey = "${index}:${modelCfg.id}"
                val isExpanded = (modelCfg.id in expandedModelKeys) || (itemKey in expandedModelKeys)
                val thinkingExpanded = (modelCfg.id in expandedThinkingKeys) || (itemKey in expandedThinkingKeys)
                val isDefault = modelCfg.id == draft.model.trim()
                val levels = resolveSupportedThinkingLevels(modelCfg)
                val capSummary = buildString {
                    append(modelCfg.id)
                    append(" · ")
                    append(if (modelCfg.reasoning) "推理(${levels.joinToString("/") { it.id }})" else "非推理")
                    append(" · ")
                    append(if (modelCfg.supportsImage) "视觉" else "纯文本")
                    append(" · ")
                    append("${modelCfg.contextWindow / 1000}K/${modelCfg.maxTokens / 1000}K")
                }

                ProviderRow(
                    title = modelCfg.name.ifBlank { modelCfg.id } + if (isDefault) "（默认）" else "",
                    summary = capSummary,
                    startAction = {
                        ProviderIcon(
                            painter = if (isExpanded) ZhiIcons.collapse else ZhiIcons.expand,
                            contentDescription = "展开或收起",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    endActions = {
                        if (!isDefault) {
                            ProviderIconButton(
                                icon = ZhiIcons.check,
                                description = "设为默认模型",
                                onClick = { onChange { it.copy(model = modelCfg.id) } },
                                iconSize = 15.dp,
                            )
                        }
                        ProviderIconButton(
                            icon = ZhiIcons.delete,
                            description = "删除模型",
                            onClick = {
                                onChange { current ->
                                    val next = current.models.filterIndexed { i, _ -> i != index }
                                    val nextDefault = if (current.model.trim() == modelCfg.id) {
                                        next.firstOrNull()?.id.orEmpty()
                                    } else {
                                        current.model
                                    }
                                    current.copy(models = next, model = nextDefault)
                                }
                            },
                            iconSize = 15.dp,
                        )
                    },
                    onClick = {
                        expandedModelKeys = if (isExpanded) {
                            expandedModelKeys - modelCfg.id - itemKey
                        } else {
                            expandedModelKeys + modelCfg.id + itemKey
                        }
                    },
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                )

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = skinMotion().expandIn(),
                    exit = skinMotion().expandOut(),
                ) {
                    PiModelCardEditor(
                        model = modelCfg,
                        isDefault = isDefault,
                        thinkingMapExpanded = thinkingExpanded,
                        onToggleThinkingMap = {
                            expandedThinkingKeys = if (thinkingExpanded) {
                                expandedThinkingKeys - modelCfg.id - itemKey
                            } else {
                                expandedThinkingKeys + modelCfg.id + itemKey
                            }
                        },
                        onSetDefault = { onChange { it.copy(model = modelCfg.id) } },
                        onUpdate = { updated ->
                            if (updated.id != modelCfg.id) {
                                val updatedKey = "${index}:${updated.id}"
                                expandedModelKeys = expandedModelKeys - modelCfg.id - itemKey + updatedKey
                                if (thinkingExpanded) {
                                    expandedThinkingKeys = expandedThinkingKeys - modelCfg.id - itemKey + updatedKey
                                }
                            }
                            val wasDefault = draft.model.trim() == modelCfg.id
                            onChange { current ->
                                current.copy(
                                    models = current.models.mapIndexed { i, existing -> if (i == index) updated else existing },
                                    model = if (wasDefault) updated.id else current.model,
                                )
                            }
                        },
                    )
                }
            }
        }

        ProviderGroup("高级选项") {
            ProviderRow(
                title = "连接与兼容性",
                startAction = {
                    ProviderIcon(
                        painter = if (advancedExpanded) ZhiIcons.collapse else ZhiIcons.expand,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = { advancedExpanded = !advancedExpanded },
            )
            AnimatedVisibility(
                visible = advancedExpanded,
                enter = fadeIn(skinMotion().fadeInSpec),
                exit = fadeOut(skinMotion().fadeOutSpec),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    ProviderField(
                        value = draft.providerKey,
                        onValueChange = { value ->
                            val cleaned = value.lowercase().replace(Regex("[^a-z0-9-]"), "")
                            onChange { it.copy(providerKey = cleaned) }
                        },
                        label = "Pi Provider Key（可选）",
                        useLabelAsPlaceholder = false,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                    ProviderToggle(
                        title = "允许明文 HTTP",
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
                    RequestHeadersKvEditor(
                        rawJson = draft.extraHeaders,
                        onUpdateJson = { json -> onChange { it.copy(extraHeaders = json) } },
                    )
                    ProviderField(
                        value = draft.compatJson,
                        onValueChange = { value -> onChange { it.copy(compatJson = value) } },
                        label = "兼容性 compat (JSON，如 {\"thinkingFormat\":\"deepseek\"})",
                        useLabelAsPlaceholder = true,
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

    }
}

/** CC Switch PiProviderForm 同款单模型展开编辑区（ID/名称/推理/视觉/窗口/thinkingLevelMap）。 */
@Composable
private fun PiModelCardEditor(
    model: PiModelConfig,
    isDefault: Boolean,
    thinkingMapExpanded: Boolean,
    onToggleThinkingMap: () -> Unit,
    onSetDefault: () -> Unit,
    onUpdate: (PiModelConfig) -> Unit,
) {
    val scheme = providerColors()
    var ctxInput by remember(model.id, model.contextWindow) {
        mutableStateOf(model.contextWindow.toString())
    }
    var maxOutInput by remember(model.id, model.maxTokens) {
        mutableStateOf(model.maxTokens.toString())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ProviderField(
            value = model.id,
            onValueChange = { raw ->
                val cleaned = raw.trim()
                if (cleaned.isNotEmpty()) {
                    onUpdate(model.copy(id = cleaned))
                } else {
                    onUpdate(model.copy(id = ""))
                }
            },
            label = "模型 ID（如 deepseek-chat / claude-sonnet-4-6）",
            useLabelAsPlaceholder = true,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProviderField(
                value = model.name,
                onValueChange = { onUpdate(model.copy(name = it)) },
                label = "显示名称（可留空同 ID）",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            if (!isDefault) {
                ProviderButton(text = "设为默认", onClick = onSetDefault)
            }
        }

        ProviderToggle(
            title = "支持推理 (Reasoning)",
            checked = model.reasoning,
            onCheckedChange = { checked -> onUpdate(model.copy(reasoning = checked)) },
        )
        ProviderToggle(
            title = "支持图片输入 (Vision)",
            checked = model.supportsImage,
            onCheckedChange = { checked -> onUpdate(model.copy(supportsImage = checked)) },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProviderField(
                value = ctxInput,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    ctxInput = digits
                    digits.toIntOrNull()?.takeIf { it >= PiModelConfig.MIN_CONTEXT_WINDOW }?.let {
                        onUpdate(model.copy(contextWindow = it))
                    }
                },
                label = "上下文窗口",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            ProviderField(
                value = maxOutInput,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }
                    maxOutInput = digits
                    digits.toIntOrNull()?.takeIf { it >= PiModelConfig.MIN_MAX_TOKENS }?.let {
                        onUpdate(model.copy(maxTokens = it))
                    }
                },
                label = "最大输出",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }

        if (model.reasoning) {
            ProviderRow(
                title = "推理档位映射 (thinkingLevelMap)",
                summary = "当前可用：${resolveSupportedThinkingLevels(model).joinToString(" / ") { it.id }} · 已自定义 ${model.thinkingLevelMap.size} 项",
                startAction = {
                    ProviderIcon(
                        painter = if (thinkingMapExpanded) ZhiIcons.collapse else ZhiIcons.expand,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                },
                onClick = onToggleThinkingMap,
            )
            AnimatedVisibility(
                visible = thinkingMapExpanded,
                enter = skinMotion().expandIn(),
                exit = skinMotion().expandOut(),
            ) {
                val configuredLevels = PiThinkingLevel.entries.filter { it in model.thinkingLevelMap }
                val remainingLevels = PiThinkingLevel.entries.filter { it !in model.thinkingLevelMap }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (configuredLevels.isEmpty()) {
                        ProviderText(
                            text = "尚未单独覆盖档位，默认支持 off / minimal / low / medium / high。",
                            color = scheme.onSurfaceVariant,
                            fontSize = providerFontSize(small = true),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    } else {
                        configuredLevels.forEach { level ->
                            ThinkingLevelMapRow(
                                level = level,
                                map = model.thinkingLevelMap,
                                onChangeMap = { nextMap -> onUpdate(model.copy(thinkingLevelMap = nextMap)) },
                            )
                        }
                    }
                    if (remainingLevels.isNotEmpty()) {
                        ProviderDropdownMenu(
                            items = remainingLevels.map { level ->
                                ZhiMenuItem(
                                    text = level.id,
                                    summary = if (level == PiThinkingLevel.OFF) "默认添加为已禁用 (null) 或发送值" else "添加自定义或禁用规则",
                                    onClick = {
                                        val next = model.thinkingLevelMap.toMutableMap()
                                        next[level] = if (level == PiThinkingLevel.OFF) null else level.id
                                        onUpdate(model.copy(thinkingLevelMap = next))
                                    },
                                )
                            },
                            backgroundColor = scheme.secondaryContainer,
                            cornerRadius = 10.dp,
                            minHeight = 34.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ProviderIcon(
                                    painter = ZhiIcons.add,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                ProviderText(
                                    text = "添加推理档位",
                                    color = scheme.primary,
                                    fontSize = providerFontSize(small = true),
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }

        ProviderField(
            value = model.compatJson,
            onValueChange = { onUpdate(model.copy(compatJson = it)) },
            label = "模型兼容性 compat (JSON，可留空)",
            useLabelAsPlaceholder = true,
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ThinkingLevelMapRow(
    level: PiThinkingLevel,
    map: Map<PiThinkingLevel, String?>,
    onChangeMap: (Map<PiThinkingLevel, String?>) -> Unit,
) {
    val scheme = providerColors()
    val mapped = map[level]
    val unsupported = mapped == null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ProviderText(
                text = level.id,
                color = scheme.onBackground,
                fontSize = providerFontSize(),
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            ProviderButton(
                text = if (unsupported) "已禁用 (null)" else "自定义值",
                onClick = {
                    val next = map.toMutableMap()
                    next[level] = if (unsupported) level.id else null
                    onChangeMap(next)
                },
            )
            ProviderIconButton(
                icon = ZhiIcons.close,
                description = "移除档位",
                onClick = {
                    val next = map.toMutableMap()
                    next.remove(level)
                    onChangeMap(next)
                },
                iconSize = 14.dp,
            )
        }
        if (!unsupported) {
            ProviderField(
                value = mapped.orEmpty(),
                onValueChange = { value ->
                    val next = map.toMutableMap()
                    next[level] = value
                    onChangeMap(next)
                },
                label = "映射发送值（如 none / high / HIGH）",
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun RequestHeadersKvEditor(
    rawJson: String,
    onUpdateJson: (String) -> Unit,
) {
    val entries = remember(rawJson) { parseHeadersList(rawJson) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderText(
                text = "请求头 (headers)",
                color = providerColors().onBackground,
                fontSize = providerFontSize(),
                modifier = Modifier.weight(1f),
            )
            ProviderButton(
                text = "+ 添加请求头",
                onClick = {
                    val next = entries + ("X-Custom-Header" to "")
                    onUpdateJson(serializeHeadersList(next))
                },
            )
        }
        entries.forEachIndexed { idx, (key, value) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ProviderField(
                    value = key,
                    onValueChange = { nextKey ->
                        val next = entries.toMutableList()
                        next[idx] = nextKey to value
                        onUpdateJson(serializeHeadersList(next))
                    },
                    label = "Header 名",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                ProviderField(
                    value = value,
                    onValueChange = { nextVal ->
                        val next = entries.toMutableList()
                        next[idx] = key to nextVal
                        onUpdateJson(serializeHeadersList(next))
                    },
                    label = "值",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                ProviderIconButton(
                    icon = ZhiIcons.close,
                    description = "删除请求头",
                    onClick = {
                        val next = entries.filterIndexed { i, _ -> i != idx }
                        onUpdateJson(serializeHeadersList(next))
                    },
                    iconSize = 14.dp,
                )
            }
        }
    }
}

private fun parseHeadersList(rawJson: String): List<Pair<String, String>> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return emptyList()
    val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
    return buildList {
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            add(k to obj.optString(k, ""))
        }
    }
}

private fun serializeHeadersList(items: List<Pair<String, String>>): String {
    val nonEmpty = items.filter { it.first.isNotBlank() }
    if (nonEmpty.isEmpty()) return ""
    val obj = JSONObject()
    for ((k, v) in nonEmpty) {
        obj.put(k.trim(), v)
    }
    return obj.toString()
}

private data class CreditPackRow(
    val name: String,
    val amountText: String,
    val expiryText: String,
)

@Composable
private fun WorkBuddyAccountSection(
    profileId: String,
    account: WorkBuddyAccountUiState?,
    onRefreshBalance: () -> Unit,
    onCheckin: () -> Unit,
    onRelogin: () -> Unit,
) {
    val regionLabel = account?.region?.label ?: "WorkBuddy"
    val identity = account?.let { acc ->
        acc.nickname.ifBlank { acc.uid.take(8) }.takeIf { it.isNotEmpty() }
    }
    val accountTitle = if (identity != null) "$regionLabel · $identity" else regionLabel
    val balance = account?.balance
    val balanceText = when {
        account == null || account.balanceLoading -> "正在读取…"
        account.balanceError != null -> "读取失败"
        balance == null -> "未读取"
        balance.unlimited -> "无限额度"
        else -> formatCompactNumber(balance.total)
    }
    val totalText = when {
        account == null || (account.balanceLoading && balance == null) -> "正在读取…"
        account.balanceError != null && balance == null -> "读取失败"
        balance == null -> "暂无积分数据"
        balance.unlimited -> "无限额度"
        else -> formatCompactNumber(balance.total)
    }
    val items = balance?.accounts.orEmpty().map { pkg ->
        val amountText = when {
            pkg.unlimited -> "无限额度"
            pkg.size > 0 -> "${formatCompactNumber(pkg.remain)} / ${formatCompactNumber(pkg.size)}"
            else -> formatCompactNumber(pkg.remain)
        }
        CreditPackRow(
            name = pkg.name,
            amountText = amountText,
            expiryText = formatWorkBuddyExpiry(pkg, balance?.cycleEnd.orEmpty()),
        )
    }
    val cycleText = if (balance?.unlimited == true) formatWorkBuddyDate(balance.cycleEnd) else ""

    OAuthAccountSection(
        groupTitle = "WorkBuddy 账号",
        accountTitle = accountTitle,
        uid = account?.takeIf { it.uid.isNotBlank() && it.nickname.isNotBlank() }?.uid,
        iconKey = "tencent",
        iconName = "WorkBuddy",
        balanceRowTitle = "剩余积分",
        balanceText = balanceText,
        hasBalanceError = account?.balanceError != null,
        dialogTitle = "积分详情",
        totalLabel = "剩余总积分",
        totalText = totalText,
        showCheckin = true,
        checkinBusy = account?.checkinBusy == true,
        checkinMessage = account?.checkinMessage.orEmpty(),
        balanceLoading = account?.balanceLoading == true,
        balanceError = account?.balanceError,
        packs = items,
        emptyNote = when {
            balance == null -> ""
            balance.unlimited && cycleText.isNotEmpty() -> "周期截止：$cycleText"
            !balance.unlimited -> "暂无积分来源明细"
            else -> ""
        },
        profileId = profileId,
        onRefreshBalance = onRefreshBalance,
        onCheckin = onCheckin,
        onRelogin = onRelogin,
    )
}

@Composable
private fun TraeAccountSection(
    profileId: String,
    account: TraeAccountUiState?,
    onRefreshBalance: () -> Unit,
    onCheckin: () -> Unit,
    onRelogin: () -> Unit,
) {
    val regionLabel = account?.region?.label ?: "Trae"
    val identity = account?.let { acc ->
        acc.nickname.ifBlank { acc.uid.take(8) }.takeIf { it.isNotEmpty() }
    }
    val accountTitle = if (identity != null) "$regionLabel · $identity" else regionLabel
    val balance = account?.balance
    val balanceText = when {
        account == null || account.balanceLoading -> "正在读取…"
        account.balanceError != null -> "读取失败"
        balance == null -> "未读取"
        balance.unlimited -> "无限额度"
        else -> formatTraeAmount(balance.totalRemain, balance.unit)
    }
    val totalText = when {
        account == null || (account.balanceLoading && balance == null) -> "正在读取…"
        account.balanceError != null && balance == null -> "读取失败"
        balance == null -> "暂无额度数据"
        balance.unlimited -> "无限额度"
        else -> formatTraeAmount(balance.totalRemain, balance.unit)
    }
    val isCn = account?.region != TraeWire.Region.GLOBAL
    val items = balance?.packs.orEmpty().map { pkg ->
        val amountText = when {
            pkg.unlimited -> "无限额度"
            pkg.limit > 0 -> "${formatTraeAmount(pkg.remain, pkg.unit)} / ${formatTraeAmount(pkg.limit, pkg.unit)}"
            else -> formatTraeAmount(pkg.remain, pkg.unit)
        }
        val exp = TraeWire.formatDateTimeMs(pkg.expiresAtMs)
        CreditPackRow(
            name = pkg.name,
            amountText = amountText,
            expiryText = if (exp.isNotEmpty()) "到期：$exp" else "到期：未提供",
        )
    }
    val resetNote = if (balance != null && balance.packs.isEmpty() && balance.nextResetAtMs > 0L) {
        "重置时间：${TraeWire.formatDateTimeMs(balance.nextResetAtMs)}"
    } else {
        ""
    }

    OAuthAccountSection(
        groupTitle = "Trae 账号",
        accountTitle = accountTitle,
        uid = account?.takeIf { it.uid.isNotBlank() && it.nickname.isNotBlank() }?.uid,
        iconKey = "trae",
        iconName = "Trae",
        balanceRowTitle = if (isCn) "剩余积分" else "剩余额度",
        balanceText = balanceText,
        hasBalanceError = account?.balanceError != null,
        dialogTitle = if (isCn) "积分详情" else "额度详情",
        totalLabel = if (isCn) "剩余总积分" else "剩余总额度",
        totalText = totalText,
        showCheckin = isCn,
        checkinBusy = account?.checkinBusy == true,
        checkinMessage = account?.checkinMessage.orEmpty(),
        balanceLoading = account?.balanceLoading == true,
        balanceError = account?.balanceError,
        packs = items,
        emptyNote = when {
            resetNote.isNotEmpty() -> resetNote
            balance != null && !balance.unlimited -> "暂无额度来源明细"
            else -> ""
        },
        profileId = profileId,
        onRefreshBalance = onRefreshBalance,
        onCheckin = onCheckin,
        onRelogin = onRelogin,
    )
}

@Composable
private fun OAuthAccountSection(
    groupTitle: String,
    accountTitle: String,
    uid: String?,
    iconKey: String,
    iconName: String,
    balanceRowTitle: String,
    balanceText: String,
    hasBalanceError: Boolean,
    dialogTitle: String,
    totalLabel: String,
    totalText: String,
    showCheckin: Boolean,
    checkinBusy: Boolean,
    checkinMessage: String,
    balanceLoading: Boolean,
    balanceError: String?,
    packs: List<CreditPackRow>,
    emptyNote: String,
    profileId: String,
    onRefreshBalance: () -> Unit,
    onCheckin: () -> Unit,
    onRelogin: () -> Unit,
) {
    val scheme = providerColors()
    var creditDialogOpen by remember(profileId) { mutableStateOf(false) }

    ProviderGroup(groupTitle) {
        ProviderRow(
            title = accountTitle,
            summary = uid?.let { "UID $it" },
            startAction = { ProviderBrandIconBox(icon = iconKey, name = iconName, size = 28.dp) },
            endActions = { ProviderButton("重新登录", onRelogin) },
        )
        ProviderRow(
            title = balanceRowTitle,
            summary = "点击查看详情",
            endActions = {
                ProviderText(
                    text = balanceText,
                    color = if (hasBalanceError) scheme.onSurfaceVariant else scheme.onBackground,
                    fontSize = providerFontSize(),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            },
            onClick = { creditDialogOpen = true },
        )
    }

    AccountCreditDialog(
        visible = creditDialogOpen,
        profileId = profileId,
        title = dialogTitle,
        totalLabel = totalLabel,
        totalText = totalText,
        showCheckin = showCheckin,
        checkinBusy = checkinBusy,
        checkinMessage = checkinMessage,
        balanceLoading = balanceLoading,
        balanceError = balanceError,
        packs = packs,
        emptyNote = emptyNote,
        onDismiss = { creditDialogOpen = false },
        onRefreshBalance = onRefreshBalance,
        onCheckin = onCheckin,
    )
}

@Composable
private fun AccountCreditDialog(
    visible: Boolean,
    profileId: String,
    title: String,
    totalLabel: String,
    totalText: String,
    showCheckin: Boolean,
    checkinBusy: Boolean,
    checkinMessage: String,
    balanceLoading: Boolean,
    balanceError: String?,
    packs: List<CreditPackRow>,
    emptyNote: String,
    onDismiss: () -> Unit,
    onRefreshBalance: () -> Unit,
    onCheckin: () -> Unit,
) {
    val scheme = providerColors()
    ProviderCustomDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showCheckin) {
                    ProviderButton(text = if (checkinBusy) "签到中…" else "签到") {
                        if (!checkinBusy && profileId.isNotBlank()) onCheckin()
                    }
                }
                ProviderText(
                    text = title,
                    color = scheme.onBackground,
                    fontSize = providerFontSize(),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (showCheckin) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.weight(1f).padding(horizontal = if (showCheckin) 8.dp else 0.dp),
                )
                ProviderButton(text = if (balanceLoading) "刷新中…" else "刷新") {
                    if (!balanceLoading && profileId.isNotBlank()) onRefreshBalance()
                }
            }
        },
        actions = {
            ProviderDialogActionButton("关闭", onDismiss)
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderText(
                text = totalLabel,
                color = scheme.onSurfaceVariant,
                fontSize = providerFontSize(small = true),
                modifier = Modifier.weight(1f),
            )
            ProviderText(
                text = totalText,
                color = scheme.primary,
                fontSize = providerFontSize(),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        if (checkinMessage.isNotBlank()) {
            ProviderText(
                text = "签到：$checkinMessage",
                color = scheme.onSurfaceVariant,
                fontSize = providerFontSize(small = true),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
        if (balanceError != null) {
            ProviderFieldError(balanceError, touched = true)
        }
        if (packs.isNotEmpty()) {
            ProviderDivider(modifier = Modifier.padding(vertical = 4.dp))
            packs.forEachIndexed { idx, pkg ->
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProviderText(
                            text = pkg.name,
                            color = scheme.onBackground,
                            fontSize = providerFontSize(),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        ProviderText(
                            text = pkg.amountText,
                            color = scheme.onBackground,
                            fontSize = providerFontSize(small = true),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                    ProviderText(
                        text = pkg.expiryText,
                        color = scheme.onSurfaceVariant,
                        fontSize = providerFontSize(small = true),
                    )
                }
                if (idx < packs.lastIndex) ProviderDivider()
            }
        } else if (emptyNote.isNotEmpty()) {
            ProviderText(
                text = emptyNote,
                color = scheme.onSurfaceVariant,
                fontSize = providerFontSize(small = true),
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

private fun formatWorkBuddyDate(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.startsWith("0001-01-01")) return ""
    return trimmed.replace('T', ' ').removeSuffix("Z").trim()
}

private fun formatWorkBuddyExpiry(pkg: WorkBuddyWire.CreditAccount, fallbackCycleEnd: String): String {
    val packageEnd = formatWorkBuddyDate(pkg.packageEnd)
    val cycleEnd = formatWorkBuddyDate(pkg.cycleEnd).ifEmpty { formatWorkBuddyDate(fallbackCycleEnd) }
    return when {
        packageEnd.isNotEmpty() && cycleEnd.isNotEmpty() && packageEnd != cycleEnd ->
            "到期：$packageEnd · 周期：$cycleEnd"
        packageEnd.isNotEmpty() -> "到期：$packageEnd"
        cycleEnd.isNotEmpty() -> "到期：$cycleEnd"
        else -> "到期：未提供"
    }
}

private fun formatTraeAmount(value: Double, unit: String): String {
    val num = formatCompactNumber(value)
    return when (unit.uppercase(Locale.US)) {
        "USD" -> "$$num"
        "CNY" -> "¥$num"
        else -> num
    }
}

private fun formatCompactNumber(value: Double): String {
    if (value <= 0.0) return "0"
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) {
        asLong.toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
