package com.zhizhu.zhicode.pi

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.system.Os
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.compose.model.PiPluginEntry
import com.zhizhu.zhicode.compose.model.PiPluginResourceType
import com.zhizhu.zhicode.compose.model.PiPluginResources
import com.zhizhu.zhicode.compose.model.PiPluginScope
import com.zhizhu.zhicode.compose.model.PiPluginSourceKind
import com.zhizhu.zhicode.compose.model.PiPluginsState
import com.zhizhu.zhicode.compose.model.PiStandaloneExtension
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream

/** 管理 Debian 容器内 Pi v1.7.0 插件包（settings.json / trust.json / 本地导入与资源发现）。 */
internal object PiPluginStore {

    private const val MANAGED_PLUGINS_DIR = "zhicode-plugins"
    private const val MAX_SINGLE_FILE_BYTES = 2 * 1024 * 1024
    private const val MAX_ARCHIVE_BYTES = 24 * 1024 * 1024
    private const val MAX_IMPORT_FILES = 1024

    private val HOST_PROVIDED_PACKAGES = setOf(
        "@earendil-works/pi-ai",
        "@earendil-works/pi-agent-core",
        "@earendil-works/pi-coding-agent",
        "@earendil-works/pi-tui",
        "typebox",
    )

    private val NPM_SPEC_REGEX = Regex("^(@?[^@]+(?:/[^@]+)?)(?:@(.+))?$")
    private val EXTENSION_EXTENSIONS = setOf("ts", "js", "mjs")
    private val revisionCounter = AtomicLong(1L)

    data class ImportedPackage(
        val source: String,
        val displayName: String,
        val hostDir: File,
        val needsNpmInstall: Boolean,
    )

    sealed class ParsedSource(val kind: PiPluginSourceKind) {
        data class Npm(val spec: String, val name: String) : ParsedSource(PiPluginSourceKind.NPM)
        data class Git(val host: String, val repoPath: String) : ParsedSource(PiPluginSourceKind.GIT)
        data class Local(val path: String) : ParsedSource(PiPluginSourceKind.LOCAL)
    }

    fun bumpRevision(): Long = revisionCounter.incrementAndGet()

    fun currentRevision(): Long = revisionCounter.get()

    fun agentDir(rootfsDir: File): File = File(rootfsDir, "root/.pi/agent")

    fun userSettingsFile(rootfsDir: File): File = File(agentDir(rootfsDir), "settings.json")

    fun projectSettingsFile(projectDir: File?): File? = projectDir?.let { File(it, ".pi/settings.json") }

    fun trustFile(rootfsDir: File): File = File(agentDir(rootfsDir), "trust.json")

    fun readState(
        projectPath: String,
        runtimeReady: Boolean = isRuntimeReady(),
        gitAvailable: Boolean = isGitInstalled(ContainerPaths.rootfsDir()),
    ): PiPluginsState {
        val rootfs = ContainerPaths.rootfsDir()
        val projectDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        val guestProject = projectPath.trim().takeIf { it.isNotEmpty() }?.let { ContainerPaths.hostToGuest(it) }
        return readState(
            rootfsDir = rootfs,
            projectDir = projectDir,
            guestProjectPath = guestProject,
            runtimeReady = runtimeReady,
            gitAvailable = gitAvailable,
        )
    }

    internal fun readState(
        rootfsDir: File,
        projectDir: File?,
        guestProjectPath: String? = projectDir?.absolutePath,
        runtimeReady: Boolean = true,
        gitAvailable: Boolean = isGitInstalled(rootfsDir),
    ): PiPluginsState {
        val userSettings = userSettingsFile(rootfsDir)
        val projSettings = projectSettingsFile(projectDir)
        val userJson = PiConfigSync.readSettingsJson(userSettings)
        val projJson = projSettings?.let { PiConfigSync.readSettingsJson(it) } ?: JSONObject()

        val entries = mutableListOf<PiPluginEntry>()
        collectConfiguredEntries(userJson, PiPluginScope.USER, rootfsDir, projectDir, entries)
        if (projectDir != null) {
            collectConfiguredEntries(projJson, PiPluginScope.PROJECT, rootfsDir, projectDir, entries)
        }

        val standalone = mutableListOf<PiStandaloneExtension>()
        collectStandaloneExtensions(agentDir(rootfsDir), userJson, PiPluginScope.USER, standalone)
        if (projectDir != null) {
            collectStandaloneExtensions(File(projectDir, ".pi"), projJson, PiPluginScope.PROJECT, standalone)
        }

        val trusted = if (!guestProjectPath.isNullOrBlank()) {
            readProjectTrusted(rootfsDir, guestProjectPath) ?: false
        } else {
            false
        }

        return PiPluginsState(
            plugins = entries,
            standaloneExtensions = standalone,
            userSettingsPath = userSettings.absolutePath,
            projectSettingsPath = projSettings?.absolutePath.orEmpty(),
            projectPath = projectDir?.absolutePath.orEmpty(),
            projectTrusted = trusted,
            runtimeReady = runtimeReady,
            gitAvailable = gitAvailable,
            loading = false,
        )
    }

    fun isRuntimeReady(rootfsDir: File = ContainerPaths.rootfsDir()): Boolean =
        rootfsDir.isDirectory &&
            (File(rootfsDir, "bin/bash").exists() || File(rootfsDir, "usr/bin/bash").exists()) &&
            File(rootfsDir, "usr/local/bin/pi").exists()

    fun isGitInstalled(rootfsDir: File = ContainerPaths.rootfsDir()): Boolean =
        File(rootfsDir, "usr/bin/git").exists() || File(rootfsDir, "usr/local/bin/git").exists()

    fun countsSummary(projectPath: String): Pair<Int, Int> {
        val rootfs = ContainerPaths.rootfsDir()
        val projectDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        return countsSummary(rootfs, projectDir)
    }

    internal fun countsSummary(rootfsDir: File, projectDir: File?): Pair<Int, Int> {
        val state = readState(rootfsDir = rootfsDir, projectDir = projectDir)
        val total = state.plugins.size + state.standaloneExtensions.size
        val enabled = state.plugins.count { it.enabled } + state.standaloneExtensions.count { it.enabled }
        return total to enabled
    }

