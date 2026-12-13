package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.PiMarketCategory
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PiMarketClientTest {

    @Test
    fun `搜索词固定带 pi-package 并叠加分类与关键词`() {
        assertEquals("keywords:pi-package", PiMarketClient.buildQuery(null, ""))
        assertEquals("keywords:pi-package", PiMarketClient.buildQuery("", "   "))
        assertEquals("keywords:pi-package keywords:skill", PiMarketClient.buildQuery("skill", ""))
        assertEquals("keywords:pi-package keywords:theme", PiMarketClient.buildQuery("theme", "  "))
        assertEquals("keywords:pi-package mcp server", PiMarketClient.buildQuery(null, " mcp server "))
        assertEquals(
            "keywords:pi-package keywords:extension pdf",
            PiMarketClient.buildQuery("extension", "pdf"),
        )
    }

    @Test
    fun `分页参数进 URL 且 from 不为负`() {
        val url = PiMarketClient.buildUrl(null, "", from = 40)
        assertTrue(url, url.startsWith("https://registry.npmjs.org/-/v1/search?"))
        assertTrue(url, url.contains("from=40"))
        assertTrue(url, url.contains("size=20"))
        // 搜索词要被 URL 编码，空格不能原样出现。
        val withQuery = PiMarketClient.buildUrl(null, "mcp server", from = 0)
        assertFalse(withQuery, withQuery.contains(" "))
        assertTrue(withQuery, withQuery.contains("text="))
        assertTrue(PiMarketClient.buildUrl(null, "", from = -5), PiMarketClient.buildUrl(null, "", from = -5).contains("from=0"))
    }

    @Test
    fun `解析完整条目`() {
        val json = JSONObject(
            """
            {"package":{"name":"pi-demo","version":"1.2.3","description":"演示插件",
            "publisher":{"username":"alice"},"license":"MIT","date":"2026-01-02T03:04:05.000Z",
            "keywords":["pi-package","skill"],
            "links":{"repository":"git+https://github.com/alice/pi-demo.git","homepage":"https://alice.dev"}},
            "downloads":{"weekly":12345,"monthly":50000},
            "score":{"final":1.0}}
            """.trimIndent(),
        )
        val entry = PiMarketClient.parseEntry(json)!!
        assertEquals("pi-demo", entry.name)
        assertEquals("1.2.3", entry.version)
        assertEquals("演示插件", entry.description)
        assertEquals("alice", entry.publisher)
        assertEquals("MIT", entry.license)
        assertEquals(12345L, entry.weeklyDownloads)
        assertEquals("https://github.com/alice/pi-demo", entry.repository)
        assertEquals("https://alice.dev", entry.homepage)
        assertEquals(listOf("pi-package", "skill"), entry.keywords)
        assertEquals("npm:pi-demo@1.2.3", entry.installSpec)
    }

    @Test
    fun `缺字段的条目按默认值兜底`() {
        val entry = PiMarketClient.parseEntry(JSONObject("""{"package":{"name":"bare"}}"""))!!
        assertEquals("bare", entry.name)
        assertEquals("", entry.version)
        assertEquals("", entry.description)
        assertEquals("", entry.publisher)
        assertEquals(0L, entry.weeklyDownloads)
        assertEquals("", entry.repository)
        assertEquals(emptyList<String>(), entry.keywords)
        // 没有版本时不钉版本，交给 npm 解析最新。
        assertEquals("npm:bare", entry.installSpec)
        assertEquals("", entry.projectUrl)
    }

    @Test
    fun `没有包名或没有 package 字段的条目被丢弃`() {
        assertNull(PiMarketClient.parseEntry(JSONObject("""{"downloads":{"weekly":1}}""")))
        assertNull(PiMarketClient.parseEntry(JSONObject("""{"package":{"name":"  "}}""")))
    }

    @Test
    fun `仓库地址去掉 git 前缀与 dot git 后缀`() {
        assertEquals(
            "https://github.com/a/b",
            PiMarketClient.normalizeRepo("git+https://github.com/a/b.git"),
        )
        assertEquals(
            "https://github.com/a/b",
            PiMarketClient.normalizeRepo("https://github.com/a/b"),
        )
        assertEquals("https://github.com/a/b", PiMarketClient.normalizeRepo("https://github.com/a/b/"))
        assertEquals("", PiMarketClient.normalizeRepo("   "))
    }

    @Test
    fun `解析分页结果并判断是否还有更多`() {
        val body = """
            {"total":3,"objects":[
              {"package":{"name":"a","version":"1.0.0"}},
              {"package":{"name":"b"}},
              {"downloads":{"weekly":9}}
            ]}
        """.trimIndent()
        val page = PiMarketClient.parsePage(body, from = 0)
        assertEquals(3, page.total)
        assertEquals(listOf("a", "b"), page.entries.map { it.name })
        // 3 条结果里有 1 条无效，0 + 2 < 3。
        assertTrue(page.hasMore)
        val lastPage = PiMarketClient.parsePage("""{"total":2,"objects":[{"package":{"name":"a"}},{"package":{"name":"b"}}]}""", from = 0)
        assertFalse(lastPage.hasMore)
    }

    @Test
    fun `空结果与畸形内容`() {
        val empty = PiMarketClient.parsePage("""{"total":0,"objects":[]}""", from = 0)
        assertEquals(emptyList<String>(), empty.entries.map { it.name })
        assertFalse(empty.hasMore)
        assertTrue(PiMarketClient.parsePage("""{"total":0}""", from = 0).entries.isEmpty())

        val broken = runCatching { PiMarketClient.parsePage("not json", from = 0) }
        assertTrue(broken.isFailure)
        assertEquals("市场返回的内容无法解析", broken.exceptionOrNull()?.message)
    }

    @Test
    fun `分类映射到自己的 keyword 且全部不加关键词`() {
        assertEquals("", PiMarketCategory.ALL.keyword)
        assertEquals("extension", PiMarketCategory.EXTENSION.keyword)
        assertEquals("skill", PiMarketCategory.SKILL.keyword)
        assertEquals("theme", PiMarketCategory.THEME.keyword)
        assertEquals("mcp", PiMarketCategory.MCP.keyword)
        assertEquals("search", PiMarketCategory.SEARCH.keyword)
    }

    @Test
    fun `下载量按千和万缩写`() {
        assertEquals("0", PiMarketClient.formatDownloads(0))
        assertEquals("999", PiMarketClient.formatDownloads(999))
        assertEquals("1.0千", PiMarketClient.formatDownloads(1_000))
        assertEquals("1.5千", PiMarketClient.formatDownloads(1_500))
        assertEquals("1.0万", PiMarketClient.formatDownloads(10_000))
        assertEquals("12.3万", PiMarketClient.formatDownloads(123_456))
    }
}
