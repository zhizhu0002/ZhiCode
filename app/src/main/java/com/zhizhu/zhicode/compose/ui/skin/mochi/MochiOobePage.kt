package com.zhizhu.zhicode.compose.ui.skin.mochi

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.collections.immutable.toImmutableList
import com.zhizhu.zhicode.RuntimeInstaller
import com.zhizhu.zhicode.UbuntuMirrorSource
import com.zhizhu.zhicode.compose.model.WorkspaceUiState
import com.zhizhu.zhicode.compose.runtime.OobePermissions
import com.zhizhu.zhicode.compose.runtime.OobeStep
import com.zhizhu.zhicode.compose.state.WorkspaceViewModel
import com.zhizhu.zhicode.shizuku.ShizukuBridge
import rikka.shizuku.Shizuku
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun MochiOobePage(state: WorkspaceUiState, viewModel: WorkspaceViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var shizukuHint by remember { mutableStateOf<String?>(null) }
    var storagePromptTried by remember { mutableStateOf(false) }
    var notificationPromptTried by remember { mutableStateOf(false) }
    var showMaintenance by remember(state.runtimeReady, state.runtimeInstalling) { mutableStateOf(false) }
    val perms = state.oobePermissions
    val step = state.oobeStep
    val hasApi = state.profileName != "未配置" && state.modelLabel != "未设置"

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshOobePermissions()
        }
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
        if (!granted && notificationPromptTried) {
            openIntent(
                OobePermissions.notificationSettingsIntent(context),
                OobePermissions.appDetailsIntent(context),
            )
        }
        notificationPromptTried = true
    }

    MochiLazyCompactTitleScaffold(
        title = step.title,
        subtitle = "欢迎使用 ZhiCode",
        navigationIcon = {
            if (step != OobeStep.PERMISSIONS) {
                if (step == OobeStep.RUNTIME && state.runtimeInstalling) {
                    MochiBarButton(text = "上一步", enabled = false, onClick = {})
                } else {
                    MochiBackButton(onClick = viewModel::goBackOobeStep)
                }
            } else {
                MochiBarButton(text = "关闭", onClick = viewModel::dismissReopenedOobe)
            }
        },
        actions = { MochiBarButton(text = "下一步", onClick = viewModel::advanceOobeStep) },
    ) {
        item {
            MochiListSection(header = "步骤") {
                MochiListPickerRow(
                    title = "当前步骤",
                    options = OobeStep.entries.map { it.title }.toImmutableList(),
                    selectedIndex = OobeStep.entries.indexOf(step).coerceAtLeast(0),
                    onSelect = { index ->
                        OobeStep.entries.getOrNull(index)?.let(viewModel::selectPreviousOobeStep)
                    },
                    enabled = !state.runtimeInstalling,
                )
            }
        }

        when (step) {
            OobeStep.PERMISSIONS -> {
                item {
                    MochiListSection(header = "基础权限") {
                        MochiListRow(
                            title = "存储空间访问",
                            subtitle = when {
                                perms.storageGranted -> "已授予"
                                !perms.legacyStorageGranted -> "未授予 · 点击授权"
                                else -> "未开启所有文件访问 · 前往设置"
                            },
                            value = if (perms.storageGranted) "✓" else null,
                            chevron = !perms.storageGranted,
                            onClick = {
                                if (!perms.legacyStorageGranted) {
                                    storageLauncher.launch(OobePermissions.STORAGE_RUNTIME_PERMISSIONS)
                                } else if (!perms.allFilesGranted) {
                                    openIntent(
                                        OobePermissions.allFilesAccessIntent(context),
                                        OobePermissions.allFilesAccessFallbackIntent(),
                                    )
                                }
                            },
                        )
                        MochiListRow(
                            title = "通知权限",
                            subtitle = if (perms.notificationsGranted) "已授予" else "未开启 · 点击授权",
                            value = if (perms.notificationsGranted) "✓" else null,
                            chevron = !perms.notificationsGranted,
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33 && !notificationPromptTried) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openIntent(
                                        OobePermissions.notificationSettingsIntent(context),
                                        OobePermissions.appDetailsIntent(context),
                                    )
                                }
                            },
                        )
                        MochiListRow(
                            title = "忽略电池优化",
                            subtitle = if (perms.batteryOptimizationIgnored) "已加入白名单" else "未加入 · 点击设置",
                            value = if (perms.batteryOptimizationIgnored) "✓" else null,
                            chevron = !perms.batteryOptimizationIgnored,
                            onClick = {
                                openIntent(
                                    OobePermissions.batteryOptimizationIntent(context),
                                    OobePermissions.batterySettingsFallbackIntent(),
                                )
                            },
                        )
                    }
                }
                item {
                    MochiListSection(header = "可选能力") {
                        MochiListRow(
                            title = "安装未知应用",
                            subtitle = if (perms.installPackagesGranted) "已允许" else "未开启",
                            value = if (perms.installPackagesGranted) "✓" else null,
                            chevron = !perms.installPackagesGranted,
                            onClick = {
                                openIntent(
                                    OobePermissions.unknownAppSourcesIntent(context),
                                    OobePermissions.appDetailsIntent(context),
                                )
                            },
                        )
                        MochiListRow(
                            title = "Shizuku",
                            subtitle = shizukuHint ?: perms.shizukuLabel,
                            value = if (perms.shizukuState == ShizukuBridge.GRANTED) "✓" else null,
                            onClick = {
                                shizukuHint = null
                                when (ShizukuBridge.state(context)) {
                                    ShizukuBridge.GRANTED -> shizukuHint = "已授权"
                                    ShizukuBridge.NOT_RUNNING -> {
                                        if (!ShizukuBridge.openManager(context)) shizukuHint = "未安装 Shizuku 管理端"
                                    }
                                    ShizukuBridge.UNAVAILABLE -> openIntent(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(ShizukuBridge.PROJECT_URL))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        null,
                                    )
                                    else -> shizukuHint = ShizukuBridge.requestPermission(4272)
                                }
                            },
                        )
                        val root = state.settings.rootExecutionEnabled
                        MochiListRow(
                            title = "Agent Root",
                            subtitle = when {
                                root -> "已启用（su）"
                                perms.rootBinaryPresent -> "检测到 su · 点击申请"
                                else -> "未启用"
                            },
                            value = if (root) "✓" else null,
                            onClick = { viewModel.toggleRootFromOobe(!root) },
                        )
                    }
                }
                item {
                    MochiListSectionFooter(
                        if (perms.allRequiredGranted) "基础权限已就绪。" else "请先授予基础权限，再继续下一步。",
                    )
                }
            }

            OobeStep.RUNTIME -> {
                val selected = UbuntuMirrorSource.findById(state.ubuntuMirrorId)
                item {
                    MochiListSection(header = "Ubuntu 24.04") {
                        MochiListRow(
                            title = when {
                                state.runtimeInstalling -> "正在安装 ${selected?.displayName.orEmpty()}"
                                state.runtimeReady -> "运行环境已就绪"
                                else -> "选择下载源"
                            },
                            subtitle = when {
                                state.runtimeInstalling -> "${state.runtimeProgress}% · ${state.runtimeMessage}"
                                state.runtimeMessage.isNotBlank() -> state.runtimeMessage
                                state.runtimeReady -> null
                                else -> RuntimeInstaller.BOOTSTRAP_SOURCE
                            },
                        )
                    }
                }
                if (state.runtimeInstalling) {
                    item {
                        MochiProgressBar(
                            progress = state.runtimeProgress.coerceIn(0, 100) / 100f,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        )
                    }
                }
                if (!state.runtimeReady || showMaintenance) {
                    item {
                        MochiListSection(header = "下载源") {
                            UbuntuMirrorSource.entries.forEach { mirror ->
                                MochiListRow(
                                    title = mirror.displayName,
                                    subtitle = mirror.summary,
                                    checked = mirror == selected,
                                    onClick = { viewModel.selectUbuntuMirror(mirror.id) },
                                )
                            }
                        }
                    }
                }
                item {
                    MochiListSection(header = "操作") {
                        if (!state.runtimeReady) {
                            MochiListRow(
                                title = "下载并安装",
                                enabled = selected != null && !state.runtimeInstalling,
                                onClick = viewModel::installRuntime,
                            )
                        } else {
                            MochiListRow(
                                title = "校准挂载链接与配置",
                                onClick = viewModel::repairRuntime,
                            )
                            MochiListRow(
                                title = if (showMaintenance) "收起下载源" else "切换镜像并重新安装",
                                onClick = { showMaintenance = !showMaintenance },
                            )
                            if (showMaintenance) {
                                MochiListRow(
                                    title = "重新安装",
                                    enabled = selected != null && !state.runtimeInstalling,
                                    onClick = viewModel::installRuntime,
                                )
                            }
                        }
                    }
                }
            }

            OobeStep.MODEL -> {
                item {
                    MochiListSection(header = "模型供应商") {
                        MochiListRow(
                            title = if (hasApi) state.profileName else "尚未配置模型供应商",
                            subtitle = if (hasApi) {
                                "${state.modelLabel} · ${if (state.apiKeyConfigured) "密钥已保存" else "未填密钥"}"
                            } else {
                                null
                            },
                            value = if (hasApi) "已配置" else null,
                            chevron = true,
                            onClick = viewModel::openApiConfigFromOobe,
                        )
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (step != OobeStep.PERMISSIONS) {
                    MochiButton(
                        onClick = viewModel::goBackOobeStep,
                        style = MochiButtonStyle.Tonal,
                        enabled = !(step == OobeStep.RUNTIME && state.runtimeInstalling),
                        modifier = Modifier.weight(1f),
                    ) { Text("上一步") }
                }
                MochiButton(
                    onClick = when {
                        hasApi -> viewModel::completeOobe
                        step == OobeStep.MODEL -> viewModel::openApiConfigFromOobe
                        else -> viewModel::completeOobe
                    },
                    style = MochiButtonStyle.Filled,
                    enabled = step != OobeStep.PERMISSIONS || perms.allRequiredGranted,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        when (step) {
                            OobeStep.PERMISSIONS -> "下一步"
                            OobeStep.RUNTIME -> "下一步"
                            OobeStep.MODEL -> if (hasApi) "开始使用" else "配置模型"
                        },
                    )
                }
            }
        }
    }
}
