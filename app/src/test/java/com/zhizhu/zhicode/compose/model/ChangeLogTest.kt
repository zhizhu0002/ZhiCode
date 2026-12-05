package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 本地自带的版本说明 */
class ChangeLogTest {

    /** 从构建脚本里取**当下**的 `versionName`，避免手工同步漏掉。 */
    private val currentVersionName: String by lazy {
        val script = File("app/build.gradle")
        assertTrue("找不到 app/build.gradle：${script.absolutePath}", script.isFile)
        val match = Regex("""versionName\s+'([^']+)'""").find(script.readText())
        assertNotNull("app/build.gradle 里没有 versionName", match)
        match!!.groupValues[1]
    }

    @Test
    fun changeLogCoversTheCurrentVersionName() {
        // 取不到就意味着更新页会显示"这个版本没有留下更新说明"。
        val entry = changeLogFor(currentVersionName)
        assertNotNull("CHANGE_LOG 里必须有当前版本（$currentVersionName）的说明", entry)
        assertEquals(currentVersionName, entry!!.version)
    }

    @Test
    fun unknownVersionReturnsNullInsteadOfFabricatingOne() {
        // 不返回"最新一条"也不返回空小节：那会让用户以为当前版本就长这样。
        assertNull(changeLogFor("99.9"))
        assertNull(changeLogFor(""))
        assertNull(changeLogFor("   "))
        assertNull(changeLogFor(null))
    }

    @Test
    fun versionLookupToleratesSurroundingWhitespace() {
        // 用当前版本号而不是字面量：这条测的是"前后空白会被 trim"，
        // 不该因为版本号变化而失效（上一版写死了 "0.2"，升级时就被它拦住了）。
        assertNotNull(changeLogFor(" $currentVersionName "))
    }

    @Test
    fun entriesAreNewestFirst() {
        // 页面按列表顺序渲染，倒序是它的隐含前提。
        // 用一个宽松的语义化比较，而不是字符串比较（`"0.9" > "0.30"` 是错的）。
        val versions = CHANGE_LOG.map { it.version }
        assertTrue("至少要有一条", versions.isNotEmpty())
        for (i in 0 until versions.lastIndex) {
            val newer = versions[i]
            val older = versions[i + 1]
            assertTrue(
                "CHANGE_LOG 必须按版本倒序：$newer 应比 $older 新",
                com.zhizhu.zhicode.compose.data.VersionCompare.isNewer(newer, older),
            )
        }
    }

    @Test
    fun everyEntryIsSubstantive() {
        for (entry in CHANGE_LOG) {
            assertTrue("${entry.version} 缺少日期标签", entry.dateLabel.isNotBlank())
            assertTrue("${entry.version} 没有任何小节", entry.sections.isNotEmpty())
            for (section in entry.sections) {
                assertTrue("${entry.version} 有小节没有标题", section.title.isNotBlank())
                assertTrue("「${section.title}」没有任何条目", section.items.isNotEmpty())
                for (item in section.items) {
                    // 正文是这一页唯一的实质内容：空正文等于一行没有信息的粗体标题。
                    assertTrue(
                        "「${section.title}」里有条目缺少正文",
                        item.detail.isNotBlank(),
                    )
                }
            }
        }
    }

    @Test
    fun noDuplicateVersions() {
        val duplicated = CHANGE_LOG.groupBy { it.version }.filterValues { it.size > 1 }.keys
        assertTrue("版本号重复：$duplicated", duplicated.isEmpty())
    }
}
