package com.zhizhu.zhicode.pi

import android.content.Context
import com.zhizhu.zhicode.ContainerPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

enum class PiSubscription(val id: String, val title: String, val protocol: String, val icon: String) {
    ANTHROPIC("anthropic", "Claude", "anthropic", "anthropic"),
    CHATGPT("openai-codex", "ChatGPT (Codex)", "codex-responses", "openai"),
    OPENAI("openai", "ChatGPT (OpenAI)", "openai-responses", "openai"),
    COPILOT("github-copilot", "GitHub Copilot", "openai-chat", "github-copilot"),
    KIMI("kimi-coding", "Kimi Code", "openai-chat", "kimi"),
    META("meta", "Meta Muse", "openai-responses", "meta"),
    XAI("xai", "SuperGrok / X Premium", "openai-responses", "xai"),
    OPENROUTER("openrouter", "OpenRouter", "openai-chat", "openrouter"),
    RADIUS("radius", "Radius", "openai-responses", "radius"),
    GOOGLE_AI_ULTRA("google-ai-ultra", "Google AI Ultra", "google-interactions", "gemini"),
    ;

    companion object {
        fun byId(id: String?): PiSubscription? = entries.firstOrNull { it.id == id }
    }
}

data class PiSubscriptionLogin(
    val provider: PiSubscription,
    val url: String = "",
    val deviceCode: String = "",
    val needsCode: Boolean = false,
    val promptId: Int = 0,
    val promptMessage: String = "",
    val promptOptions: List<PiSubscriptionChoice> = emptyList(),
    val allowEmpty: Boolean = false,
    val authorized: Boolean = false,
    val error: String? = null,
)

data class PiSubscriptionChoice(val id: String, val label: String)

internal object PiSubscriptionRuntime {
    private const val SDK = "/usr/local/lib/node_modules/@earendil-works/pi-coding-agent/dist/index.js"
    private const val PREFIX = "ZHICODE_SUBSCRIPTION:"
    private val revisionCounter = AtomicLong()
    val revision: Long get() = revisionCounter.get()

    data class Catalog(val baseUrl: String, val models: List<PiModelConfig>)

    fun signedIn(provider: PiSubscription, rootfs: File = ContainerPaths.rootfsDir()): Boolean =
        runCatching {
            val auth = File(rootfs, "root/.pi/agent/auth.json")
            JSONObject(auth.readText()).optJSONObject(provider.id)?.optString("type") == "oauth"
        }.getOrDefault(false)

    suspend fun login(
        context: Context,
        provider: PiSubscription,
        onInput: (OutputStream) -> Unit,
        onEvent: (PiSubscriptionLogin) -> Unit,
    ): Catalog = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val process = AtomicReference<Process?>()
            continuation.invokeOnCancellation { process.get()?.destroyForcibly() }
            continuation.resumeWith(runCatching {
                loginBlocking(context, provider, onEvent) { started ->
                    process.set(started)
                    if (continuation.isActive) onInput(started.outputStream) else started.destroyForcibly()
                }
            })
        }
    }

    private fun loginBlocking(
        context: Context,
        provider: PiSubscription,
        onEvent: (PiSubscriptionLogin) -> Unit,
        onStart: (Process) -> Unit,
    ): Catalog {
        var progress = PiSubscriptionLogin(provider)
        val result = execute(context, provider, "login", 335_000L, onStart) { event ->
            progress = when (event.optString("type")) {
                "browser" -> progress.copy(
                    url = event.getString("url"),
                    deviceCode = event.optString("code"),
                )
                "prompt" -> progress.copy(
                    needsCode = true,
                    promptId = event.getInt("id"),
                    promptMessage = event.optString("message"),
                    promptOptions = event.optJSONArray("options").let { options ->
                        List(options?.length() ?: 0) { index ->
                            val option = checkNotNull(options).getJSONObject(index)
                            PiSubscriptionChoice(option.getString("id"), option.getString("label"))
                        }
                    },
                    allowEmpty = event.optBoolean("allowEmpty"),
                )
                "prompt_closed" -> if (progress.promptId == event.getInt("id")) {
                    progress.copy(needsCode = false, promptOptions = emptyList())
                } else return@execute
                "authorized" -> {
                    revisionCounter.incrementAndGet()
                    progress.copy(authorized = true, needsCode = false, deviceCode = "", url = "")
                }
                else -> return@execute
            }
            onEvent(progress)
        }
        val models = PiModelConfig.decodeList(result.optJSONArray("models")?.toString())
        val baseUrl = result.optString("baseUrl")
        check(models.isNotEmpty() && baseUrl.isNotBlank()) { "已授权，暂时无法读取模型，请重试" }
        return Catalog(baseUrl, models)
    }

    suspend fun logout(context: Context, provider: PiSubscription) = runInterruptible(Dispatchers.IO) {
        execute(context, provider, "logout", 20_000L)
        revisionCounter.incrementAndGet()
        Unit
    }

    private fun execute(
        context: Context,
        provider: PiSubscription,
        mode: String,
        timeoutMs: Long,
        onStart: ((Process) -> Unit)? = null,
        onEvent: (JSONObject) -> Unit = {},
    ): JSONObject {
        check(PiPluginStore.isRuntimeReady()) { "请先安装 Ubuntu 与 Pi" }
        val helper = PiBridgeFiles.installSubscriptionHelper(context)
        var result: JSONObject? = null
        var reason = ""
        val command = PiPluginRuntime.execContainerCommand(
            context = context,
            guestCwd = "/root",
            command = listOf("node", helper, SDK, provider.id, mode),
            timeoutMs = timeoutMs,
            onStart = onStart,
            onProgress = { line ->
                if (line.startsWith(PREFIX)) {
                    val event = JSONObject(line.removePrefix(PREFIX))
                    when (event.optString("type")) {
                        "success" -> result = event
                        "error" -> reason = event.optString("reason")
                        else -> onEvent(event)
                    }
                }
            },
        )
        return result?.takeIf { command.exitCode == 0 } ?: error(
            when {
                reason == "timeout" || command.exitCode == 124 -> "授权超时，请重试"
                reason == "sync" -> "授权完成，模型配置同步失败，请重试"
                mode == "logout" -> "退出登录失败，请重试"
                else -> "授权失败，请检查网络或浏览器中的提示后重试"
            },
        )
    }
}
