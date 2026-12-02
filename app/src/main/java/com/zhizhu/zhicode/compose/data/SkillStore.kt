package com.zhizhu.zhicode.compose.data

import com.termux.shared.termux.TermuxConstants
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.compose.model.LegacySkillEntry
import com.zhizhu.zhicode.compose.model.SkillCreateDraft
import com.zhizhu.zhicode.compose.model.SkillEntry
import com.zhizhu.zhicode.compose.model.SkillFile
import com.zhizhu.zhicode.compose.model.SkillFileNode
import com.zhizhu.zhicode.compose.model.SkillOrigin
import com.zhizhu.zhicode.compose.model.SkillScope
import com.zhizhu.zhicode.pi.PiConfigSync
import com.zhizhu.zhicode.pi.PiPluginStore
import org.json.JSONArray
import java.io.File

internal object SkillStore {

    /** 附加文件名的字符规则（含 SKILL.md、reference.md 等）。 */
    private val FILE_NAME_PATTERN = Regex("[A-Za-z0-9._-]{1,64}")

    private const val FILE_NAME = "SKILL.md"
    private const val SKILLS_DIR = "skills"
    private const val PI_PROJECT_DIR = ".pi"
    private const val AGENTS_DIR = ".agents"

    private const val TREE_MAX_DEPTH = 4
    private const val TREE_MAX_FILES = 400
    private const val MAX_DESCRIPTION_LENGTH = 1024

    data class SkillSnapshot(
        val skills: List<SkillEntry>,
        val projectTrusted: Boolean,
        val projectHasPiSkills: Boolean,
        val legacySkills: List<LegacySkillEntry>,
    )

    private data class SkillMeta(
        val name: String?,
        val description: String?,
        val disableModelInvocation: Boolean,
    )

    private data class DiscoveryRoot(
        val skillsDir: File,
        val baseDir: File,
        val scope: SkillScope,
        val origin: SkillOrigin,
    )

    fun isValidName(name: String): Boolean = SkillCreateDraft.isValidAgentSkillName(name)

    fun isValidFileName(name: String): Boolean =
        FILE_NAME_PATTERN.matches(name) && name != "." && name != ".."

    fun defaultRootfs(): File = ContainerPaths.rootfsDir()

    private fun defaultHomeDir(rootfsDir: File): File = File(rootfsDir, "root")

    /** 解析技能目录里的一个文件，并确认它没有跑出技能目录。 */
    private fun fileInSkillDir(dir: File, fileName: String): File {
        require(isValidFileName(fileName)) { "文件名只能包含字母、数字、. _ -（1–64 个字符）" }
        val target = File(dir, fileName)
        val root = dir.canonicalPath + File.separator
        require(target.canonicalPath.startsWith(root)) { "文件名不合法：$fileName" }
        return target
    }

    /** 解析技能目录里的一个相对路径（允许 `sub/doc.md` 这种子目录）。 */
    private fun fileInSkillDirByPath(dir: File, relativePath: String): File {
        require(relativePath.isNotBlank()) { "文件名不能为空" }
        var target = dir
        relativePath.split('/').forEach { segment ->
            require(segment.isNotEmpty()) { "路径不合法：$relativePath" }
            target = fileInSkillDir(target, segment)
        }
        return target
    }

    /** 新建/导入技能时的写入根目录（对齐 Pi 原生路径）。 */
    fun root(
        projectPath: String,
        scope: SkillScope,
        rootfsDir: File = defaultRootfs(),
    ): File = when (scope) {
        SkillScope.PROJECT -> File(File(projectPath, PI_PROJECT_DIR), SKILLS_DIR)
        SkillScope.USER -> File(PiPluginStore.agentDir(rootfsDir), SKILLS_DIR)
    }

    fun directoryOf(
        projectPath: String,
        scope: SkillScope,
        name: String,
        rootfsDir: File = defaultRootfs(),
    ): File = File(root(projectPath, scope, rootfsDir), name)

