package com.zhizhu.zhicode.pi

import com.termux.app.zhicode.storage.SessionStore
import com.zhizhu.zhicode.compose.model.ChatImage
import org.json.JSONArray
import org.json.JSONObject

internal class PiTurnInput private constructor(
    private val prompt: String,
    private val images: List<ChatImage>,
    val includesQuietContext: Boolean,
) {
    fun toCommand(): JSONObject = JSONObject().put("type", "prompt").put("message", prompt).apply {
        if (images.isNotEmpty()) {
            put("images", JSONArray().also { array ->
                for (image in images) {
                    array.put(JSONObject().put("type", "image").put("data", image.data).put("mimeType", image.mimeType))
                }
            })
        }
    }

    companion object {
        fun prepare(prompt: String, images: JSONArray?, quiet: List<JSONArray>, visionEnabled: Boolean): PiTurnInput {
            val quietImages = quiet.flatMap { PiRpcBackend.extractPromptImages(it, true) }
            check(quietImages.isEmpty() || visionEnabled) { "待发送的上下文有图片，请切换到支持图片的模型" }
            val quietText = quiet.map { it.optJSONObject(0)?.optString("text").orEmpty() }
            return PiTurnInput(
                SessionStore.quietContextPrompt(quietText, prompt),
                quietImages + PiRpcBackend.extractPromptImages(images, visionEnabled),
                quiet.isNotEmpty(),
            )
        }
    }
}
