package com.zhizhu.zhicode.pi

import android.content.Context
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.ProotCommand
import com.zhizhu.zhicode.RuntimeInstaller
import com.zhizhu.zhicode.compose.model.PiPluginEntry
import com.zhizhu.zhicode.compose.model.PiPluginScope
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/** 在 Debian PRoot 容器内执行 Pi 插件包管理命令与 Git 安装。 */
internal class PiPluginRuntime(context: Context) {

    sealed interface OpResult {
        data class Success(val message: String) : OpResult
        data class GitMissing(val message: String) : OpResult
        data class Failure(val message: String) : OpResult
    }

    private val appContext = context.applicationContext

    fun install(
        rawSource: String,
        scope: PiPluginScope,
        projectPath: String,
        onProgress: (String) -> Unit = {},
    ): OpResult {
        val source = PiPluginStore.normalizeInstallSource(rawSource)
        if (source.isEmpty()) return OpResult.Failure("请输入插件包名、Git 地址或本地路径")
        val parsed = PiPluginStore.parseSource(source)

        val rootfs = ContainerPaths.rootfsDir()
        if (!PiPluginStore.isRuntimeReady(rootfs)) {
            return OpResult.Failure("Ubuntu 24.04 运行环境尚未就绪，请先在设置中安装")
        }
        if (parsed is PiPluginStore.ParsedSource.Git && !PiPluginStore.isGitInstalled(rootfs)) {
            return OpResult.GitMissing("安装 Git 来源的插件需要先在运行环境中安装 git")
        }

        val guestCwd = resolveGuestCwd(projectPath)
        if (scope == PiPluginScope.PROJECT) {
            if (projectPath.isBlank()) return OpResult.Failure("未选择当前项目目录")
            PiPluginStore.setProjectTrusted(rootfs, guestCwd, true)
        }

        val cmd = buildList {
            add("pi")
            add("install")
            add(source)
            if (scope == PiPluginScope.PROJECT) {
                add("--local")
                add("--approve")
            }
        }
        val res = runContainerCommand(guestCwd, cmd, CMD_TIMEOUT_MS, onProgress)
        if (res.exitCode != 0) {
            return OpResult.Failure(extractFailureSummary(res.output, "安装失败（退出码 ${res.exitCode}）"))
        }
        PiPluginStore.bumpRevision()
        return OpResult.Success("已安装插件：$source")
    }

    fun update(
        source: String?,
        hasGitPlugin: Boolean,
        projectPath: String,
        projectTrusted: Boolean,
        onProgress: (String) -> Unit = {},
    ): OpResult {
        val rootfs = ContainerPaths.rootfsDir()
        if (!PiPluginStore.isRuntimeReady(rootfs)) {
            return OpResult.Failure("Ubuntu 24.04 运行环境尚未就绪")
        }
        val needsGit = hasGitPlugin || (source != null && PiPluginStore.parseSource(source) is PiPluginStore.ParsedSource.Git)
        if (needsGit && !PiPluginStore.isGitInstalled(rootfs)) {
            return OpResult.GitMissing("更新 Git 插件需要先在运行环境中安装 git")
        }

        val guestCwd = resolveGuestCwd(projectPath)
        val cmd = buildList {
            add("pi")
            add("update")
            if (source.isNullOrBlank()) {
                add("--extensions")
            } else {
                add(source)
            }
            if (projectTrusted) add("--approve")
        }
        val res = runContainerCommand(guestCwd, cmd, CMD_TIMEOUT_MS, onProgress)
        if (res.exitCode != 0) {
            return OpResult.Failure(extractFailureSummary(res.output, "更新失败（退出码 ${res.exitCode}）"))
        }
        PiPluginStore.bumpRevision()
        val msg = extractLastUsefulLine(res.output).ifBlank {
            if (source.isNullOrBlank()) "插件检查更新完成" else "已更新插件：$source"
        }
        return OpResult.Success(msg)
    }