    fun fileOf(
        projectPath: String,
        scope: SkillScope,
        name: String,
        rootfsDir: File = defaultRootfs(),
    ): File = File(directoryOf(projectPath, scope, name, rootfsDir), FILE_NAME)

    fun readSnapshot(
        projectPath: String,
        rootfsDir: File = defaultRootfs(),
        legacyUserDir: File = TermuxConstants.dataDir(),
    ): SkillSnapshot {
        val trimmedProject = projectPath.trim()
        val projectDir = trimmedProject.takeIf { it.isNotEmpty() }?.let { File(it) }
        val homeDir = defaultHomeDir(rootfsDir)
        val agentDir = PiPluginStore.agentDir(rootfsDir)
        val userAgentsSkillsDir = File(File(homeDir, AGENTS_DIR), SKILLS_DIR)

        val userSettings = PiConfigSync.readSettingsJson(PiPluginStore.userSettingsFile(rootfsDir))
        val projectSettings = PiPluginStore.projectSettingsFile(projectDir)
            ?.let { PiConfigSync.readSettingsJson(it) }

        val projectTrusted = if (projectDir != null) {
            PiPluginStore.readProjectTrusted(rootfsDir, guestPathFor(trimmedProject, rootfsDir)) ?: false
        } else {
            true
        }

        val roots = buildList {
            if (projectDir != null) {
                add(
                    DiscoveryRoot(
                        skillsDir = File(File(projectDir, PI_PROJECT_DIR), SKILLS_DIR),
                        baseDir = File(projectDir, PI_PROJECT_DIR),
                        scope = SkillScope.PROJECT,
                        origin = SkillOrigin.PI,
                    ),
                )
                for (agentsSkillsDir in ancestorAgentsSkillDirs(projectDir, userAgentsSkillsDir)) {
                    add(
                        DiscoveryRoot(
                            skillsDir = agentsSkillsDir,
                            baseDir = agentsSkillsDir.parentFile ?: projectDir,
                            scope = SkillScope.PROJECT,
                            origin = SkillOrigin.AGENTS,
                        ),
                    )
                }
            }
            add(
                DiscoveryRoot(
                    skillsDir = File(agentDir, SKILLS_DIR),
                    baseDir = agentDir,
                    scope = SkillScope.USER,
                    origin = SkillOrigin.PI,
                ),
            )
            add(
                DiscoveryRoot(
                    skillsDir = userAgentsSkillsDir,
                    baseDir = File(homeDir, AGENTS_DIR),
                    scope = SkillScope.USER,
                    origin = SkillOrigin.AGENTS,
                ),
            )
        }

        val out = mutableListOf<SkillEntry>()
        val seen = mutableSetOf<String>()
        for (discovery in roots) {
            val children = discovery.skillsDir.listFiles() ?: continue
            val settingsPatterns = when (discovery.scope) {
                SkillScope.USER -> userSettings.optJSONArray("skills")
                SkillScope.PROJECT -> projectSettings?.optJSONArray("skills")
            }
            children.filter { it.isDirectory && !it.name.startsWith(".") }
                .sortedBy { it.name.lowercase() }
                .forEach { dir ->
                    if (!seen.add(dir.canonicalPathOrSelf())) return@forEach
                    val file = fileInSkillDir(dir, FILE_NAME)
                    if (!file.isFile) return@forEach
                    val meta = parseSkillMeta(file)
                    val declaredName = meta.name?.takeIf { it.isNotBlank() } ?: dir.name
                    val warning = validationWarning(declaredName, meta.description)
                    val enabled = isSkillEnabled(
                        skillFile = file,
                        skillDir = dir,
                        baseDir = discovery.baseDir,
                        patterns = settingsPatterns,
                        rootfsDir = rootfsDir,
                    )
                    out += SkillEntry(
                        name = dir.name,
                        scope = discovery.scope,
                        origin = discovery.origin,
                        path = file.absolutePath,
                        dirPath = dir.absolutePath,
                        summary = meta.description?.takeIf { it.isNotBlank() } ?: "未写 description（Pi 将跳过加载）",
                        sizeLabel = humanSize(file.length()),
                        enabled = enabled,
                        disableModelInvocation = meta.disableModelInvocation,
                        warning = warning,
                    )
                }
        }

        val projectHasPiSkills = projectDir != null && out.any { it.scope == SkillScope.PROJECT }
        val legacy = listLegacy(trimmedProject, out, legacyUserDir)
        return SkillSnapshot(
            skills = out,
            projectTrusted = projectTrusted,
            projectHasPiSkills = projectHasPiSkills,
            legacySkills = legacy,
        )
    }

