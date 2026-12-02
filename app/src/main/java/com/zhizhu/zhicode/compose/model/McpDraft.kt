package com.zhizhu.zhicode.compose.model

/** MCP 服务器的传输类型（Pi 1.7.0 仅支持 stdio 与 streamable HTTP）。 */
enum class McpType(val value: String, val label: String) {
    STDIO("stdio", "标准输入输出（stdio）"),
    HTTP("http", "Streamable HTTP"),
    ;

    val needsCommand: Boolean get() = this == STDIO
}

/** MCP 服务器的作用范围，对应 `~/.pi/agent/mcp.json` 与 `<project>/.pi/mcp.json`。 */
enum class McpScope(val value: String, val label: String) {
    USER("user", "全局（所有项目）"),
    PROJECT("project", "项目级（当前项目）"),
}

/** Pi 原生 MCP 工具暴露策略。 */
enum class McpExposure(val value: String, val label: String, val shortLabel: String) {
    CODEMODE("codemode", "CodeMode（默认）", "CodeMode"),
    DEFERRED("deferred", "延迟搜索（deferred）", "Deferred"),
    DIRECT("direct", "直接暴露（direct）", "Direct"),
    HIDDEN("hidden", "隐藏（hidden）", "Hidden"),
    ;

    companion object {
        fun fromRaw(raw: String?): McpExposure {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return when (normalized) {
                "codemode", "codemode-deferred", "" -> CODEMODE
                "deferred" -> DEFERRED
                "direct" -> DIRECT
                "hidden" -> HIDDEN
                else -> CODEMODE
            }
        }
    }
}

/** MCP 配置列表里的一条。 */
data class McpServer(
    val name: String,
    val type: McpType,
    val command: String,
    val url: String,
    val argCount: Int,
    val scope: McpScope,
    val enabled: Boolean,
    val exposure: McpExposure = McpExposure.CODEMODE,
    val description: String = "",
    val cwd: String = "",
    val timeoutSec: Int? = null,
    val toolExposure: Map<String, McpExposure> = emptyMap(),
    val isProjectOverride: Boolean = false,
    val sourcePath: String = "",
) {
    val summary: String
        get() = buildString {
            append(if (type.needsCommand) "stdio" else "HTTP")
            if (type.needsCommand) {
                append(" · ").append(command.ifBlank { "未填命令" })
                if (argCount > 0) append("（").append(argCount).append(" 个参数）")
            } else {
                append(" · ").append(url.ifBlank { "未填地址" })
            }
            if (isProjectOverride) append(" · 项目覆盖")
        }
}

/** 按筛选词过滤服务器（名称 / 命令 / 地址 / 传输方式 / 说明都参与）。 */
fun List<McpServer>.filterByQuery(query: String): List<McpServer> {
    if (query.isBlank()) return this
    return filter {
        it.name.contains(query, ignoreCase = true) ||
            it.command.contains(query, ignoreCase = true) ||
            it.url.contains(query, ignoreCase = true) ||
            it.type.label.contains(query, ignoreCase = true) ||
            it.description.contains(query, ignoreCase = true)
    }
}

/** 新增 / 编辑 MCP 服务器的草稿。 */
data class McpServerDraft(
    val originalName: String?,
    val originalScope: McpScope? = null,
    val name: String = "",
    val type: McpType = McpType.STDIO,
    val command: String = "",
    val argsText: String = "",
    val cwd: String = "",
    val url: String = "",
    val envText: String = "",
    val headersText: String = "",
    val scope: McpScope = McpScope.USER,
    val enabled: Boolean = true,
    val exposure: McpExposure = McpExposure.CODEMODE,
    val description: String = "",
    val timeoutText: String = "",
    val isProjectOverride: Boolean = false,
    val savedFingerprint: String = fingerprintOf(
        name, type, command, argsText, cwd, url, envText, headersText, scope, enabled, exposure, description, timeoutText,
    ),
) {
    val isEditing: Boolean get() = originalName != null

    val dirty: Boolean
        get() = fingerprintOf(
            name, type, command, argsText, cwd, url, envText, headersText, scope, enabled, exposure, description, timeoutText,
        ) != savedFingerprint

    val endpointLabel: String
        get() = if (type.needsCommand) {
            buildString {
                if (command.isBlank()) {
                    append("未填命令")
                } else {
                    append(command)
                    if (args.isNotEmpty()) append(" ").append(args.joinToString(" "))
                }
            }
        } else {
            url.ifBlank { "未填地址" }
        }

    val nameError: String?
        get() = when {
            name.isBlank() -> "请填写服务器名称"
            !SERVER_NAME_PATTERN.matches(name.trim()) -> "名称只能包含字母、数字、_ 和 -"
            else -> null
        }

    val commandError: String?
        get() = if (type.needsCommand && command.isBlank()) "stdio 服务器必须填写启动命令" else null

    val urlError: String?
        get() = if (!type.needsCommand && url.isBlank()) "HTTP 服务器必须填写 URL" else null

    val timeoutError: String?
        get() {
            val trimmed = timeoutText.trim()
            if (trimmed.isEmpty()) return null
            val num = trimmed.toIntOrNull()
            return if (num == null || num <= 0) "超时需为正整数（秒）" else null
        }

    val timeoutSec: Int? get() = timeoutText.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.takeIf { it > 0 }

    val envError: String? get() = jsonError(envText)
    val headersError: String? get() = jsonError(headersText)

    val saveable: Boolean
        get() = nameError == null && commandError == null && urlError == null &&
            timeoutError == null && envError == null && headersError == null

    val args: List<String>
        get() = argsText.lines().map { it.trim() }.filter { it.isNotEmpty() }

    companion object {
        val SERVER_NAME_PATTERN = Regex("[A-Za-z0-9_-]+")

        fun fingerprintOf(
            name: String,
            type: McpType,
            command: String,
            argsText: String,
            cwd: String = "",
            url: String,
            envText: String,
            headersText: String,
            scope: McpScope,
            enabled: Boolean,
            exposure: McpExposure = McpExposure.CODEMODE,
            description: String = "",
            timeoutText: String = "",
        ): String = listOf(
            name, type.value, command, argsText, cwd, url, envText, headersText,
            scope.value, enabled.toString(), exposure.value, description, timeoutText,
        ).joinToString("\u0000")

        fun jsonError(text: String): String? {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return null
            return runCatching { org.json.JSONObject(trimmed) }
                .fold(onSuccess = { null }, onFailure = { "JSON 格式错误：${it.message ?: "无法解析"}" })
        }
    }
}
