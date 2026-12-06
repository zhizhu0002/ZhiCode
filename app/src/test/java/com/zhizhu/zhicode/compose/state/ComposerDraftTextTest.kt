package com.zhizhu.zhicode.compose.state

import com.zhizhu.zhicode.compose.ui.core.ComposerTextState
import org.junit.Assert.assertEquals
import org.junit.Test

class ComposerDraftTextTest {
    @Test
    fun keepsPlaceholderAndHistoryDraftsAcrossSwitches() {
        val draft = ComposerTextState()
        draft.setText("new conversation")
        draft.synchronize("history", 0, "")
        assertEquals("", draft.text())
        draft.setText("history draft")
        draft.synchronize("", 0, "")
        assertEquals("new conversation", draft.text())
        draft.adoptSession("created")
        draft.synchronize("created", 0, "")
        assertEquals("new conversation", draft.text())
        draft.synchronize("history", 0, "")
        assertEquals("history draft", draft.text())
        draft.synchronize("", 0, "")
        assertEquals("", draft.text())
    }
}