    fun list(
        projectPath: String,
        rootfsDir: File = defaultRootfs(),
        legacyUserDir: File = TermuxConstants.dataDir(),
    ): List<SkillEntry> = readSnapshot(projectPath, rootfsDir, legacyUserDir).skills

    /** 列出旧版 `.zhicode/skills` 里存在、尚未出现在 Pi 路径的技能。 */
    internal fun listLegacy(
        projectPath: String,
        existing: List<SkillEntry>,
        legacyUserDir: File = TermuxConstants.dataDir(),
    ): List<LegacySkillEntry> {
        val existingByScopeAndName = existing.map { it.scope to it.name.lowercase() }.toSet()
        val out = mutableListOf<LegacySkillEntry>()
        val candidates = buildList {
            if (projectPath.isNotBlank()) {
                add(SkillScope.PROJECT to File(TermuxConstants.dataDirIn(File(projectPath)), SKILLS_DIR))
            }
            add(SkillScope.USER to File(legacyUserDir, SKILLS_DIR))
        }
        for ((scope, dir) in candidates) {
            val children = dir.listFiles() ?: continue
            children.filter { it.isDirectory && File(it, FILE_NAME).isFile }
                .sortedBy { it.name.lowercase() }
                .forEach { skillDir ->
                    if ((scope to skillDir.name.lowercase()) !in existingByScopeAndName) {
                        out += LegacySkillEntry(scope = scope, name = skillDir.name, dirPath = skillDir.absolutePath)
                    }
                }
        }
        return out
    }

    /** 将旧版 `.zhicode/skills` 中的技能目录复制迁移到对应 `.pi/skills` 或 `/root/.pi/agent/skills`。 */
    fun migrateLegacy(
        projectPath: String,
        rootfsDir: File = defaultRootfs(),
        legacyUserDir: File = TermuxConstants.dataDir(),
    ): Result<Int> = runCatching {
        val snapshot = readSnapshot(projectPath, rootfsDir, legacyUserDir)
        var migrated = 0
        for (legacy in snapshot.legacySkills) {
            val src = File(legacy.dirPath)
            if (!src.isDirectory) continue
            val dest = directoryOf(projectPath, legacy.scope, legacy.name, rootfsDir)
            if (dest.exists()) continue
            dest.parentFile?.mkdirs()
            if (src.copyRecursively(dest, overwrite = false)) {
                migrated++
            }
        }
        if (migrated > 0) PiPluginStore.bumpRevision()
        migrated
    }