    fun remove(
        entry: PiPluginEntry,
        projectPath: String,
        onProgress: (String) -> Unit = {},
    ): OpResult {
        val rootfs = ContainerPaths.rootfsDir()
        val projectDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        val guestCwd = resolveGuestCwd(projectPath)

        // 本地/导入插件无需走网络 uninstall；若容器就绪且为 npm/git，优先交由 pi remove 清理依赖目录。
        if (entry.sourceKind != com.zhizhu.zhicode.compose.model.PiPluginSourceKind.LOCAL &&
            PiPluginStore.isRuntimeReady(rootfs)
        ) {
            if (entry.scope == PiPluginScope.PROJECT && projectPath.isNotBlank()) {
                PiPluginStore.setProjectTrusted(rootfs, guestCwd, true)
            }
            val cmd = buildList {
                add("pi")
                add("remove")
                add(entry.source)
                if (entry.scope == PiPluginScope.PROJECT) {
                    add("--local")
                    add("--approve")
                }
            }
            val res = runContainerCommand(guestCwd, cmd, CMD_TIMEOUT_MS, onProgress)
            if (res.exitCode == 0) {
                PiPluginStore.removePackageFromSettings(rootfs, projectDir, entry.source, entry.scope)
                PiPluginStore.bumpRevision()
                return OpResult.Success("已移除插件：${entry.displayName}")
            }
        }

        val removed = PiPluginStore.removePackageFromSettings(rootfs, projectDir, entry.source, entry.scope)
        return if (removed) {
            PiPluginStore.bumpRevision()
            OpResult.Success("已移除插件：${entry.displayName}")
        } else {
            OpResult.Failure("配置中未找到该插件：${entry.source}")
        }
    }

    fun installGit(onProgress: (String) -> Unit = {}): OpResult {
        val rootfs = ContainerPaths.rootfsDir()
        if (!PiPluginStore.isRuntimeReady(rootfs)) {
            return OpResult.Failure("Ubuntu 24.04 运行环境尚未就绪，请先安装运行环境")
        }
        runCatching { RuntimeInstaller(appContext).repairIfInstalled() }
        onProgress("正在更新 apt 软件源并安装 git…")
        val cmd = listOf(
            "/bin/bash",
            "-lc",
            "apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends git ca-certificates",
        )
        val res = runContainerCommand("/root", cmd, APT_TIMEOUT_MS, onProgress)
        if (res.exitCode != 0 || !PiPluginStore.isGitInstalled(rootfs)) {
            return OpResult.Failure(extractFailureSummary(res.output, "安装 git 失败（退出码 ${res.exitCode}）"))
        }
        return OpResult.Success("Git 已安装就绪")
    }

    fun installImportedDeps(pkgHostDir: File, onProgress: (String) -> Unit = {}): OpResult {
        val rootfs = ContainerPaths.rootfsDir()
        if (!PiPluginStore.isRuntimeReady(rootfs)) {
            return OpResult.Failure("Ubuntu 24.04 运行环境未就绪，无法安装 npm 依赖")
        }
        val guestDir = ContainerPaths.hostToGuest(pkgHostDir.absolutePath)
        val cmd = listOf("npm", "install", "--omit=dev", "--legacy-peer-deps", "--no-audit", "--no-fund")
        val res = runContainerCommand(guestDir, cmd, CMD_TIMEOUT_MS, onProgress)
        if (res.exitCode != 0) {
            return OpResult.Failure(extractFailureSummary(res.output, "依赖安装失败（退出码 ${res.exitCode}）"))
        }
        PiPluginStore.bumpRevision()
        return OpResult.Success("依赖安装完成")
    }

    private fun resolveGuestCwd(projectPath: String): String {
        val trimmed = projectPath.trim()
        return if (trimmed.isEmpty()) "/root" else ContainerPaths.hostToGuest(trimmed)
    }

