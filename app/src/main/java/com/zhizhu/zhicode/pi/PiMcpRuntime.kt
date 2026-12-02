package com.zhizhu.zhicode.pi

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.compose.model.McpExposure
import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.McpServerStatus
import com.zhizhu.zhicode.compose.model.McpToolInfo
import org.json.JSONObject

/** 调用内置 Pi CLI 执行 MCP 探活、工具发现与 OAuth 登录/登出。 */
internal class PiMcpRuntime(context: Context) {

    private val appContext = context.applicationContext

    data class ListReport(
        val statuses: List<McpServerStatus>,
        val errors: List<String> = emptyList(),
        val note: String? = null,
    )

    fun listServers(projectPath: String): ListReport {
        val rootfs = ContainerPaths.rootfsDir()
        if (!PiPluginStore.isRuntimeReady(rootfs)) {
            error("Ubuntu 24.04 运行环境尚未就绪")
        }
        val guestCwd = resolveGuestCwd(projectPath)
        val exec = PiPluginRuntime.execContainerCommand(
            context = appContext,
            guestCwd = guestCwd,
            command = listOf("pi", "mcp", "list", "--json"),
            timeoutMs = LIST_TIMEOUT_MS,
            maxLines = 4000,
        )
        return parseListJson(exec.output)
            ?: error(PiPluginRuntime.extractFailureSummary(exec.output, "MCP 检查失败（退出码 ${exec.exitCode}）"))
    }

    fun login(
        projectPath: String,
        serverName: String,
        scope: McpScope,
        onStatus: (String) -> Unit = {},
    ): Result<String> = runCatching {
        val rootfs = ContainerPaths.rootfsDir()
        require(PiPluginStore.isRuntimeReady(rootfs)) { "Ubuntu 24.04 运行环境尚未就绪" }
        val guestCwd = resolveGuestCwd(projectPath)
        val cmd = buildList {
            add("pi")
            add("mcp")
            add("login")
            add(serverName)
            if (scope == McpScope.PROJECT) add("--local")
            add("--timeout")
            add(LOGIN_TIMEOUT_SEC.toString())
        }
        var openedBrowser = false
        val exec = PiPluginRuntime.execContainerCommand(
            context = appContext,
            guestCwd = guestCwd,
            command = cmd,
            timeoutMs = (LOGIN_TIMEOUT_SEC + 15) * 1000L,
            onProgress = { line ->
                if (!openedBrowser && (line.startsWith("https://") || line.startsWith("http://"))) {
                    openedBrowser = true
                    openExternalBrowser(line)
                    onStatus("已打开浏览器授权，请完成登录后返回 ZhiCode…")
                }
            },
        )
        if (exec.exitCode != 0) {
            error(PiPluginRuntime.extractFailureSummary(exec.output, "登录失败（退出码 ${exec.exitCode}）"))
        }
        PiPluginStore.bumpRevision()
        PiPluginRuntime.extractLastUsefulLine(exec.output).ifBlank { "已完成 MCP 登录：$serverName" }
    }

    fun logout(
        projectPath: String,
        serverName: String,
        scope: McpScope,
    ): Result<String> = runCatching {
        val rootfs = ContainerPaths.rootfsDir()
        require(PiPluginStore.isRuntimeReady(rootfs)) { "Ubuntu 24.04 运行环境尚未就绪" }
        val guestCwd = resolveGuestCwd(projectPath)
        val cmd = buildList {
            add("pi")
            add("mcp")
            add("logout")
            add(serverName)
            if (scope == McpScope.PROJECT) add("--local")
        }
        val exec = PiPluginRuntime.execContainerCommand(
            context = appContext,
            guestCwd = guestCwd,
            command = cmd,
            timeoutMs = 20_000L,
        )
        if (exec.exitCode != 0) {
            error(PiPluginRuntime.extractFailureSummary(exec.output, "退出登录失败（退出码 ${exec.exitCode}）"))
        }
        PiPluginStore.bumpRevision()
        PiPluginRuntime.extractLastUsefulLine(exec.output).ifBlank { "已清除登录凭证：$serverName" }
    }

    private fun openExternalBrowser(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
        }
    }

    private fun resolveGuestCwd(projectPath: String): String {
        val trimmed = projectPath.trim()
        return if (trimmed.isEmpty()) "/root" else ContainerPaths.hostToGuest(trimmed)
    }

    companion object {
        private const val LIST_TIMEOUT_MS = 60_000L
        private const val LOGIN_TIMEOUT_SEC = 180

        /** 解析 `pi mcp list --json` 的输出（允许前面混杂 PRoot 警告行，定位 JSON 起止）。 */
        internal fun parseListJson(rawOutput: String): ListReport? {
            val start = rawOutput.indexOf('{')
            val end = rawOutput.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            val obj = runCatching { JSONObject(rawOutput.substring(start, end + 1)) }.getOrNull()
                ?: return null
            val serversArr = obj.optJSONArray("servers") ?: return null

            val statuses = buildList {
                for (i in 0 until serversArr.length()) {
                    val row = serversArr.optJSONObject(i) ?: continue
                    val name = row.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    val state = row.optString("state", "").trim()
                    val serverExposure = McpExposure.fromRaw(row.optString("exposure", "codemode"))
                    val overridesObj = row.optJSONObject("toolExposure")
                    val toolsArr = row.optJSONArray("tools")
                    val tools = buildList {
                        if (toolsArr != null) {
                            for (j in 0 until toolsArr.length()) {
                                val toolName = toolsArr.optString(j, "").trim()
                                if (toolName.isEmpty()) continue
                                val rawOverride = overridesObj?.optString(toolName, "")?.trim().orEmpty()
                                val hasOverride = rawOverride.isNotEmpty()
                                val effective = if (hasOverride) McpExposure.fromRaw(rawOverride) else serverExposure
                                add(
                                    McpToolInfo(
                                        name = toolName,
                                        effectiveExposure = effective,
                                        hasOverride = hasOverride,
                                    ),
                                )
                            }
                        }
                    }
                    val connected = state == "connected"
                    val needsAuth = state == "needs-auth"
                    val errorText = row.optString("error", "").trim().ifBlank {
                        when {
                            needsAuth -> "需要登录鉴权"
                            state == "disabled" -> "该服务器已停用"
                            !connected -> "状态：$state"
                            else -> ""
                        }
                    }
                    add(
                        McpServerStatus(
                            name = name,
                            connected = connected,
                            needsAuth = needsAuth,
                            stateLabel = state.ifEmpty { if (connected) "connected" else "error" },
                            error = if (connected) "" else errorText,
                            authProvider = row.optString("authProvider", "").trim(),
                            hasResources = row.optBoolean("resources", false),
                            tools = tools,
                        ),
                    )
                }
            }

            val errorsArr = obj.optJSONArray("errors")
            val errors = buildList {
                if (errorsArr != null) {
                    for (i in 0 until errorsArr.length()) {
                        errorsArr.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }
            val note = obj.optString("note", "").trim().takeIf { it.isNotEmpty() }
            return ListReport(statuses = statuses, errors = errors, note = note)
        }
    }
}
