package com.zhizhu.zhicode.compose.data

import com.termux.app.zhicode.storage.McpConfigStore
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.compose.model.McpConfigState
import com.zhizhu.zhicode.compose.model.McpExposure
import com.zhizhu.zhicode.compose.model.McpImportResult
import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.McpServer
import com.zhizhu.zhicode.compose.model.McpServerDraft
import com.zhizhu.zhicode.compose.model.McpType
import com.zhizhu.zhicode.pi.PiConfigSync
import com.zhizhu.zhicode.pi.PiPluginStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Locale

/** 基于 Pi 原生 `~/.pi/agent/mcp.json` 与 `<project>/.pi/mcp.json` 的配置读写层。 */
internal object McpStore {

    private val OVERRIDE_KEYS = setOf("enabled", "exposure", "toolExposure")

    fun defaultRootfs(): File = ContainerPaths.rootfsDir()

    fun defaultLegacyFile(): File? = runCatching { McpConfigStore().file }.getOrNull()

    fun userFile(rootfsDir: File = defaultRootfs()): File =
        File(PiPluginStore.agentDir(rootfsDir), "mcp.json")

    fun projectFile(projectPath: String): File? =
        projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it, ".pi/mcp.json") }

    fun read(
        projectPath: String = "",
        rootfsDir: File = defaultRootfs(),
        legacyFile: File? = defaultLegacyFile(),
    ): McpConfigState {
        migrateLegacyIfNeeded(projectPath, rootfsDir, legacyFile)

        val uFile = userFile(rootfsDir)
        val pFile = projectFile(projectPath)
        val trimmedProject = projectPath.trim()
        val projectTrusted = if (trimmedProject.isNotEmpty()) {
            PiPluginStore.readProjectTrusted(rootfsDir, guestPathFor(trimmedProject, rootfsDir)) ?: false
        } else {
            true
        }

        val errors = mutableListOf<String>()
        val merged = linkedMapOf<String, McpServer>()

        readFileInto(uFile, McpScope.USER, merged, errors)
        if (pFile != null) {
            readFileInto(pFile, McpScope.PROJECT, merged, errors)
        }

        return McpConfigState(
            servers = merged.values.toList(),
            filePath = uFile.absolutePath,
            projectFilePath = pFile?.absolutePath.orEmpty(),
            projectTrusted = projectTrusted,
            parseErrors = errors,
        )
    }

    /** 保存（新增、编辑或跨作用域移动）。 */
    fun save(
        projectPath: String = "",
        draft: McpServerDraft,
        rootfsDir: File = defaultRootfs(),
    ): Result<Unit> = runCatching {
        val name = draft.name.trim()
        require(name.isNotEmpty()) { "服务器名称不能为空" }
        require(McpServerDraft.SERVER_NAME_PATTERN.matches(name)) { "名称只能包含字母、数字、_ 和 -" }
        if (draft.type.needsCommand) require(draft.command.isNotBlank()) { "stdio 服务器必须填写启动命令" }
        else require(draft.url.isNotBlank()) { "HTTP 服务器必须填写 URL" }
        require(draft.saveable) {
            draft.nameError ?: draft.commandError ?: draft.urlError ?: draft.timeoutError
                ?: draft.envError ?: draft.headersError ?: "配置有误"
        }

        val current = read(projectPath, rootfsDir, legacyFile = null).servers
        val targetNs = mcpNamespace(name)
        val conflict = current.firstOrNull { existing ->
            val isSameOriginal = existing.name.equals(draft.originalName, ignoreCase = false) &&
                existing.scope == (draft.originalScope ?: draft.scope)
            if (isSameOriginal) return@firstOrNull false
            // 同作用域内不允许重名或 -/_ 命名空间冲突
            existing.scope == draft.scope &&
                (existing.name.equals(name, ignoreCase = false) || mcpNamespace(existing.name) == targetNs)
        }
        if (conflict != null) {
            throw IllegalArgumentException("同范围已存在同名或命名空间冲突的服务器：${conflict.name}")
        }

        val targetFile = targetFileFor(projectPath, draft.scope, rootfsDir)
        val oldScope = draft.originalScope ?: draft.scope
        val oldName = draft.originalName
        val oldFile = oldName?.let { targetFileFor(projectPath, oldScope, rootfsDir) }
        val entry = buildServerJson(draft, oldFile?.let { readServerRawObject(it, checkNotNull(oldName)) })
        val sameFile = oldFile != null && oldFile.canonicalFile == targetFile.canonicalFile
        val previousEntry = if (oldFile != null && !sameFile) readServerRawObject(targetFile, name) else null
        upsertServerInFile(targetFile, name, entry, oldName?.takeIf { sameFile && it != name })

        try {
            if (draft.scope == McpScope.PROJECT && projectPath.isNotBlank()) {
                PiPluginStore.setProjectTrusted(rootfsDir, guestPathFor(projectPath, rootfsDir), true)
            }
            if (oldFile != null && oldName != null && !sameFile) removeServerFromFile(oldFile, oldName)
        } catch (failure: Exception) {
            if (oldFile != null && !sameFile) {
                runCatching {
                    if (previousEntry == null) removeServerFromFile(targetFile, name)
                    else upsertServerInFile(targetFile, name, previousEntry)
                }.exceptionOrNull()?.let(failure::addSuppressed)
            }
            throw failure
        }
        PiPluginStore.bumpRevision()
        Unit
    }

    fun setEnabled(
        projectPath: String = "",
        server: McpServer,
        enabled: Boolean,
        rootfsDir: File = defaultRootfs(),
    ): Result<Unit> = runCatching {
        val targetFile = resolveTargetFileForMutation(projectPath, server, rootfsDir)
        PiConfigSync.mutateSettingsJson(targetFile) { root ->
            val servers = root.optJSONObject("mcpServers") ?: JSONObject().also { root.put("mcpServers", it) }
            val existing = servers.optJSONObject(server.name) ?: JSONObject().also { servers.put(server.name, it) }
            val isOverrideOnly = existing.length() == 0 || isOverrideObject(existing)
            if (enabled && !isOverrideOnly) {
                existing.remove("enabled")
            } else {
                existing.put("enabled", enabled)
            }
        }
        PiPluginStore.bumpRevision()
        Unit
    }

    fun setToolExposure(
        projectPath: String = "",
        server: McpServer,
        toolName: String,
        exposureOrNull: McpExposure?,
        rootfsDir: File = defaultRootfs(),
    ): Result<Unit> = runCatching {
        val cleanTool = toolName.trim()
        require(cleanTool.isNotEmpty()) { "工具名不能为空" }
        val targetFile = resolveTargetFileForMutation(projectPath, server, rootfsDir)
        PiConfigSync.mutateSettingsJson(targetFile) { root ->
            val servers = root.optJSONObject("mcpServers") ?: JSONObject().also { root.put("mcpServers", it) }
            val existing = servers.optJSONObject(server.name) ?: JSONObject().also { servers.put(server.name, it) }
            val map = existing.optJSONObject("toolExposure") ?: JSONObject()
            if (exposureOrNull == null || exposureOrNull == server.exposure) {
                map.remove(cleanTool)
            } else {
                map.put(cleanTool, exposureOrNull.value)
            }
            if (map.length() == 0) existing.remove("toolExposure") else existing.put("toolExposure", map)
        }
        PiPluginStore.bumpRevision()
        Unit
    }

    fun delete(
        projectPath: String = "",
        server: McpServer,
        rootfsDir: File = defaultRootfs(),
    ): Result<Unit> = runCatching {
        val file = targetFileFor(projectPath, server.scope, rootfsDir)
        val removed = removeServerFromFile(file, server.name)
        if (!removed) throw IllegalArgumentException("在配置中找不到服务器：${server.name}")
        PiPluginStore.bumpRevision()
        Unit
    }

    fun importJson(
        projectPath: String = "",
        text: String,
        scope: McpScope = McpScope.USER,
        rootfsDir: File = defaultRootfs(),
    ): Result<McpImportResult> = runCatching {
        val existingInScope = readFileServers(targetFileFor(projectPath, scope, rootfsDir), scope).map { it.name }
        val parsed = parseImport(text, existingInScope)
        if (parsed.added.isNotEmpty()) {
            val targetFile = targetFileFor(projectPath, scope, rootfsDir)
            PiConfigSync.mutateSettingsJson(targetFile) { root ->
                val servers = root.optJSONObject("mcpServers") ?: JSONObject().also { root.put("mcpServers", it) }
                for ((name, jsonObj) in parsed.added) {
                    servers.put(name, jsonObj)
                }
            }
            if (scope == McpScope.PROJECT && projectPath.isNotBlank()) {
                PiPluginStore.setProjectTrusted(rootfsDir, guestPathFor(projectPath, rootfsDir), true)
            }
            PiPluginStore.bumpRevision()
        }
        McpImportResult(
            added = parsed.added.map { it.first },
            skipped = parsed.skipped,
            invalid = parsed.invalid,
        )
    }

    data class ParsedImport(
        val added: List<Pair<String, JSONObject>>,
        val skipped: List<String>,
        val invalid: List<String>,
    )

    /** 解析导入用的 `{"mcpServers": ...}` JSON（纯函数，不碰磁盘）。 */
    fun parseImport(text: String, existingNames: List<String>): ParsedImport {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "请粘贴 JSON 配置" }
        val root = runCatching { JSONObject(trimmed) }
            .getOrElse { throw IllegalArgumentException("不是合法的 JSON：${it.message ?: "无法解析"}") }
        val servers = root.optJSONObject("mcpServers")
            ?: throw IllegalArgumentException("找不到 mcpServers 字段")
        if (servers.length() == 0) throw IllegalArgumentException("mcpServers 里没有任何服务器")

        val seenExact = existingNames.map { it.lowercase(Locale.US) }.toMutableSet()
        val seenNs = existingNames.map { mcpNamespace(it) }.toMutableSet()
        val added = mutableListOf<Pair<String, JSONObject>>()
        val skipped = mutableListOf<String>()
        val invalid = mutableListOf<String>()

        servers.keys().asSequence().sorted().forEach { name ->
            val entry = servers.optJSONObject(name)
            val url = entry?.optString("url", "").orEmpty().trim()
            val command = entry?.optString("command", "").orEmpty().trim()
            val rawType = entry?.optString("type", "").orEmpty().trim().lowercase(Locale.US)
            val ns = mcpNamespace(name)
            when {
                name.isBlank() -> invalid += "(空名字)"
                !McpServerDraft.SERVER_NAME_PATTERN.matches(name) -> invalid += "$name（名称只允许字母/数字/_/-）"
                rawType == "sse" -> invalid += "$name（Pi 不支持 sse 传输）"
                rawType.isNotEmpty() && rawType !in setOf("stdio", "http", "streamable-http") -> invalid += "$name（未知 type：$rawType）"
                url.isEmpty() && command.isEmpty() -> invalid += name
                rawType in setOf("http", "streamable-http") && url.isEmpty() ->
                    invalid += "$name（HTTP 服务器必须填写 URL）"
                !seenExact.add(name.lowercase(Locale.US)) -> skipped += name
                !seenNs.add(ns) -> invalid += "$name（与已有服务器命名空间冲突）"
                else -> {
                    val out = JSONObject(requireNotNull(entry).toString())
                    if (url.isNotEmpty() && rawType == "streamable-http") out.put("type", "http")
                    added += name to out
                }
            }
        }
        return ParsedImport(added = added, skipped = skipped, invalid = invalid)
    }

    fun draftOf(
        server: McpServer,
        args: List<String>,
        env: String,
        headers: String,
    ): McpServerDraft = McpServerDraft(
        originalName = server.name,
        originalScope = server.scope,
        name = server.name,
        type = server.type,
        command = server.command,
        argsText = args.joinToString("\n"),
        cwd = server.cwd,
        url = server.url,
        envText = env,
        headersText = headers,
        scope = server.scope,
        enabled = server.enabled,
        exposure = server.exposure,
        description = server.description,
        timeoutText = server.timeoutSec?.toString().orEmpty(),
        isProjectOverride = server.isProjectOverride,
    )

    fun rawOf(
        projectPath: String,
        server: McpServer,
        rootfsDir: File = defaultRootfs(),
    ): Triple<List<String>, String, String>? {
        val file = targetFileFor(projectPath, server.scope, rootfsDir)
        val obj = readServerRawObject(file, server.name) ?: return null
        val targetObj = if (server.isProjectOverride && isOverrideObject(obj)) {
            readServerRawObject(userFile(rootfsDir), server.name) ?: obj
        } else {
            obj
        }
        val argsArr = targetObj.optJSONArray("args")
        val argsList = buildList {
            if (argsArr != null) {
                for (i in 0 until argsArr.length()) add(argsArr.optString(i, ""))
            }
        }
        return Triple(
            argsList,
            pretty(targetObj.optJSONObject("env")),
            pretty(targetObj.optJSONObject("headers")),
        )
    }

    /** 检查是否从旧版 `~/.zhicode/mcp.json` 迁移（幂等：迁移后把旧文件改名留档）。 */
    internal fun migrateLegacyIfNeeded(
        projectPath: String,
        rootfsDir: File,
        legacyFile: File?,
    ) {
        if (legacyFile == null || !legacyFile.isFile) return
        val legacyServers = runCatching {
            val text = legacyFile.readText(StandardCharsets.UTF_8)
            val arr = JSONObject(text).optJSONArray("servers") ?: return@runCatching emptyList<McpConfigStore.Server>()
            val list = mutableListOf<McpConfigStore.Server>()
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                val s = McpConfigStore.Server()
                s.name = entry.optString("name", "")
                s.type = entry.optString("type", "stdio")
                s.command = entry.optString("command", "")
                s.url = entry.optString("url", "")
                val argsArr = entry.optJSONArray("args")
                if (argsArr != null) for (j in 0 until argsArr.length()) s.args.add(argsArr.optString(j, ""))
                entry.optJSONObject("env")?.let { s.env = it }
                entry.optJSONObject("headers")?.let { s.headers = it }
                s.scope = entry.optString("scope", "user")
                s.enabled = entry.optBoolean("enabled", true)
                entry.optJSONObject("tools")?.let { s.tools = it }
                if (s.name.isNotBlank()) list += s
            }
            list
        }.getOrNull() ?: return

        if (legacyServers.isEmpty()) {
            legacyFile.renameTo(File(legacyFile.parentFile, "${legacyFile.name}.migrated-${System.currentTimeMillis()}"))
            return
        }

        val uFile = userFile(rootfsDir)
        val pFile = projectFile(projectPath)
        for (legacy in legacyServers) {
            if ("sse".equals(legacy.type, ignoreCase = true)) continue
            if (!McpServerDraft.SERVER_NAME_PATTERN.matches(legacy.name.trim())) continue
            val targetScope = if ("project".equals(legacy.scope, ignoreCase = true) && pFile != null) {
                McpScope.PROJECT
            } else {
                McpScope.USER
            }
            val dest = if (targetScope == McpScope.PROJECT && pFile != null) pFile else uFile
            PiConfigSync.mutateSettingsJson(dest) { root ->
                val servers = root.optJSONObject("mcpServers") ?: JSONObject().also { root.put("mcpServers", it) }
                if (servers.has(legacy.name)) return@mutateSettingsJson
                val obj = JSONObject()
                if (!legacy.enabled) obj.put("enabled", false)
                if ("http".equals(legacy.type, ignoreCase = true) || legacy.url.isNotBlank()) {
                    if (legacy.url.isBlank()) return@mutateSettingsJson
                    obj.put("url", legacy.url.trim())
                    if (legacy.headers != null && legacy.headers.length() > 0) obj.put("headers", legacy.headers)
                } else {
                    if (legacy.command.isBlank()) return@mutateSettingsJson
                    obj.put("command", legacy.command.trim())
                    if (legacy.args.isNotEmpty()) {
                        obj.put("args", JSONArray().apply { legacy.args.forEach { put(it) } })
                    }
                    if (legacy.env != null && legacy.env.length() > 0) obj.put("env", legacy.env)
                }
                // 迁移旧版被停用的工具为 Pi 的 toolExposure = hidden
                val toolExposure = JSONObject()
                legacy.tools?.keys()?.forEach { toolName ->
                    val opts = legacy.tools.optJSONObject(toolName)
                    if (opts != null && !opts.optBoolean("enabled", true)) {
                        toolExposure.put(toolName, McpExposure.HIDDEN.value)
                    }
                }
                if (toolExposure.length() > 0) obj.put("toolExposure", toolExposure)
                servers.put(legacy.name, obj)
            }
        }
        legacyFile.renameTo(File(legacyFile.parentFile, "${legacyFile.name}.migrated-${System.currentTimeMillis()}"))
        PiPluginStore.bumpRevision()
    }

    // ------------------------------------------------------------------ 内部读写工具

    private fun readFileInto(
        file: File,
        scope: McpScope,
        merged: MutableMap<String, McpServer>,
        errors: MutableList<String>,
    ) {
        if (!file.isFile) return
        val rawText = runCatching { file.readText(StandardCharsets.UTF_8).removePrefix("\uFEFF") }.getOrElse { err ->
            errors += "${file.name}: ${err.message ?: "读取失败"}"
            return
        }
        if (rawText.isBlank()) return
        val root = runCatching { JSONObject(rawText) }.getOrElse { err ->
            errors += "${file.name}: JSON 解析失败（${err.message ?: "格式错误"}）"
            return
        }
        val servers = root.optJSONObject("mcpServers") ?: return
        servers.keys().asSequence().sorted().forEach { name ->
            val obj = servers.optJSONObject(name) ?: return@forEach
            if (scope == McpScope.PROJECT && isOverrideObject(obj)) {
                val base = merged[name]
                if (base == null) {
                    errors += "${file.name}: \"$name\" 仅有覆盖字段，未找到全局定义"
                } else {
                    merged[name] = base.copy(
                        scope = McpScope.PROJECT,
                        enabled = if (obj.has("enabled")) obj.optBoolean("enabled", base.enabled) else base.enabled,
                        exposure = if (obj.has("exposure")) McpExposure.fromRaw(obj.optString("exposure")) else base.exposure,
                        toolExposure = mergeToolExposure(base.toolExposure, parseToolExposure(obj.optJSONObject("toolExposure"))),
                        isProjectOverride = true,
                        sourcePath = file.absolutePath,
                    )
                }
                return@forEach
            }

            val url = obj.optString("url", "").trim()
            val command = obj.optString("command", "").trim()
            val rawType = obj.optString("type", "").trim().lowercase(Locale.US)
            if (rawType == "sse") {
                errors += "${file.name}: \"$name\" 使用了 Pi 已不支持的 sse 类型"
                return@forEach
            }
            val type = if (url.isNotEmpty() || rawType == "http" || rawType == "streamable-http") McpType.HTTP else McpType.STDIO
            val argsArr = obj.optJSONArray("args")
            merged[name] = McpServer(
                name = name,
                type = type,
                command = command,
                url = url,
                argCount = argsArr?.length() ?: 0,
                scope = scope,
                enabled = obj.optBoolean("enabled", true),
                exposure = McpExposure.fromRaw(obj.optString("exposure", "")),
                description = obj.optString("description", "").trim(),
                cwd = obj.optString("cwd", "").trim(),
                timeoutSec = obj.optInt("timeout", -1).takeIf { it > 0 },
                toolExposure = parseToolExposure(obj.optJSONObject("toolExposure")),
                isProjectOverride = false,
                sourcePath = file.absolutePath,
            )
        }
    }

    private fun readFileServers(file: File, scope: McpScope): List<McpServer> {
        val out = linkedMapOf<String, McpServer>()
        readFileInto(file, scope, out, mutableListOf())
        return out.values.toList()
    }

    private fun targetFileFor(projectPath: String, scope: McpScope, rootfsDir: File): File = when (scope) {
        McpScope.USER -> userFile(rootfsDir)
        McpScope.PROJECT -> projectFile(projectPath) ?: throw IllegalStateException("未选择当前项目目录")
    }

    private fun resolveTargetFileForMutation(projectPath: String, server: McpServer, rootfsDir: File): File {
        if (server.sourcePath.isNotBlank()) return File(server.sourcePath)
        return targetFileFor(projectPath, server.scope, rootfsDir)
    }

    private fun readServerRawObject(file: File, name: String): JSONObject? {
        if (!file.isFile) return null
        return PiConfigSync.readSettingsJson(file).optJSONObject("mcpServers")?.optJSONObject(name)
    }

    private fun upsertServerInFile(file: File, name: String, entry: JSONObject, replaceName: String? = null) {
        PiConfigSync.mutateSettingsJson(file) { root ->
            val servers = root.optJSONObject("mcpServers") ?: JSONObject().also { root.put("mcpServers", it) }
            if (replaceName != null) servers.remove(replaceName)
            servers.put(name, entry)
        }
    }

    private fun removeServerFromFile(file: File, name: String): Boolean {
        if (!file.isFile) return false
        var removed = false
        PiConfigSync.mutateSettingsJson(file) { root ->
            val servers = root.optJSONObject("mcpServers") ?: return@mutateSettingsJson
            if (servers.has(name)) {
                servers.remove(name)
                removed = true
            }
        }
        return removed
    }

    private fun buildServerJson(draft: McpServerDraft, preservedExtras: JSONObject?): JSONObject {
        val out = if (preservedExtras != null) JSONObject(preservedExtras.toString()) else JSONObject()
        listOf("type", "command", "args", "cwd", "env", "url", "headers", "enabled", "exposure", "description", "timeout")
            .forEach { out.remove(it) }

        if (!draft.enabled) out.put("enabled", false)
        if (draft.exposure != McpExposure.CODEMODE) out.put("exposure", draft.exposure.value)
        draft.description.trim().takeIf { it.isNotEmpty() }?.let { out.put("description", it) }
        draft.timeoutSec?.let { out.put("timeout", it) }

        if (draft.type.needsCommand) {
            out.put("command", draft.command.trim())
            if (draft.args.isNotEmpty()) {
                out.put("args", JSONArray().apply { draft.args.forEach { put(it) } })
            }
            draft.cwd.trim().takeIf { it.isNotEmpty() }?.let { out.put("cwd", it) }
            val envObj = parseObject(draft.envText)
            if (envObj.length() > 0) out.put("env", envObj)
        } else {
            out.put("url", draft.url.trim())
            val headersObj = parseObject(draft.headersText)
            if (headersObj.length() > 0) out.put("headers", headersObj)
        }
        return out
    }

    private fun isOverrideObject(obj: JSONObject): Boolean =
        !obj.has("command") && !obj.has("url") && !obj.has("type") &&
            obj.keys().asSequence().all { it in OVERRIDE_KEYS }

    private fun parseToolExposure(obj: JSONObject?): Map<String, McpExposure> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, McpExposure>()
        obj.keys().forEach { k ->
            val v = obj.optString(k, "").trim()
            if (v.isNotEmpty()) out[k] = McpExposure.fromRaw(v)
        }
        return out
    }

    private fun mergeToolExposure(base: Map<String, McpExposure>, override: Map<String, McpExposure>): Map<String, McpExposure> =
        if (override.isEmpty()) base else (base + override)

    private fun parseObject(text: String): JSONObject {
        val trimmed = text.trim()
        return if (trimmed.isEmpty()) JSONObject() else JSONObject(trimmed)
    }

    private fun pretty(value: JSONObject?): String =
        if (value == null || value.length() == 0) "" else value.toString(2)

    private fun mcpNamespace(name: String): String =
        name.trim().replace(Regex("[^A-Za-z0-9_]"), "_").lowercase(Locale.US)

    private fun guestPathFor(hostPath: String, rootfsDir: File): String {
        val normalizedHost = hostPath.replace('\\', '/')
        val rootPrefix = rootfsDir.absolutePath.replace('\\', '/').trimEnd('/')
        if (normalizedHost.startsWith("$rootPrefix/")) {
            return "/" + normalizedHost.removePrefix("$rootPrefix/")
        }
        return if (rootfsDir == defaultRootfs()) ContainerPaths.hostToGuest(hostPath) else normalizedHost
    }
}
