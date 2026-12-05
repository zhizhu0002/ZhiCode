package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/** 品牌口径：界面与引擎源码里**不许**再出现旧称 */
class BrandTextTest {

    /** 旧称。写在常量里而不是散在断言中：将来若再改口径，只动这一行。 */
    private val retiredName = "智蛛"

    @Test
    fun mainSourcesNoLongerUseTheRetiredBrand() {
        val root = File("app/src/main/java")
        // 快路径从工程根目录起跑；万一从别处跑，先给出可读的失败原因，
        // 而不是让 forEachLine 抛一个 FileNotFoundException。
        assertTrue(
            "找不到源码目录：${root.absolutePath}（请在工程根目录运行测试）",
            root.isDirectory,
        )

        val offenders = StringBuilder()
        var scanned = 0
        root.walkTopDown()
            .filter { it.isFile && (it.name.endsWith(".kt") || it.name.endsWith(".java")) }
            .forEach { file ->
                scanned++
                file.readLines().forEachIndexed { index, line ->
                    if (line.contains(retiredName)) {
                        offenders.append(file.path).append(':').append(index + 1)
                            .append("  ").append(line.trim()).append('\n')
                    }
                }
            }

        // 「一个文件都没扫到」与「扫到了但没有命中」是两件事：前者说明过滤条件写错了
        // （比如扩展名改了），那种情况下这条测试会永远通过 —— 比失败更糟。
        assertTrue("没有扫到任何源码文件，过滤条件失效了", scanned > 100)
        assertEquals(
            "源码里仍在使用旧称「$retiredName」：\n$offenders",
            0,
            offenders.length,
        )
    }

    /** `README.md` 是发行物的一部分，同样按同一口径要求。 */
    @Test
    fun readmeNoLongerUsesTheRetiredBrand() {
        val readme = File("README.md")
        assertTrue("没找到 README.md", readme.isFile)

        assertFalse(
            "README.md 里仍在使用旧称「$retiredName」",
            readme.readText().contains(retiredName),
        )
    }
}
