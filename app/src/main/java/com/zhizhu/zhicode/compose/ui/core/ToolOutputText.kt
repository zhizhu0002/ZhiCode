package com.zhizhu.zhicode.compose.ui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import java.util.LinkedHashMap
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zhizhu.zhicode.compose.theme.ZhiColors

/** 工具输出的有界、懒渲染文本视图。 */

/** 默认预览最多显示多少行；原文仍保留在 ToolActivity 中。 */
internal const val MaxRenderedLines = 300

/** 单个工具预览最多读取的字符数，防止一行超长文本撑爆测量。 */
private const val MaxRenderedChars = 48_000

/** 每个懒列表 item 的行数；只会组合视口附近的几个 chunk。 */
private const val LinesPerChunk = 24

/** 同一份完成态输出在多个工具行/多次回收中复用行索引；流式输出不进入此缓存。 */
private const val MaxCachedIndexChars = 128 * 1024
private const val MaxCachedIndexes = 12

/** 内层输出窗口的高度上限，避免展开工具卡独占整个对话流。 */
private val OutputWindowMaxHeight = 360.dp

@Composable
fun DiffLines(diff: String) {
    if (diff.isEmpty()) return
    var showAll by remember(diff) { mutableStateOf(false) }
    val parsed = remember(diff) { parseDiffLines(diff) }
    val visibleCount = if (showAll) parsed.size else minOf(parsed.size, MaxRenderedLines)
    val hidden = parsed.size - visibleCount
    val gutterWidth = remember(parsed) {
        val maxDigits = parsed.maxOfOrNull {
            if (it.kind == DiffLineKind.ELLIPSIS) 0 else it.lineNumber.length
        } ?: 2
        (maxOf(2, maxDigits) * 7 + 12).dp
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = OutputWindowMaxHeight),
        userScrollEnabled = visibleCount > LinesPerChunk,
    ) {
        val chunkCount = (visibleCount + LinesPerChunk - 1) / LinesPerChunk
        items(
            count = chunkCount,
            key = { chunk -> "diff-chunk-$chunk" },
        ) { chunk ->
            val first = chunk * LinesPerChunk
            val last = minOf(first + LinesPerChunk, visibleCount)
            Column(modifier = Modifier.fillMaxWidth()) {
                for (i in first until last) {
                    DiffRowView(row = parsed[i], gutterWidth = gutterWidth)
                }
            }
        }
    }

    if (hidden > 0) {
        MoreLinesRow(hidden = hidden, onClick = { showAll = true })
    }
}

@Composable
fun OutputLines(text: String) {
    OutputWindow(text = text)
}

@Composable
private fun OutputWindow(text: String) {
    if (text.isEmpty()) return

    var showAll by remember(text) { mutableStateOf(false) }
    val index = remember(text) { ToolTextIndexCache.getOrBuild(text) }
    val window = remember(index, showAll) { index.window(showAll) }
    val tokens = LocalSkinTokens.current

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = OutputWindowMaxHeight),
        userScrollEnabled = window.lineCount > LinesPerChunk,
    ) {
        val chunkCount = (window.lineCount + LinesPerChunk - 1) / LinesPerChunk
        items(
            count = chunkCount,
            key = { chunk -> "output-chunk-$chunk" },
        ) { chunk ->
            val firstLine = chunk * LinesPerChunk
            val lastLine = minOf(firstLine + LinesPerChunk, window.lineCount)
            Column(modifier = Modifier.fillMaxWidth()) {
                for (lineIndex in firstLine until lastLine) {
                    val line = index.line(
                        lineIndex = lineIndex,
                        clippedLine = window.clippedLine,
                        clippedEnd = window.clippedEnd,
                    )
                    LineText(text = line, color = tokens.onSurface)
                }
            }
        }
    }

    if (window.hiddenLines > 0) {
        MoreLinesRow(hidden = window.hiddenLines, onClick = { showAll = true })
    }
}

internal enum class DiffLineKind { CONTEXT, ADD, DEL, HUNK, META, ELLIPSIS }

internal data class ParsedDiffLine(
    val lineNumber: String,
    val marker: Char,
    val code: String,
    val kind: DiffLineKind,
)

