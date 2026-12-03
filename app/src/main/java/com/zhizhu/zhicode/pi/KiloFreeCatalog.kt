package com.zhizhu.zhicode.pi

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** 拉取并解析 Kilo 公共免费模型目录。 */
internal object KiloFreeCatalog {
    const val ID = "kilo-free"
    const val NAME = "Kilo"
    const val BASE_URL = "https://ai-gateway.kilo.ai/api/v1"
    const val PI_KEY_PLACEHOLDER = "zhicode-kilo-anonymous"
    private const val AUTO_FREE_ID = "kilo-auto/free"
    private const val MAX_CATALOG_BYTES = 2 * 1024 * 1024

    fun fetch(): List<PiModelConfig> {
        val connection = (URL("$BASE_URL/models").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            check(status == HttpURLConnection.HTTP_OK) { "Kilo 模型目录请求失败（HTTP $status）" }
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(output.size() + count <= MAX_CATALOG_BYTES) { "Kilo 模型目录过大" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return parse(bytes.toString(Charsets.UTF_8))
        } finally {
            connection.disconnect()
        }
    }

    fun parse(raw: String): List<PiModelConfig> {
        val models = JSONObject(raw).getJSONArray("data")
        return (0 until models.length())
            .mapNotNull { index -> models.optJSONObject(index)?.let(::parseModel) }
            .distinctBy { it.id }
            .sortedBy { if (it.id == AUTO_FREE_ID) 0 else 1 }
    }

    private fun parseModel(model: JSONObject): PiModelConfig? {
        val id = model.optString("id").trim()
        if (model.opt("isFree") != true || id.isEmpty()) return null
        val prices = model.optJSONObject("pricing") ?: return null
        if (!prices.has("prompt") || !prices.has("completion")) return null
        if (prices.keys().asSequence().any { key -> key != "discount" && prices.optString(key).toBigDecimalOrNull()?.signum() != 0 }) {
            return null
        }

        val architecture = model.optJSONObject("architecture")
        val output = architecture?.optJSONArray("output_modalities")
        if (output != null && !output.includes("text")) return null

        val params = model.optJSONArray("supported_parameters")
        val top = model.optJSONObject("top_provider")
        val hasReasoningObject = params.includes("reasoning")
        val hasReasoningEffort = params.includes("reasoning_effort")
        val reasoning = hasReasoningObject || hasReasoningEffort
        val compat = JSONObject().apply {
            put("supportsStore", false)
            put("supportsReasoningEffort", hasReasoningEffort)
            if (hasReasoningObject) put("thinkingFormat", "openrouter")
            if (params.includes("max_tokens") && !params.includes("max_completion_tokens")) {
                put("maxTokensField", "max_tokens")
            }
        }
        val levelMap = if (isOffUnsupported(id, reasoning)) {
            mapOf(PiThinkingLevel.OFF to null)
        } else {
            emptyMap()
        }
        return PiModelConfig(
            id = id,
            name = model.optString("name").trim().ifEmpty { id },
            reasoning = reasoning,
            supportsImage = architecture?.optJSONArray("input_modalities").includes("image"),
            contextWindow = model.optInt("context_length").takeIf { it > 0 }
                ?: top?.optInt("context_length")?.takeIf { it > 0 }
                ?: PiModelConfig.DEFAULT_CONTEXT_WINDOW,
            maxTokens = top?.optInt("max_completion_tokens")?.takeIf { it > 0 } ?: PiModelConfig.DEFAULT_MAX_TOKENS,
            thinkingLevelMap = levelMap,
            compatJson = compat.toString(),
        )
    }

    private fun isOffUnsupported(id: String, reasoning: Boolean): Boolean {
        if (!reasoning) return false
        val lower = id.lowercase(Locale.US)
        return lower.startsWith("liquid/") ||
            lower.startsWith("stepfun/") ||
            lower.startsWith("recursive/flint")
    }

    private fun JSONArray?.includes(value: String): Boolean =
        this != null && (0 until length()).any { optString(it) == value }
}
