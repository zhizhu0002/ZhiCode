package com.zhizhu.zhicode.pi

import android.content.Context
import com.zhizhu.zhicode.ContainerPaths
import com.zhizhu.zhicode.compose.model.PiPluginScope
import org.json.JSONObject
import java.io.File

internal class PiSubagentSettings(context: Context) {
    data class Selection(
        val profileId: String = "",
        val modelId: String = "",
        val thinking: PiThinkingLevel? = null,
    )

    private val prefs = context.getSharedPreferences("pi_subagents", Context.MODE_PRIVATE)
    fun read(): Selection = prefs.all.let { values ->
        Selection(
            profileId = (values["profile"] as? String).orEmpty(),
            modelId = (values["model"] as? String).orEmpty(),
            thinking = PiThinkingLevel.entries.firstOrNull { it.id == values["thinking"] },
        )
    }

    fun save(selection: Selection) {
        require(selection.profileId.isEmpty() || selection.modelId.isNotBlank())
        prefs.edit()
            .putString("profile", selection.profileId)
            .putString("model", selection.modelId)
            .putString("thinking", selection.thinking?.id)
            .apply()
    }

    companion object {
        internal fun resolveRoute(profileId: String, model: String, profiles: List<PiConfigSync.PiProviderSnapshot>): Pair<String, String> {
            if (profileId.isEmpty()) return "" to ""
            val profile = profiles.firstOrNull { it.profileId == profileId }
                ?: return "" to "子 Agent 供应商已删除，请在 Agent 与安全中重新选择"
            if (profile.models.none { it.id == model }) return "" to "子 Agent 模型不可用，请在 Agent 与安全中重新选择"
            return "${profile.key}/$model" to ""
        }

        const val SOURCE = "npm:pi-subagents@0.90.0"
        const val GUEST_PACKAGE = "/root/.pi/agent/npm/node_modules/pi-subagents"

        private fun configuredPackage(rootfs: File): Pair<String, Boolean>? {
            val settings = PiConfigSync.readSettingsJson(PiPluginStore.userSettingsFile(rootfs))
            val packages = settings.optJSONArray("packages") ?: return null
            for (index in 0 until packages.length()) {
                val item = packages.opt(index)
                val source = when (item) {
                    is String -> item
                    is JSONObject -> item.optString("source")
                    else -> continue
                }
                val npm = PiPluginStore.parseSource(source) as? PiPluginStore.ParsedSource.Npm ?: continue
                if (npm.name == "pi-subagents") {
                    return source to ((item as? JSONObject)?.optJSONArray("extensions")?.length() != 0)
                }
            }
            return null
        }

        private fun installed(rootfs: File): Boolean = File(rootfs, GUEST_PACKAGE.trimStart('/')).let {
            File(it, "bundle/index.js").isFile && File(it, "bundle/capability-ceiling.js").isFile
        }

        fun isEnabled(rootfs: File = ContainerPaths.rootfsDir()): Boolean =
            configuredPackage(rootfs)?.second == true && installed(rootfs)

        internal fun ensureToolActivation(piAgentDir: File): String = synchronized(PiConfigSync.settingsFileLock) {
            val file = File(piAgentDir, "extensions/subagent/config.json")
            val config = if (file.isFile) {
                runCatching { JSONObject(file.readText()) }.getOrElse { return@synchronized "" }
            } else {
                JSONObject()
            }
            if (!config.has("toolActivation")) {
                config.put("toolActivation", "dynamic")
                PiConfigSync.writeTextAtomicLocked(file, config.toString(2) + "\n")
            }
            config.optString("toolActivation")
        }

        @Synchronized
        fun setEnabled(context: Context, enabled: Boolean, onProgress: (String) -> Unit) {
            val rootfs = ContainerPaths.rootfsDir()
            val existing = configuredPackage(rootfs)
            if (enabled && (existing == null || !installed(rootfs))) {
                onProgress("正在下载安装 pi-subagents…")
                val result = PiPluginRuntime(context).install(existing?.first ?: SOURCE, PiPluginScope.USER, "", onProgress)
                check(result is PiPluginRuntime.OpResult.Success) {
                    when (result) {
                        is PiPluginRuntime.OpResult.Failure -> result.message
                        is PiPluginRuntime.OpResult.GitMissing -> result.message
                        else -> "子 Agent 插件安装失败"
                    }
                }
            }
            if (enabled) onProgress("正在检查插件并启用子 Agent…")
            val configured = configuredPackage(rootfs)
            if (configured != null && configured.second != enabled) {
                PiPluginStore.setPackageEnabled(rootfs, null, configured.first, PiPluginScope.USER, enabled)
            }
            check(!enabled || isEnabled(rootfs)) { "子 Agent 插件缺少需要的接口，请更新 pi-subagents" }
        }
    }
}
