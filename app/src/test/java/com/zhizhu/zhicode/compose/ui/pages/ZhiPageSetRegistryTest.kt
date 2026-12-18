package com.zhizhu.zhicode.compose.ui.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 界面主题组注册表 —— **纯逻辑**守卫 */
class ZhiPageSetRegistryTest {

    @Test
    fun idsAreStableAndUnique() {
        val ids = ZhiPageSets.all.map { it.id }
        assertEquals("主题组 id 有重复", ids.size, ids.toSet().size)
        assertTrue("主题组列表不能为空", ids.isNotEmpty())
        for (id in ids) {
            assertTrue("主题组 id 不能是空白（它会作为落盘键）", id.isNotBlank())
        }
    }

    @Test
    fun firstEntryIsTheDefault() {
        // `byId` 的兜底和 `default` 都取首项。首项若被换成一个非默认组，
        // 没有 `pageSetId` 的老用户就会进到一个不确定的界面。
        assertSame(ZhiPageSets.all.first(), ZhiPageSets.default)
        assertEquals("默认组应当是 miuix", "miuix", ZhiPageSets.default.id)
    }

    @Test
    fun removedThemeFallsBackToMiuix() {
        assertEquals(listOf("miuix", "m3_expressive"), ZhiPageSets.all.map { it.id })
        assertSame(MiuixPageSet, ZhiPageSets.byId("mochi"))
    }

    @Test
    fun unknownIdFallsBackToDefault() {
        // 老版本写下的 id 在新版本里可能已经不存在（改名、删除）。
        // 那时必须回落，不能崩、不能空白 —— 与 presetId 同一套兜底。
        assertSame(ZhiPageSets.default, ZhiPageSets.byId("nope"))
        assertSame(ZhiPageSets.default, ZhiPageSets.byId(""))
        assertSame(ZhiPageSets.default, ZhiPageSets.byId(null))
        // 己有的 id 必须能查到自身，不能因为兜底逻辑写错而永远返回默认。
        assertSame(ZhiPageSets.default, ZhiPageSets.byId("miuix"))
        assertEquals("m3_expressive", ZhiPageSets.byId("m3_expressive").id)
    }

    @Test
    fun everySetHasDisplayName() {
        for (set in ZhiPageSets.all) {
            assertNotNull("主题组 ${set.id} 没有展示名", set.name)
            assertTrue("主题组 ${set.id} 的展示名不能为空", set.name.isNotBlank())
        }
    }
}
