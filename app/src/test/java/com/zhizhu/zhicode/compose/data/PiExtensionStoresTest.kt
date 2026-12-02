package com.zhizhu.zhicode.compose.data

import com.zhizhu.zhicode.compose.model.McpExposure
import com.zhizhu.zhicode.compose.model.McpScope
import com.zhizhu.zhicode.compose.model.McpServerDraft
import com.zhizhu.zhicode.compose.model.McpType
import com.zhizhu.zhicode.compose.model.MemoryScope
import com.zhizhu.zhicode.compose.model.SkillOrigin
import com.zhizhu.zhicode.compose.model.SkillScope
import com.zhizhu.zhicode.pi.PiPluginStore
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PiExtensionStoresTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun memoryStore_usesAgentsMdAndMigratesLegacyZhiCodeMd() {
        val agentDir = tempFolder.newFolder("agent")
        val legacyUser = tempFolder.newFolder("legacy-user")
        val projectDir = tempFolder.newFolder("proj")
        File(projectDir, "ZhiCode.md").writeText("legacy project rule")
        File(projectDir, "CLAUDE.md").writeText("fallback claude rule")

        assertEquals(
            File(agentDir, "AGENTS.md").absolutePath,
            MemoryStore.fileOf(projectDir.absolutePath, MemoryScope.USER, agentDir).path,
        )
        assertEquals(
            File(projectDir, "AGENTS.md").absolutePath,
            MemoryStore.fileOf(projectDir.absolutePath, MemoryScope.PROJECT, agentDir).path,
        )

        MemoryStore.migrateLegacy(projectDir.absolutePath, MemoryScope.PROJECT, agentDir, legacyUser).getOrThrow()
        assertEquals("legacy project rule", MemoryStore.read(projectDir.absolutePath, MemoryScope.PROJECT, agentDir).getOrThrow())

        val files = MemoryStore.list(projectDir.absolutePath, agentDir, legacyUser)
        val projectItem = files.first { it.scope == MemoryScope.PROJECT }
        assertTrue(projectItem.exists)
        assertTrue(projectItem.legacyPath.isNullOrEmpty())

        val discovered = MemoryStore.discoverContextFiles(projectDir.absolutePath, agentDir)
        assertTrue(discovered.contains(File(projectDir, "AGENTS.md").absolutePath))
    }

    @Test
    fun skillStore_discoversPiAndAgentsTogglesInSettingsAndMigratesLegacy() {
        val rootfs = tempFolder.newFolder("rootfs")
        val legacyUser = tempFolder.newFolder("legacy-user")
        val projectDir = tempFolder.newFolder("proj")

        File(projectDir, ".agents/skills/shared-check/SKILL.md").apply {
            parentFile?.mkdirs()
            writeText("---\nname: shared-check\ndescription: Check repo\n---\nBody\n")
        }
        File(projectDir, ".zhicode/skills/old-helper/SKILL.md").apply {
            parentFile?.mkdirs()
            writeText("---\nname: old-helper\ndescription: Old helper\n---\nOld\n")
        }

        val created = SkillStore.create(
            projectPath = projectDir.absolutePath,
            scope = SkillScope.PROJECT,
            name = "lint-fix",
            content = "---\nname: lint-fix\ndescription: Run lint fix\n---\nInstructions\n",
            rootfsDir = rootfs,
        ).getOrThrow()
        assertTrue(created)

        val snap1 = SkillStore.readSnapshot(projectDir.absolutePath, rootfs, legacyUser)
        assertTrue(snap1.projectTrusted)
        assertTrue(snap1.projectHasPiSkills)
        assertEquals(1, snap1.legacySkills.size)
        assertEquals("old-helper", snap1.legacySkills.single().name)
        assertTrue(snap1.skills.any { it.name == "shared-check" && it.origin == SkillOrigin.AGENTS })

        val targetSkill = snap1.skills.first { it.name == "lint-fix" }
        SkillStore.setSkillEnabled(projectDir.absolutePath, targetSkill, false, rootfs).getOrThrow()
        val snap2 = SkillStore.readSnapshot(projectDir.absolutePath, rootfs, legacyUser)
        assertFalse(snap2.skills.first { it.name == "lint-fix" }.enabled)

        SkillStore.setSkillEnabled(projectDir.absolutePath, targetSkill, true, rootfs).getOrThrow()
        val snap3 = SkillStore.readSnapshot(projectDir.absolutePath, rootfs, legacyUser)
        assertTrue(snap3.skills.first { it.name == "lint-fix" }.enabled)

        val migratedCount = SkillStore.migrateLegacy(projectDir.absolutePath, rootfs, legacyUser).getOrThrow()
        assertEquals(1, migratedCount)
        assertTrue(File(projectDir, ".pi/skills/old-helper/SKILL.md").isFile)
    }

    @Test
    fun mcpStore_managesUserAndProjectConfigsOverridesExposureAndMigration() {
        val rootfs = tempFolder.newFolder("rootfs")
        val projectDir = tempFolder.newFolder("proj")
        val legacyFile = File(tempFolder.root, "legacy-mcp.json").apply {
            writeText(
                JSONObject()
                    .put(
                        "servers",
                        org.json.JSONArray().put(
                            JSONObject()
                                .put("name", "legacy-remote")
                                .put("type", "http")
                                .put("url", "https://legacy.example/mcp")
                                .put("enabled", true)
                                .put("tools", JSONObject().put("danger_tool", JSONObject().put("enabled", false))),
                        ),
                    )
                    .toString(),
            )
        }

        val initial = McpStore.read(projectDir.absolutePath, rootfs, legacyFile)
        assertFalse(legacyFile.exists())
        val backupFiles = tempFolder.root.listFiles { _, name -> name.startsWith("legacy-mcp.json.migrated-") }.orEmpty()
        assertEquals(1, backupFiles.size)
        assertEquals(listOf("legacy-remote"), initial.servers.map { it.name })
        assertEquals(McpExposure.HIDDEN, initial.servers.single().toolExposure["danger_tool"])

        McpStore.save(
            projectPath = projectDir.absolutePath,
            draft = McpServerDraft(
                originalName = null,
                name = "fs",
                type = McpType.STDIO,
                command = "npx",
                argsText = "-y\n@modelcontextprotocol/server-filesystem\n.",
                cwd = "/root/work",
                scope = McpScope.USER,
                enabled = true,
                exposure = McpExposure.DEFERRED,
                description = "Filesystem access",
                timeoutText = "45",
            ),
            rootfsDir = rootfs,
        ).getOrThrow()

        File(projectDir, ".pi/mcp.json").apply {
            parentFile?.mkdirs()
            writeText("""{"mcpServers":{"fs":{"enabled":false,"exposure":"direct"}}}""")
        }
        PiPluginStore.setProjectTrusted(rootfs, projectDir.absolutePath, true)

        val merged = McpStore.read(projectDir.absolutePath, rootfs, legacyFile = null)
        val fs = merged.servers.first { it.name == "fs" }
        assertEquals(McpScope.PROJECT, fs.scope)
        assertFalse(fs.enabled)
        assertEquals(McpExposure.DIRECT, fs.exposure)
        assertTrue(fs.isProjectOverride)
        assertEquals("/root/work", fs.cwd)
        assertEquals(45, fs.timeoutSec)

        McpStore.setToolExposure(projectDir.absolutePath, fs, "read_file", McpExposure.HIDDEN, rootfs).getOrThrow()
        val withOverride = McpStore.read(projectDir.absolutePath, rootfs, legacyFile = null).servers.first { it.name == "fs" }
        assertEquals(McpExposure.HIDDEN, withOverride.toolExposure["read_file"])

        McpStore.setEnabled(projectDir.absolutePath, withOverride, true, rootfs).getOrThrow()
        val reEnabled = McpStore.read(projectDir.absolutePath, rootfs, legacyFile = null).servers.first { it.name == "fs" }
        assertTrue(reEnabled.enabled)
    }
}
