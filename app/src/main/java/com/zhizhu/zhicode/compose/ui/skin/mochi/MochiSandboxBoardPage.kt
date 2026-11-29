package com.zhizhu.zhicode.compose.ui.skin.mochi

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.zhizhu.zhicode.compose.data.SandboxApp
import com.zhizhu.zhicode.compose.data.SandboxInspection
import com.zhizhu.zhicode.compose.data.SandboxRepository
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

private const val MochiSandboxPollMillis = 2_000L
private const val MochiSandboxInspectMillis = 3_000L

private data class MochiSandboxNotice(val text: String, val isError: Boolean)

private sealed interface MochiScreenshot {
    data object Loading : MochiScreenshot
    data class Ready(val path: String) : MochiScreenshot
    data class Failed(val message: String) : MochiScreenshot
}

@Composable
internal fun MochiSandboxBoardPage(onExit: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { SandboxRepository(context) }

    var loaded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("正在读取引擎状态…") }
    var hideRoot by remember { mutableStateOf(true) }
    var floatingLog by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<SandboxApp>>(emptyList()) }
    var fridaInstalled by remember { mutableStateOf<Boolean?>(null) }
    var fridaVersion by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<MochiSandboxNotice?>(null) }
    var inFlight by remember { mutableStateOf<String?>(null) }
    var snapshot by remember { mutableStateOf<String?>(null) }
    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var viewingShot by remember { mutableStateOf<String?>(null) }

    val screenshots = remember { mutableStateMapOf<String, MochiScreenshot>() }
    val inspections = remember { mutableStateMapOf<String, SandboxInspection>() }
    val livePackages = remember { mutableStateMapOf<String, Unit>() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) canOverlay = Settings.canDrawOverlays(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    suspend fun reloadApps() {
        repository.readApps().onSuccess { apps = it }
    }

    fun run(label: String, affectsList: Boolean = false, block: suspend () -> String?) {
        if (inFlight != null) return
        inFlight = label
        scope.launch {
            val outcome = runCatching { block() }
            outcome.exceptionOrNull()?.let {
                notice = MochiSandboxNotice("$label 失败：${it.message ?: "未知原因"}", true)
            }
            outcome.getOrNull()?.let { notice = MochiSandboxNotice(it, false) }
            if (affectsList) runCatching { reloadApps() }
            inFlight = null
        }
    }

    suspend fun refreshAll() {
        repository.readStatus().onSuccess {
            status = it.text
            hideRoot = it.hideRoot
            floatingLog = it.floatingLog
        }.onFailure {
            status = "引擎不可用：${it.message ?: "未知原因"}"
        }
        repository.readFrida().onSuccess {
            fridaInstalled = it.installed
            fridaVersion = it.version
        }
        runCatching { reloadApps() }
        loaded = true
    }

    suspend fun openDiagnostics() {
        snapshot = "正在读取诊断快照…"
        snapshot = repository.readSnapshot().getOrElse { "读取诊断失败：${it.message ?: "未知原因"}" }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            run("导入 APK", affectsList = true) {
                repository.importApk(uri).fold(
                    onSuccess = { "已安装到沙箱：$it" },
                    onFailure = { throw it },
                )
            }
        }
    }

    LaunchedEffect(Unit) { refreshAll() }

    LaunchedEffect(Unit) {
        while (true) {
            delay(MochiSandboxPollMillis)
            val snap = repository.pollRuntime().getOrNull() ?: continue
            status = snap.statusText
            apps = apps.map { it.copy(running = it.packageName in snap.runningPackages) }
        }
    }

    LaunchedEffect(livePackages.keys.toList()) {
        if (livePackages.isEmpty()) return@LaunchedEffect
        while (true) {
            for (pkg in livePackages.keys.toList()) {
                repository.inspect(pkg).onSuccess { inspections[pkg] = it }
            }
            delay(MochiSandboxInspectMillis)
        }
    }

    val unsupported = com.zhizhu.zhicode.sandbox.SandboxHostClient.isUnsupportedHere()
    val failed = !unsupported && isMochiSandboxUnavailable(status)
    val ready = !failed && !unsupported && status.contains("就绪")

    MochiLazyCompactTitleScaffold(
        title = "沙箱",
        subtitle = "虚拟安卓运行环境 · BlackBox",
        navigationIcon = { MochiBackButton(onClick = onExit) },
        actions = {
            MochiBarButton(
                text = "诊断",
                enabled = inFlight == null,
                onClick = { run("诊断") { openDiagnostics(); null } },
            )
        },
    ) {
        item {
            MochiListSection(header = "引擎") {
                MochiListRow(
                    title = "BlackBox 引擎",
                    subtitle = status,
                    value = when {
                        ready -> "就绪"
                        failed -> "不可用"
                        else -> "未就绪"
                    },
                    chevron = true,
                    onClick = { run("诊断") { openDiagnostics(); null } },
                )
                MochiListRow(
                    title = "应用",
                    subtitle = "点这张卡看诊断",
                    value = "${apps.size} 个 · ${apps.count { it.running }} 运行中",
                )
            }
        }

        if (!canOverlay) {
            item {
                MochiListSection(header = "需要授权") {
                    MochiListRow(
                        title = "缺少「悬浮条置顶」权限",
                        subtitle = "点这里去授权，否则日志浮层盖不住应用自己的对话框",
                        chevron = true,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                            notice = MochiSandboxNotice("授予「显示在其他应用上层」后返回本页即可", false)
                        },
                    )
                }
            }
        }

        item {
            MochiListSection(header = "运行环境") {
                MochiListRow(
                    title = "隐藏 Root",
                    subtitle = "Guest 看不到常见的 root 路径与管理包",
                    trailing = {
                        MochiSwitch(
                            checked = hideRoot,
                            enabled = inFlight == null,
                            onCheckedChange = { next ->
                                val previous = hideRoot
                                hideRoot = next
                                run("隐藏 Root") {
                                    repository.setHideRoot(next).fold(
                                        onSuccess = {
                                            if (next) "已开启 Root 隐藏（全部 Guest 已停止）"
                                            else "已关闭 Root 隐藏（全部 Guest 已停止）"
                                        },
                                        onFailure = {
                                            hideRoot = previous
                                            throw it
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
                MochiListRow(
                    title = "日志悬浮窗",
                    subtitle = if (canOverlay) {
                        "在 Guest 界面显示可拖动的调试浮层"
                    } else {
                        "需要上面的「悬浮条置顶」授权才能盖住应用自己的对话框"
                    },
                    trailing = {
                        MochiSwitch(
                            checked = floatingLog,
                            enabled = inFlight == null,
                            onCheckedChange = { next ->
                                val previous = floatingLog
                                floatingLog = next
                                run("日志悬浮窗") {
                                    repository.setFloatingLog(next).fold(
                                        onSuccess = { if (next) "已开启日志悬浮窗" else "已关闭日志悬浮窗" },
                                        onFailure = {
                                            floatingLog = previous
                                            throw it
                                        },
                                    )
                                }
                            },
                        )
                    },
                )
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MochiButton(
                    onClick = {
                        importLauncher.launch(
                            arrayOf(
                                "application/vnd.android.package-archive",
                                "application/octet-stream",
                            ),
                        )
                    },
                    enabled = inFlight == null,
                    modifier = Modifier.weight(2f),
                ) { Text("导入 APK") }
                MochiButton(
                    onClick = { run("刷新") { refreshAll(); null } },
                    style = MochiButtonStyle.Tonal,
                    enabled = inFlight == null,
                    modifier = Modifier.weight(1f),
                ) { Text(if (inFlight == "刷新") "读取中" else "刷新") }
            }
        }

        if (apps.isEmpty()) {
            item {
                MochiListSectionFooter(
                    if (loaded) "沙箱里还没有应用。点上面的「导入 APK」装一个。" else "正在读取…",
                )
            }
        } else {
            apps.forEach { app ->
                item(key = "app-${app.packageName}") {
                    key(app.packageName) {
                        MochiSandboxAppSection(
                            app = app,
                            packageInFlight = inFlight?.takeIf { it.endsWith(app.packageName) },
                            screenshot = screenshots[app.packageName],
                            inspection = inspections[app.packageName],
                            fridaInstalled = fridaInstalled,
                            onOpenScreenshot = { path -> viewingShot = path },
                            onScreenshot = {
                                screenshots[app.packageName] = MochiScreenshot.Loading
                                scope.launch {
                                    screenshots[app.packageName] = repository.screenshot(app.packageName).fold(
                                        onSuccess = { MochiScreenshot.Ready(it) },
                                        onFailure = { MochiScreenshot.Failed(it.message ?: "截图失败") },
                                    )
                                }
                            },
                            onLaunch = {
                                run("运行 ${app.packageName}", affectsList = true) {
                                    repository.launch(app.packageName).fold(
                                        onSuccess = { "已启动 ${app.packageName}" },
                                        onFailure = { throw it },
                                    )
                                }
                            },
                            onStop = {
                                run("停止 ${app.packageName}", affectsList = true) {
                                    repository.stop(app.packageName).fold(
                                        onSuccess = { "已停止 ${app.packageName}" },
                                        onFailure = { throw it },
                                    )
                                }
                            },
                            onClearData = {
                                run("清除数据 ${app.packageName}") {
                                    repository.clearData(app.packageName).fold(
                                        onSuccess = { "已清除 ${app.packageName} 的沙箱数据" },
                                        onFailure = { throw it },
                                    )
                                }
                            },
                            onUninstall = {
                                run("卸载 ${app.packageName}", affectsList = true) {
                                    repository.uninstall(app.packageName).fold(
                                        onSuccess = { "已从沙箱卸载 ${app.packageName}" },
                                        onFailure = { throw it },
                                    )
                                }
                            },
                            onInspect = {
                                if (inspections.containsKey(app.packageName)) {
                                    inspections.remove(app.packageName)
                                    livePackages.remove(app.packageName)
                                } else {
                                    livePackages[app.packageName] = Unit
                                    run("进程 / SO 基址") {
                                        inspections[app.packageName] = repository.inspect(app.packageName).getOrThrow()
                                        null
                                    }
                                }
                            },
                            onFrida = {
                                if (fridaInstalled == false) {
                                    run("安装 Frida") {
                                        repository.installFrida().fold(
                                            onSuccess = {
                                                fridaInstalled = it.installed
                                                fridaVersion = it.version
                                                "Frida Gadget ${it.version} 已安装"
                                            },
                                            onFailure = { throw it },
                                        )
                                    }
                                } else {
                                    run("Frida") {
                                        "Frida Gadget $fridaVersion 已就绪；由 Agent 使用：Debug scope=sandbox " +
                                            "action=frida_load / frida_command / frida_events"
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        if (inFlight != null) {
            item {
                MochiProgressBar(progress = 1f, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            item { MochiListSectionFooter("正在执行：$inFlight") }
        }

        notice?.let {
            item {
                MochiListSection {
                    MochiListRow(
                        title = it.text,
                        destructive = it.isError,
                    )
                }
            }
        }
    }

    if (snapshot != null) {
        MochiDialog(
            visible = true,
            onDismissRequest = { snapshot = null },
            title = "诊断",
            actions = persistentListOf(
                MochiDialogAction("刷新", MochiDialogActionRole.Default, onClick = {
                    run("诊断") { openDiagnostics(); null }
                }),
                MochiDialogAction("关闭", MochiDialogActionRole.Cancel, onClick = { snapshot = null }),
                MochiDialogAction("清空日志", MochiDialogActionRole.Primary, onClick = {
                    run("清空日志") {
                        repository.clearDebug().fold(
                            onSuccess = { "引擎日志已清空" },
                            onFailure = { throw it },
                        )
                    }
                }),
            ),
        ) {
            SelectionContainer {
                Text(
                    text = snapshot.orEmpty(),
                    style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MochiTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }
        }
    }

    viewingShot?.let { path ->
        MochiDialog(
            visible = true,
            onDismissRequest = { viewingShot = null },
            title = "截图",
            actions = persistentListOf(
                MochiDialogAction("关闭", MochiDialogActionRole.Cancel, onClick = { viewingShot = null }),
            ),
        ) {
            Text(
                text = path,
                style = MochiTheme.textStyles.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MochiTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun MochiSandboxAppSection(
    app: SandboxApp,
    packageInFlight: String?,
    screenshot: MochiScreenshot?,
    inspection: SandboxInspection?,
    fridaInstalled: Boolean?,
    onOpenScreenshot: (String) -> Unit,
    onScreenshot: () -> Unit,
    onLaunch: () -> Unit,
    onStop: () -> Unit,
    onClearData: () -> Unit,
    onUninstall: () -> Unit,
    onInspect: () -> Unit,
    onFrida: () -> Unit,
) {
    val busy = packageInFlight != null
    MochiListSection(header = app.packageName) {
        MochiListRow(
            title = app.packageName,
            subtitle = if (app.running) "运行中 · 已安装到沙箱" else "已安装到沙箱",
        )
        MochiListRow(
            title = if (app.running) "停止" else "运行",
            enabled = !busy,
            destructive = app.running,
            onClick = if (app.running) onStop else onLaunch,
        )
        MochiListRow(title = "截图", enabled = !busy, onClick = onScreenshot)
        MochiListRow(
            title = "进程 / SO 基址",
            enabled = !busy,
            value = if (inspection != null) "收起" else null,
            onClick = onInspect,
        )
        MochiListRow(
            title = "Frida",
            enabled = !busy,
            subtitle = if (fridaInstalled == false) "未安装，点此安装" else null,
            onClick = onFrida,
        )
        MochiListRow(title = "清除数据", enabled = !busy, onClick = onClearData)
        MochiListRow(title = "卸载", enabled = !busy, destructive = true, onClick = onUninstall)

        when (screenshot) {
            is MochiScreenshot.Ready -> MochiListRow(
                title = "截图已就绪",
                subtitle = screenshot.path,
                chevron = true,
                onClick = { onOpenScreenshot(screenshot.path) },
            )
            is MochiScreenshot.Failed -> MochiListRow(title = "截图失败", subtitle = screenshot.message, destructive = true)
            MochiScreenshot.Loading -> MochiListRow(title = "正在截图…")
            null -> Unit
        }

        inspection?.let { report ->
            report.processes.forEach { process ->
                MochiListRow(
                    title = "PID ${process.pid} · ${process.name}",
                    subtitle = buildString {
                        process.modules.take(4).forEach { module ->
                            append(module.base)
                            append(' ')
                            append(module.path)
                            append('\n')
                        }
                        if (process.modules.size > 4) append("…共 ${process.modules.size} 个模块")
                    },
                )
            }
        }
    }
}

/** 引擎状态里「不可用」的判定。 */
private fun isMochiSandboxUnavailable(status: String): Boolean =
    com.zhizhu.zhicode.sandbox.SandboxHostClient.isUnsupportedHere() ||
        status.contains("异常") || status.contains("不可用") || status.contains("失败") ||
        status.contains("超时") || status.contains("尚未") || status.contains("没有回话")
