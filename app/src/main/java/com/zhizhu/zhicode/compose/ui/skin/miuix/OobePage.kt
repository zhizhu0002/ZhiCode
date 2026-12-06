@file:OptIn(top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi::class)

package com.zhizhu.zhicode.compose.ui.skin.miuix

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zhizhu.zhicode.RuntimeInstaller
import com.zhizhu.zhicode.UbuntuMirrorSource
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.runtime.OobePermissions
import com.zhizhu.zhicode.compose.runtime.OobePermissionsSnapshot
import com.zhizhu.zhicode.compose.runtime.OobeStep
import com.zhizhu.zhicode.compose.runtime.oobeNextEnabled
import com.zhizhu.zhicode.compose.data.ThemeSettings
import com.zhizhu.zhicode.compose.theme.ZhiRadius
import com.zhizhu.zhicode.compose.ui.PageFeedbackSlot
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.compose.ui.ZhiMotion
import com.zhizhu.zhicode.compose.ui.dialogs.DialogShell
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideInsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.DialogWideOutsideMargin
import com.zhizhu.zhicode.compose.ui.dialogs.PrimaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.SecondaryButton
import com.zhizhu.zhicode.compose.ui.dialogs.ZhiDialogWidth
import com.zhizhu.zhicode.compose.ui.settings.SettingsGroup
import com.zhizhu.zhicode.compose.ui.settings.SettingsIconPlate
import com.zhizhu.zhicode.compose.ui.settings.SettingsPlateColors
import com.zhizhu.zhicode.shizuku.ShizukuBridge
import rikka.shizuku.Shizuku
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/** 初始引导页。 */
@Composable
fun OobePage(
    state: WorkspaceUiState,
    canDismissDirectly: Boolean,
    onRefreshPermissions: () -> Unit,
    onNextStep: () -> Unit,
    onBackStep: () -> Unit,
    onDismissReopened: () -> Unit,
    onSelectRuntimeMirror: (String) -> Unit = {},
    onInstallRuntime: () -> Unit,
    onRepairRuntime: () -> Unit,
    onToggleRoot: (Boolean) -> Unit,
    onChangeTheme: ((ThemeSettings) -> ThemeSettings) -> Unit,
    onOpenApiConfig: () -> Unit,
    onSkipOrFinish: () -> Unit,
    onInstallMirror: (String) -> Unit = { mirrorId ->
        onSelectRuntimeMirror(mirrorId)
        onInstallRuntime()
    },
) {
    val context = LocalContext.current
    val scheme = MiuixTheme.colorScheme
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrollBehavior = MiuixScrollBehavior()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onRefreshPermissions()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var shizukuHint by remember { mutableStateOf<String?>(null) }
    var storagePromptTried by remember { mutableStateOf(false) }
    var notifPromptTried by remember { mutableStateOf(false) }
    var mirrorDialogOpen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val onPerm = Shizuku.OnRequestPermissionResultListener { _, _ -> onRefreshPermissions() }
        val onDead = Shizuku.OnBinderDeadListener { onRefreshPermissions() }
        val onRecv = Shizuku.OnBinderReceivedListener { onRefreshPermissions() }
        runCatching { Shizuku.addRequestPermissionResultListener(onPerm) }
        runCatching { Shizuku.addBinderDeadListener(onDead) }
        runCatching { Shizuku.addBinderReceivedListenerSticky(onRecv) }
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(onPerm) }
            runCatching { Shizuku.removeBinderDeadListener(onDead) }
            runCatching { Shizuku.removeBinderReceivedListener(onRecv) }
        }
    }

    val openIntentSafe: (Intent, Intent?) -> Unit = { primary, fallback ->
        val ok = runCatching { context.startActivity(primary); true }.getOrDefault(false)
        if (!ok && fallback != null) {
            runCatching { context.startActivity(fallback) }
        }
    }

    val storageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        onRefreshPermissions()
        val snap = OobePermissions.inspect(context)
        if (snap.legacyStorageGranted && !snap.allFilesGranted && Build.VERSION.SDK_INT >= 30) {
            openIntentSafe(
                OobePermissions.allFilesAccessIntent(context),
                OobePermissions.allFilesAccessFallbackIntent(),
            )
        } else if (!snap.legacyStorageGranted && storagePromptTried) {
            openIntentSafe(OobePermissions.appDetailsIntent(context), null)
        }
        storagePromptTried = true
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onRefreshPermissions()
        if (!granted && notifPromptTried) {
            openIntentSafe(
                OobePermissions.notificationSettingsIntent(context),
                OobePermissions.appDetailsIntent(context),
            )
        }
        notifPromptTried = true
    }

    val step = state.oobeStep
    val perms = state.oobePermissions
    val hasActiveApi = state.profileName != "未配置" && state.modelLabel != "未设置"
    val selectedRuntimeMirror = UbuntuMirrorSource.findById(state.ubuntuMirrorId)
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(step) { keyboardController?.hide() }
    LaunchedEffect(state.runtimeInstalling) {
        if (state.runtimeInstalling) mirrorDialogOpen = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = step.title,
                largeTitle = "欢迎使用 ZhiCode",
                scrollBehavior = scrollBehavior,
                color = scheme.surface,
                navigationIcon = {
                    AnimatedContent(
                        targetState = step != OobeStep.PERMISSIONS,
                        transitionSpec = {
                            fadeIn(animationSpec = ZhiMotion.fadeInSpec)
                                .togetherWith(fadeOut(animationSpec = ZhiMotion.fadeOutSpec))
                        },
                        label = "oobeNavIcon",
                    ) { showBack ->
                        if (showBack) {
                            IconButton(
                                onClick = onBackStep,
                                enabled = !(step == OobeStep.RUNTIME && state.runtimeInstalling),
                            ) {
                                Icon(
                                    painter = ZhiIcons.back,
                                    contentDescription = "上一步",
                                    tint = scheme.onBackground,
                                )
                            }
                        } else if (canDismissDirectly) {
                            IconButton(onClick = onDismissReopened) {
                                Icon(
                                    painter = ZhiIcons.close,
                                    contentDescription = "关闭引导",
                                    tint = scheme.onBackground,
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = scheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    AnimatedContent(
                        targetState = step,
                        transitionSpec = {
                            fadeIn(animationSpec = ZhiMotion.fadeInSpec)
                                .togetherWith(fadeOut(animationSpec = ZhiMotion.fadeOutSpec))
                                .using(SizeTransform(clip = false))
                        },
                        label = "oobeBottomBar",
                    ) { activeStep ->
                        OobeBottomBar(
                            state = state.copy(oobeStep = activeStep),
                            perms = perms,
                            hasActiveApi = hasActiveApi,
                            onNextStep = onNextStep,
                            onBackStep = onBackStep,
                            onOpenApiConfig = onOpenApiConfig,
                            onSkipOrFinish = onSkipOrFinish,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                OobeStepStrip(
                    current = step,
                    modifier = Modifier.padding(
                        top = padding.calculateTopPadding() + 4.dp,
                        start = 12.dp,
                        end = 12.dp,
                        bottom = 8.dp,
                    ),
                )
                AnimatedContent(
                    targetState = step,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    transitionSpec = {
                        val forward = targetState.index >= initialState.index
                        (slideInHorizontally(animationSpec = ZhiMotion.enterSpec) { if (forward) it / 4 else -it / 4 } +
                            fadeIn(animationSpec = ZhiMotion.fadeInSpec))
                            .togetherWith(
                                slideOutHorizontally(animationSpec = ZhiMotion.exitSpec) { if (forward) -it / 4 else it / 4 } +
                                    fadeOut(animationSpec = ZhiMotion.fadeOutSpec),
                            )
                            .using(SizeTransform(clip = false))
                    },
                    label = "oobeStepContent",
                ) { activeStep ->
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxHeight()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            top = 4.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp,
                        ),
                        overscrollEffect = null,
                    ) {
                        when (activeStep) {
                            OobeStep.AGREEMENT -> {
                                item(key = "agreementBody") { OobeAgreementBody() }
                            }
                            OobeStep.PERMISSIONS -> {
                        item(key = "requiredPerms") {
                            SettingsGroup("基础权限（必需）") {
                                PermissionRow(
                                    title = "存储空间访问",
                                    summary = when {
                                        perms.storageGranted -> "已授予"
                                        !perms.legacyStorageGranted -> "未授予读写权限 · 点击授权"
                                        else -> "未开启所有文件访问权限 · 点击前往设置"
                                    },
                                    granted = perms.storageGranted,
                                    icon = ZhiIcons.directory,
                                    plate = SettingsPlateColors.blue,
                                    onClick = {
                                        if (!perms.legacyStorageGranted) {
                                            storageLauncher.launch(OobePermissions.STORAGE_RUNTIME_PERMISSIONS)
                                        } else if (!perms.allFilesGranted) {
                                            openIntentSafe(
                                                OobePermissions.allFilesAccessIntent(context),
                                                OobePermissions.allFilesAccessFallbackIntent(),
                                            )
                                        }
                                    },
                                )
                                PermissionRow(
                                    title = "通知权限",
                                    summary = if (perms.notificationsGranted) "已授予" else "未开启 · 点击授权",
                                    granted = perms.notificationsGranted,
                                    icon = ZhiIcons.info,
                                    plate = SettingsPlateColors.green,
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= 33 && !notifPromptTried) {
                                            notifPromptTried = true
                                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            openIntentSafe(
                                                OobePermissions.notificationSettingsIntent(context),
                                                OobePermissions.appDetailsIntent(context),
                                            )
                                        }
                                    },
                                )
                                PermissionRow(
                                    title = "忽略电池优化",
                                    summary = if (perms.batteryOptimizationIgnored) "已加入白名单" else "未加入 · 点击允许后台运行",
                                    granted = perms.batteryOptimizationIgnored,
                                    icon = ZhiIcons.timeout,
                                    plate = SettingsPlateColors.orange,
                                    onClick = {
                                        openIntentSafe(
                                            OobePermissions.batteryOptimizationIntent(context),
                                            OobePermissions.batterySettingsFallbackIntent(),
                                        )
                                    },
                                )
                            }
                        }
                        item(key = "optionalCaps") {
                            SettingsGroup("可选能力") {
                                PermissionRow(
                                    title = "安装未知应用",
                                    summary = if (perms.installPackagesGranted) "已允许" else "未开启 · Agent 安装 APK 时需要",
                                    granted = perms.installPackagesGranted,
                                    icon = ZhiIcons.apps,
                                    plate = SettingsPlateColors.purple,
                                    onClick = {
                                        openIntentSafe(
                                            OobePermissions.unknownAppSourcesIntent(context),
                                            OobePermissions.appDetailsIntent(context),
                                        )
                                    },
                                )
                                PermissionRow(
                                    title = "Shizuku",
                                    summary = shizukuHint ?: perms.shizukuLabel,
                                    granted = perms.shizukuState == ShizukuBridge.GRANTED,
                                    icon = ZhiIcons.terminal,
                                    plate = SettingsPlateColors.green,
                                    onClick = {
                                        shizukuHint = null
                                        when (ShizukuBridge.state(context)) {
                                            ShizukuBridge.GRANTED -> shizukuHint = "已授权"
                                            ShizukuBridge.NOT_RUNNING -> {
                                                if (!ShizukuBridge.openManager(context)) {
                                                    shizukuHint = "未安装 Shizuku 管理端"
                                                }
                                            }
                                            ShizukuBridge.UNAVAILABLE -> {
                                                openIntentSafe(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(ShizukuBridge.PROJECT_URL))
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                    null,
                                                )
                                            }
                                            else -> {
                                                shizukuHint = ShizukuBridge.requestPermission(OOBE_SHIZUKU_REQ)
                                            }
                                        }
                                    },
                                )
                                val rootEnabled = state.settings.rootExecutionEnabled
                                PermissionRow(
                                    title = "Agent Root",
                                    summary = when {
                                        rootEnabled -> "已启用（su）"
                                        perms.rootBinaryPresent -> "检测到 su · 点击申请并启用"
                                        else -> "未启用 · 若设备已 Root 可点击申请授权"
                                    },
                                    granted = rootEnabled,
                                    icon = ZhiIcons.lock,
                                    plate = SettingsPlateColors.red,
                                    onClick = { onToggleRoot(!rootEnabled) },
                                )
                            }
                        }
                    }
                    OobeStep.RUNTIME -> {
                        val selectedMirror = selectedRuntimeMirror
                        item(key = "runtimeInstall") {
                            SettingsGroup("Ubuntu 24.04 运行环境") {
                                val animatedProgress by animateFloatAsState(
                                    targetValue = (state.runtimeProgress.coerceIn(0, 100)) / 100f,
                                    animationSpec = ZhiMotion.progressSpec,
                                    label = "oobeRuntimeProgress",
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !state.runtimeInstalling) {
                                            mirrorDialogOpen = true
                                        }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        SettingsIconPlate(
                                            icon = if (state.runtimeReady && !state.runtimeInstalling) ZhiIcons.done else ZhiIcons.runtime,
                                            color = if (state.runtimeReady && !state.runtimeInstalling) SettingsPlateColors.green else SettingsPlateColors.blue,
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = when {
                                                    state.runtimeInstalling -> "正在从 ${selectedMirror?.displayName ?: "云端"} 下载安装"
                                                    state.runtimeReady -> "Ubuntu 24.04 运行环境已就绪"
                                                    else -> "Ubuntu 24.04 运行环境"
                                                },
                                                color = if (state.runtimeReady && !state.runtimeInstalling) scheme.primary else scheme.onBackground,
                                                fontSize = MiuixTheme.textStyles.headline2.fontSize,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(
                                                text = when {
                                                    state.runtimeInstalling -> "${state.runtimeProgress}% · ${state.runtimeMessage.ifBlank { RuntimeInstaller.BOOTSTRAP_SOURCE }}"
                                                    state.runtimeReady -> selectedMirror?.let { "下载源：${it.displayName} · 内置 Node.js + Pi 已就绪" }
                                                        ?: "Ubuntu 24.04 + 内置 Node.js + Pi 已就绪"
                                                    state.runtimeMessage.isNotBlank() -> state.runtimeMessage
                                                    else -> RuntimeInstaller.BOOTSTRAP_SOURCE
                                                },
                                                color = scheme.onSurfaceVariantSummary,
                                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        if (state.runtimeReady && !state.runtimeInstalling) {
                                            SecondaryButton(
                                                text = "重装",
                                                onClick = { mirrorDialogOpen = true },
                                            )
                                        } else {
                                            PrimaryButton(
                                                text = if (state.runtimeInstalling) "${state.runtimeProgress}%" else "安装",
                                                onClick = { mirrorDialogOpen = true },
                                                enabled = !state.runtimeInstalling,
                                            )
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = state.runtimeInstalling,
                                        enter = expandVertically(animationSpec = ZhiMotion.sizeSpec) + fadeIn(animationSpec = ZhiMotion.fadeInSpec),
                                        exit = shrinkVertically(animationSpec = ZhiMotion.sizeSpec) + fadeOut(animationSpec = ZhiMotion.fadeOutSpec),
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Spacer(Modifier.height(14.dp))
                                            LinearProgressIndicator(
                                                progress = animatedProgress,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp),
                                            )
                                        }
                                    }
                                }
                                AnimatedVisibility(
                                    visible = state.runtimeReady && !state.runtimeInstalling,
                                    enter = expandVertically(animationSpec = ZhiMotion.sizeSpec) + fadeIn(animationSpec = ZhiMotion.fadeInSpec),
                                    exit = shrinkVertically(animationSpec = ZhiMotion.sizeSpec) + fadeOut(animationSpec = ZhiMotion.fadeOutSpec),
                                ) {
                                    BasicComponent(
                                        title = "校准挂载链接与配置",
                                        summary = "校验容器路径并修复共享存储链接",
                                        onClick = onRepairRuntime,
                                        endActions = {
                                            Icon(
                                                painter = ZhiIcons.arrowRight,
                                                contentDescription = null,
                                                tint = scheme.onSurfaceVariantSummary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                    OobeStep.APPEARANCE -> {
                        miuixThemeSettingsItems(state.themeSettings, onChangeTheme, forOobe = true)
                    }
                    OobeStep.MODEL -> {
                        item(key = "modelConfig") {
                            SettingsGroup("模型供应商（可跳过）") {
                                BasicComponent(
                                    title = if (hasActiveApi) state.profileName else "尚未配置模型供应商",
                                    titleColor = BasicComponentDefaults.titleColor(
                                        color = if (hasActiveApi) scheme.primary else scheme.onBackground,
                                    ),
                                    summary = if (hasActiveApi) {
                                        "${state.modelLabel} · ${if (state.apiKeyConfigured) "密钥已保存" else "未填密钥"}"
                                    } else {
                                        "未配置，也可先跳过并稍后在设置里添加"
                                    },
                                    summaryColor = BasicComponentDefaults.summaryColor(color = scheme.onSurfaceVariantSummary),
                                    startAction = {
                                        SettingsIconPlate(icon = ZhiIcons.link, color = SettingsPlateColors.blue)
                                    },
                                    endActions = {
                                        Icon(
                                            painter = if (hasActiveApi && state.apiKeyConfigured) ZhiIcons.done else ZhiIcons.arrowRight,
                                            contentDescription = null,
                                            tint = if (hasActiveApi && state.apiKeyConfigured) scheme.primary else scheme.onSurfaceVariantSummary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = onOpenApiConfig,
                                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
                }
            }
            PageFeedbackSlot(modifier = Modifier.align(Alignment.BottomCenter))
            OobeRuntimeMirrorDialog(
                visible = mirrorDialogOpen,
                selectedMirror = selectedRuntimeMirror,
                onDismiss = { mirrorDialogOpen = false },
                onPickMirror = { mirror ->
                    mirrorDialogOpen = false
                    onInstallMirror(mirror.id)
                },
            )
        }
    }
}

@Composable
private fun OobeStepStrip(current: OobeStep, modifier: Modifier = Modifier) {
    val scheme = MiuixTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OobeStep.entries.forEach { step ->
            val active = step == current
            val completed = step.index < current.index
            val bg by animateColorAsState(
                targetValue = when {
                    active -> scheme.primary
                    completed -> scheme.secondaryContainer
                    else -> scheme.surfaceContainer
                },
                animationSpec = ZhiMotion.colorSpec,
                label = "oobeStepBg_${step.name}",
            )
            val fg by animateColorAsState(
                targetValue = when {
                    active -> scheme.onPrimary
                    completed -> scheme.primary
                    else -> scheme.onSurfaceVariantSummary
                },
                animationSpec = ZhiMotion.colorSpec,
                label = "oobeStepFg_${step.name}",
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(ZhiRadius.button))
                    .background(bg)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = step.title,
                    color = fg,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    summary: String,
    granted: Boolean,
    icon: androidx.compose.ui.graphics.painter.Painter,
    plate: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    BasicComponent(
        title = title,
        titleColor = BasicComponentDefaults.titleColor(color = scheme.onBackground),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor(
            color = if (granted) scheme.primary else scheme.onSurfaceVariantSummary,
        ),
        startAction = { SettingsIconPlate(icon = icon, color = plate) },
        endActions = {
            Icon(
                painter = if (granted) ZhiIcons.done else ZhiIcons.arrowRight,
                contentDescription = null,
                tint = if (granted) scheme.primary else scheme.onSurfaceVariantSummary,
                modifier = Modifier.size(18.dp),
            )
        },
        onClick = onClick,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    )
}

/** 引导第一步的协议正文：和底部的大按钮分工，正文只负责读。 */
@Composable
private fun OobeAgreementBody() {
    val scheme = MiuixTheme.colorScheme
    val body = MiuixTheme.textStyles.body2
    val title = MiuixTheme.textStyles.title3
    val sections = listOf(
        "用户义务" to listOf(
            "使用本软件需自行承担网络服务及其他相关费用。",
            "你对自己使用本软件产生的行为与后果负责。",
            "请确保你的使用符合所在地区的法律法规。",
        ),
        "隐私与数据" to listOf(
            "本软件不主动收集你的个人信息，没有自己的服务器，不中转、不另存你的对话。",
            "你输入的对话内容只发送给你自己配置的模型服务商，由它按其隐私政策处理。",
            "配置项与会话保存在应用私有目录，卸载即全部删除。",
        ),
        "开源许可" to listOf(
            "ZhiCode 以 Apache-2.0 许可开源，随应用分发的第三方组件继续适用各自的许可。",
            "完整归属与许可文本可在「关于 → 第三方开源项目」中查阅。",
        ),
        "免责" to listOf(
            "本软件按「现状」提供，不附带任何明示或暗示的担保。",
            "因使用本软件造成的任何直接或间接损失，作者不承担责任。",
            "测试版本可能存在不稳定或功能缺失。",
        ),
    )
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("ZhiCode 用户协议与隐私政策", color = scheme.onBackground, style = title)
        Text(
            text = "开始使用前请阅读以下条款。",
            color = scheme.onSurfaceVariantSummary,
            style = body,
            modifier = Modifier.padding(top = 8.dp),
        )
        sections.forEach { (heading, lines) ->
            Text(
                text = heading,
                color = scheme.onBackground,
                fontWeight = FontWeight.Medium,
                style = body,
                modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
            )
            lines.forEach { line ->
                Text(
                    text = "· $line",
                    color = scheme.onSurfaceVariantSummary,
                    style = body,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun OobeBottomBar(    state: WorkspaceUiState,
    perms: OobePermissionsSnapshot,
    hasActiveApi: Boolean,
    onNextStep: () -> Unit,
    onBackStep: () -> Unit,
    onOpenApiConfig: () -> Unit,
    onSkipOrFinish: () -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    when (state.oobeStep) {
        OobeStep.AGREEMENT -> {
            // 按钮即同意动作，不依赖 agreementAccepted。
            PrimaryButton(
                text = "同意并继续",
                onClick = onNextStep,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OobeStep.PERMISSIONS -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryButton(
                    text = "上一步",
                    onClick = onBackStep,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = "下一步",
                    onClick = onNextStep,
                    enabled = oobeNextEnabled(perms.allRequiredGranted),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        OobeStep.RUNTIME, OobeStep.APPEARANCE -> {
            val installing = state.oobeStep == OobeStep.RUNTIME && state.runtimeInstalling
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!installing) {
                    SecondaryButton(
                        text = "上一步",
                        onClick = onBackStep,
                        modifier = Modifier.weight(1f),
                    )
                }
                PrimaryButton(
                    text = if (installing) "安装中…" else "下一步",
                    onClick = onNextStep,
                    enabled = oobeNextEnabled(state.oobeStep == OobeStep.APPEARANCE || (state.runtimeReady && !installing)),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        OobeStep.MODEL -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (hasActiveApi) {
                    SecondaryButton(
                        text = "前往 API 配置",
                        onClick = onOpenApiConfig,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "开始使用",
                        onClick = onSkipOrFinish,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    SecondaryButton(
                        text = "跳过",
                        onClick = onSkipOrFinish,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = "前往 API 配置",
                        onClick = onOpenApiConfig,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun OobeRuntimeMirrorDialog(
    visible: Boolean,
    selectedMirror: UbuntuMirrorSource?,
    onDismiss: () -> Unit,
    onPickMirror: (UbuntuMirrorSource) -> Unit,
) {
    val scheme = MiuixTheme.colorScheme
    var shown by remember { mutableStateOf(visible) }
    if (visible) shown = true
    OverlayDialog(
        show = visible,
        onDismissRequest = onDismiss,
        largeScreen = true,
        maxWidth = ZhiDialogWidth.Regular,
        outsideMargin = DialogWideOutsideMargin,
        insideMargin = DialogWideInsideMargin,
    ) {
        if (!shown) return@OverlayDialog
        DialogShell(
            title = "选择下载源",
            groupBody = true,
            bodyMaxHeight = 200.dp,
            prompt = {
                Text(
                    text = "选择后开始安装 Ubuntu 24.04。",
                    color = scheme.onSurfaceVariantSummary,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                )
            },
            actions = {
                SecondaryButton(text = "取消", onClick = onDismiss)
            },
        ) {
            UbuntuMirrorSource.entries.forEach { mirror ->
                val picked = mirror == selectedMirror
                BasicComponent(
                    title = mirror.displayName,
                    titleColor = BasicComponentDefaults.titleColor(
                        color = if (picked) scheme.primary else scheme.onBackground,
                    ),
                    summary = mirror.summary,
                    summaryColor = BasicComponentDefaults.summaryColor(
                        color = scheme.onSurfaceVariantSummary,
                    ),
                    endActions = {
                        Icon(
                            painter = if (picked) ZhiIcons.done else ZhiIcons.arrowRight,
                            contentDescription = null,
                            tint = if (picked) scheme.primary else scheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = { onPickMirror(mirror) },
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private const val OOBE_SHIZUKU_REQ = 4272
