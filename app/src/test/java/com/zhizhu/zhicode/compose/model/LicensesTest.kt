package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 「关于 → 第三方组件许可」与根 `NOTICE` 的一致性 */
class LicensesTest {

    private fun notice(): String {
        val file = File("NOTICE")
        assertTrue("找不到根目录的 NOTICE：${file.absolutePath}", file.isFile)
        return file.readText()
    }

    @Test
    fun everyEntryMatchesANoticeSection() {
        val text = notice()
        val missing = THIRD_PARTY_LICENSES
            .filterNot { text.contains(it.name) }
            .map { it.name }
        assertEquals(
            "以下条目在 NOTICE 里找不到同名小节（名字必须逐字一致）：$missing",
            emptyList<String>(),
            missing,
        )
    }

    @Test
    fun everyEntryDeclaresALicenseThatNoticeAlsoNames() {
        val text = notice()
        val mismatched = THIRD_PARTY_LICENSES
            .filter { entry ->
                // 有些条目的许可是"各程序各自的许可"这类复合描述，那一行的许可名不逐字出现在 NOTICE 里也没关系 —— 但**单一名**的…
                val simple = entry.license.split(" ", "·", "（", "/").first().trim()
                simple.length > 2 && !text.contains(simple)
            }
            .map { "${it.name} 声称 ${it.license}" }
        assertEquals(
            "以下条目的许可名在 NOTICE 里找不到：$mismatched",
            emptyList<String>(),
            mismatched,
        )
    }

    @Test
    fun theListCoversTheItemsThatAreEasyToForget() {
        val names = THIRD_PARTY_LICENSES.map { it.name }
        // 这两项最容易被漏掉：它们不是 Gradle 依赖，只存在于归档或数据文件里。
        listOf("Ubuntu 24.04 容器镜像与内置 Node.js / Pi 运行时", "XZ for Java (org.tukaani:xz)", "Material Symbols 图标")
            .forEach { assertTrue("清单缺少易漏项：$it", names.contains(it)) }
        // 自身许可也在这一页里（用户点进来会以为只有第三方）。
        assertTrue(names.any { it.contains("ZhiCode 自身") })
    }

    @Test
    fun theSandboxEngineIsListed() {
        // 沙盒（Bcore / black-reflection / compiler + 静态链接的 Dobby）**重新分发**了， …
        val names = THIRD_PARTY_LICENSES.map { it.name }
        listOf("BlackBox 虚拟化引擎（Bcore / black-reflection / compiler）", "静态链接在 libblackbox.so 内的 Dobby")
            .forEach {
                assertTrue("沙盒已回填，清单里必须有：$it", names.contains(it))
            }
    }

    @Test
    fun entriesAreNonEmptyAndOrderedLikeNotice() {
        assertTrue("清单为空", THIRD_PARTY_LICENSES.size >= 10)
        THIRD_PARTY_LICENSES.forEach { entry ->
            assertTrue("${entry.name} 缺少许可", entry.license.isNotBlank())
            assertTrue("${entry.name} 缺少版本/说明列", entry.version.isNotBlank())
            // 详情是这一页**唯一**的实质内容：只给名字与许可，用户不如去看 NOTICE。
            assertTrue("${entry.name} 的详情太短（少于 20 字）", entry.detail.length > 20)
        }
        // 顺序与 NOTICE 一致不是硬要求，但"第一项是 IQ Code"是刻意的：
        // 它是本工程的起点，放在最前面是对上游的致谢。
        assertTrue(THIRD_PARTY_LICENSES.first().name.startsWith("IQ Code"))
    }

    @Test
    fun projectUrlPointsAtAConcreteRepository() {
        assertTrue(PROJECT_URL.startsWith("https://"))
        // ⚠️ 断言的是**本工程自己的仓库**（zhizhu0002/ZhiCode），不是上游 IQ Code
        assertTrue(
            "PROJECT_URL 应指向本工程仓库：$PROJECT_URL",
            PROJECT_URL.endsWith("zhizhu0002/ZhiCode"),
        )
        assertEquals("Apache-2.0", OWN_LICENSE)
    }

    @Test
    fun repoSlugAndUrlsAgreeWithEachOther() {
        // 三个常量都由 REPO_SLUG 派生；这条防的是「改了 owner/repo 但漏改派生值」——
        // 那种不一致会让更新检查去问另一个仓库要 tag（进而拿别人的版本号比大小）。
        assertTrue("REPO_SLUG 必须是 owner/repo：$REPO_SLUG", REPO_SLUG.split("/").size == 2)
        assertEquals("https://github.com/$REPO_SLUG", PROJECT_URL)
        assertEquals("https://api.github.com/repos/$REPO_SLUG/releases", RELEASES_API_URL)
        assertTrue(RELEASES_PAGE_URL.startsWith(PROJECT_URL))
    }
}
