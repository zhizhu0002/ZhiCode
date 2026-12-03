package com.zhizhu.zhicode.compose.model

internal enum class DiffLineKind { CONTEXT, ADD, DEL, HUNK, META, ELLIPSIS }

internal data class ParsedDiffLine(
    val lineNumber: String,
    val marker: Char,
    val code: String,
    val kind: DiffLineKind,
)

private val unifiedHunk = Regex("""^@@\s+-(\d+)(?:,(\d+))?\s+\+(\d+)(?:,(\d+))?\s+@@(?=\s|$)""")
private val piNumberedPrefix = Regex("""^([+ -]) *(\d{1,10}) """)

internal fun looksLikeToolDiff(text: String): Boolean {
    var previousWasOldFile = false
    for (line in text.lineSequence()) {
        if (line.startsWith("@@") && unifiedHunk.find(line) != null) return true
        if (previousWasOldFile && line.startsWith("+++ ")) return true
        if ((line.startsWith('+') || line.startsWith('-')) && piNumberedPrefix.find(line) != null) return true
        previousWasOldFile = line.startsWith("--- ")
    }
    return false
}

internal fun countDiffLines(diff: String): Pair<Int, Int> {
    var additions = 0
    var deletions = 0
    for (row in parseDiffLines(diff)) {
        when (row.kind) {
            DiffLineKind.ADD -> additions++
            DiffLineKind.DEL -> deletions++
            else -> Unit
        }
    }
    return additions to deletions
}

internal fun parseDiffLines(diff: String): List<ParsedDiffLine> {
    if (diff.isEmpty()) return emptyList()
    var unified = false
    var oldLine = 0
    var newLine = 0
    var oldRemaining = 0
    var newRemaining = 0
    return buildList {
        for (line in diff.removeSuffix("\n").lineSequence()) {
            if (line.startsWith("@@")) {
                val range = unifiedHunk.find(line)?.groupValues
                unified = true
                oldLine = range?.get(1)?.toIntOrNull() ?: 0
                oldRemaining = range?.let { it[2].ifEmpty { "1" }.toIntOrNull() } ?: 0
                newLine = range?.get(3)?.toIntOrNull() ?: 0
                newRemaining = range?.let { it[4].ifEmpty { "1" }.toIntOrNull() } ?: 0
                add(ParsedDiffLine("", ' ', line, DiffLineKind.HUNK))
                continue
            }
            if (line.startsWith("\\ No newline")) {
                add(ParsedDiffLine("", ' ', line, DiffLineKind.META))
                continue
            }
            val marker = line.firstOrNull()
            val inHunk = when (marker) {
                '-' -> oldRemaining > 0
                '+' -> newRemaining > 0
                ' ' -> oldRemaining > 0 && newRemaining > 0
                else -> false
            }
            if (inHunk) {
                add(diffBodyLine(line, oldLine, newLine))
                if (marker != '+') {
                    oldLine++
                    oldRemaining--
                }
                if (marker != '-') {
                    newLine++
                    newRemaining--
                }
                continue
            }
            if (line.isEmpty() || isFileMetadata(line)) {
                oldRemaining = 0
                newRemaining = 0
                if (line.isNotEmpty()) {
                    unified = true
                    add(ParsedDiffLine("", ' ', line, DiffLineKind.META))
                }
                continue
            }
            val numbered = if (unified) null else piNumberedPrefix.find(line)
            add(
                when {
                    numbered != null -> {
                        val (_, sign, number) = numbered.groupValues
                        val marker = sign.single()
                        ParsedDiffLine(number, marker, line.substring(numbered.range.last + 1), diffKind(marker))
                    }
                    !unified && line.trim() == "..." -> ParsedDiffLine("", ' ', "", DiffLineKind.ELLIPSIS)
                    else -> diffBodyLine(line, 0, 0)
                },
            )
        }
    }
}

private fun isFileMetadata(line: String): Boolean =
    line.startsWith("diff ") || line.startsWith("index ") ||
        line.startsWith("new file ") || line.startsWith("deleted file ") ||
        line.startsWith("--- ") || line.startsWith("+++ ")

private fun diffBodyLine(line: String, oldLine: Int, newLine: Int): ParsedDiffLine {
    val marker = line.firstOrNull()
    if (marker != '+' && marker != '-' && marker != ' ') {
        return ParsedDiffLine("", ' ', line, DiffLineKind.CONTEXT)
    }
    val number = if (marker == '-') oldLine else newLine
    return ParsedDiffLine(if (number > 0) number.toString() else "", marker, line.substring(1), diffKind(marker))
}

private fun diffKind(marker: Char): DiffLineKind = when (marker) {
    '+' -> DiffLineKind.ADD
    '-' -> DiffLineKind.DEL
    else -> DiffLineKind.CONTEXT
}