    /** 通过 Pi `settings.json` 的 `skills` 过滤数组启停一条技能。 */
    fun setSkillEnabled(
        projectPath: String,
        entry: SkillEntry,
        enabled: Boolean,
        rootfsDir: File = defaultRootfs(),
    ): Result<Unit> = runCatching {
        val projectDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        val settingsFile = when (entry.scope) {
            SkillScope.USER -> PiPluginStore.userSettingsFile(rootfsDir)
            SkillScope.PROJECT -> PiPluginStore.projectSettingsFile(projectDir)
                ?: throw IllegalStateException("未选择项目目录")
        }
        val baseDir = when (entry.scope) {
            SkillScope.USER -> if (entry.origin == SkillOrigin.AGENTS) {
                File(defaultHomeDir(rootfsDir), AGENTS_DIR)
            } else {
                PiPluginStore.agentDir(rootfsDir)
            }
            SkillScope.PROJECT -> projectDir?.let { File(it, PI_PROJECT_DIR) }
                ?: throw IllegalStateException("未选择项目目录")
        }
        val dirFile = File(entry.dirPath)
        val exactToken = guestPathFor(dirFile.absolutePath, rootfsDir)
        val relToken = relativeUnixPath(baseDir, dirFile)
        val relFileToken = relToken?.let { "$it/$FILE_NAME" }
        val matchTokens = listOfNotNull(exactToken, "$exactToken/$FILE_NAME", relToken, relFileToken)
            .map { it.replace('\\', '/').trimStart('/') }
            .toSet()

        PiConfigSync.mutateSettingsJson(settingsFile) { root ->
            val current = root.optJSONArray("skills") ?: JSONArray()
            val next = JSONArray()
            for (i in 0 until current.length()) {
                val raw = current.optString(i, "").trim().replace('\\', '/')
                if (raw.isEmpty()) continue
                val stripped = raw.removePrefix("+").removePrefix("-").removePrefix("!").removePrefix("./").trimStart('/')
                if (stripped in matchTokens) continue
                next.put(raw)
            }
            if (!enabled) {
                // 使用精确目录路径（若为默认 .pi/user 则可用相对路径 `skills/<name>`，与 settings.json 解耦且跨路径稳定）
                val pattern = if (entry.origin == SkillOrigin.PI && relToken != null) {
                    "-$relToken"
                } else {
                    "-$exactToken"
                }
                next.put(pattern)
            }
            if (next.length() == 0) root.remove("skills") else root.put("skills", next)
        }
        PiPluginStore.bumpRevision()
        Unit
    }

    private fun parseSkillMeta(file: File): SkillMeta = runCatching {
        val head = file.bufferedReader().use { reader ->
            val lines = mutableListOf<String>()
            while (lines.size < 60) {
                val line = reader.readLine() ?: break
                lines += line
            }
            lines.joinToString("\n")
        }
        val block = frontMatterBlock(head)
        SkillMeta(
            name = block?.let { bareValue(frontMatterValue(it, "name").orEmpty()) },
            description = block?.let { bareValue(frontMatterValue(it, "description").orEmpty()) },
            disableModelInvocation = block?.let {
                bareValue(frontMatterValue(it, "disable-model-invocation").orEmpty()).equals("true", ignoreCase = true)
            } ?: false,
        )
    }.getOrDefault(SkillMeta(name = null, description = null, disableModelInvocation = false))

    private fun validationWarning(name: String, description: String?): String? {
        if (description.isNullOrBlank()) return "缺少 description，Pi 不会加载此技能"
        if (description.length > MAX_DESCRIPTION_LENGTH) return "description 超过 $MAX_DESCRIPTION_LENGTH 字符"
        if (!isValidName(name)) return "名称「$name」不符合 Agent Skills 规范（仅支持小写 a-z、数字、单连字符 -）"
        return null
    }

    private fun isSkillEnabled(
        skillFile: File,
        skillDir: File,
        baseDir: File,
        patterns: JSONArray?,
        rootfsDir: File,
    ): Boolean {
        if (patterns == null || patterns.length() == 0) return true
        val relFile = relativeUnixPath(baseDir, skillFile)
        val relDir = relativeUnixPath(baseDir, skillDir)
        val guestFile = guestPathFor(skillFile.absolutePath, rootfsDir)
        val guestDir = guestPathFor(skillDir.absolutePath, rootfsDir)
        val exactTargets = listOfNotNull(
            relFile,
            relDir,
            guestFile,
            guestDir,
            skillFile.absolutePath.replace('\\', '/'),
            skillDir.absolutePath.replace('\\', '/'),
        ).toSet()

        var enabled = true
        for (i in 0 until patterns.length()) {
            val raw = patterns.optString(i, "").trim().replace('\\', '/')
            if (raw.isEmpty()) continue
            val clean = raw.dropWhile { it == '+' || it == '-' || it == '!' }.removePrefix("./")
            when {
                raw.startsWith("!") -> if (globMatch(clean, relFile, relDir, guestFile, guestDir)) enabled = false
                raw.startsWith("+") -> if (clean in exactTargets) enabled = true
                raw.startsWith("-") -> if (clean in exactTargets) enabled = false
            }
        }
        return enabled
    }

