package com.zhizhu.zhicode.compose.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateStateStoreTest {
    @Test
    fun updateCacheExpiresAndCannotBeReusedAcrossVersions() {
        val now = 100_000_000L
        assertTrue(UpdateStateStore.isFresh(now - 1000, 7, 7, now))
        assertFalse(UpdateStateStore.isFresh(now - 24 * 60 * 60 * 1000, 7, 7, now))
        assertFalse(UpdateStateStore.isFresh(now - 1000, 6, 7, now))
        assertFalse(UpdateStateStore.isFresh(now + 1000, 7, 7, now))
        assertFalse(UpdateStateStore.isFresh(0, 7, 7, now))
    }
}
