package com.zhizhu.zhicode.background

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import com.zhizhu.zhicode.compose.BuildConfig
import org.json.JSONObject
import java.util.UUID

internal fun isColorOsDevice(): Boolean = Build.MANUFACTURER.lowercase() in setOf("oppo", "oneplus") ||
    Build.BRAND.lowercase() in setOf("oppo", "oneplus")

internal data class ColorOsActivityConfig(val intentName: String, val serviceId: String, val launcherId: String) {
    companion object {
        fun current(): ColorOsActivityConfig? {
            val configured = ColorOsActivityConfig(
                BuildConfig.COLOROS_ACTIVITY_INTENT,
                BuildConfig.COLOROS_ACTIVITY_SERVICE_ID,
                BuildConfig.COLOROS_ACTIVITY_LAUNCHER_ID,
            )
            if (configured.intentName.isNotBlank() && configured.serviceId.isNotBlank()) return configured
            return if (BuildConfig.DEBUG) ColorOsActivityConfig("Example.StressText", "999900003", "999800003") else null
        }
    }
}

internal class ColorOsAgentActivity(private val context: Context) {
    private val config = ColorOsActivityConfig.current()
    private var current: AgentActivityUpdate? = null
    private var rejectedRun: String? = null
    private var sharedAt = 0L

    fun display(update: AgentActivityUpdate): Boolean {
        val config = config ?: return false
        if (rejectedRun == update.id) return false
        if (current?.id != null && current?.id != update.id) clear()
        val old = current
        val now = SystemClock.elapsedRealtime()
        if (old != null && old.status.copy(preview = null) == update.status.copy(preview = null) &&
            now - sharedAt < 120_000L) return true
        val code = share(colorOsPayload(config, update, if (old == null) 0 else 1, activityLink(update.id).toString()))
        if (code == 0) {
            current = update
            sharedAt = now
            return true
        }
        if (code == 10103002 && old != null) return true
        clear()
        rejectedRun = update.id
        return false
    }

    fun clear() {
        val config = config ?: return
        val update = current ?: return
        current = null
        share(colorOsPayload(config, update, 2, activityLink(update.id).toString()))
    }

    private fun share(payload: JSONObject): Int? = try {
        context.contentResolver.acquireUnstableContentProviderClient("IntelligentIntent")?.use { client ->
            val extras = Bundle().apply { putString("intentData", payload.toString()) }
            val raw = client.call("shareIntent", null, extras)?.getString("result")
            raw?.let { JSONObject(it).getInt("code") }
        }.also { code -> if (code != 0) Log.i(TAG, "流体云响应：${code ?: "接口不可用"}") }
    } catch (error: Exception) {
        Log.i(TAG, "流体云接口不可用：${error.javaClass.simpleName}")
        null
    }

    private companion object { const val TAG = "AgentLiveActivity" }
}

internal fun colorOsPayload(config: ColorOsActivityConfig, update: AgentActivityUpdate, action: Int, link: String): JSONObject {
    val status = update.status
    val phase = status.stage.label
    val starting = action == 0
    val serviceIds = JSONObject().put("fluidCloud", config.serviceId)
    if (config.launcherId.isNotBlank()) serviceIds.put("launcher", config.launcherId)
    return JSONObject()
        .put("intentName", config.intentName)
        .put("identifier", UUID.randomUUID().toString())
        .put("timestamp", System.currentTimeMillis())
        .put("serviceId", serviceIds)
        .put("intentAction", JSONObject().put("actionStatus", action))
        .put("intentEntity", JSONObject()
            .put("entityName", "TASK")
            .put("entityId", update.id)
            .put("milestone", JSONObject()
                .put("code", if (starting) 11 else 21)
                .put("text", if (starting) "task_start_no_progress" else "in_progress_no_progress"))
            .put("capsule", JSONObject().put("leftText", phase))
            .put("primary", JSONObject().put("title", phase).put("topLeftText", "ZhiCode")
                .put("content", status.detail ?: status.lastStep ?: "后台任务")
                .put("clickAction", link)))
}
