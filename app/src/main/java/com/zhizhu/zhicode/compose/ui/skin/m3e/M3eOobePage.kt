package com.zhizhu.zhicode.compose.ui.skin.m3e

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zhizhu.zhicode.UbuntuMirrorSource
import com.zhizhu.zhicode.RuntimeInstaller
import com.zhizhu.zhicode.compose.data.OobeStore
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.runtime.OobePermissions
import com.zhizhu.zhicode.compose.runtime.OobeStep
import com.zhizhu.zhicode.compose.runtime.oobeNextEnabled
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.compose.ui.ZhiIcons
import com.zhizhu.zhicode.shizuku.ShizukuBridge
import rikka.shizuku.Shizuku

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun M3eOobePage(state: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var shizukuHint by remember { mutableStateOf<String?>(null) }
    var storagePromptTried by remember { mutableStateOf(false) }
    var notificationPromptTried by remember { mutableStateOf(false) }
    var mirrorDialogOpen by remember { mutableStateOf(false) }
    val perms = state.oobePermissions
    val step = state.oobeStep
    val hasApi = state.profileName != "未配置" && state.modelLabel != "未设置"
    LaunchedEffect(state.runtimeInstalling) {
        if (state.runtimeInstalling) mirrorDialogOpen = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshOobePermissions() }
        lifecycleOwner.lifecycle.addObserver(observer)
        viewModel.refreshOobePermissions()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ -> viewModel.refreshOobePermissions() }
        val deadListener = Shizuku.OnBinderDeadListener { viewModel.refreshOobePermissions() }
        val binderListener = Shizuku.OnBinderReceivedListener { viewModel.refreshOobePermissions() }
        runCatching { Shizuku.addRequestPermissionResultListener(permissionListener) }
        runCatching { Shizuku.addBinderDeadListener(deadListener) }
        runCatching { Shizuku.addBinderReceivedListenerSticky(binderListener) }
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(permissionListener) }
            runCatching { Shizuku.removeBinderDeadListener(deadListener) }
            runCatching { Shizuku.removeBinderReceivedListener(binderListener) }
        }
    }
    val openIntent: (Intent, Intent?) -> Unit = { primary, fallback ->
        val started = runCatching { context.startActivity(primary); true }.getOrDefault(false)
        if (!started && fallback != null) runCatching { context.startActivity(fallback) }
    }
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshOobePermissions()
        val snapshot = OobePermissions.inspect(context)
        if (snapshot.legacyStorageGranted && !snapshot.allFilesGranted && Build.VERSION.SDK_INT >= 30) {
            openIntent(OobePermissions.allFilesAccessIntent(context), OobePermissions.allFilesAccessFallbackIntent())
        } else if (!snapshot.legacyStorageGranted && storagePromptTried) {
            openIntent(OobePermissions.appDetailsIntent(context), null)
        }
        storagePromptTried = true
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshOobePermissions()
        if (!granted && notificationPromptTried) openIntent(
            OobePermissions.notificationSettingsIntent(context), OobePermissions.appDetailsIntent(context),
        )
        notificationPromptTried = true
    }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(step.title) },
                subtitle = { Text("欢迎使用 ZhiCode") },
                navigationIcon = {
                    AnimatedContent(
                        targetState = step != OobeStep.PERMISSIONS,
                        transitionSpec = { fadeIn().togetherWith(fadeOut()) },
                        label = "m3eOobeNavIcon",
                    ) { showBack ->
                        if (showBack) {
                            androidx.compose.material3.IconButton(
                                onClick = viewModel::goBackOobeStep,
                                enabled = !(step == OobeStep.RUNTIME && state.runtimeInstalling),
                            ) {
                                androidx.compose.material3.Icon(ZhiIcons.back, contentDescription = "上一步")
                            }
                        } else if (!OobeStore.isRequired(context)) {
                            androidx.compose.material3.IconButton(onClick = viewModel::dismissReopenedOobe) {
                                androidx.compose.material3.Icon(ZhiIcons.close, contentDescription = "关闭引导")
                            }
                        }
                    }
                },
                scrollBehavior = scroll,
            )
        },
        bottomBar = {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    fadeIn().togetherWith(fadeOut()).using(SizeTransform(clip = false))
                },
                label = "m3eOobeBottomBar",
            ) { activeStep ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (activeStep) {
                        OobeStep.AGREEMENT -> {
                            // 按钮即同意动作，始终可点。
                            Button(
                                onClick = viewModel::advanceOobeStep,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("同意并继续") }
                        }
                        OobeStep.PERMISSIONS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::goBackOobeStep,
                                    modifier = Modifier.weight(1f),
                                    shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                                ) { Text("上一步") }
                                Button(
                                    onClick = viewModel::advanceOobeStep,
                                    enabled = oobeNextEnabled(perms.allRequiredGranted),
                                    modifier = Modifier.weight(1f),
                                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                ) { Text("下一步") }
                            }
                        }
                        OobeStep.RUNTIME, OobeStep.APPEARANCE -> {
                            val installing = activeStep == OobeStep.RUNTIME && state.runtimeInstalling
                            // M3E 连接式按钮组：首尾形状按位置配对，相邻角收窄
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::goBackOobeStep,
                                    enabled = !installing,
                                    modifier = Modifier.weight(1f),
                                    shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                                ) { Text("上一步") }
                                Button(
                                    onClick = viewModel::advanceOobeStep,
                                    enabled = oobeNextEnabled(activeStep == OobeStep.APPEARANCE || (state.runtimeReady && !installing)),
                                    modifier = Modifier.weight(1f),
                                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                ) { Text("下一步") }
                            }
                        }
                        OobeStep.MODEL -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::completeOobe,
                                    modifier = Modifier.weight(1f),
                                    shape = ButtonGroupDefaults.connectedLeadingButtonShape,
                                ) { Text(if (hasApi) "稍后" else "跳过") }
                                Button(
                                    onClick = if (hasApi) viewModel::completeOobe else viewModel::openApiConfigFromOobe,
                                    modifier = Modifier.weight(1f),
                                    shape = ButtonGroupDefaults.connectedTrailingButtonShape,
                                ) { Text(if (hasApi) "开始使用" else "配置模型") }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                OobeStep.entries.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = item == step,
                        onClick = { viewModel.selectPreviousOobeStep(item) },
                        enabled = item.index <= step.index && !state.runtimeInstalling,
                        shape = SegmentedButtonDefaults.itemShape(index, OobeStep.entries.size),
                        icon = {},
                        label = { Text(item.title, maxLines = 1) },
                    )
                }
            }
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState.index >= initialState.index
                    (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn())
                        .togetherWith(slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
                        .using(SizeTransform(clip = false))
                },
                label = "m3eOobeStep",
            ) { activeStep ->
                val stepModifier = Modifier.fillMaxSize()
                Column(
                    if (activeStep == OobeStep.APPEARANCE) {
                        stepModifier
                    } else {
                        stepModifier.verticalScroll(rememberScrollState())
                    },
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (activeStep) {
                OobeStep.AGREEMENT -> {
                    M3eSectionHeader("ZhiCode 用户协议与隐私政策")
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        listOf(
                            "本软件不主动收集你的个人信息，没有自己的服务器，不中转、不另存你的对话。",
                            "你输入的对话内容只发送给你自己配置的模型服务商，由它按其隐私政策处理。",
                            "配置项与会话保存在应用私有目录，卸载即全部删除。",
                            "ZhiCode 以 Apache-2.0 许可开源；第三方组件继续适用各自的许可。",
                            "本软件按「现状」提供，因使用本软件造成的损失作者不承担责任。",
                        ).forEach { line ->
                            Text(
                                text = "· $line",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                    }
                }
                OobeStep.PERMISSIONS -> {
                    M3eSectionHeader("基础权限")
                    M3eSegmentedColumn {
                        PermissionRow(0, 3, "存储空间访问", when {
                            perms.storageGranted -> "已授予"
                            !perms.legacyStorageGranted -> "未授予 · 点击授权"
                            else -> "未开启所有文件访问 · 前往设置"
                        }, perms.storageGranted) {
                            if (!perms.legacyStorageGranted) storageLauncher.launch(OobePermissions.STORAGE_RUNTIME_PERMISSIONS)
                            else if (!perms.allFilesGranted) openIntent(OobePermissions.allFilesAccessIntent(context), OobePermissions.allFilesAccessFallbackIntent())
                        }
                        PermissionRow(1, 3, "通知权限", if (perms.notificationsGranted) "已授予" else "未开启 · 点击授权", perms.notificationsGranted) {
                            if (Build.VERSION.SDK_INT >= 33 && !notificationPromptTried) {
                                notificationPromptTried = true
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            else openIntent(OobePermissions.notificationSettingsIntent(context), OobePermissions.appDetailsIntent(context))
                        }
                        PermissionRow(2, 3, "忽略电池优化", if (perms.batteryOptimizationIgnored) "已加入白名单" else "未加入 · 点击设置", perms.batteryOptimizationIgnored) {
                            openIntent(OobePermissions.batteryOptimizationIntent(context), OobePermissions.batterySettingsFallbackIntent())
                        }
                    }
                    M3eSectionHeader("可选能力")
                    M3eSegmentedColumn {
                        PermissionRow(0, 3, "安装未知应用", if (perms.installPackagesGranted) "已允许" else "未开启", perms.installPackagesGranted) {
                            openIntent(OobePermissions.unknownAppSourcesIntent(context), OobePermissions.appDetailsIntent(context))
                        }
                        PermissionRow(1, 3, "Shizuku", shizukuHint ?: perms.shizukuLabel, perms.shizukuState == ShizukuBridge.GRANTED) {
                            shizukuHint = null
                            when (ShizukuBridge.state(context)) {
                                ShizukuBridge.GRANTED -> shizukuHint = "已授权"
                                ShizukuBridge.NOT_RUNNING -> if (!ShizukuBridge.openManager(context)) shizukuHint = "未安装 Shizuku 管理端"
                                ShizukuBridge.UNAVAILABLE -> openIntent(Intent(Intent.ACTION_VIEW, Uri.parse(ShizukuBridge.PROJECT_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), null)
                                else -> shizukuHint = ShizukuBridge.requestPermission(4272)
                            }
                        }
                        val root = state.settings.rootExecutionEnabled
                        PermissionRow(2, 3, "Agent Root", when {
                            root -> "已启用（su）"
                            perms.rootBinaryPresent -> "检测到 su · 点击申请"
                            else -> "未启用"
                        }, root) { viewModel.setAgentRootExecution(!root) }
                    }
                }
                OobeStep.RUNTIME -> {
                    val selected = UbuntuMirrorSource.findById(state.ubuntuMirrorId)
                    val animatedProgress by animateFloatAsState(
                        targetValue = (state.runtimeProgress.coerceIn(0, 100)) / 100f,
                        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                        label = "m3eRuntimeProgress",
                    )
                    val itemCount = if (state.runtimeReady && !state.runtimeInstalling) 2 else 1
                    M3eSectionHeader("Ubuntu 24.04 运行环境")
                    M3eSegmentedColumn {
                        M3eSegmentedItem(0, itemCount) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !state.runtimeInstalling) { mirrorDialogOpen = true }
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = when {
                                                state.runtimeInstalling -> "正在从 ${selected?.displayName ?: "云端"} 下载安装"
                                                state.runtimeReady -> "Ubuntu 24.04 运行环境已就绪"
                                                else -> "Ubuntu 24.04 运行环境"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = when {
                                                state.runtimeInstalling -> "${state.runtimeProgress}% · ${state.runtimeMessage.ifBlank { RuntimeInstaller.BOOTSTRAP_SOURCE }}"
                                                state.runtimeReady -> selected?.let { "下载源：${it.displayName} · 内置 Node.js + Pi 已就绪" }
                                                    ?: "Ubuntu 24.04 + 内置 Node.js + Pi 已就绪"
                                                state.runtimeMessage.isNotBlank() -> state.runtimeMessage
                                                else -> RuntimeInstaller.BOOTSTRAP_SOURCE
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    if (state.runtimeReady && !state.runtimeInstalling) {
                                        OutlinedButton(onClick = { mirrorDialogOpen = true }) { Text("重装") }
                                    } else {
                                        Button(
                                            onClick = { mirrorDialogOpen = true },
                                            enabled = !state.runtimeInstalling,
                                        ) {
                                            Text(if (state.runtimeInstalling) "${state.runtimeProgress}%" else "安装")
                                        }
                                    }
                                }
                                AnimatedVisibility(
                                    visible = state.runtimeInstalling,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut(),
                                ) {
                                    LinearWavyProgressIndicator(
                                        progress = { animatedProgress },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        if (state.runtimeReady && !state.runtimeInstalling) {
                            M3eNavigationRow(
                                index = 1,
                                count = 2,
                                title = "校准挂载链接与配置",
                                summary = "校验容器路径并修复共享存储链接",
                                onClick = viewModel::repairRuntime,
                            )
                        }
                    }
                }
                OobeStep.APPEARANCE -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        m3eThemeSettingsItems(state.themeSettings, viewModel::updateOobeTheme, forOobe = true)
                    }
                }
                OobeStep.MODEL -> {
                    M3eSectionHeader("模型供应商")
                    M3eSegmentedColumn {
                        M3eNavigationRow(
                            index = 0, count = 1,
                            title = if (hasApi) state.profileName else "尚未配置模型供应商",
                            summary = if (hasApi) "${state.modelLabel} · ${if (state.apiKeyConfigured) "密钥已保存" else "未填密钥"}" else null,
                            valueText = if (hasApi) "已配置" else null,
                            icon = ZhiIcons.link,
                            onClick = viewModel::openApiConfigFromOobe,
                        )
                    }
                }
            }
                }
            }
        }
    }
    if (mirrorDialogOpen) {
        val selected = UbuntuMirrorSource.findById(state.ubuntuMirrorId)
        M3eDialogShell(
            title = "选择下载源",
            onDismissRequest = { mirrorDialogOpen = false },
            prompt = "选择后开始安装 Ubuntu 24.04。",
            bodyMaxHeight = 200.dp,
            actions = {
                TextButton(onClick = { mirrorDialogOpen = false }) { Text("取消") }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                UbuntuMirrorSource.entries.forEachIndexed { index, mirror ->
                    val picked = mirror == selected
                    val scheme = MaterialTheme.colorScheme
                    M3eSegmentedItem(
                        index = index,
                        count = UbuntuMirrorSource.entries.size,
                        modifier = Modifier.semantics { this.selected = picked },
                        containerColor = if (picked) scheme.secondaryContainer else scheme.surfaceContainerLow,
                        onClick = {
                            mirrorDialogOpen = false
                            viewModel.installRuntimeFromMirror(mirror.id)
                        },
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = mirror.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (picked) scheme.onSecondaryContainer else scheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                            )
                            Text(
                                text = mirror.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (picked) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(index: Int, count: Int, title: String, status: String, granted: Boolean, onClick: () -> Unit) {
    M3eNavigationRow(
        index = index, count = count, title = title, summary = status,
        valueText = if (granted) "✓" else null,
        onClick = onClick,
    )
}
