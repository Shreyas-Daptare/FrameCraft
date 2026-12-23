package com.framecraft.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ProviderErrorAndModelsTest {

    @Test
    fun catalogDefaults_matchRequestedModels() {
        assertEquals("gemini-3.5-flash-lite", ProviderCatalog.byId("gemini_ai_studio").defaultModelId)
        assertEquals("gemini-4-argon", ProviderCatalog.byId("opencode_go").defaultModelId)
        assertFalse(ProviderCatalog.FRAME_AI.pricingHint.contains("₹"))
    }

    @Test
    fun errorMapper_mapsOfflineAndTimeoutCleanly() {
        val offline = ProviderErrorMapper.fromThrowable(UnknownHostException("generativelanguage.googleapis.com"), "Gemini")
        assertEquals(ProviderErrorKind.OFFLINE, offline.error.kind)
        assertFalse(offline.error.message.contains("Unable to resolve host", ignoreCase = true))

        val timeout = ProviderErrorMapper.fromThrowable(SocketTimeoutException("timeout"), "NVIDIA Build")
        assertEquals(ProviderErrorKind.TIMEOUT, timeout.error.kind)
    }

    @Test
    fun errorMapper_mapsHttpStatusAndProviderBodies() {
        val invalidKey = ProviderErrorMapper.fromHttp(401, """{"error":{"message":"Invalid API key"}}""", "OpenAI")
        assertEquals(ProviderErrorKind.INVALID_API_KEY, invalidKey.error.kind)
        assertTrue(invalidKey.error.openSettingsSuggested)

        val missingModel = ProviderErrorMapper.fromHttp(
            404,
            """{"status":404,"detail":"Function 'abc': Not found for account 'xyz'"}""",
            "NVIDIA Build",
            "google/gemma-3-12b-it",
        )
        assertEquals(ProviderErrorKind.MODEL_UNAVAILABLE, missingModel.error.kind)

        val safetyDown = ProviderErrorMapper.fromHttp(
            503,
            """{"error":{"message":"content safety screening is temporarily unavailable"}}""",
            "NVIDIA Build",
        )
        assertEquals(ProviderErrorKind.SAFETY_UNAVAILABLE, safetyDown.error.kind)

        val rateLimited = ProviderErrorMapper.fromHttp(429, """{"error":{"message":"Free usage limit reached"}}""", "OpenCode Go")
        assertEquals(ProviderErrorKind.RATE_LIMITED, rateLimited.error.kind)

        val missingSession = ProviderErrorMapper.fromHttp(
            400,
            """{"type":"error","error":{"type":"MissingSessionID","message":"Request is missing x-opencode-session"}}""",
            "OpenCode Go",
        )
        assertEquals(ProviderErrorKind.BAD_REQUEST, missingSession.error.kind)
        assertTrue(missingSession.error.message.contains("session header", ignoreCase = true))
    }

    @Test
    fun modelListParser_filtersAndPrioritizesGeminiAndOpenAi() {
        val geminiRaw = """
            {"models":[
              {"name":"models/gemini-2.5-flash-tts","supportedGenerationMethods":["generateContent"]},
              {"name":"models/gemini-embedding-001","supportedGenerationMethods":["embedContent"]},
              {"name":"models/gemini-3.5-flash-lite","supportedGenerationMethods":["generateContent"]},
              {"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]}
            ]}
        """.trimIndent()
        val parsedGemini = ModelListParser.parseGeminiModels(geminiRaw)
        assertEquals(listOf("gemini-3.5-flash-lite", "gemini-2.5-flash"), parsedGemini)

        val openAiRaw = """
            {"data":[
              {"id":"text-embedding-3-small"},
              {"id":"whisper-large-v3"},
              {"id":"qwen3.8-flash"},
              {"id":"gemini-4-argon"}
            ]}
        """.trimIndent()
        val parsedOpenAi = ModelListParser.parseOpenAiModels(openAiRaw)
        assertEquals(listOf("gemini-4-argon", "qwen3.8-flash"), parsedOpenAi)
    }

    @Test
    fun urlValidator_blocksCleartextAndPathTraversal() {
        assertEquals(null, ProviderUrlValidator.validateHttpsBaseUrl("https://api.openai.com/v1", "OpenAI"))
        assertTrue(ProviderUrlValidator.validateHttpsBaseUrl("http://example.com/v1", "Custom") != null)
        assertTrue(ProviderUrlValidator.validateHttpsBaseUrl("ftp://example.com/v1", "Custom") != null)
        assertTrue(ProviderUrlValidator.validateHttpsBaseUrl("not-a-url", "Custom") != null)

        assertEquals(null, ProviderUrlValidator.validateGeminiModelId("gemini-3.5-flash-lite"))
        assertTrue(ProviderUrlValidator.validateGeminiModelId("../other?key=x") != null)
        assertTrue(ProviderUrlValidator.validateGeminiModelId("models/gemini-3.5-flash-lite") != null)
        assertTrue(ProviderUrlValidator.validateGeminiModelId("gemini-3.5?alt=json") != null)
    }
}
