package com.zhizhu.zhicode.compose.data

import com.termux.shared.termux.TermuxConstants
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.compose.model.MemoryFile
import com.zhizhu.zhicode.compose.model.MemoryScope
import com.zhizhu.zhicode.pi.PiPluginStore
import java.io.File

internal object MemoryStore {

    private val CONTEXT_CANDIDATES = listOf(
        "AGENTS.override.md",
        "AGENTS.md",
        "AGENTS.MD",
        "CLAUDE.md",
        "CLAUDE.MD",
    )

    fun defaultAgentDir(): File = PiPluginStore.agentDir(ContainerPaths.rootfsDir())

    fun fileOf(
        projectPath: String,
        scope: MemoryScope,
        agentDir: File = defaultAgentDir(),
    ): File = when (scope) {
        MemoryScope.PROJECT -> File(projectPath, TermuxConstants.MEMORY_FILE_NAME)
        MemoryScope.USER -> File(agentDir, TermuxConstants.MEMORY_FILE_NAME)
    }

    fun legacyFileOf(
        projectPath: String,
        scope: MemoryScope,
        legacyUserDir: File = TermuxConstants.dataDir(),
    ): File = when (scope) {
        MemoryScope.PROJECT -> File(projectPath, TermuxConstants.LEGACY_MEMORY_FILE_NAME)
        MemoryScope.USER -> File(legacyUserDir, TermuxConstants.LEGACY_MEMORY_FILE_NAME)
    }

    fun list(
        projectPath: String,
        agentDir: File = defaultAgentDir(),
        legacyUserDir: File = TermuxConstants.dataDir(),
    ): List<MemoryFile> = MemoryScope.entries.map { scope ->
        val file = fileOf(projectPath, scope, agentDir)
        val legacy = legacyFileOf(projectPath, scope, legacyUserDir)
        val canMigrate = !file.isFile && legacy.isFile && legacy.length() > 0L
        MemoryFile(
            scope = scope,
            path = file.absolutePath,
            exists = file.isFile,
            sizeLabel = if (file.isFile) humanSize(file.length()) else "尚未创建",
            legacyPath = if (canMigrate) legacy.absolutePath else null,
        )
    }

    /** 列出 Pi 会随当前工作目录自动加载的上下文文件（按 Pi 加载顺序）。 */
    fun discoverContextFiles(
        projectPath: String,
        agentDir: File = defaultAgentDir(),
    ): List<String> {
        val out = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        findContextFileInDir(agentDir)?.let { file ->
            val key = file.canonicalFileOrSelf().absolutePath
            if (seen.add(key)) out += file.absolutePath
        }
        val project = File(projectPath.ifBlank { return out })
        val ancestors = mutableListOf<File>()
        var current: File? = project
        while (current != null) {
            findContextFileInDir(current)?.let { file ->
                val key = file.canonicalFileOrSelf().absolutePath
                if (seen.add(key)) ancestors.add(0, file)
            }
            current = current.parentFile
        }
        ancestors.forEach { out += it.absolutePath }
        return out
    }

    fun read(
        projectPath: String,
        scope: MemoryScope,
        agentDir: File = defaultAgentDir(),
    ): Result<String> = runCatching {
        val file = fileOf(projectPath, scope, agentDir)
        if (!file.isFile) return@runCatching ""
        file.readText()
    }

    fun save(
        projectPath: String,
        scope: MemoryScope,
        body: String,
        agentDir: File = defaultAgentDir(),
    ): Result<Unit> = runCatching {
        val file = fileOf(projectPath, scope, agentDir)
        file.parentFile?.let { parent ->
            if (!parent.isDirectory && !parent.mkdirs()) {
                throw IllegalStateException("无法创建目录：${parent.absolutePath}")
            }
        }
        file.writeText(body)
        PiPluginStore.bumpRevision()
        Unit
    }

    /** 从旧版 ZhiCode.md 复制迁移到 AGENTS.md（保留原文件避免数据丢失）。 */
    fun migrateLegacy(
        projectPath: String,
        scope: MemoryScope,
        agentDir: File = defaultAgentDir(),
        legacyUserDir: File = TermuxConstants.dataDir(),
    ): Result<Unit> = runCatching {
        val legacy = legacyFileOf(projectPath, scope, legacyUserDir)
        require(legacy.isFile) { "找不到旧版文件：${legacy.absolutePath}" }
        val target = fileOf(projectPath, scope, agentDir)
        require(!target.exists()) { "目标文件已存在：${target.absolutePath}" }
        val content = legacy.readText()
        target.parentFile?.let { parent ->
            if (!parent.isDirectory && !parent.mkdirs()) {
                throw IllegalStateException("无法创建目录：${parent.absolutePath}")
            }
        }
        target.writeText(content)
        PiPluginStore.bumpRevision()
        Unit
    }

    private fun findContextFileInDir(dir: File): File? {
        if (!dir.isDirectory) return null
        return CONTEXT_CANDIDATES.asSequence()
            .map { File(dir, it) }
            .firstOrNull { it.isFile && it.canRead() }
    }

    private fun File.canonicalFileOrSelf(): File = runCatching { canonicalFile }.getOrDefault(this)

    private fun humanSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
