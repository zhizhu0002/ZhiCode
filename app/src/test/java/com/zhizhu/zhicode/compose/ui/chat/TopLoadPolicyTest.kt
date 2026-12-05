package com.zhizhu.zhicode.compose.ui.chat

import com.zhizhu.zhicode.compose.ui.core.AutoFollowPolicy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「翻到顶部就补更早一页」的触发判定。 */
class TopLoadPolicyTest {

    @Test
    fun aFreshlyRebuiltListSittingAtTheTopDoesNotLoadOlderPages() {
        // 列表刚组合时停在顶部是重建瞬间的假象，不是用户翻到了顶
        assertFalse(AutoFollowPolicy.reachedTop(atTop = true, leftTopSinceComposition = false))
    }

    @Test
    fun returningToTheTopAfterLeavingItLoadsOlderPages() {
        assertTrue(AutoFollowPolicy.reachedTop(atTop = true, leftTopSinceComposition = true))
    }

    @Test
    fun beingAwayFromTheTopNeverLoads() {
        assertFalse(AutoFollowPolicy.reachedTop(atTop = false, leftTopSinceComposition = true))
    }
}
