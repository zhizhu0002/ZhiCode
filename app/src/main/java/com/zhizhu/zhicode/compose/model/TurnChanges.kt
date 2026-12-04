package com.zhizhu.zhicode.compose.model

import com.zhizhu.zhicode.compose.engine.ToolText

private const val TRUNCATED_DIFF_MARKER = "（输出过长，展开查看全文）"
private val MULTI_EDIT_SUFFIX = Regex("""\s*·\s*\d+\s+edits$""")

/** 单轮对话中单个文件的变更汇总。 */
data class TurnFileChange(
    val path: String,
    val additions: Int,
    val deletions: Int,
    val diff: String,
    val toolIds: List<String> = emptyList(),
    val needsFullDiff: Boolean = false,
)

/** 单轮对话结束后的文件改动总览。 */
data class TurnChangesSummary(
    val files: List<TurnFileChange>,
    val totalAdditions: Int,
    val totalDeletions: Int,
) {
    val fileCount: Int get() = files.size
}

internal fun needsFullToolDiff(tool: ToolActivity): Boolean {
    if (tool.id.isEmpty()) return false
    return (tool.diff.isBlank() && (tool.additions > 0 || tool.deletions > 0)) ||
        tool.diff.endsWith(TRUNCATED_DIFF_MARKER)
}

/** 从助手回合的条目列表汇总改动文件数、增删行与分文件 Diff。 */
internal fun summarizeTurnChanges(members: List<ChatItem>): TurnChangesSummary? {
    if (members.isEmpty()) return null
    val byPath = LinkedHashMap<String, MutableFileChange>()

    for (item in members) {
        for (tool in item.allTools()) {
            if (!tool.completed || tool.failed) continue
            val effectiveDiff = tool.diff.ifBlank {
                if (ToolText.isFileDiff(tool.toolName, tool.output)) tool.output else ""
            }
            if (effectiveDiff.isBlank() && tool.additions <= 0 && tool.deletions <= 0) continue

            val needsFull = needsFullToolDiff(tool)
            val sections = splitUnifiedDiffByFile(effectiveDiff)
            if (sections.isNotEmpty()) {
                for (section in sections) {
                    val path = section.path.ifBlank { fallbackPath(tool) }
                    val (adds, dels) = if (sections.size == 1 && (needsFull || (section.additions == 0 && section.deletions == 0))) {
                        maxOf(section.additions, tool.additions) to maxOf(section.deletions, tool.deletions)
                    } else {
                        section.additions to section.deletions
                    }
                    byPath.getOrPut(path) { MutableFileChange(path) }.append(
                        additions = adds,
                        deletions = dels,
                        diff = section.diff,
                        toolId = tool.id,
                        needsFullDiff = needsFull,
                    )
                }
            } else {
                val path = fallbackPath(tool)
                val (adds, dels) = if (tool.additions > 0 || tool.deletions > 0) {
                    tool.additions to tool.deletions
                } else {
                    countDiffLines(effectiveDiff)
                }
                byPath.getOrPut(path) { MutableFileChange(path) }.append(
                    additions = adds,
                    deletions = dels,
                    diff = effectiveDiff,
                    toolId = tool.id,
                    needsFullDiff = needsFull,
                )
            }
        }
    }

    if (byPath.isEmpty()) return null
    val files = byPath.values.map { it.toImmutable() }
    return TurnChangesSummary(
        files = files,
        totalAdditions = files.sumOf { it.additions },
        totalDeletions = files.sumOf { it.deletions },
    )
}

private class MutableFileChange(val path: String) {
    var additions = 0
    var deletions = 0
    val diffs = ArrayList<String>()
    val toolIds = LinkedHashSet<String>()
    var needsFullDiff = false

    fun append(additions: Int, deletions: Int, diff: String, toolId: String, needsFullDiff: Boolean) {
        this.additions += additions.coerceAtLeast(0)
        this.deletions += deletions.coerceAtLeast(0)
        if (diff.isNotBlank()) diffs.add(diff.trimEnd())
        if (toolId.isNotEmpty()) toolIds.add(toolId)
        if (needsFullDiff) this.needsFullDiff = true
    }

    fun toImmutable(): TurnFileChange = TurnFileChange(
        path = path,
        additions = additions,
        deletions = deletions,
        diff = diffs.joinToString("\n"),
        toolIds = toolIds.toList(),
        needsFullDiff = needsFullDiff,
    )
}

private class DiffSection(
    val path: String,
    val diff: String,
    val additions: Int,
    val deletions: Int,
)

/** 将可能包含多文件的 unified diff 拆分为单文件片段。 */
private fun splitUnifiedDiffByFile(diff: String): List<DiffSection> {
    if (diff.isBlank()) return emptyList()
    val lines = diff.removeSuffix("\n").lines()
    val headerStarts = ArrayList<Int>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        if (line.startsWith("diff --git ")) {
            headerStarts.add(i)
            while (i + 1 < lines.size && !lines[i + 1].startsWith("+++ ")) i++
        } else if (line.startsWith("--- ") && i + 1 < lines.size && lines[i + 1].startsWith("+++ ")) {
            headerStarts.add(i)
            i++
        }
        i++
    }
    if (headerStarts.isEmpty()) return emptyList()

    val sections = ArrayList<DiffSection>(headerStarts.size)
    for (idx in headerStarts.indices) {
        val start = headerStarts[idx]
        val end = if (idx + 1 < headerStarts.size) headerStarts[idx + 1] else lines.size
        val chunkLines = lines.subList(start, end)
        val chunkText = chunkLines.joinToString("\n")
        val path = extractPathFromHeaders(chunkLines)
        val (adds, dels) = countDiffLines(chunkText)
        sections.add(DiffSection(path = path, diff = chunkText, additions = adds, deletions = dels))
    }
    return sections
}

private fun extractPathFromHeaders(lines: List<String>): String {
    var oldPath = ""
    var newPath = ""
    for (line in lines) {
        when {
            line.startsWith("--- ") -> oldPath = cleanHeaderPath(line.removePrefix("--- "))
            line.startsWith("+++ ") -> {
                newPath = cleanHeaderPath(line.removePrefix("+++ "))
                break
            }
        }
    }
    return when {
        newPath.isNotEmpty() && newPath != "/dev/null" -> newPath
        oldPath.isNotEmpty() && oldPath != "/dev/null" -> oldPath
        else -> ""
    }
}

private fun cleanHeaderPath(raw: String): String {
    val trimmed = raw.trim().substringBefore('\t')
    return when {
        trimmed == "/dev/null" -> "/dev/null"
        trimmed.startsWith("a/") || trimmed.startsWith("b/") -> trimmed.substring(2)
        else -> trimmed
    }
}

private fun fallbackPath(tool: ToolActivity): String {
    val raw = tool.summary.trim().replace(MULTI_EDIT_SUFFIX, "").trim()
    return raw.ifBlank { tool.displayName.ifBlank { tool.toolName.ifBlank { "未知文件" } } }
}