    private fun globMatch(pattern: String, vararg candidates: String?): Boolean {
        val regex = Regex(
            "^" + pattern.split("**").joinToString(".*") { part ->
                part.split('*').joinToString("[^/]*") { Regex.escape(it) }
            } + "$",
        )
        return candidates.any { it != null && regex.matches(it) }
    }

    private fun ancestorAgentsSkillDirs(projectDir: File, userAgentsSkillsDir: File): List<File> {
        val userCanonical = userAgentsSkillsDir.canonicalPathOrSelf()
        val gitRoot = findGitRepoRoot(projectDir)?.canonicalPathOrSelf()
        val dirs = mutableListOf<File>()
        var current: File? = projectDir
        while (current != null) {
            val candidate = File(File(current, AGENTS_DIR), SKILLS_DIR)
            if (candidate.canonicalPathOrSelf() != userCanonical && candidate.isDirectory) {
                dirs += candidate
            }
            if (gitRoot != null && current.canonicalPathOrSelf() == gitRoot) break
            current = current.parentFile
        }
        return dirs
    }

    private fun findGitRepoRoot(startDir: File): File? {
        var cur: File? = startDir
        while (cur != null) {
            if (File(cur, ".git").exists()) return cur
            cur = cur.parentFile
        }
        return null
    }

    private fun guestPathFor(hostPath: String, rootfsDir: File): String {
        val normalizedHost = hostPath.replace('\\', '/')
        val rootPrefix = rootfsDir.absolutePath.replace('\\', '/').trimEnd('/')
        if (normalizedHost.startsWith("$rootPrefix/")) {
            return "/" + normalizedHost.removePrefix("$rootPrefix/")
        }
        if (rootfsDir == defaultRootfs()) {
            return ContainerPaths.hostToGuest(hostPath)
        }
        return normalizedHost
    }

    private fun relativeUnixPath(baseDir: File, target: File): String? {
        val base = baseDir.canonicalPathOrSelf().trimEnd('/', '\\') + "/"
        val path = target.canonicalPathOrSelf()
        return if (path.startsWith(base)) path.removePrefix(base) else null
    }

    private fun File.canonicalPathOrSelf(): String =
        runCatching { canonicalPath }.getOrDefault(absolutePath).replace('\\', '/')

