package com.zhizhu.zhicode.pi

import com.zhizhu.zhicode.compose.model.PiPluginResourceType
import com.zhizhu.zhicode.compose.model.PiPluginScope
import com.zhizhu.zhicode.compose.model.PiPluginSourceKind
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PiPluginStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parseSource_classifiesNpmGitAndLocalCorrectly() {
        val npm = PiPluginStore.parseSource("npm:@acme/pi-tools@1.2.3")
        assertTrue(npm is PiPluginStore.ParsedSource.Npm)
        assertEquals("@acme/pi-tools", (npm as PiPluginStore.ParsedSource.Npm).name)

        val gitShort = PiPluginStore.parseSource("git:github.com/example/pi-ext@v2")
        assertTrue(gitShort is PiPluginStore.ParsedSource.Git)
        assertEquals("github.com", (gitShort as PiPluginStore.ParsedSource.Git).host)
        assertEquals("example/pi-ext", gitShort.repoPath)

        val https = PiPluginStore.parseSource("https://github.com/example/pi-ext.git")
        assertTrue(https is PiPluginStore.ParsedSource.Git)
        assertEquals("example/pi-ext", (https as PiPluginStore.ParsedSource.Git).repoPath)

        val ssh = PiPluginStore.parseSource("git@gitlab.com:team/plugin.git")
        assertTrue(ssh is PiPluginStore.ParsedSource.Git)
        assertEquals("gitlab.com", (ssh as PiPluginStore.ParsedSource.Git).host)
        assertEquals("team/plugin", ssh.repoPath)

        val local = PiPluginStore.parseSource("./zhicode-plugins/custom")
        assertTrue(local is PiPluginStore.ParsedSource.Local)
    }

    @Test
    fun readState_discoversResourcesAndStandaloneExtensions() {
        val rootfs = tempFolder.newFolder("rootfs")
        val agentDir = File(rootfs, "root/.pi/agent").apply { mkdirs() }
        val pkgDir = File(agentDir, "npm/node_modules/@acme/tools").apply { mkdirs() }
        File(pkgDir, "package.json").writeText(
            """
            {
              "name": "@acme/tools",
              "version": "1.4.0",
              "description": "Test Pi toolkit"
            }
            """.trimIndent(),
        )
        File(pkgDir, "extensions/hello.ts").apply { parentFile?.mkdirs(); writeText("export default function() {}") }
        File(pkgDir, "skills/lint/SKILL.md").apply { parentFile?.mkdirs(); writeText("---\nname: lint\n---\n") }
        File(pkgDir, "prompts/review.md").apply { parentFile?.mkdirs(); writeText("Review code") }
        File(pkgDir, "themes/nord.json").apply { parentFile?.mkdirs(); writeText("{}") }

        File(agentDir, "extensions/standalone.ts").apply {
            parentFile?.mkdirs()
            writeText("export default function() {}")
        }
        File(agentDir, "settings.json").writeText(
            JSONObject()
                .put("compaction", JSONObject().put("enabled", true))
                .put(
                    "packages",
                    JSONArray().put(
                        JSONObject()
                            .put("source", "npm:@acme/tools")
                            .put("prompts", JSONArray()),
                    ),
                )
                .put("extensions", JSONArray().put("-extensions/standalone.ts"))
                .toString(2),
        )

        val state = PiPluginStore.readState(rootfsDir = rootfs, projectDir = null)
        assertEquals(1, state.plugins.size)
        val entry = state.plugins.single()
        assertEquals("@acme/tools", entry.displayName)
        assertEquals("1.4.0", entry.version)
        assertEquals(PiPluginSourceKind.NPM, entry.sourceKind)
        assertTrue(entry.installed)
        assertTrue(entry.enabled)
        assertEquals(setOf(PiPluginResourceType.PROMPTS), entry.disabledTypes)
        assertEquals(listOf("extensions/hello.ts"), entry.resources.extensions)
        assertEquals(listOf("skills/lint/SKILL.md"), entry.resources.skills)
        assertEquals(listOf("prompts/review.md"), entry.resources.prompts)
        assertEquals(listOf("themes/nord.json"), entry.resources.themes)

        assertEquals(1, state.standaloneExtensions.size)
        assertFalse(state.standaloneExtensions.single().enabled)
    }

    @Test
    fun togglePackageAndResourceTypes_preservesOtherSettingsAndUpdatesFingerprint() {
        val rootfs = tempFolder.newFolder("rootfs")
        val settingsFile = PiPluginStore.userSettingsFile(rootfs)
        PiConfigSync.mutateSettingsJson(settingsFile) {
            it.put("compaction", JSONObject().put("enabled", false).put("reserveTokens", 8192))
            it.put("packages", JSONArray().put("npm:demo-plugin"))
        }
        val fpInitial = PiPluginStore.pluginStateFingerprint(rootfsDir = rootfs, projectDir = null)

        assertTrue(PiPluginStore.setPackageEnabled(rootfs, null, "npm:demo-plugin", PiPluginScope.USER, false))
        val afterDisable = PiPluginStore.readState(rootfsDir = rootfs, projectDir = null).plugins.single()
        assertFalse(afterDisable.enabled)
        assertEquals(PiPluginResourceType.entries.toSet(), afterDisable.disabledTypes)
        val fpDisabled = PiPluginStore.pluginStateFingerprint(rootfsDir = rootfs, projectDir = null)
        assertFalse(fpInitial == fpDisabled)

        assertTrue(PiPluginStore.setPackageEnabled(rootfs, null, "npm:demo-plugin", PiPluginScope.USER, true))
        val rawPackages = PiConfigSync.readSettingsJson(settingsFile).getJSONArray("packages")
        assertEquals("npm:demo-plugin", rawPackages.getString(0))
        val preservedCompaction = PiConfigSync.readSettingsJson(settingsFile).getJSONObject("compaction")
        assertFalse(preservedCompaction.getBoolean("enabled"))
        assertEquals(8192, preservedCompaction.getInt("reserveTokens"))

        assertTrue(
            PiPluginStore.setPackageResourceTypeEnabled(
                rootfs, null, "npm:demo-plugin", PiPluginScope.USER, PiPluginResourceType.THEMES, false,
            ),
        )
        val partial = PiPluginStore.readState(rootfsDir = rootfs, projectDir = null).plugins.single()
        assertTrue(partial.enabled)
        assertEquals(setOf(PiPluginResourceType.THEMES), partial.disabledTypes)
    }

    @Test
    fun importSingleFileAndZip_validatesAndRemovesCleanly() {
        val rootfs = tempFolder.newFolder("rootfs")

        val single = PiPluginStore.importSingleExtensionFile(
            rootfsDir = rootfs,
            projectDir = null,
            scope = PiPluginScope.USER,
            fileName = "hello.ts",
            bytes = "export default function(pi) {}".toByteArray(),
        )
        assertTrue(File(single.hostDir, "extensions/hello.ts").isFile)
        assertFalse(single.needsNpmInstall)

        val zipBytes = createZip(
            "wrapped-pkg/package.json" to """{"name":"wrapped-pkg","dependencies":{"chalk":"^5.0.0"}}""",
            "wrapped-pkg/extensions/index.ts" to "export default function() {}",
        )
        val importedZip = PiPluginStore.importPackageZip(
            rootfsDir = rootfs,
            projectDir = null,
            scope = PiPluginScope.USER,
            archiveName = "wrapped.zip",
            bytes = zipBytes,
        )
        assertTrue(File(importedZip.hostDir, "extensions/index.ts").isFile)
        assertTrue(importedZip.needsNpmInstall)

        val state = PiPluginStore.readState(rootfsDir = rootfs, projectDir = null)
        assertEquals(2, state.plugins.size)
        assertTrue(state.plugins.all { it.managedLocalImport && it.installed })

        assertTrue(PiPluginStore.removePackageFromSettings(rootfs, null, single.source, PiPluginScope.USER))
        assertFalse(single.hostDir.exists())
        assertEquals(1, PiPluginStore.readState(rootfsDir = rootfs, projectDir = null).plugins.size)
    }

    @Test(expected = IllegalStateException::class)
    fun importZip_rejectsPathTraversal() {
        val rootfs = tempFolder.newFolder("rootfs")
        val badZip = createZip("../escape.ts" to "bad")
        PiPluginStore.importPackageZip(rootfs, null, PiPluginScope.USER, "evil.zip", badZip)
    }

    @Test
    fun projectTrust_writesSortedJsonAndResolvesNearestAncestor() {
        val rootfs = tempFolder.newFolder("rootfs")
        PiPluginStore.setProjectTrusted(rootfs, "/root/work/proj-a", true)
        assertEquals(true, PiPluginStore.readProjectTrusted(rootfs, "/root/work/proj-a"))
        assertEquals(true, PiPluginStore.readProjectTrusted(rootfs, "/root/work/proj-a/sub"))
        assertEquals(null, PiPluginStore.readProjectTrusted(rootfs, "/root/other"))
    }

    @Test
    fun pluginStateFingerprint_detectsMcpSkillsAndAgentsChanges() {
        val rootfs = tempFolder.newFolder("rootfs")
        val proj = tempFolder.newFolder("proj")
        val fp0 = PiPluginStore.pluginStateFingerprint(rootfs, proj, proj.absolutePath)

        val userMcp = File(rootfs, "root/.pi/agent/mcp.json").apply {
            parentFile?.mkdirs()
            writeText("""{"mcpServers":{"fs":{"command":"npx"}}}""")
        }
        val fp1 = PiPluginStore.pluginStateFingerprint(rootfs, proj, proj.absolutePath)
        assertTrue(fp1 != fp0)

        val projSkill = File(proj, ".pi/skills/my-skill/SKILL.md").apply {
            parentFile?.mkdirs()
            writeText("---\nname: my-skill\ndescription: demo\n---\n")
        }
        val fp2 = PiPluginStore.pluginStateFingerprint(rootfs, proj, proj.absolutePath)
        assertTrue(fp2 != fp1)

        File(proj, "AGENTS.md").writeText("# Project rules\n")
        val fp3 = PiPluginStore.pluginStateFingerprint(rootfs, proj, proj.absolutePath)
        assertTrue(fp3 != fp2)

        assertTrue(userMcp.exists() && projSkill.exists())
    }

    private fun createZip(vararg items: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((path, body) in items) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
