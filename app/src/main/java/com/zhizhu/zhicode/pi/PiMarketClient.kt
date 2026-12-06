package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.PiMarketCategory
import com.zhizhu.zhicode.compose.model.PiMarketEntry
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/** 读 npm registry 的搜索接口，把 `keywords:pi-package` 的包当作 Pi 插件市场。 */
internal object PiMarketClient {

    private const val ENDPOINT = "https://registry.npmjs.org/-/v1/search"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val USER_AGENT = "ZhiCode"
    private const val PAGE_SIZE = 20
    private const val MAX_BODY_CHARS = 4 * 1024 * 1024

    /** Pi 官方约定的包标记，见 packages.md 的 `pi-package` keyword。 */
    const val PACKAGE_KEYWORD = "pi-package"

    data class Page(val entries: List<PiMarketEntry>, val total: Int, val from: Int) {
        val hasMore: Boolean get() = from + entries.size < total
    }

    /** 取消信号。界面离开或用户改搜索词时用它中断正在进行的请求。 */
    fun interface Cancellation {
        fun isCancelled(): Boolean
    }

    /** 拼搜索用的 text 参数：固定带 pi-package，再叠加分类与用户关键词。 */
    fun buildQuery(keyword: String?, query: String): String {
        val parts = mutableListOf("keywords:$PACKAGE_KEYWORD")
        keyword?.takeIf { it.isNotBlank() }?.let { parts += "keywords:$it" }
        query.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        return parts.joinToString(" ")
    }

    fun buildUrl(keyword: String?, query: String, from: Int): String {
        val text = URLEncoder.encode(buildQuery(keyword, query), StandardCharsets.UTF_8.name())
        return "$ENDPOINT?text=$text&size=$PAGE_SIZE&from=${from.coerceAtLeast(0)}"
    }

    fun search(
        category: PiMarketCategory,
        query: String,
        from: Int = 0,
        cancellation: Cancellation = Cancellation { false },
    ): Page {
        val url = buildUrl(category.keyword.takeIf { category != PiMarketCategory.ALL }, query, from)
        val body = fetch(url, cancellation)
        return parsePage(body, from)
    }

    private fun fetch(url: String, cancellation: Cancellation): String {
        if (cancellation.isCancelled()) throw IllegalStateException("已取消")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            if (status == 403 || status == 429) throw IllegalStateException("请求过于频繁，请稍后重试")
            if (status !in 200..299) throw IllegalStateException("市场请求失败（HTTP $status）")
            val builder = StringBuilder()
            BufferedReader(InputStreamReader(connection.inputStream, StandardCharsets.UTF_8)).use { reader ->
                val buffer = CharArray(8 * 1024)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (cancellation.isCancelled()) throw IllegalStateException("已取消")
                    if (builder.length + count > MAX_BODY_CHARS) throw IllegalStateException("市场响应过大")
                    builder.append(buffer, 0, count)
                }
            }
            return builder.toString()
        } finally {
            // 不断开的话连接会挂在池里，连点几次就把池占满。
            connection.disconnect()
        }
    }

    internal fun parsePage(body: String, from: Int): Page {
        val root = runCatching { JSONObject(body) }.getOrElse { throw IllegalStateException("市场返回的内容无法解析") }
        val total = root.optInt("total", 0)
        val objects = root.optJSONArray("objects") ?: return Page(emptyList(), total, from)
        val entries = buildList {
            for (i in 0 until objects.length()) {
                val objectJson = objects.optJSONObject(i) ?: continue
                parseEntry(objectJson)?.let { add(it) }
            }
        }
        return Page(entries, total, from)
    }

    /** 搜索条目是 `{ package: {...}, downloads: {...}, score: {...} }`，包信息全在 package 里。 */
    internal fun parseEntry(objectJson: JSONObject): PiMarketEntry? {
        val pkg = objectJson.optJSONObject("package") ?: return null
        val name = pkg.optString("name").trim()
        if (name.isEmpty()) return null
        val downloads = objectJson.optJSONObject("downloads")
        val links = pkg.optJSONObject("links")
        return PiMarketEntry(
            name = name,
            version = pkg.optString("version").trim(),
            description = pkg.optString("description").trim(),
            publisher = pkg.optJSONObject("publisher")?.optString("username")?.trim().orEmpty(),
            weeklyDownloads = downloads?.optLong("weekly", 0L) ?: 0L,
            license = pkg.optString("license").trim(),
            repository = normalizeRepo(links?.optString("repository").orEmpty()),
            homepage = links?.optString("homepage").orEmpty().trim(),
            updatedAt = pkg.optString("date").trim(),
            keywords = parseKeywords(pkg),
        )
    }

    private fun parseKeywords(pkg: JSONObject): List<String> {
        val array = pkg.optJSONArray("keywords") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                array.optString(i).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
            }
        }
    }

    /** registry 常给 `git+https://...`，打开浏览器前去掉 git 前缀与 `.git` 后缀。 */
    internal fun normalizeRepo(raw: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        val withoutPrefix = when {
            text.startsWith("git+") -> text.removePrefix("git+")
            else -> text
        }
        return withoutPrefix.removeSuffix("/").removeSuffix(".git")
    }

    /** 下载量按万/千缩写，避免长数字把行撑开。 */
    fun formatDownloads(value: Long): String = when {
        value >= 10_000 -> String.format(Locale.US, "%.1f万", value / 10_000.0)
        value >= 1_000 -> String.format(Locale.US, "%.1f千", value / 1_000.0)
        else -> value.toString()
    }
}