    private fun runContainerCommand(
        guestCwd: String,
        command: List<String>,
        timeoutMs: Long,
        onProgress: (String) -> Unit,
    ): ExecOutput = execContainerCommand(appContext, guestCwd, command, timeoutMs, onProgress)

    internal data class ExecOutput(val exitCode: Int, val output: String)

    companion object {
        private const val CMD_TIMEOUT_MS = 180_000L
        private const val APT_TIMEOUT_MS = 300_000L
        private const val MAX_OUTPUT_LINES = 80
        private val ANSI_REGEX = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")

        internal fun execContainerCommand(
            context: Context,
            guestCwd: String,
            command: List<String>,
            timeoutMs: Long,
            onProgress: (String) -> Unit = {},
            maxLines: Int = MAX_OUTPUT_LINES,
            onStart: ((Process) -> Unit)? = null,
        ): ExecOutput {
            val proot = ProotCommand.prootBinary(context)
            val loader = ProotCommand.loaderBinary(context)
            val rootfs = ContainerPaths.rootfsDir()
            if (!proot.isFile || !loader.isFile || !rootfs.isDirectory) {
                return ExecOutput(127, "PRoot 或运行环境缺失")
            }

            val extraEnv = mapOf(
                "GIT_TERMINAL_PROMPT" to "0",
                "NPM_CONFIG_UPDATE_NOTIFIER" to "false",
                "NPM_CONFIG_FUND" to "false",
                "NPM_CONFIG_AUDIT" to "false",
            )
            val args = ProotCommand.buildArgs(context, guestCwd, command, extraEnv, false)
            val pb = ProcessBuilder(args)
            pb.directory(rootfs)
            pb.redirectErrorStream(true)
            ProotCommand.applyHostEnv(context, pb.environment())

            // 容器二进制可能因权限或执行限制起不来，这里必须兜住，否则整个界面会崩。
            val proc = runCatching { pb.start() }.getOrElse { e ->
                return ExecOutput(126, "无法在运行环境中执行命令：${e.message.orEmpty().ifBlank { "启动失败" }}")
            }
            val lines = ArrayDeque<String>(maxLines.coerceAtLeast(16))
            val readerThread = Thread({
                runCatching {
                    BufferedReader(InputStreamReader(proc.inputStream, StandardCharsets.UTF_8)).use { reader ->
                        while (true) {
                            val raw = reader.readLine() ?: break
                            val clean = stripAnsi(raw).trim()
                            if (clean.isEmpty()) continue
                            synchronized(lines) {
                                if (lines.size >= maxLines) lines.removeFirst()
                                lines.addLast(clean)
                            }
                            onProgress(clean)
                        }
                    }
                }
            }, "pi-cli-out").apply { isDaemon = true; start() }

            try {
                onStart?.invoke(proc)
                if (!proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                    return ExecOutput(124, "执行超时（已超过 ${timeoutMs / 1000} 秒）")
                }
                readerThread.join(1500L)
                val text = synchronized(lines) { lines.joinToString("\n") }
                return ExecOutput(proc.exitValue(), text)
            } finally {
                if (proc.isAlive) proc.destroyForcibly()
                runCatching { proc.outputStream.close() }
            }
        }

        internal fun stripAnsi(text: String): String = ANSI_REGEX.replace(text, "")

        internal fun extractFailureSummary(output: String, fallback: String): String {
            val lines = output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            if (lines.isEmpty()) return fallback
            val errLine = lines.lastOrNull {
                it.startsWith("Error:", ignoreCase = true) ||
                    it.contains("npm error", ignoreCase = true) ||
                    it.contains("fatal:", ignoreCase = true) ||
                    it.contains("ENOENT", ignoreCase = true)
            }
            return (errLine ?: lines.takeLast(3).joinToString(" | ")).take(240)
        }

        internal fun extractLastUsefulLine(output: String): String =
            output.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .lastOrNull()
                .orEmpty()
                .take(180)
    }
}