private val UNIFIED_HUNK_REGEX = Regex("""^@@\s*-(\d+)(?:,\d+)?\s+\+(\d+)(?:,\d+)?\s*@@""")

internal fun parseDiffLines(diff: String): List<ParsedDiffLine> {
    if (diff.isEmpty()) return emptyList()
    var inUnifiedDiff = false
    var oldLine = -1
    var newLine = -1
    return buildList {
        for (raw in diff.lineSequence()) {
            val line = raw.trimEnd('\r')
            when {
                line.startsWith("diff ") || line.startsWith("index ") ||
                    line.startsWith("new file") || line.startsWith("deleted file") ||
                    line.startsWith("--- ") || line.startsWith("+++ ") -> {
                    inUnifiedDiff = true
                    add(ParsedDiffLine("", ' ', line, DiffLineKind.META))
                }
                line.startsWith("@@") -> {
                    inUnifiedDiff = true
                    val m = UNIFIED_HUNK_REGEX.find(line)
                    if (m != null) {
                        oldLine = m.groupValues[1].toIntOrNull() ?: -1
                        newLine = m.groupValues[2].toIntOrNull() ?: -1
                    }
                    add(ParsedDiffLine("", ' ', line, DiffLineKind.HUNK))
                }
                line.startsWith("\\ No newline") -> {
                    add(ParsedDiffLine("", ' ', line, DiffLineKind.META))
                }
                !inUnifiedDiff && line.trim() == "..." -> {
                    add(ParsedDiffLine("···", ' ', "", DiffLineKind.ELLIPSIS))
                }
                !inUnifiedDiff -> {
                    val piParsed = tryParsePiNumberedDiffLine(line)
                    if (piParsed != null) {
                        add(piParsed)
                    } else {
                        add(parseUnifiedBodyLine(line, oldLine, newLine).also {
                            if (it.kind == DiffLineKind.ADD && newLine > 0) newLine++
                            else if (it.kind == DiffLineKind.DEL && oldLine > 0) oldLine++
                            else if (it.kind == DiffLineKind.CONTEXT) {
                                if (oldLine > 0) oldLine++
                                if (newLine > 0) newLine++
                            }
                        })
                    }
                }
                else -> {
                    val parsed = parseUnifiedBodyLine(line, oldLine, newLine)
                    when (parsed.kind) {
                        DiffLineKind.ADD -> if (newLine > 0) newLine++
                        DiffLineKind.DEL -> if (oldLine > 0) oldLine++
                        DiffLineKind.CONTEXT -> {
                            if (oldLine > 0) oldLine++
                            if (newLine > 0) newLine++
                        }
                        else -> Unit
                    }
                    add(parsed)
                }
            }
        }
    }
}

private fun tryParsePiNumberedDiffLine(line: String): ParsedDiffLine? {
    if (line.isEmpty()) return null
    val sign = line[0]
    if (sign != '+' && sign != '-' && sign != ' ') return null
    var i = 1
    while (i < line.length && line[i] == ' ') i++
    val digitStart = i
    while (i < line.length && line[i].isDigit()) i++
    if (i == digitStart) return null
    if (i < line.length && line[i] != ' ') return null
    val num = line.substring(digitStart, i)
    val code = if (i < line.length) line.substring(i + 1) else ""
    val kind = when (sign) {
        '+' -> DiffLineKind.ADD
        '-' -> DiffLineKind.DEL
        else -> DiffLineKind.CONTEXT
    }
    return ParsedDiffLine(lineNumber = num, marker = sign, code = code, kind = kind)
}

private fun parseUnifiedBodyLine(line: String, oldLine: Int, newLine: Int): ParsedDiffLine = when {
    line.startsWith("+") -> ParsedDiffLine(
        lineNumber = if (newLine > 0) newLine.toString() else "",
        marker = '+',
        code = line.substring(1),
        kind = DiffLineKind.ADD,
    )
    line.startsWith("-") -> ParsedDiffLine(
        lineNumber = if (oldLine > 0) oldLine.toString() else "",
        marker = '-',
        code = line.substring(1),
        kind = DiffLineKind.DEL,
    )
    line.startsWith(" ") -> ParsedDiffLine(
        lineNumber = if (newLine > 0) newLine.toString() else "",
        marker = ' ',
        code = line.substring(1),
        kind = DiffLineKind.CONTEXT,
    )
    else -> ParsedDiffLine(
        lineNumber = "",
        marker = ' ',
        code = line,
        kind = DiffLineKind.CONTEXT,
    )
}

