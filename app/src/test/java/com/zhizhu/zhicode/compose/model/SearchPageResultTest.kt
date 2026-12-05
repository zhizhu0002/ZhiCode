package com.zhizhu.zhicode.compose.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SearchPageResultTest {
    @Test
    fun updateDoesNotReplaceNewPageOrNewDraft() {
        val draft = SearchServiceDraft.blank()
        val original = SearchServicesState(form = draft)
        val replacement = SearchServicesState(form = SearchServiceDraft.blank())
        val loaded = SearchServicesState(activeId = "updated")
        assertSame(replacement, replacement.applyResult(original, loaded, draft))
        val changed = original.copy(form = replacement.form)
        assertSame(replacement.form, changed.applyResult(original, loaded, draft).form)
        val updated = original.applyResult(original, loaded, draft)
        assertNull(updated.form)
        assertEquals("updated", updated.activeId)
    }
}