    /** 从 YAML 前置元数据里取一个字段。 */
    private fun frontMatterValue(text: String, key: String): String? {
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("$key:")) return trimmed.removePrefix("$key:").trim()
        }
        return null
    }

    private fun frontMatterBlock(content: String): String? {
        val lines = content.lineSequence().toList()
        val start = lines.indexOfFirst { it.trim() == "---" }
        if (start < 0) return null
        val rest = lines.drop(start + 1)
        val end = rest.indexOfFirst { it.trim() == "---" }
        if (end < 0) return null
        return rest.take(end).joinToString("\n")
    }

    private fun bareValue(raw: String): String {
        val text = raw.trim()
        if (text.length >= 2) {
            val first = text.first()
            if ((first == '"' || first == '\'') && text.last() == first) {
                return text.substring(1, text.length - 1).trim()
            }
        }
        return text
    }

    fun nameFromContent(content: String): String? =
        frontMatterBlock(content)?.let { bareValue(frontMatterValue(it, "name").orEmpty()) }
            ?.takeIf { it.isNotBlank() }

    fun descriptionFromContent(content: String): String? =
        frontMatterBlock(content)?.let { bareValue(frontMatterValue(it, "description").orEmpty()) }
            ?.takeIf { it.isNotBlank() }

    fun listTree(dirPath: String): List<SkillFileNode> {
        val dir = File(dirPath)
        if (!dir.isDirectory) return emptyList()
        return buildNodes(dir, prefix = "", depth = 0, seen = intArrayOf(0))
    }

    fun listTree(projectPath: String, scope: SkillScope, skillName: String): List<SkillFileNode> =
        listTree(directoryOf(projectPath, scope, skillName).absolutePath)

    private fun buildNodes(dir: File, prefix: String, depth: Int, seen: IntArray): List<SkillFileNode> {
        val children = dir.listFiles().orEmpty()
        val dirs = mutableListOf<SkillFileNode>()
        val files = mutableListOf<SkillFile>()
        children.forEach { child ->
            if (seen[0] >= TREE_MAX_FILES) return@forEach
            val relative = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
            when {
                child.isDirectory && depth < TREE_MAX_DEPTH -> {
                    seen[0]++
                    dirs += SkillFileNode.DirNode(
                        name = child.name,
                        relativePath = relative,
                        children = buildNodes(child, relative, depth + 1, seen),
                    )
                }

                child.isFile -> {
                    seen[0]++
                    files += SkillFile(
                        name = child.name,
                        relativePath = relative,
                        sizeLabel = humanSize(child.length()),
                        primary = relative == FILE_NAME,
                    )
                }
            }
        }
        val sortedFiles = files.sortedWith(compareBy({ !it.primary }, { it.name.lowercase() }))
        return dirs + sortedFiles.map { SkillFileNode.FileNode(it) }
    }

    fun nameConflict(skillName: String, content: String): String? {
        val declared = nameFromContent(content)
            ?: return "SKILL.md 的 frontmatter 里必须有一行 name: $skillName"
        if (declared != skillName) {
            return "name 必须是「$skillName」，现在写的是「$declared」；要改名请新建技能"
        }
        val desc = descriptionFromContent(content)
        if (desc.isNullOrBlank()) {
            return "SKILL.md 必须填写 description，否则 Pi 不会加载此技能"
        }
        if (desc.length > MAX_DESCRIPTION_LENGTH) {
            return "description 超过 $MAX_DESCRIPTION_LENGTH 字符上限"
        }
        return null
    }

    fun listFiles(projectPath: String, scope: SkillScope, skillName: String): List<SkillFile> =
        flatten(listTree(projectPath, scope, skillName))

    fun flatten(nodes: List<SkillFileNode>): List<SkillFile> = nodes.flatMap { node ->
        when (node) {
            is SkillFileNode.FileNode -> listOf(node.file)
            is SkillFileNode.DirNode -> flatten(node.children)
        }
    }

    fun readFile(dirPath: String, relativePath: String): Result<String> = runCatching {
        val file = fileInSkillDirByPath(File(dirPath), relativePath)
        if (!file.isFile) throw IllegalArgumentException("找不到文件：$relativePath")
        file.readText()
    }

    fun readFile(projectPath: String, scope: SkillScope, skillName: String, relativePath: String): Result<String> =
        readFile(directoryOf(projectPath, scope, skillName).absolutePath, relativePath)

    fun writeFile(dirPath: String, skillName: String, relativePath: String, body: String): Result<Unit> = runCatching {
        val dir = File(dirPath)
        if (!dir.isDirectory && !dir.mkdirs()) throw IllegalStateException("无法创建目录：${dir.absolutePath}")
        if (relativePath == FILE_NAME) {
            nameConflict(skillName, body)?.let { throw IllegalArgumentException(it) }
        }
        val target = fileInSkillDirByPath(dir, relativePath)
        target.parentFile?.let { if (!it.isDirectory && !it.mkdirs()) throw IllegalStateException("无法创建目录：${it.absolutePath}") }
        target.writeText(body)
        PiPluginStore.bumpRevision()
        Unit
    }

    fun writeFile(
        projectPath: String,
        scope: SkillScope,
        skillName: String,
        relativePath: String,
        body: String,
    ): Result<Unit> = writeFile(directoryOf(projectPath, scope, skillName).absolutePath, skillName, relativePath, body)

    fun deleteFile(dirPath: String, relativePath: String): Result<Unit> = runCatching {
        require(relativePath != FILE_NAME) { "SKILL.md 是技能本体，不能单独删除；要删请删整个技能" }
        val target = fileInSkillDirByPath(File(dirPath), relativePath)
        if (!target.isFile) throw IllegalArgumentException("找不到文件：$relativePath")
        if (!target.delete()) throw IllegalStateException("无法删除：$relativePath")
        PiPluginStore.bumpRevision()
        Unit
    }

    fun deleteFile(projectPath: String, scope: SkillScope, skillName: String, relativePath: String): Result<Unit> =
        deleteFile(directoryOf(projectPath, scope, skillName).absolutePath, relativePath)

    fun fileExists(dirPath: String, relativePath: String): Boolean =
        runCatching { fileInSkillDirByPath(File(dirPath), relativePath).isFile }.getOrDefault(false)

    fun fileExists(projectPath: String, scope: SkillScope, skillName: String, relativePath: String): Boolean =
        fileExists(directoryOf(projectPath, scope, skillName).absolutePath, relativePath)

    fun read(dirPath: String): Result<String> = readFile(dirPath, FILE_NAME)

    fun read(projectPath: String, scope: SkillScope, name: String): Result<String> =
        readFile(projectPath, scope, name, FILE_NAME)

    fun create(
        projectPath: String,
        scope: SkillScope,
        name: String,
        content: String? = null,
        rootfsDir: File = defaultRootfs(),
    ): Result<Boolean> = runCatching {
        require(isValidName(name)) { "名称只能包含小写字母 a-z、数字和单个连字符 -（1–64 个字符）" }
        if (content != null) nameConflict(name, content)?.let { throw IllegalArgumentException(it) }
        val dir = directoryOf(projectPath, scope, name, rootfsDir)
        if (!dir.exists() && !dir.mkdirs()) throw IllegalStateException("无法创建目录：${dir.absolutePath}")
        if (!dir.isDirectory) throw IllegalStateException("同名路径已存在且不是目录：${dir.absolutePath}")
        val file = fileInSkillDir(dir, FILE_NAME)
        if (file.exists()) return@runCatching false
        file.writeText(content ?: template(name))
        if (scope == SkillScope.PROJECT && projectPath.isNotBlank()) {
            PiPluginStore.setProjectTrusted(rootfsDir, guestPathFor(projectPath, rootfsDir), true)
        }
        PiPluginStore.bumpRevision()
        true
    }

    fun delete(dirPath: String): Result<Unit> = runCatching {
        val dir = File(dirPath)
        if (!dir.isDirectory) throw IllegalArgumentException("找不到技能目录：${dir.absolutePath}")
        if (!dir.deleteRecursively()) throw IllegalStateException("无法删除：${dir.absolutePath}")
        PiPluginStore.bumpRevision()
        Unit
    }

    fun delete(projectPath: String, scope: SkillScope, name: String): Result<Unit> =
        delete(directoryOf(projectPath, scope, name).absolutePath)

    private fun template(name: String): String = """
        |---
        |name: $name
        |description: 请一句话说明这个技能的功能及适用场景
        |---
        |
        |# $name
        |
        |在这里编写给 ZhiCode 的技能说明。
        |
    """.trimMargin()

    val starterTemplate: String = """
        |---
        |name: my-skill
        |description: 一句话说明这个技能做什么、什么时候适用
        |---
        |
        |# my-skill
        |
        |写给 ZhiCode 的说明：适用条件、执行步骤与相对路径资源约定。
        |
    """.trimMargin()

    private fun humanSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
