package com.zhizhu.zhicode.compose.data

import com.zhizhu.zhicode.compose.model.McpScope
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** `McpStore.parseImport` 的行为：导入 JSON 配置时的两条判定 */
class McpStoreImportTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun parse(json: String, existing: List<String> = emptyList()) =
        McpStore.parseImport(json, existing)

    @Test
    fun projectImportPreservesOverridesAndAddsOnlyNewNames() {
        val root = tmp.newFolder("rootfs")
        val project = root.resolve("project").apply { mkdir() }
        val globalFile = McpStore.userFile(root)
        globalFile.parentFile.mkdirs()
        val global = """{"mcpServers":{"demo-tool":{"command":"global"}}}"""
        globalFile.writeText(global)
        val projectFile = checkNotNull(McpStore.projectFile(project.path))
        projectFile.parentFile.mkdirs()
        val original = """{"mcpServers":{"demo-tool":{"exposure":"deferred"}}}"""
        projectFile.writeText(original)

        fun importEntries(entries: String) = McpStore.importJson(
            project.path, """{"mcpServers":{$entries}}""", McpScope.PROJECT, root,
        ).getOrThrow()

        val duplicate = """"demo-tool":{"command":"replacement"}"""
        val skipped = importEntries(duplicate)
        assertEquals(listOf("demo-tool"), skipped.skipped)
        assertTrue(skipped.added.isEmpty())
        assertEquals(original, projectFile.readText())

        val mixed = importEntries(""""DEMO-tool":{"command":"dup"},"demo_tool":{"command":"alias"},"new":{"command":"ok"}""")
        assertEquals(listOf("new"), mixed.added)
        assertEquals(listOf("DEMO-tool"), mixed.skipped)
        assertTrue(mixed.invalid.single().contains("demo_tool"))
        val servers = JSONObject(projectFile.readText()).getJSONObject("mcpServers")
        assertEquals(2, servers.length())
        assertEquals("deferred", servers.getJSONObject("demo-tool").getString("exposure"))
        assertEquals("ok", servers.getJSONObject("new").getString("command"))
        assertEquals(global, globalFile.readText())
    }

    @Test
    fun `基本导入_url 型保留配置`() {
        val parsed = parse(
            """
            |{"mcpServers":{"web":{"url":"https://example.com/mcp"}}}
            """.trimMargin()
        )
        assertEquals(listOf("web"), parsed.added.map { it.first })
        assertEquals("https://example.com/mcp", parsed.added.first().second.optString("url"))
        assertTrue(parsed.skipped.isEmpty() && parsed.invalid.isEmpty())
    }

    @Test
    fun `显式 type 为 sse 时被拒绝`() {
        val parsed = parse(
            """{"mcpServers":{"a":{"url":"https://x/sse","type":"sse"}}}"""
        )
        assertTrue(parsed.added.isEmpty())
        assertTrue(parsed.invalid.single().contains("sse"))
    }

    @Test
    fun `streamable-http 归一化为 http`() {
        val parsed = parse(
            """{"mcpServers":{"remote":{"url":"https://x/mcp","type":"streamable-http"}}}"""
        )
        assertEquals("http", parsed.added.first().second.optString("type"))
    }

    @Test
    fun `只有 command 的按 stdio 保留参数`() {
        val parsed = parse(
            """{"mcpServers":{"local":{"command":"npx","args":["-y","some-server"]}}}"""
        )
        val entry = parsed.added.first().second
        assertEquals("npx", entry.optString("command"))
        assertEquals(listOf("-y", "some-server"), listOf(
            entry.getJSONArray("args").getString(0),
            entry.getJSONArray("args").getString(1),
        ))
    }

    @Test
    fun `- 与 _ 命名空间冲突的服务器被拒绝`() {
        val parsed = parse(
            """{"mcpServers":{"my_srv":{"url":"https://x/mcp"}}}""",
            existing = listOf("my-srv"),
        )
        assertTrue(parsed.added.isEmpty())
        assertTrue(parsed.invalid.single().contains("命名空间冲突"))
    }

    @Test
    fun `非法服务器名称被拒绝`() {
        val parsed = parse(
            """{"mcpServers":{"bad.name":{"url":"https://x/mcp"}}}"""
        )
        assertTrue(parsed.added.isEmpty())
        assertTrue(parsed.invalid.single().contains("bad.name"))
    }

    @Test
    fun `同名跳过不覆盖`() {
        // 静默覆盖等于丢数据：用户可能已经在本机改过那份配置。
        val parsed = parse(
            """{"mcpServers":{"Web":{"url":"https://new"}}}""",
            existing = listOf("web"),
        )
        assertTrue("同名必须跳过，不能加进去", parsed.added.isEmpty())
        assertEquals(listOf("Web"), parsed.skipped)
    }

    @Test
    fun `同一批里的大小写变体只加一次`() {
        val parsed = parse(
            """{"mcpServers":{"A":{"url":"https://1"},"a":{"url":"https://2"}}}"""
        )
        assertEquals(1, parsed.added.size)
        assertEquals(1, parsed.skipped.size)
    }

    @Test
    fun `既没有 url 也没有 command 的被拒绝`() {
        val parsed = parse(
            """{"mcpServers":{"broken":{"name":"看起来正常"},"ok":{"url":"https://x"}}}"""
        )
        assertEquals(listOf("ok"), parsed.added.map { it.first })
        assertEquals(listOf("broken"), parsed.invalid)
    }

    @Test
    fun `空白 url 也算没有`() {
        val parsed = parse("""{"mcpServers":{"a":{"url":"   "}} }""")
        assertTrue(parsed.added.isEmpty())
        assertEquals(listOf("a"), parsed.invalid)
    }

    @Test
    fun `HTTP 类型缺少地址时拒绝且继续导入有效条目`() {
        for (type in listOf("http", "streamable-http")) {
            for (url in listOf("", "   ")) {
                val parsed = parse(
                    """{"mcpServers":{"broken":{"type":"$type","command":"npx","url":"$url"},"ok":{"command":"node"}}}""",
                )
                assertEquals(listOf("ok"), parsed.added.map { it.first })
                assertEquals(listOf("broken（HTTP 服务器必须填写 URL）"), parsed.invalid)
            }
        }
    }

    @Test
    fun `坏 JSON 给出可读原因`() {
        try {
            parse("{这不是 JSON")
            fail("坏 JSON 必须报错，而不是静默导入 0 个")
        } catch (e: IllegalArgumentException) {
            assertTrue("错误信息要能看懂，实际：" + e.message, e.message.orEmpty().contains("JSON"))
        }
    }

    @Test
    fun `缺少 mcpServers 字段时明确报出来`() {
        try {
            parse("""{"servers":[]}""")
            fail("缺少 mcpServers 必须报错")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("mcpServers"))
        }
    }

    @Test
    fun `空的 mcpServers 被拒绝`() {
        try {
            parse("""{"mcpServers":{}}""")
            fail("空的 mcpServers 必须报错，否则界面上会出现一次「导入成功 0 个」")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("没有任何服务器"))
        }
    }

    @Test
    fun `空文本被拒绝`() {
        try {
            parse("   ")
            fail("空文本必须报错")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().isNotBlank())
        }
    }

    @Test
    fun `env 与 headers 原样带过去`() {
        val parsed = parse(
            """{"mcpServers":{"a":{"url":"https://x","headers":{"Authorization":"Bearer t"}}}}"""
        )
        assertEquals("Bearer t", parsed.added.first().second.getJSONObject("headers").optString("Authorization"))
    }

    @Test
    fun `enabled 与 exposure 等 Pi 字段原样带过去`() {
        val parsed = parse("""{"mcpServers":{"a":{"url":"https://x","enabled":false,"exposure":"deferred"}}}""")
        val entry = parsed.added.first().second
        assertTrue(parsed.added.isNotEmpty())
        assertTrue(!entry.optBoolean("enabled", true))
        assertEquals("deferred", entry.optString("exposure"))
    }
}
