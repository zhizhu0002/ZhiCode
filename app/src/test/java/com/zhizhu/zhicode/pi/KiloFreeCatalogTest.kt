package com.zhizhu.zhicode.pi

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KiloFreeCatalogTest {

    @Test
    fun parsesFreeChatModelsPrioritizesAutoFreeAndNormalizesCompat() {
        val models = KiloFreeCatalog.parse(
            """
            {"data":[
              {"id":"org/vision:free","name":"Vision","isFree":true,
               "context_length":100000,"top_provider":{"max_completion_tokens":8192},
               "supported_parameters":["tools","reasoning","max_tokens"],
               "architecture":{"input_modalities":["text","image"],"output_modalities":["text"]},
               "pricing":{"prompt":0,"completion":"0.0","request":"0","discount":0}},
              {"id":"liquid/lfm-3-1.7b:free","name":"Liquid","isFree":true,
               "supported_parameters":["reasoning","max_tokens","max_completion_tokens"],
               "pricing":{"prompt":"0","completion":"0"}},
              {"id":"recursive/flint-v1.1:free","name":"Flint","isFree":true,
               "supported_parameters":["reasoning"],
               "pricing":{"prompt":"0","completion":"0"}},
              {"id":"scaledown/toolcall:free","name":"Toolcall","isFree":true,
               "supported_parameters":["tools"],
               "pricing":{"prompt":"0","completion":"0"}},
              {"id":"kilo-auto/free","name":"Auto Free","isFree":true,
               "supported_parameters":["reasoning","max_tokens"],
               "pricing":{"prompt":"0","completion":"0"}},
              {"id":"org/paid:free","isFree":true,"pricing":{"prompt":"0","completion":"0","request":"1"}},
              {"id":"org/unknown:free","isFree":true,"pricing":{"prompt":"0"}},
              {"id":"org/ended:free","isFree":false,"pricing":{"prompt":"0","completion":"0"}},
              {"id":"reflection/beam-contributor","isFree":true,"pricing":{"prompt":"0","completion":"0"}},
              {"id":"","isFree":true,"pricing":{"prompt":"0","completion":"0"}},
              {"id":"org/image:free","isFree":true,"architecture":{"output_modalities":["image"]},
               "pricing":{"prompt":"0","completion":"0"}}
            ]}
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                "kilo-auto/free",
                "org/vision:free",
                "liquid/lfm-3-1.7b:free",
                "recursive/flint-v1.1:free",
                "scaledown/toolcall:free",
                "reflection/beam-contributor",
            ),
            models.map { it.id },
        )

        val vision = models[1]
        assertEquals("Vision", vision.name)
        assertEquals(100_000, vision.contextWindow)
        assertEquals(8192, vision.maxTokens)
        assertTrue(vision.supportsImage)
        assertTrue(vision.reasoning)
        val visionCompat = JSONObject(vision.compatJson)
        assertFalse(visionCompat.getBoolean("supportsStore"))
        assertFalse(visionCompat.getBoolean("supportsReasoningEffort"))
        assertEquals("openrouter", visionCompat.getString("thinkingFormat"))
        assertEquals("max_tokens", visionCompat.getString("maxTokensField"))

        val liquid = models[2]
        assertFalse(PiThinkingLevel.OFF in resolveSupportedThinkingLevels(liquid))
        assertFalse(JSONObject(liquid.compatJson).has("maxTokensField"))

        val flint = models[3]
        assertFalse(PiThinkingLevel.OFF in resolveSupportedThinkingLevels(flint))

        val toolcall = models[4]
        assertFalse(toolcall.reasoning)
        assertEquals(listOf(PiThinkingLevel.OFF), resolveSupportedThinkingLevels(toolcall))
    }
}
