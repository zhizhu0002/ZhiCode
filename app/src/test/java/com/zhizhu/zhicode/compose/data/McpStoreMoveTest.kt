package com.zhizhu.zhicode.compose.data

import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.McpServerDraft
import com.zhizhu.zhicode.compose.model.McpType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class McpStoreMoveTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun projectOverrideDoesNotHideGlobalNameConflicts() {
        val root = tmp.newFolder("rootfs")
        val project = tmp.newFolder("project")
        val original = McpServerDraft(originalName = null, name = "my-server", command = "original")
        McpStore.save(project.path, original, root).getOrThrow()
        val projectFile = checkNotNull(McpStore.projectFile(project.path))
        projectFile.parentFile.mkdirs()
        projectFile.writeText("""{"mcpServers":{"my-server":{"enabled":false}}}""")
        val userFile = McpStore.userFile(root)
        val before = userFile.readText()
        for (name in listOf("my-server", "my_server", "MY-SERVER")) {
            assertTrue(McpStore.save(project.path, original.copy(name = name, command = "replacement"), root).isFailure)
            assertEquals(before, userFile.readText())
        }
        McpStore.save(project.path, original.copy(originalName = original.name, command = "updated"), root).getOrThrow()
        assertTrue(userFile.readText().contains("updated"))
        assertEquals("""{"mcpServers":{"my-server":{"enabled":false}}}""", projectFile.readText())
    }

    @Test
    fun failedDestinationWriteKeepsOriginalAndCanBeRetried() {
        val root = tmp.newFolder("rootfs")
        val project = tmp.newFolder("project")
        val draft = McpServerDraft(originalName = null, name = "provider", type = McpType.HTTP, url = "https://example.test/mcp")
        McpStore.save(project.path, draft, root).getOrThrow()
        val user = McpStore.userFile(root)
        val original = user.readText()
        val blocker = File(project, ".pi").apply { writeText("not a directory") }
        val move = draft.copy(originalName = draft.name, originalScope = McpScope.USER, scope = McpScope.PROJECT)

        assertTrue(McpStore.save(project.path, move, root).isFailure)
        assertEquals(original, user.readText())
        assertTrue(blocker.delete())
        McpStore.save(project.path, move, root).getOrThrow()

        assertFalse(user.readText().contains("\"provider\""))
        assertTrue(checkNotNull(McpStore.projectFile(project.path)).readText().contains("\"provider\""))
    }
}