    fun normalizeInstallSource(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.startsWith("npm:") || trimmed.startsWith("git:") -> trimmed
            trimmed.startsWith("https://") || trimmed.startsWith("http://") ||
                trimmed.startsWith("ssh://") || trimmed.startsWith("git://") ||
                trimmed.startsWith("git@") -> trimmed
            trimmed.startsWith(".") || trimmed.startsWith("/") || trimmed.startsWith("~") -> trimmed
            // 像 `@scope/pkg` 或不带前缀的 npm 包名自动补齐 `npm:`，符合用户直觉。
            else -> "npm:$trimmed"
        }
    }

    fun parseSource(rawSource: String): ParsedSource {
        val source = rawSource.trim()
        if (source.startsWith("npm:")) {
            val spec = source.removePrefix("npm:").trim()
            val match = NPM_SPEC_REGEX.matchEntire(spec)
            val pkgName = match?.groupValues?.getOrNull(1)?.ifBlank { spec } ?: spec
            return ParsedSource.Npm(spec = spec, name = pkgName)
        }
        if (isLocalPathSyntax(source)) {
            return ParsedSource.Local(source)
        }
        parseGitSource(source)?.let { return it }
        return ParsedSource.Local(source)
    }

    private fun isLocalPathSyntax(source: String): Boolean {
        if (source.startsWith("./") || source.startsWith("../") || source == "." || source == ".." ||
            source.startsWith("/") || source.startsWith("~")
        ) {
            return true
        }
        return source.length >= 2 && source[0].isLetter() && source[1] == ':'
    }

    private fun parseGitSource(raw: String): ParsedSource.Git? {
        val cleaned = if (raw.startsWith("git:")) raw.removePrefix("git:").trim() else raw
        val hadGitPrefix = raw.startsWith("git:")

        if (cleaned.startsWith("git@")) {
            val withoutUser = cleaned.removePrefix("git@")
            val colon = withoutUser.indexOf(':')
            if (colon > 0) {
                val host = withoutUser.substring(0, colon)
                val pathAndRef = stripGitRef(withoutUser.substring(colon + 1)).removeSuffix(".git").trim('/')
                if (host.isNotBlank() && pathAndRef.isNotBlank()) {
                    return ParsedSource.Git(host = host, repoPath = pathAndRef)
                }
            }
        }

        val schemeMatch = Regex("^(?:https?|ssh|git)://(?:[^@/]+@)?([^/]+)/(.+)$").matchEntire(cleaned)
        if (schemeMatch != null) {
            val host = schemeMatch.groupValues[1]
            val repoPath = stripGitRef(schemeMatch.groupValues[2]).removeSuffix(".git").trim('/')
            if (host.isNotBlank() && repoPath.isNotBlank()) {
                return ParsedSource.Git(host = host, repoPath = repoPath)
            }
        }

        if (hadGitPrefix || Regex("^[A-Za-z0-9.-]+\\.[A-Za-z]{2,}/[^/]+").containsMatchIn(cleaned)) {
            val slash = cleaned.indexOf('/')
            if (slash > 0) {
                val host = cleaned.substring(0, slash)
                val repoPath = stripGitRef(cleaned.substring(slash + 1)).removeSuffix(".git").trim('/')
                if (host.isNotBlank() && repoPath.isNotBlank()) {
                    return ParsedSource.Git(host = host, repoPath = repoPath)
                }
            }
        }
        return null
    }

    private fun stripGitRef(pathWithOptionalRef: String): String {
        val at = pathWithOptionalRef.lastIndexOf('@')
        if (at > 0 && at > pathWithOptionalRef.lastIndexOf('/')) {
            return pathWithOptionalRef.substring(0, at)
        }
        val hash = pathWithOptionalRef.lastIndexOf('#')
        if (hash > 0) {
            return pathWithOptionalRef.substring(0, hash)
        }
        return pathWithOptionalRef
    }

    private fun collectConfiguredEntries(
        settingsJson: JSONObject,
        scope: PiPluginScope,
        rootfsDir: File,
        projectDir: File?,
        out: MutableList<PiPluginEntry>,
    ) {
        val packages = settingsJson.optJSONArray("packages") ?: return
        val baseHostDir = scopeBaseHostDir(rootfsDir, projectDir, scope) ?: return
        for (i in 0 until packages.length()) {
            val rawItem = packages.opt(i) ?: continue
            val source: String
            val filterObj: JSONObject?
            when (rawItem) {
                is String -> {
                    source = rawItem.trim()
                    filterObj = null
                }
                is JSONObject -> {
                    source = rawItem.optString("source", "").trim()
                    filterObj = rawItem
                }
                else -> continue
            }
            if (source.isEmpty()) continue

            val parsed = parseSource(source)
            val installedFile = resolveInstalledPath(parsed, rootfsDir, baseHostDir)
            val exists = installedFile.exists()
            val resources = if (exists) scanResources(installedFile) else PiPluginResources()
            val meta = if (exists) readPackageManifestMeta(installedFile) else ManifestMeta()

            val disabledTypes = parseDisabledTypes(filterObj)
            val allTypesDisabled = PiPluginResourceType.entries.all { it in disabledTypes }
            val enabled = if (installedFile.isFile && parsed is ParsedSource.Local) {
                !isExtensionExcludedBySettings(settingsJson, installedFile, baseHostDir)
            } else {
                !allTypesDisabled
            }

            val fallbackName = deriveDisplayName(parsed, installedFile)
            val managedRoot = File(baseHostDir, MANAGED_PLUGINS_DIR)
            val isManaged = exists && isUnderDir(installedFile, managedRoot)

            out += PiPluginEntry(
                source = source,
                displayName = meta.name.ifBlank { fallbackName },
                version = meta.version,
                description = meta.description,
                scope = scope,
                sourceKind = parsed.kind,
                installedPath = if (exists) installedFile.absolutePath else "",
                installed = exists,
                enabled = enabled,
                filtered = filterObj != null,
                disabledTypes = disabledTypes,
                resources = resources,
                managedLocalImport = isManaged,
            )
        }
    }

    private fun collectStandaloneExtensions(
        baseConfigDir: File,
        settingsJson: JSONObject,
        scope: PiPluginScope,
        out: MutableList<PiStandaloneExtension>,
    ) {
        val extDir = File(baseConfigDir, "extensions")
        if (!extDir.isDirectory) return
        val children = extDir.listFiles()?.sortedBy { it.name.lowercase(Locale.US) } ?: return
        for (child in children) {
            val entryFile = when {
                child.isFile && child.extension.lowercase(Locale.US) in EXTENSION_EXTENSIONS -> child
                child.isDirectory && (File(child, "index.ts").isFile ||
                    File(child, "index.js").isFile ||
                    File(child, "package.json").isFile) -> child
                else -> null
            } ?: continue
            val rel = "extensions/${child.name}"
            val enabled = !isPathPatternDisabled(settingsJson.optJSONArray("extensions"), rel)
            out += PiStandaloneExtension(
                relativePath = rel,
                hostPath = entryFile.absolutePath,
                displayName = child.name,
                scope = scope,
                enabled = enabled,
            )
        }
    }

    private fun scopeBaseHostDir(rootfsDir: File, projectDir: File?, scope: PiPluginScope): File? = when (scope) {
        PiPluginScope.USER -> agentDir(rootfsDir)
        PiPluginScope.PROJECT -> projectDir?.let { File(it, ".pi") }
    }

    internal fun resolveInstalledPath(
        parsed: ParsedSource,
        rootfsDir: File,
        baseHostDir: File,
    ): File = when (parsed) {
        is ParsedSource.Npm -> File(baseHostDir, "npm/node_modules/${parsed.name}")
        is ParsedSource.Git -> File(baseHostDir, "git/${parsed.host}/${parsed.repoPath}")
        is ParsedSource.Local -> resolveLocalHostPath(parsed.path, rootfsDir, baseHostDir)
    }

    private fun resolveLocalHostPath(raw: String, rootfsDir: File, baseHostDir: File): File {
        val trimmed = raw.trim()
        return when {
            trimmed == "~" -> File(rootfsDir, "root")
            trimmed.startsWith("~/") -> File(rootfsDir, "root/${trimmed.removePrefix("~/")}")
            trimmed.startsWith("/root") || trimmed.startsWith("/etc") ||
                trimmed.startsWith("/usr") || trimmed.startsWith("/var") ||
                trimmed.startsWith("/home") || trimmed.startsWith("/tmp") ->
                File(rootfsDir, trimmed.trimStart('/'))
            trimmed.startsWith("/") -> File(trimmed)
            else -> File(baseHostDir, trimmed).canonicalFileOrSelf()
        }
    }

    private fun parseDisabledTypes(filterObj: JSONObject?): Set<PiPluginResourceType> {
        if (filterObj == null) return emptySet()
        val disabled = linkedSetOf<PiPluginResourceType>()
        for (type in PiPluginResourceType.entries) {
            val arr = filterObj.optJSONArray(type.jsonKey)
            if (arr != null && arr.length() == 0) {
                disabled += type
            }
        }
        return disabled
    }

    private fun isExtensionExcludedBySettings(settingsJson: JSONObject, file: File, baseHostDir: File): Boolean {
        val rel = relativeUnixPath(baseHostDir, file) ?: file.absolutePath
        return isPathPatternDisabled(settingsJson.optJSONArray("extensions"), rel)
    }

    private fun isPathPatternDisabled(array: JSONArray?, relPath: String): Boolean {
        if (array == null) return false
        val normalized = relPath.replace('\\', '/').trimStart('/')
        var disabled = false
        for (i in 0 until array.length()) {
            val item = array.optString(i, "").trim().replace('\\', '/')
            if (item == "-$normalized" || item == "-./$normalized" || item == "!$normalized") {
                disabled = true
            } else if (item == "+$normalized" || item == "+./$normalized" || item == normalized) {
                disabled = false
            }
        }
        return disabled
    }

    private data class ManifestMeta(
        val name: String = "",
        val version: String = "",
        val description: String = "",
        val piObj: JSONObject? = null,
    )

    private fun readPackageManifestMeta(installedFile: File): ManifestMeta {
        val pkgFile = if (installedFile.isDirectory) File(installedFile, "package.json") else return ManifestMeta()
        if (!pkgFile.isFile) return ManifestMeta()
        return runCatching {
            val obj = JSONObject(pkgFile.readText(StandardCharsets.UTF_8))
            ManifestMeta(
                name = obj.optString("name", "").trim(),
                version = obj.optString("version", "").trim(),
                description = obj.optString("description", "").trim(),
                piObj = obj.optJSONObject("pi"),
            )
        }.getOrDefault(ManifestMeta())
    }

    internal fun scanResources(installedFile: File): PiPluginResources {
        if (installedFile.isFile) {
            val ext = installedFile.extension.lowercase(Locale.US)
            return if (ext in EXTENSION_EXTENSIONS) {
                PiPluginResources(extensions = listOf(installedFile.name))
            } else {
                PiPluginResources()
            }
        }
        if (!installedFile.isDirectory) return PiPluginResources()

        val meta = readPackageManifestMeta(installedFile)
        val piObj = meta.piObj
        val hasExplicitManifest = piObj != null &&
            PiPluginResourceType.entries.any { piObj.optJSONArray(it.jsonKey) != null }

        fun scanType(type: PiPluginResourceType): List<String> {
            val manifestArr = piObj?.optJSONArray(type.jsonKey)
            if (manifestArr != null) {
                return resolveManifestPatternList(installedFile, manifestArr, type)
            }
            if (hasExplicitManifest) return emptyList()
            val dir = File(installedFile, type.jsonKey)
            return if (dir.isDirectory) collectConventionFiles(installedFile, dir, type) else emptyList()
        }

        return PiPluginResources(
            extensions = scanType(PiPluginResourceType.EXTENSIONS),
            skills = scanType(PiPluginResourceType.SKILLS),
            prompts = scanType(PiPluginResourceType.PROMPTS),
            themes = scanType(PiPluginResourceType.THEMES),
        )
    }

    private fun resolveManifestPatternList(
        root: File,
        arr: JSONArray,
        type: PiPluginResourceType,
    ): List<String> {
        val out = linkedSetOf<String>()
        for (i in 0 until arr.length()) {
            val raw = arr.optString(i, "").trim()
            if (raw.isEmpty() || raw.startsWith("!") || raw.startsWith("-")) continue
            val clean = raw.removePrefix("+").removePrefix("./")
            if ('*' !in clean && '?' !in clean) {
                val target = File(root, clean).canonicalFileOrSelf()
                if (!isUnderDir(target, root) && target != root.canonicalFileOrSelf()) continue
                if (target.isFile) {
                    relativeUnixPath(root, target)?.let(out::add)
                } else if (target.isDirectory) {
                    out += collectConventionFiles(root, target, type)
                }
            } else {
                val regex = globToRegex(clean)
                walkBounded(root, maxFiles = 200) { f ->
                    val rel = relativeUnixPath(root, f) ?: return@walkBounded
                    if (regex.matches(rel) && matchesResourceFile(f, type)) {
                        out += rel
                    }
                }
            }
        }
        return out.toList()
    }

    private fun collectConventionFiles(root: File, dir: File, type: PiPluginResourceType): List<String> {
        val out = mutableListOf<String>()
        when (type) {
            PiPluginResourceType.EXTENSIONS -> {
                val children = dir.listFiles()?.sortedBy { it.name.lowercase(Locale.US) } ?: return emptyList()
                for (child in children) {
                    if (child.isFile && child.extension.lowercase(Locale.US) in EXTENSION_EXTENSIONS) {
                        relativeUnixPath(root, child)?.let(out::add)
                    } else if (child.isDirectory) {
                        val idx = listOf("index.ts", "index.js", "package.json")
                            .map { File(child, it) }
                            .firstOrNull { it.isFile }
                        if (idx != null) {
                            relativeUnixPath(root, idx)?.let(out::add)
                        }
                    }
                }
            }
            PiPluginResourceType.SKILLS -> {
                walkBounded(dir, maxFiles = 200) { f ->
                    if (f.name.equals("SKILL.md", ignoreCase = true) ||
                        (f.parentFile == dir && f.extension.equals("md", ignoreCase = true))
                    ) {
                        relativeUnixPath(root, f)?.let(out::add)
                    }
                }
            }
            PiPluginResourceType.PROMPTS -> {
                walkBounded(dir, maxFiles = 200) { f ->
                    if (f.extension.equals("md", ignoreCase = true)) {
                        relativeUnixPath(root, f)?.let(out::add)
                    }
                }
            }
            PiPluginResourceType.THEMES -> {
                walkBounded(dir, maxFiles = 200) { f ->
                    if (f.extension.equals("json", ignoreCase = true)) {
                        relativeUnixPath(root, f)?.let(out::add)
                    }
                }
            }
        }
        return out.sorted()
    }

    private fun matchesResourceFile(f: File, type: PiPluginResourceType): Boolean = when (type) {
        PiPluginResourceType.EXTENSIONS -> f.extension.lowercase(Locale.US) in EXTENSION_EXTENSIONS
        PiPluginResourceType.SKILLS -> f.name.equals("SKILL.md", ignoreCase = true) || f.extension.equals("md", ignoreCase = true)
        PiPluginResourceType.PROMPTS -> f.extension.equals("md", ignoreCase = true)
        PiPluginResourceType.THEMES -> f.extension.equals("json", ignoreCase = true)
    }

    private fun walkBounded(dir: File, maxFiles: Int, visitor: (File) -> Unit) {
        var count = 0
        val stack = ArrayDeque<File>()
        stack.addLast(dir)
        while (stack.isNotEmpty() && count < maxFiles) {
            val cur = stack.removeFirst()
            val files = cur.listFiles()?.sortedBy { it.name.lowercase(Locale.US) } ?: continue
            for (child in files) {
                if (count >= maxFiles) break
                if (child.isDirectory) {
                    if (child.name == "node_modules" || child.name == ".git") continue
                    stack.addLast(child)
                } else if (child.isFile) {
                    count++
                    visitor(child)
                }
            }
        }
    }

    private fun deriveDisplayName(parsed: ParsedSource, installedFile: File?): String = when (parsed) {
        is ParsedSource.Npm -> parsed.name
        is ParsedSource.Git -> parsed.repoPath.substringAfterLast('/').ifBlank { parsed.repoPath }
        is ParsedSource.Local -> installedFile?.name?.takeIf { it.isNotBlank() }
            ?: parsed.path.trimEnd('/', '\\').substringAfterLast('/').ifBlank { parsed.path }
    }

    // ------------------------------------------------------------------ 启停 / 过滤 / 删改

    fun setPackageEnabled(
        rootfsDir: File,
        projectDir: File?,
        source: String,
        scope: PiPluginScope,
        enabled: Boolean,
    ): Boolean {
        val settingsFile = when (scope) {
            PiPluginScope.USER -> userSettingsFile(rootfsDir)
            PiPluginScope.PROJECT -> projectSettingsFile(projectDir) ?: return false
        }
        var changed = false
        PiConfigSync.mutateSettingsJson(settingsFile) { root ->
            val packages = root.optJSONArray("packages") ?: return@mutateSettingsJson
            val idx = findPackageIndex(packages, source)
            if (idx < 0) return@mutateSettingsJson
            val entry = packages.opt(idx)
            val rawSource = when (entry) {
                is String -> entry
                is JSONObject -> entry.optString("source", source)
                else -> return@mutateSettingsJson
            }
            if (!enabled) {
                val next = if (entry is JSONObject) JSONObject(entry.toString()) else JSONObject().put("source", rawSource)
                for (t in PiPluginResourceType.entries) {
                    next.put(t.jsonKey, JSONArray())
                }
                packages.put(idx, next)
                changed = true
            } else {
                if (entry is JSONObject) {
                    val next = JSONObject(entry.toString())
                    for (t in PiPluginResourceType.entries) {
                        val arr = next.optJSONArray(t.jsonKey)
                        if (arr != null && arr.length() == 0) next.remove(t.jsonKey)
                    }
                    packages.put(idx, simplifyPackageEntry(next))
                    changed = true
                }
            }
        }
        if (changed) bumpRevision()
        return changed
    }

    fun setPackageResourceTypeEnabled(
        rootfsDir: File,
        projectDir: File?,
        source: String,
        scope: PiPluginScope,
        type: PiPluginResourceType,
        enabled: Boolean,
    ): Boolean {
        val settingsFile = when (scope) {
            PiPluginScope.USER -> userSettingsFile(rootfsDir)
            PiPluginScope.PROJECT -> projectSettingsFile(projectDir) ?: return false
        }
        var changed = false
        PiConfigSync.mutateSettingsJson(settingsFile) { root ->
            val packages = root.optJSONArray("packages") ?: return@mutateSettingsJson
            val idx = findPackageIndex(packages, source)
            if (idx < 0) return@mutateSettingsJson
            val entry = packages.opt(idx)
            val obj = when (entry) {
                is String -> JSONObject().put("source", entry)
                is JSONObject -> JSONObject(entry.toString())
                else -> return@mutateSettingsJson
            }
            if (!enabled) {
                obj.put(type.jsonKey, JSONArray())
                packages.put(idx, obj)
                changed = true
            } else {
                if (obj.has(type.jsonKey)) {
                    obj.remove(type.jsonKey)
                    packages.put(idx, simplifyPackageEntry(obj))
                    changed = true
                }
            }
        }
        if (changed) bumpRevision()
        return changed
    }

    fun addLocalPackageToSettings(
        rootfsDir: File,
        projectDir: File?,
        source: String,
        scope: PiPluginScope,
    ) {
        val settingsFile = when (scope) {
            PiPluginScope.USER -> userSettingsFile(rootfsDir)
            PiPluginScope.PROJECT -> projectSettingsFile(projectDir)
                ?: throw IllegalStateException("未选择项目目录，无法添加到项目级插件")
        }
        PiConfigSync.mutateSettingsJson(settingsFile) { root ->
            val packages = root.optJSONArray("packages") ?: JSONArray().also { root.put("packages", it) }
            val idx = findPackageIndex(packages, source)
            if (idx >= 0) return@mutateSettingsJson
            packages.put(source)
        }
        bumpRevision()
    }

    fun removePackageFromSettings(
        rootfsDir: File,
        projectDir: File?,
        source: String,
        scope: PiPluginScope,
    ): Boolean {
        val settingsFile = when (scope) {
            PiPluginScope.USER -> userSettingsFile(rootfsDir)
            PiPluginScope.PROJECT -> projectSettingsFile(projectDir) ?: return false
        }
        val baseHostDir = scopeBaseHostDir(rootfsDir, projectDir, scope)
        val parsed = parseSource(source)
        val resolvedHost = baseHostDir?.let { resolveInstalledPath(parsed, rootfsDir, it) }

        var removed = false
        PiConfigSync.mutateSettingsJson(settingsFile) { root ->
            val packages = root.optJSONArray("packages") ?: return@mutateSettingsJson
            val next = JSONArray()
            for (i in 0 until packages.length()) {
                val item = packages.opt(i) ?: continue
                val itemSource = when (item) {
                    is String -> item.trim()
                    is JSONObject -> item.optString("source", "").trim()
                    else -> ""
                }
                if (itemSource == source.trim()) {
                    removed = true
                } else {
                    next.put(item)
                }
            }
            if (removed) {
                if (next.length() == 0) root.remove("packages") else root.put("packages", next)
            }
        }

        if (baseHostDir != null && resolvedHost != null) {
            val managedRoot = File(baseHostDir, MANAGED_PLUGINS_DIR)
            if (isUnderDir(resolvedHost, managedRoot)) {
                deleteRecursive(resolvedHost)
            }
        }
        if (removed) bumpRevision()
        return removed
    }

    fun setStandaloneExtensionEnabled(
        rootfsDir: File,
        projectDir: File?,
        relativePath: String,
        scope: PiPluginScope,
        enabled: Boolean,
    ): Boolean {
        val settingsFile = when (scope) {
            PiPluginScope.USER -> userSettingsFile(rootfsDir)
            PiPluginScope.PROJECT -> projectSettingsFile(projectDir) ?: return false
        }
        val normalized = relativePath.replace('\\', '/').trimStart('/')
        PiConfigSync.mutateSettingsJson(settingsFile) { root ->
            val current = root.optJSONArray("extensions") ?: JSONArray()
            val next = JSONArray()
            for (i in 0 until current.length()) {
                val item = current.optString(i, "").trim().replace('\\', '/')
                if (item == "-$normalized" || item == "-./$normalized" || item == "+$normalized" || item == "+./$normalized") {
                    continue
                }
                if (item.isNotEmpty()) next.put(item)
            }
            if (!enabled) {
                next.put("-$normalized")
            }
            if (next.length() == 0) root.remove("extensions") else root.put("extensions", next)
        }
        bumpRevision()
        return true
    }

    fun deleteStandaloneExtension(
        rootfsDir: File,
        projectDir: File?,
        relativePath: String,
        scope: PiPluginScope,
    ): Boolean {
        val baseHostDir = scopeBaseHostDir(rootfsDir, projectDir, scope) ?: return false
        val target = File(baseHostDir, relativePath).canonicalFileOrSelf()
        val extRoot = File(baseHostDir, "extensions")
        if (!isUnderDir(target, extRoot)) return false
        val deleted = deleteRecursive(target)
        setStandaloneExtensionEnabled(rootfsDir, projectDir, relativePath, scope, true)
        bumpRevision()
        return deleted
    }

    private fun simplifyPackageEntry(obj: JSONObject): Any {
        val keys = obj.keys().asSequence().toList()
        return if (keys.size == 1 && keys.first() == "source") {
            obj.getString("source")
        } else {
            obj
        }
    }

    private fun findPackageIndex(packages: JSONArray, source: String): Int {
        val target = source.trim()
        for (i in 0 until packages.length()) {
            val raw = packages.opt(i) ?: continue
            val s = when (raw) {
                is String -> raw.trim()
                is JSONObject -> raw.optString("source", "").trim()
                else -> ""
            }
            if (s == target) return i
        }
        return -1
    }

    // ------------------------------------------------------------------ Project Trust（匹配 trust-manager.ts）

    fun readProjectTrusted(rootfsDir: File, guestProjectPath: String): Boolean? {
        val file = trustFile(rootfsDir)
        if (!file.isFile) return null
        val json = runCatching { JSONObject(file.readText(StandardCharsets.UTF_8)) }.getOrNull() ?: return null
        var current = normalizeGuestPath(guestProjectPath)
        while (true) {
            if (json.has(current)) {
                val value = json.opt(current)
                if (value is Boolean) return value
            }
            if (current == "/") break
            val slash = current.lastIndexOf('/')
            val parent = if (slash <= 0) "/" else current.substring(0, slash)
            if (parent == current) break
            current = parent
        }
        return null
    }

    fun setProjectTrusted(rootfsDir: File, guestProjectPath: String, trusted: Boolean) {
        val key = normalizeGuestPath(guestProjectPath)
        val file = trustFile(rootfsDir)
        val existing = runCatching {
            if (file.isFile) JSONObject(file.readText(StandardCharsets.UTF_8)) else JSONObject()
        }.getOrElse { JSONObject() }
        existing.put(key, trusted)
        val sortedKeys = existing.keys().asSequence().sorted().toList()
        val sorted = JSONObject()
        for (k in sortedKeys) {
            val v = existing.opt(k)
            if (v is Boolean) sorted.put(k, v)
        }
        PiConfigSync.writeTextAtomicLocked(file, sorted.toString(2) + "\n")
        bumpRevision()
    }

    private fun normalizeGuestPath(raw: String): String =
        raw.trim().replace('\\', '/').trimEnd('/').ifEmpty { "/" }

    // ------------------------------------------------------------------ 进程重启指纹

    fun pluginStateFingerprint(rootfsDir: File, projectPath: String?): String {
        val projectDir = projectPath?.trim()?.takeIf { it.isNotEmpty() }?.let { File(it) }
        val guestProject = projectPath?.trim()?.takeIf { it.isNotEmpty() }?.let { ContainerPaths.hostToGuest(it) }
        return pluginStateFingerprint(rootfsDir, projectDir, guestProject)
    }

    internal fun pluginStateFingerprint(
        rootfsDir: File,
        projectDir: File?,
        guestProjectPath: String? = projectDir?.absolutePath,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun feed(text: String) {
            digest.update(text.toByteArray(StandardCharsets.UTF_8))
            digest.update(0)
        }

        feed("rev=${revisionCounter.get()}")
        feedSettingsPluginKeys(userSettingsFile(rootfsDir), ::feed)
        projectSettingsFile(projectDir)?.let { feedSettingsPluginKeys(it, ::feed) }
        guestProjectPath?.let { feed("trust=${readProjectTrusted(rootfsDir, it)}") }

        listOfNotNull(
            agentDir(rootfsDir),
            projectDir?.let { File(it, ".pi") },
        ).forEach { base ->
            for (sub in listOf("npm", "git", MANAGED_PLUGINS_DIR, "extensions", "skills")) {
                val dir = File(base, sub)
                feed("$sub:${dir.exists()}:${dir.lastModified()}:${dir.list()?.size ?: 0}")
            }
            val mcpFile = File(base, "mcp.json")
            feed("mcp:${mcpFile.exists()}:${mcpFile.lastModified()}:${mcpFile.length()}")
        }
        listOfNotNull(
            agentDir(rootfsDir),
            File(rootfsDir, "root"),
            projectDir,
        ).forEach { dir ->
            val agentSkills = File(dir, ".agents/skills")
            feed("agentsSkills:${agentSkills.exists()}:${agentSkills.lastModified()}:${agentSkills.list()?.size ?: 0}")
            for (ctxName in listOf("AGENTS.override.md", "AGENTS.md", "AGENTS.MD", "CLAUDE.md", "CLAUDE.MD")) {
                val ctx = File(dir, ctxName)
                if (ctx.isFile) feed("ctx:${ctx.name}:${ctx.lastModified()}:${ctx.length()}")
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.take(24)
    }

    private fun feedSettingsPluginKeys(file: File, feed: (String) -> Unit) {
        if (!file.isFile) {
            feed("${file.absolutePath}=absent")
            return
        }
        val json = PiConfigSync.readSettingsJson(file)
        for (key in listOf("packages", "extensions", "skills", "prompts", "themes")) {
            feed("${file.name}:$key=${json.opt(key)?.toString().orEmpty()}")
        }
    }

    // ------------------------------------------------------------------ 本地 SAF 导入

    fun importFromDocumentUri(
        context: Context,
        uri: Uri,
        scope: PiPluginScope,
        projectPath: String,
    ): ImportedPackage {
        val rootfs = ContainerPaths.rootfsDir()
        val projectDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        val resolver = context.contentResolver
        val fileName = queryDisplayName(context, uri) ?: uri.lastPathSegment?.substringAfterLast('/') ?: "plugin"
        val bytes = resolver.openInputStream(uri)?.use { readBounded(it, MAX_ARCHIVE_BYTES) }
            ?: throw IllegalStateException("无法读取所选文件")

        return if (looksLikeZip(bytes)) {
            importPackageZip(rootfs, projectDir, scope, fileName, bytes)
        } else {
            importSingleExtensionFile(rootfs, projectDir, scope, fileName, bytes)
        }
    }

    fun importFromTreeUri(
        context: Context,
        treeUri: Uri,
        scope: PiPluginScope,
        projectPath: String,
    ): ImportedPackage {
        val rootfs = ContainerPaths.rootfsDir()
        val projectDir = projectPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        val rawName = queryDisplayName(context, rootDocUri) ?: "plugin"
        val baseHostDir = scopeBaseHostDir(rootfs, projectDir, scope)
            ?: throw IllegalStateException("请先选择项目目录")
        val targetDir = allocateManagedDir(baseHostDir, rawName)
        var fileCount = 0
        var totalBytes = 0L

        try {
            copyDocumentTree(context, treeUri, rootDocId, targetDir) { bytesLen ->
                fileCount++
                totalBytes += bytesLen
                if (fileCount > MAX_IMPORT_FILES) {
                    throw IllegalStateException("目录文件数量超过上限（$MAX_IMPORT_FILES）")
                }
                if (totalBytes > MAX_ARCHIVE_BYTES) {
                    throw IllegalStateException("目录总大小超过上限（${MAX_ARCHIVE_BYTES / (1024 * 1024)} MB）")
                }
            }
            validateImportedPackageDir(targetDir)
            chmodTree(targetDir)
            val relativeSource = "./$MANAGED_PLUGINS_DIR/${targetDir.name}"
            addLocalPackageToSettings(rootfs, projectDir, relativeSource, scope)
            val meta = readPackageManifestMeta(targetDir)
            return ImportedPackage(
                source = relativeSource,
                displayName = meta.name.ifBlank { targetDir.name },
                hostDir = targetDir,
                needsNpmInstall = hasUninstalledDependencies(targetDir),
            )
        } catch (t: Throwable) {
            deleteRecursive(targetDir)
            throw t
        }
    }

    internal fun importSingleExtensionFile(
        rootfsDir: File,
        projectDir: File?,
        scope: PiPluginScope,
        fileName: String,
        bytes: ByteArray,
    ): ImportedPackage {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        require(ext in EXTENSION_EXTENSIONS) { "仅支持导入 .zip 插件包或 .ts / .js / .mjs 扩展文件" }
        require(bytes.isNotEmpty() && bytes.size <= MAX_SINGLE_FILE_BYTES) {
            "扩展文件大小需在 1B – ${MAX_SINGLE_FILE_BYTES / 1024} KB 之间"
        }
        require(!bytes.take(4096).any { it == 0.toByte() }) { "扩展文件不是有效文本源码" }

        val baseHostDir = scopeBaseHostDir(rootfsDir, projectDir, scope)
            ?: throw IllegalStateException("请先选择项目目录")
        val baseName = fileName.substringBeforeLast('.')
        val targetDir = allocateManagedDir(baseHostDir, baseName)
        val safeFileName = sanitizeFileName(fileName)
        try {
            val extFile = File(targetDir, "extensions/$safeFileName")
            extFile.parentFile?.mkdirs()
            extFile.writeBytes(bytes)
            val manifest = JSONObject()
                .put("name", targetDir.name)
                .put("private", true)
                .put("pi", JSONObject().put("extensions", JSONArray().put("./extensions/$safeFileName")))
            File(targetDir, "package.json").writeText(manifest.toString(2) + "\n", StandardCharsets.UTF_8)
            chmodTree(targetDir)

            val relativeSource = "./$MANAGED_PLUGINS_DIR/${targetDir.name}"
            addLocalPackageToSettings(rootfsDir, projectDir, relativeSource, scope)
            return ImportedPackage(
                source = relativeSource,
                displayName = targetDir.name,
                hostDir = targetDir,
                needsNpmInstall = false,
            )
        } catch (t: Throwable) {
            deleteRecursive(targetDir)
            throw t
        }
    }

    internal fun importPackageZip(
        rootfsDir: File,
        projectDir: File?,
        scope: PiPluginScope,
        archiveName: String,
        bytes: ByteArray,
    ): ImportedPackage {
        require(looksLikeZip(bytes)) { "所选文件不是有效的 .zip 压缩包" }
        val entries = linkedMapOf<String, ByteArray>()
        var totalSize = 0L

        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                try {
                    if (entry.isDirectory) continue
                    val clean = normalizeZipEntryPath(entry.name) ?: continue
                    if (clean.startsWith(".git/") || clean.contains("/.git/")) continue
                    if (entries.size >= MAX_IMPORT_FILES) {
                        throw IllegalStateException("压缩包内文件超过上限（$MAX_IMPORT_FILES 个）")
                    }
                    val remaining = (MAX_ARCHIVE_BYTES - totalSize).toInt().coerceAtLeast(1)
                    val content = readBounded(zip, remaining)
                    totalSize += content.size
                    entries[clean] = content
                } finally {
                    zip.closeEntry()
                }
            }
        }
        require(entries.isNotEmpty()) { "压缩包内没有可用文件" }

        val stripped = stripCommonWrapperDir(entries)
        val baseHostDir = scopeBaseHostDir(rootfsDir, projectDir, scope)
            ?: throw IllegalStateException("请先选择项目目录")
        val targetDir = allocateManagedDir(baseHostDir, archiveName.removeSuffix(".zip"))

        try {
            val targetCanonical = targetDir.canonicalFile
            for ((relPath, content) in stripped) {
                val outFile = File(targetDir, relPath)
                if (!outFile.canonicalFile.path.startsWith(targetCanonical.path + File.separator)) {
                    throw IllegalStateException("压缩包包含非法路径：$relPath")
                }
                outFile.parentFile?.mkdirs()
                outFile.writeBytes(content)
            }
            validateImportedPackageDir(targetDir)
            chmodTree(targetDir)
            val relativeSource = "./$MANAGED_PLUGINS_DIR/${targetDir.name}"
            addLocalPackageToSettings(rootfsDir, projectDir, relativeSource, scope)
            val meta = readPackageManifestMeta(targetDir)
            return ImportedPackage(
                source = relativeSource,
                displayName = meta.name.ifBlank { targetDir.name },
                hostDir = targetDir,
                needsNpmInstall = hasUninstalledDependencies(targetDir),
            )
        } catch (t: Throwable) {
            deleteRecursive(targetDir)
            throw t
        }
    }

    internal fun hasUninstalledDependencies(pkgDir: File): Boolean {
        val pkgFile = File(pkgDir, "package.json")
        if (!pkgFile.isFile) return false
        return runCatching {
            val obj = JSONObject(pkgFile.readText(StandardCharsets.UTF_8))
            val deps = obj.optJSONObject("dependencies") ?: return@runCatching false
            val nmDir = File(pkgDir, "node_modules")
            val keys = deps.keys()
            while (keys.hasNext()) {
                val name = keys.next()
                if (name in HOST_PROVIDED_PACKAGES) continue
                if (!File(nmDir, name).exists()) return@runCatching true
            }
            false
        }.getOrDefault(false)
    }

    private fun validateImportedPackageDir(dir: File) {
        val resources = scanResources(dir)
        val hasPackageJson = File(dir, "package.json").isFile
        if (hasPackageJson || resources.totalCount > 0) return

        // 允许顶层直接放 `.ts`/`.js`/`.mjs` 的简单插件目录，统一识别或报明确提示。
        val topScripts = dir.listFiles()?.filter {
            it.isFile && it.extension.lowercase(Locale.US) in EXTENSION_EXTENSIONS
        }.orEmpty()
        require(topScripts.isNotEmpty()) {
            "目录中未检测到 package.json 或 Pi 插件资源（extensions / skills / prompts / themes）"
        }
        val arr = JSONArray()
        topScripts.forEach { arr.put("./${it.name}") }
        val manifest = JSONObject()
            .put("name", dir.name)
            .put("private", true)
            .put("pi", JSONObject().put("extensions", arr))
        File(dir, "package.json").writeText(manifest.toString(2) + "\n", StandardCharsets.UTF_8)
    }

    private fun copyDocumentTree(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        destDir: File,
        onFileCopied: (Long) -> Unit,
    ) {
        destDir.mkdirs()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val children = mutableListOf<Triple<String, String, String>>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
                val rawName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                if (docId.isNotEmpty() && rawName.isNotEmpty()) {
                    children += Triple(docId, rawName, mime)
                }
            }
        } ?: throw IllegalStateException("无法列举所选目录")

        for ((docId, rawName, mime) in children) {
            val name = sanitizeFileName(rawName)
            if (name == ".git") continue
            val target = File(destDir, name)
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                copyDocumentTree(context, treeUri, docId, target, onFileCopied)
            } else {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val len = context.contentResolver.openInputStream(docUri)?.use { input ->
                    val data = readBounded(input, MAX_ARCHIVE_BYTES)
                    target.writeBytes(data)
                    data.size.toLong()
                } ?: throw IllegalStateException("无法读取文件：$rawName")
                onFileCopied(len)
            }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun allocateManagedDir(baseHostDir: File, rawName: String): File {
        val managedRoot = File(baseHostDir, MANAGED_PLUGINS_DIR).apply { mkdirs() }
        val slug = sanitizeSlug(rawName)
        var candidate = File(managedRoot, slug)
        var index = 2
        while (candidate.exists()) {
            candidate = File(managedRoot, "$slug-$index")
            index++
        }
        candidate.mkdirs()
        return candidate
    }

    private fun sanitizeSlug(raw: String): String =
        raw.trim()
            .replace(Regex("[^A-Za-z0-9._-]+"), "-")
            .trim('-', '.')
            .ifBlank { "pi-plugin" }
            .take(48)

    private fun sanitizeFileName(raw: String): String {
        val clean = raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        require(clean.isNotEmpty() && clean != "." && clean != "..") { "非法文件名：$raw" }
        return clean
    }

    private fun looksLikeZip(bytes: ByteArray): Boolean =
        bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    private fun readBounded(input: java.io.InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > limit) throw IllegalStateException("文件体积超过限制（${limit / 1024} KB）")
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun normalizeZipEntryPath(raw: String): String? {
        val unix = raw.replace('\\', '/').trimStart('/')
        if (unix.isEmpty()) return null
        val segments = unix.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            throw IllegalStateException("压缩包包含非法路径：$raw")
        }
        return segments.joinToString("/")
    }

    private fun stripCommonWrapperDir(entries: Map<String, ByteArray>): Map<String, ByteArray> {
        val topDirs = entries.keys.map { it.substringBefore('/') }.distinct()
        val allHaveSlash = entries.keys.all { '/' in it }
        if (!allHaveSlash || topDirs.size != 1) return entries
        val prefix = "${topDirs.first()}/"
        val unwrapped = entries.mapKeys { (k, _) -> k.removePrefix(prefix) }
        val looksLikePackage = unwrapped.keys.any {
            it == "package.json" ||
                it.startsWith("extensions/") ||
                it.startsWith("skills/") ||
                it.startsWith("prompts/") ||
                it.startsWith("themes/") ||
                it.substringAfterLast('.', "").lowercase(Locale.US) in EXTENSION_EXTENSIONS
        }
        return if (looksLikePackage) unwrapped else entries
    }

    private fun chmodTree(dir: File) {
        runCatching { Os.chmod(dir.absolutePath, 0b111101101) }
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                chmodTree(child)
            } else {
                runCatching { Os.chmod(child.absolutePath, 0b110100100) }
            }
        }
    }

    private fun deleteRecursive(target: File): Boolean {
        if (!target.exists()) return false
        target.listFiles()?.forEach { deleteRecursive(it) }
        return target.delete()
    }

    private fun isUnderDir(file: File, root: File): Boolean = runCatching {
        val rootPath = root.canonicalFile.path
        val filePath = file.canonicalFile.path
        filePath.startsWith(rootPath + File.separator)
    }.getOrDefault(false)

    private fun File.canonicalFileOrSelf(): File = runCatching { canonicalFile }.getOrElse { absoluteFile }

    private fun relativeUnixPath(root: File, file: File): String? = runCatching {
        val rootPath = root.canonicalFile.path.trimEnd(File.separatorChar) + File.separator
        val filePath = file.canonicalFile.path
        if (filePath.startsWith(rootPath)) {
            filePath.removePrefix(rootPath).replace('\\', '/')
        } else {
            null
        }
    }.getOrNull()

    private fun globToRegex(glob: String): Regex {
        val sb = StringBuilder("^")
        var i = 0
        while (i < glob.length) {
            val c = glob[i]
            when {
                c == '*' && i + 1 < glob.length && glob[i + 1] == '*' -> {
                    sb.append(".*")
                    i += 2
                    if (i < glob.length && glob[i] == '/') i++
                }
                c == '*' -> {
                    sb.append("[^/]*")
                    i++
                }
                c == '?' -> {
                    sb.append("[^/]")
                    i++
                }
                c in ".+()|^$\\[]{}" -> {
                    sb.append('\\').append(c)
                    i++
                }
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        sb.append('$')
        return Regex(sb.toString())
    }
}