@Composable
private fun DiffRowView(row: ParsedDiffLine, gutterWidth: Dp) {
    val tokens = LocalSkinTokens.current
    if (row.kind == DiffLineKind.META || row.kind == DiffLineKind.HUNK) {
        val color = if (row.kind == DiffLineKind.HUNK) tokens.primary else tokens.onSurfaceVariant
        val bg = if (row.kind == DiffLineKind.HUNK) tokens.primary.copy(alpha = 0.08f) else Color.Transparent
        BasicText(
            text = row.code.ifEmpty { " " },
            style = TextStyle(
                color = color,
                fontSize = tokens.labelSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (row.kind == DiffLineKind.HUNK) FontWeight.Medium else FontWeight.Normal,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .background(bg)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        return
    }
    if (row.kind == DiffLineKind.ELLIPSIS) {
        BasicText(
            text = "  ···",
            style = TextStyle(
                color = tokens.onSurfaceVariant.copy(alpha = 0.65f),
                fontSize = tokens.labelSize,
                fontFamily = FontFamily.Monospace,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 1.dp),
        )
        return
    }

    val (foreground, background, markerColor) = when (row.kind) {
        DiffLineKind.ADD -> Triple(ZhiColors.green(), ZhiColors.greenContainer(), ZhiColors.green())
        DiffLineKind.DEL -> Triple(ZhiColors.red(), ZhiColors.redContainer(), ZhiColors.red())
        else -> Triple(tokens.onSurface, Color.Transparent, tokens.onSurfaceVariant.copy(alpha = 0.4f))
    }
    val lineNumColor = when (row.kind) {
        DiffLineKind.ADD -> ZhiColors.green().copy(alpha = 0.75f)
        DiffLineKind.DEL -> ZhiColors.red().copy(alpha = 0.75f)
        else -> tokens.onSurfaceVariant.copy(alpha = 0.55f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .padding(vertical = 0.5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (row.lineNumber.isNotEmpty()) {
            BasicText(
                text = row.lineNumber,
                style = TextStyle(
                    color = lineNumColor,
                    fontSize = tokens.labelSize,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                ),
                modifier = Modifier
                    .width(gutterWidth)
                    .padding(end = 6.dp),
            )
        } else {
            Box(modifier = Modifier.width(8.dp))
        }
        BasicText(
            text = row.marker.toString(),
            style = TextStyle(
                color = markerColor,
                fontSize = tokens.labelSize,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier.width(12.dp),
        )
        BasicText(
            text = row.code.ifEmpty { " " },
            style = TextStyle(
                color = foreground,
                fontSize = tokens.labelSize,
                fontFamily = FontFamily.Monospace,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
    }
}

/**
 * 等宽文本的基元。
 *
 * 用 `BasicText` 而不是任一主题的 `Text`：这里是 core，不能依赖任何皮肤；
 * 而且行内颜色/字号全部显式给出，`BasicText` 正好只做排版不做主题注入。
 */
@Composable
private fun LineText(text: String, color: Color, modifier: Modifier = Modifier) {
    val tokens = LocalSkinTokens.current
    BasicText(
        text = text.ifEmpty { " " },
        style = TextStyle(
            color = color,
            fontSize = tokens.labelSize,
            fontFamily = FontFamily.Monospace,
        ),
        modifier = modifier,
    )
}

@Composable
private fun MoreLinesRow(hidden: Int, onClick: () -> Unit) {
    val tokens = LocalSkinTokens.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(top = 4.dp, bottom = 2.dp),
    ) {
        LineText(text = "还有 $hidden 行 · 点按显示全部", color = tokens.onSurfaceVariant)
    }
}

/** 原文的轻量行索引。 */
private object ToolTextIndexCache {
    private val entries = LinkedHashMap<String, TextLayoutIndex>(MaxCachedIndexes, 0.75f, true)
    private var sourceChars = 0

    fun getOrBuild(source: String): TextLayoutIndex {
        if (source.length > MaxCachedIndexChars) return TextLayoutIndex(source)
        synchronized(this) {
            entries[source]?.let { return it }
        }
        val index = TextLayoutIndex(source)
        synchronized(this) {
            entries[source]?.let { return it }
            entries[source] = index
            sourceChars += source.length
            trim()
        }
        return index
    }

    private fun trim() {
        val iterator = entries.entries.iterator()
        while (entries.size > MaxCachedIndexes || sourceChars > MaxCachedIndexChars * 2) {
            if (!iterator.hasNext()) break
            sourceChars -= iterator.next().key.length
            iterator.remove()
        }
    }
}

private class TextLayoutIndex(private val source: String) {
    private val starts: IntArray = buildList {
        add(0)
        source.forEachIndexed { index, char ->
            if (char == '\n' && index + 1 <= source.length) add(index + 1)
        }
    }.toIntArray()

    val lineCount: Int get() = starts.size

    fun line(lineIndex: Int, clippedLine: Int, clippedEnd: Int): String {
        val start = starts[lineIndex]
        val naturalEnd = if (lineIndex + 1 < starts.size) starts[lineIndex + 1] - 1 else source.length
        val end = if (lineIndex == clippedLine) clippedEnd.coerceIn(start, naturalEnd) else naturalEnd
        return source.substring(start, end)
    }

    fun window(showAll: Boolean): RenderedWindow {
        if (showAll) {
            return RenderedWindow(
                lineCount = lineCount,
                clippedLine = -1,
                clippedEnd = -1,
                hiddenLines = 0,
            )
        }

        val lineLimit = minOf(lineCount, MaxRenderedLines)
        var chars = 0
        var rendered = 0
        var clippedLine = -1
        var clippedEnd = -1
        while (rendered < lineLimit) {
            val start = starts[rendered]
            val naturalEnd = if (rendered + 1 < starts.size) starts[rendered + 1] - 1 else source.length
            val length = naturalEnd - start
            if (chars + length > MaxRenderedChars) {
                clippedLine = rendered
                clippedEnd = start + (MaxRenderedChars - chars).coerceAtLeast(1).coerceAtMost(length)
                rendered++
                break
            }
            chars += length
            if (rendered + 1 < starts.size) chars++
            rendered++
        }

        val hasMoreLines = rendered < lineCount
        val hasClippedText = clippedLine >= 0
        return RenderedWindow(
            lineCount = rendered,
            clippedLine = clippedLine,
            clippedEnd = clippedEnd,
            hiddenLines = (lineCount - rendered) + if (hasClippedText) 1 else 0,
        ).takeIf { it.lineCount > 0 } ?: RenderedWindow(1, -1, -1, if (hasMoreLines) 1 else 0)
    }
}

private data class RenderedWindow(
    val lineCount: Int,
    val clippedLine: Int,
    val clippedEnd: Int,
    val hiddenLines: Int,
)

/** 兼容旧的纯函数调用点：只保留前 [max] 行，不在 Compose 中创建行数组。 */
internal class LimitedLines(val text: String, val hidden: Int)

internal fun limitLines(text: String, max: Int): LimitedLines {
    if (text.isEmpty()) return LimitedLines(text, 0)
    if (max <= 0) return LimitedLines("", 1 + countNewlines(text, 0))
    var lines = 1
    var cut = -1
    for (i in text.indices) {
        if (text[i] == '\n') {
            lines++
            if (lines > max) {
                cut = i
                break
            }
        }
    }
    if (cut < 0) return LimitedLines(text, 0)
    return LimitedLines(text.substring(0, cut), lines + countNewlines(text, cut + 1) - max)
}

private fun countNewlines(text: String, from: Int): Int {
    var count = 0
    for (i in from until text.length) {
        if (text[i] == '\n') count++
    }
    return count
}
