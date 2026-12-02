package com.zhizhu.zhicode.background

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import java.util.UUID

internal data class AgentActivityPreferences(val enabled: Boolean, val showThinking: Boolean) {
    fun save(context: Context) {
        store(context).edit().putBoolean("enabled", enabled).putBoolean("show_thinking", showThinking).apply()
    }

    companion object {
        fun store(context: Context): SharedPreferences =
            context.getSharedPreferences("agent_live_activity", Context.MODE_PRIVATE)

        fun read(context: Context): AgentActivityPreferences = with(store(context)) {
            AgentActivityPreferences(getBoolean("enabled", false), getBoolean("show_thinking", false))
        }
    }
}

internal data class AgentActivityUpdate(
    val id: String,
    val sessionId: String,
    val startedAt: Long,
    val background: Boolean,
    val status: AgentActivityStatus,
    val outcome: AgentActivityOutcome? = null,
)

internal class AgentLiveActivity(private val context: Context, private val stopTask: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var thinkingUpdateScheduled = false
    private val publishThinking = Runnable { publish() }
    private var preferences = AgentActivityPreferences.read(context)
    private var progress: AgentActivityProgress? = null
    private var update: AgentActivityUpdate? = null
    private var foreground = false
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        val current = AgentActivityPreferences.read(context)
        if (current == preferences) return@OnSharedPreferenceChangeListener
        preferences = current
        if (!current.enabled) closeRun()
        else {
            if (!current.showThinking) progress?.clearPreview()
            publish()
        }
    }

    init {
        AgentActivityPreferences.store(context).registerOnSharedPreferenceChangeListener(settingsListener)
    }

    fun begin(sessionId: String) {
        if (!preferences.enabled) return
        val model = AgentActivityProgress()
        progress = model
        val existing = update
        update = AgentActivityUpdate(
            existing?.id ?: UUID.randomUUID().toString(), sessionId,
            existing?.startedAt ?: System.currentTimeMillis(), !foreground, model.snapshot(),
        )
        publish()
        if (existing == null && !AgentLiveActivityService.begin(context) {
                if (update != null) stopTask()
            }) closeRun()
    }

    fun setForeground(visible: Boolean) {
        foreground = visible
        publish()
    }

    fun setSessionId(id: String?) {
        if (id.isNullOrBlank()) return
        update = update?.copy(sessionId = id)
        publish()
    }

    fun owns(id: String): Boolean = update?.id == id

    fun nextStep() = change { nextStep() }
    fun thinking(index: Int) = change { thinking(index) }
    fun endThinking(index: Int, redacted: Boolean) {
        if (redacted) change { endThinking(index, redacted = true) }
    }
    fun answering() = change { answering() }
    fun startTool(id: String, name: String) = change { startTool(id, name) }
    fun finishTool(id: String, failed: Boolean) = change { finishTool(id, failed) }
    fun waitFor(id: String) = change { waitFor(id) }
    fun resumeFrom(id: String) = change { resumeFrom(id) }
    fun stopping() = change { stopping() }

    fun appendThinking(index: Int, delta: String) {
        val model = progress ?: return
        if (!preferences.showThinking) return
        val firstPreview = model.appendThinking(index, delta)
        if (foreground) return
        if (firstPreview) publish()
        else if (!thinkingUpdateScheduled) {
            thinkingUpdateScheduled = true
            handler.postDelayed(publishThinking, 1_000L)
        }
    }

    fun finish(outcome: AgentActivityOutcome, sessionId: String?) {
        val current = update ?: return
        val final = current.copy(
            sessionId = sessionId?.takeIf { it.isNotBlank() } ?: current.sessionId,
            background = !foreground,
            status = progress?.snapshot() ?: current.status,
            outcome = outcome,
        )
        closeRun(final)
    }

    fun closeRun(final: AgentActivityUpdate? = null) {
        val id = update?.id ?: return
        handler.removeCallbacks(publishThinking)
        thinkingUpdateScheduled = false
        progress = null
        update = null
        AgentLiveActivityService.end(id, final)
    }

    fun dispose() {
        closeRun()
        AgentActivityPreferences.store(context).unregisterOnSharedPreferenceChangeListener(settingsListener)
    }

    private inline fun change(action: AgentActivityProgress.() -> Unit) {
        val model = progress ?: return
        model.action()
        publish()
    }

    private fun publish() {
        val current = update ?: return
        val model = progress ?: return
        handler.removeCallbacks(publishThinking)
        thinkingUpdateScheduled = false
        val next = current.copy(background = !foreground, status = model.snapshot(preferences.showThinking && !foreground))
        update = next
        AgentLiveActivityService.update(next)
    }
}
