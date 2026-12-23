package com.framecraft.core.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

object FrameCraftHttp {
    /** Stable per-process session ID required by OpenCode Go (`x-opencode-session`). */
    val openCodeSessionId: String by lazy { "framecraft-${UUID.randomUUID().toString().replace("-", "")}" }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false) // Never silently double-bill paid keys
            .build()
    }
}

/** Validates user-supplied endpoint URLs and path-interpolated model IDs before requests leave the device. */
internal object ProviderUrlValidator {
    private val safeModelIdRegex = Regex("^[A-Za-z0-9._:/-]+$")

    fun validateHttpsBaseUrl(rawUrl: String, providerName: String): ProviderError? {
        val trimmed = rawUrl.trim()
        val parsed = trimmed.toHttpUrlOrNull()
        if (parsed == null || parsed.scheme != "https" || parsed.host.isBlank()) {
            return ProviderError(
                kind = ProviderErrorKind.BAD_REQUEST,
                title = "HTTPS endpoint required",
                message = "$providerName requires a valid https:// base URL before sending your API key.",
                openSettingsSuggested = true,
            )
        }
        return null
    }

    fun validateGeminiModelId(modelId: String): ProviderError? {
        val trimmed = modelId.trim()
        if (trimmed.isEmpty() || !safeModelIdRegex.matches(trimmed) || trimmed.contains("..") || trimmed.contains('/')) {
            return ProviderError(
                kind = ProviderErrorKind.BAD_REQUEST,
                title = "Invalid model ID",
                message = "Model ID '$trimmed' contains unsupported characters. Fetch models in Settings to select one.",
                openSettingsSuggested = true,
            )
        }
        return null
    }
}

/**
 * Translates raw network exceptions and provider HTTP responses into concise,
 * actionable user-facing errors without leaking raw URLs, HTML, or API keys.
 */
object ProviderErrorMapper {
    fun fromThrowable(t: Throwable, providerName: String): ProviderException {
        if (t is ProviderException) return t
        val err = when (t) {
            is UnknownHostException, is NoRouteToHostException, is ConnectException -> ProviderError(
                kind = ProviderErrorKind.OFFLINE,
                title = "No internet connection",
                message = "Turn on Wi-Fi or mobile data to use ✦ AI Scan, or keep shooting offline with Drag-to-Frame.",
            )
            is SocketTimeoutException -> ProviderError(
                kind = ProviderErrorKind.TIMEOUT,
                title = "Request timed out",
                message = "$providerName took too long to respond. Try again or pick a faster model.",
            )
            is SSLException -> ProviderError(
                kind = ProviderErrorKind.SSL,
                title = "Secure connection failed",
                message = "Couldn't establish a safe HTTPS connection to $providerName.",
            )
            else -> {
                val msg = t.message.orEmpty()
                if (msg.contains("Unable to resolve host", ignoreCase = true) ||
                    msg.contains("Failed to connect", ignoreCase = true) ||
                    msg.contains("Network is unreachable", ignoreCase = true)
                ) {
                    ProviderError(
                        kind = ProviderErrorKind.OFFLINE,
                        title = "No internet connection",
                        message = "Turn on Wi-Fi or mobile data to use ✦ AI Scan, or keep shooting offline with Drag-to-Frame.",
                    )
                } else {
                    ProviderError(
                        kind = ProviderErrorKind.UNKNOWN,
                        title = "$providerName error",
                        message = msg.takeIf { it.isNotBlank() }?.take(140) ?: "Something went wrong. Try again shortly.",
                    )
                }
            }
        }
        return ProviderException(err, t)
    }

    fun fromHttp(
        code: Int,
        rawBody: String,
        providerName: String,
        modelId: String = "",
    ): ProviderException {
        val detail = extractErrorMessage(rawBody)
        val lower = detail.lowercase()
        val error = when {
            code == 401 || lower.contains("invalid api key") || lower.contains("api_key_invalid") || lower.contains("unauthorized") -> ProviderError(
                kind = ProviderErrorKind.INVALID_API_KEY,
                title = "Invalid API key",
                message = "$providerName rejected your API key. Double-check it in Settings.",
                openSettingsSuggested = true,
            )
            code == 403 -> ProviderError(
                kind = ProviderErrorKind.ACCESS_DENIED,
                title = "Access denied",
                message = if (detail.isNotBlank()) {
                    "$providerName denied access: ${shorten(detail)}"
                } else {
                    "Your key doesn't have permission for $providerName or this model."
                },
                openSettingsSuggested = true,
            )
            code == 404 ||
                lower.contains("model not found") ||
                lower.contains("not found for account") ||
                lower.contains("does not exist") ||
                lower.contains("no such model") -> ProviderError(
                kind = ProviderErrorKind.MODEL_UNAVAILABLE,
                title = "Model unavailable",
                message = buildString {
                    if (modelId.isNotBlank()) append("'$modelId' ") else append("The selected model ")
                    append("isn't available on $providerName. Open Settings and fetch models to pick another.")
                },
                openSettingsSuggested = true,
            )
            code == 429 || lower.contains("rate limit") || lower.contains("quota") || lower.contains("free usage limit") -> ProviderError(
                kind = ProviderErrorKind.RATE_LIMITED,
                title = "Rate limit or quota reached",
                message = "$providerName rate limit or quota reached. Wait a moment or switch provider.",
                openSettingsSuggested = true,
            )
            code == 503 && (lower.contains("safety") || lower.contains("screening")) -> ProviderError(
                kind = ProviderErrorKind.SAFETY_UNAVAILABLE,
                title = "Provider safety filter down",
                message = "$providerName's image safety screening is temporarily unavailable. Try again later or switch provider.",
                openSettingsSuggested = true,
            )
            code in setOf(500, 502, 503, 504) -> ProviderError(
                kind = ProviderErrorKind.PROVIDER_UNAVAILABLE,
                title = "Provider unavailable",
                message = "$providerName is temporarily down or overloaded (HTTP $code). Try again shortly.",
                openSettingsSuggested = true,
            )
            code == 400 -> ProviderError(
                kind = ProviderErrorKind.BAD_REQUEST,
                title = "Request rejected",
                message = when {
                    lower.contains("x-opencode-session") -> "OpenCode Go rejected the request (missing session header). Update FrameCraft and retry."
                    lower.contains("model") && (lower.contains("invalid") || lower.contains("unsupported")) ->
                        "Model '$modelId' isn't supported by $providerName. Open Settings to pick another model."
                    detail.isNotBlank() -> "$providerName rejected the request: ${shorten(detail)}"
                    else -> "$providerName rejected the request (HTTP 400)."
                },
                openSettingsSuggested = true,
            )
            else -> ProviderError(
                kind = ProviderErrorKind.UNKNOWN,
                title = "$providerName error (HTTP $code)",
                message = shorten(detail).ifBlank { "Unexpected response from $providerName." },
            )
        }
        return ProviderException(error)
    }

    internal fun extractErrorMessage(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("<")) return "" // Ignore HTML error pages
        return runCatching {
            val el = jsonParser.parseToJsonElement(trimmed).jsonObject
            val errObj = el["error"]
            when {
                errObj is JsonObject -> errObj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                errObj != null -> errObj.jsonPrimitive.contentOrNull.orEmpty()
                else -> el["detail"]?.jsonPrimitive?.contentOrNull
                    ?: el["message"]?.jsonPrimitive?.contentOrNull
                    ?: ""
            }
        }.getOrDefault(if (trimmed.length <= 160) trimmed else "")
    }

    private fun shorten(s: String): String {
        val clean = s.replace(Regex("https?://\\S+"), "").replace(Regex("\\s+"), " ").trim()
        return if (clean.length > 130) clean.take(127) + "…" else clean
    }
}

internal object ModelListParser {
    private val geminiExcludedTokens = listOf(
        "embedding", "tts", "audio", "transcribe", "live", "lyria", "imagen", "veo", "aqa", "robotics",
    )
    private val openAiExcludedTokens = listOf(
        "embedding", "embed", "whisper", "tts", "transcribe", "voice", "audio", "video", "image-", "seedance", "seedream", "kokoro", "sonic", "veo", "voyage", "rerank",
    )

    fun parseGeminiModels(raw: String): List<String> = runCatching {
        val root = jsonParser.parseToJsonElement(raw).jsonObject
        val list = root["models"]?.jsonArray ?: return emptyList()
        list.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val methods = obj["supportedGenerationMethods"]?.jsonArray?.mapNotNull {
                it.jsonPrimitive.contentOrNull
            }.orEmpty()
            if (methods.isNotEmpty() && "generateContent" !in methods) return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val id = name.removePrefix("models/")
            val lower = id.lowercase()
            if (geminiExcludedTokens.any { it in lower }) return@mapNotNull null
            if (!lower.contains("gemini") && !lower.contains("gemma")) return@mapNotNull null
            id
        }.distinct().sortedWith(
            compareBy<String>(
                { if (it == "gemini-3.5-flash-lite") 0 else if (it.contains("flash-lite")) 1 else if (it.contains("flash")) 2 else 3 },
                { it },
            ),
        )
    }.getOrDefault(emptyList())

    fun parseOpenAiModels(raw: String): List<String> = runCatching {
        val root = jsonParser.parseToJsonElement(raw).jsonObject
        val list = root["data"]?.jsonArray ?: return emptyList()
        list.mapNotNull { el ->
            val id = (el as? JsonObject)?.get("id")?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val lower = id.lowercase()
            if (openAiExcludedTokens.any { it in lower }) return@mapNotNull null
            id
        }.distinct().sorted()
    }.getOrDefault(emptyList())

    fun parseAnthropicModels(raw: String): List<String> = parseOpenAiModels(raw)
}

/**
 * Placeholder provider for the upcoming managed FrameAI cloud service (zero API key needed).
 */
class FrameAiProvider : VisionCompositionProvider {
    override val descriptor: ProviderDescriptor = ProviderCatalog.FRAME_AI

    override suspend fun scanScene(
        jpegBytes: ByteArray,
        aspectRatio: String,
        availableZoomStops: List<String>,
    ): Result<ScanResult> = Result.failure(
        ProviderException(
            ProviderError(
                kind = ProviderErrorKind.COMING_SOON,
                title = "FrameAI Cloud is coming soon",
                message = "Keep shooting offline with Drag-to-Frame, or connect your own BYOK key in Settings.",
                openSettingsSuggested = true,
            ),
        ),
    )

    override suspend fun testConnection(): Result<String> = Result.failure(
        ProviderException(
            ProviderError(
                kind = ProviderErrorKind.COMING_SOON,
                title = "FrameAI Cloud is coming soon",
                message = "Managed cloud framing isn't live yet.",
            ),
        ),
    )
}

class GeminiNativeAdapter(
    override val descriptor: ProviderDescriptor,
    private val apiKey: String,
    private val modelId: String,
    private val client: OkHttpClient = FrameCraftHttp.client,
) : VisionCompositionProvider {

    override suspend fun scanScene(
        jpegBytes: ByteArray,
        aspectRatio: String,
        availableZoomStops: List<String>,
    ): Result<ScanResult> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(
                    ProviderError(
                        kind = ProviderErrorKind.INVALID_API_KEY,
                        title = "Missing API key",
                        message = "Add your Google AI Studio API key in Settings.",
                        openSettingsSuggested = true,
                    ),
                ),
            )
        }
        ProviderUrlValidator.validateGeminiModelId(modelId)?.let {
            return@withContext Result.failure(ProviderException(it))
        }
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val url = "${descriptor.defaultBaseUrl.trimEnd('/')}/v1beta/models/$modelId:generateContent"
        val userPrompt = "This image is already cropped to $aspectRatio. Find 2–3 distinct, genuinely photogenic tighter frames inside it (best first), prioritizing light, framing layers, leading lines, and clean backgrounds over mundane clutter. Remember: in 0..1000 coordinates, keep (xmax - xmin) ≈ (ymax - ymin). Available lens stops: ${availableZoomStops.joinToString(", ")}."
        // Note: gemini-3.5+ rejects thinkingConfig.thinkingBudget=0 with HTTP 400 INVALID_ARGUMENT.
        val supportsZeroThinkingBudget = modelId.startsWith("gemini-2.5") || modelId.startsWith("gemini-3.1")
        val payload = buildJsonObject {
            put("system_instruction", buildJsonObject {
                put("parts", buildJsonArray { add(buildJsonObject { put("text", ProviderCatalog.SYSTEM_PROMPT) }) })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", userPrompt) })
                        add(buildJsonObject {
                            put("inline_data", buildJsonObject {
                                put("mime_type", "image/jpeg")
                                put("data", b64)
                            })
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("responseMimeType", "application/json")
                put("temperature", 0.2)
                put("maxOutputTokens", 1024)
                put("mediaResolution", "MEDIA_RESOLUTION_MEDIUM")
                if (supportsZeroThinkingBudget) {
                    put("thinkingConfig", buildJsonObject { put("thinkingBudget", 0) })
                }
            })
        }
        val t0 = System.currentTimeMillis()
        try {
            val req = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        ProviderErrorMapper.fromHttp(resp.code, raw, "Gemini", modelId),
                    )
                }
                val root = jsonParser.parseToJsonElement(raw).jsonObject
                val text = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
                val usage = root["usageMetadata"]?.jsonObject
                val crops = VisionJsonParser.parseAndValidate(text)
                if (crops.isEmpty()) {
                    return@withContext Result.failure(
                        ProviderException(
                            ProviderError(
                                kind = ProviderErrorKind.EMPTY_RESPONSE,
                                title = "No framing box found",
                                message = "Aim at a clearer subject or use Drag-to-Frame.",
                            ),
                        ),
                    )
                }
                Result.success(
                    ScanResult(
                        crops = crops,
                        providerId = descriptor.id,
                        modelId = modelId,
                        latencyMs = System.currentTimeMillis() - t0,
                        promptTokens = usage?.get("promptTokenCount")?.jsonPrimitive?.intOrNull,
                        completionTokens = usage?.get("candidatesTokenCount")?.jsonPrimitive?.intOrNull,
                        estimatedCostUsd = estimateCost(
                            descriptor.id,
                            modelId,
                            usage?.get("promptTokenCount")?.jsonPrimitive?.intOrNull,
                            usage?.get("candidatesTokenCount")?.jsonPrimitive?.intOrNull,
                        ),
                    ),
                )
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, "Gemini"))
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(ProviderError(ProviderErrorKind.INVALID_API_KEY, "Missing API key", "Enter an API key first.", true)),
            )
        }
        ProviderUrlValidator.validateGeminiModelId(modelId)?.let {
            return@withContext Result.failure(ProviderException(it))
        }
        try {
            val req = Request.Builder()
                .url("${descriptor.defaultBaseUrl.trimEnd('/')}/v1beta/models/$modelId")
                .header("x-goog-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(ProviderErrorMapper.fromHttp(resp.code, raw, "Gemini", modelId))
                }
                Result.success("Connected to $modelId")
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, "Gemini"))
        }
    }

    override suspend fun fetchModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(ProviderError(ProviderErrorKind.INVALID_API_KEY, "Missing API key", "Enter your Gemini API key first to load models.", true)),
            )
        }
        try {
            val req = Request.Builder()
                .url("${descriptor.defaultBaseUrl.trimEnd('/')}/v1beta/models?pageSize=200")
                .header("x-goog-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(ProviderErrorMapper.fromHttp(resp.code, raw, "Gemini", modelId))
                }
                val models = ModelListParser.parseGeminiModels(raw)
                if (models.isEmpty()) {
                    Result.failure(ProviderException(ProviderError(ProviderErrorKind.EMPTY_RESPONSE, "No models found", "Gemini returned an empty model list.")))
                } else {
                    Result.success(models)
                }
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, "Gemini"))
        }
    }
}

class OpenAICompatAdapter(
    override val descriptor: ProviderDescriptor,
    private val apiKey: String,
    private val baseUrl: String,
    private val modelId: String,
    private val client: OkHttpClient = FrameCraftHttp.client,
) : VisionCompositionProvider {

    private fun Request.Builder.applyProviderHeaders(): Request.Builder {
        if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey")
        when (descriptor.id) {
            "openrouter" -> {
                header("HTTP-Referer", "https://github.com/Shreyas-Daptare/FrameCraft")
                header("X-Title", "FrameCraft Android")
            }
            "opencode_go" -> {
                header("x-opencode-session", FrameCraftHttp.openCodeSessionId)
                header("User-Agent", "FrameCraft/0.1")
            }
        }
        return this
    }

    override suspend fun scanScene(
        jpegBytes: ByteArray,
        aspectRatio: String,
        availableZoomStops: List<String>,
    ): Result<ScanResult> = withContext(Dispatchers.IO) {
        if (descriptor.requiresApiKey && apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(
                    ProviderError(
                        kind = ProviderErrorKind.INVALID_API_KEY,
                        title = "Missing API key",
                        message = "Add your ${descriptor.displayName} API key in Settings.",
                        openSettingsSuggested = true,
                    ),
                ),
            )
        }
        ProviderUrlValidator.validateHttpsBaseUrl(baseUrl, descriptor.displayName)?.let {
            return@withContext Result.failure(ProviderException(it))
        }
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val endpoint = baseUrl.trimEnd('/') + "/chat/completions"
        val userPrompt = "This image is already cropped to $aspectRatio. Find 2–3 distinct, genuinely photogenic tighter frames inside it (best first), prioritizing light, framing layers, leading lines, and clean backgrounds over mundane clutter. Remember: in 0..1000 coordinates, keep (xmax - xmin) ≈ (ymax - ymin). Available lens stops: ${availableZoomStops.joinToString(", ")}."
        val normalizedModel = if (descriptor.id == "opencode_go") modelId.removePrefix("opencode-go/") else modelId
        val payload = buildJsonObject {
            put("model", normalizedModel)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", ProviderCatalog.SYSTEM_PROMPT)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", userPrompt)
                        })
                        add(buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject {
                                put("url", "data:image/jpeg;base64,$b64")
                            })
                        })
                    })
                })
            })
            put("max_tokens", 1024)
            put("temperature", 0.2)
        }
        val req = Request.Builder()
            .url(endpoint)
            .applyProviderHeaders()
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        val t0 = System.currentTimeMillis()
        try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        ProviderErrorMapper.fromHttp(resp.code, raw, descriptor.displayName, normalizedModel),
                    )
                }
                val root = jsonParser.parseToJsonElement(raw).jsonObject
                val contentEl = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject?.get("content")
                val text = when (contentEl) {
                    is JsonPrimitive -> contentEl.contentOrNull.orEmpty()
                    is JsonArray -> contentEl.joinToString("\n") {
                        (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
                    }
                    else -> ""
                }
                val usage = root["usage"]?.jsonObject
                val crops = VisionJsonParser.parseAndValidate(text)
                if (crops.isEmpty()) {
                    return@withContext Result.failure(
                        ProviderException(
                            ProviderError(
                                kind = ProviderErrorKind.EMPTY_RESPONSE,
                                title = "No framing box found",
                                message = "Aim at a clearer subject or use Drag-to-Frame.",
                            ),
                        ),
                    )
                }
                Result.success(
                    ScanResult(
                        crops = crops,
                        providerId = descriptor.id,
                        modelId = normalizedModel,
                        latencyMs = System.currentTimeMillis() - t0,
                        promptTokens = usage?.get("prompt_tokens")?.jsonPrimitive?.intOrNull,
                        completionTokens = usage?.get("completion_tokens")?.jsonPrimitive?.intOrNull,
                        estimatedCostUsd = estimateCost(
                            descriptor.id,
                            normalizedModel,
                            usage?.get("prompt_tokens")?.jsonPrimitive?.intOrNull,
                            usage?.get("completion_tokens")?.jsonPrimitive?.intOrNull,
                        ),
                    ),
                )
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, descriptor.displayName))
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        if (descriptor.requiresApiKey && apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(ProviderError(ProviderErrorKind.INVALID_API_KEY, "Missing API key", "Enter an API key first.", true)),
            )
        }
        ProviderUrlValidator.validateHttpsBaseUrl(baseUrl, descriptor.displayName)?.let {
            return@withContext Result.failure(ProviderException(it))
        }
        try {
            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/models")
                .applyProviderHeaders()
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(ProviderErrorMapper.fromHttp(resp.code, raw, descriptor.displayName, modelId))
                }
                val count = ModelListParser.parseOpenAiModels(raw).size
                if (count > 0) Result.success("Connected ($count models available)") else Result.success("Endpoint reachable (${resp.code})")
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, descriptor.displayName))
        }
    }

    override suspend fun fetchModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        if (descriptor.requiresApiKey && apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(ProviderError(ProviderErrorKind.INVALID_API_KEY, "Missing API key", "Enter an API key first to load models.", true)),
            )
        }
        ProviderUrlValidator.validateHttpsBaseUrl(baseUrl, descriptor.displayName)?.let {
            return@withContext Result.failure(ProviderException(it))
        }
        try {
            val req = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/models")
                .applyProviderHeaders()
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(ProviderErrorMapper.fromHttp(resp.code, raw, descriptor.displayName, modelId))
                }
                val models = ModelListParser.parseOpenAiModels(raw)
                if (models.isEmpty()) {
                    Result.failure(ProviderException(ProviderError(ProviderErrorKind.EMPTY_RESPONSE, "No models found", "${descriptor.displayName} returned an empty model list.")))
                } else {
                    Result.success(models)
                }
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, descriptor.displayName))
        }
    }
}

class AnthropicMessagesAdapter(
    override val descriptor: ProviderDescriptor,
    private val apiKey: String,
    private val modelId: String,
    private val client: OkHttpClient = FrameCraftHttp.client,
) : VisionCompositionProvider {

    override suspend fun scanScene(
        jpegBytes: ByteArray,
        aspectRatio: String,
        availableZoomStops: List<String>,
    ): Result<ScanResult> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(ProviderError(ProviderErrorKind.INVALID_API_KEY, "Missing API key", "Add your Anthropic API key in Settings.", true)),
            )
        }
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val userPrompt = "This image is already cropped to $aspectRatio. Find 2–3 distinct, genuinely photogenic tighter frames inside it (best first), prioritizing light, framing layers, leading lines, and clean backgrounds over mundane clutter. Remember: in 0..1000 coordinates, keep (xmax - xmin) ≈ (ymax - ymin). Available lens stops: ${availableZoomStops.joinToString(", ")}."
        val payload = buildJsonObject {
            put("model", modelId)
            put("max_tokens", 1024)
            put("system", ProviderCatalog.SYSTEM_PROMPT)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "image")
                            put("source", buildJsonObject {
                                put("type", "base64")
                                put("media_type", "image/jpeg")
                                put("data", b64)
                            })
                        })
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", userPrompt)
                        })
                    })
                })
            })
        }
        val req = Request.Builder()
            .url("${descriptor.defaultBaseUrl.trimEnd('/')}/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
        val t0 = System.currentTimeMillis()
        try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(ProviderErrorMapper.fromHttp(resp.code, raw, "Claude", modelId))
                }
                val root = jsonParser.parseToJsonElement(raw).jsonObject
                val text = root["content"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
                val usage = root["usage"]?.jsonObject
                val crops = VisionJsonParser.parseAndValidate(text)
                if (crops.isEmpty()) {
                    return@withContext Result.failure(
                        ProviderException(ProviderError(ProviderErrorKind.EMPTY_RESPONSE, "No framing box found", "Aim at a clearer subject or use Drag-to-Frame.")),
                    )
                }
                Result.success(
                    ScanResult(
                        crops = crops,
                        providerId = descriptor.id,
                        modelId = modelId,
                        latencyMs = System.currentTimeMillis() - t0,
                        promptTokens = usage?.get("input_tokens")?.jsonPrimitive?.intOrNull,
                        completionTokens = usage?.get("output_tokens")?.jsonPrimitive?.intOrNull,
                        estimatedCostUsd = estimateCost(
                            descriptor.id,
                            modelId,
                            usage?.get("input_tokens")?.jsonPrimitive?.intOrNull,
                            usage?.get("output_tokens")?.jsonPrimitive?.intOrNull,
                        ),
                    ),
                )
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, "Claude"))
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(ProviderError(ProviderErrorKind.INVALID_API_KEY, "Missing API key", "Enter an API key first.", true)),
            )
        }
        try {
            val req = Request.Builder()
                .url("${descriptor.defaultBaseUrl.trimEnd('/')}/v1/models")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .get().build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(ProviderErrorMapper.fromHttp(resp.code, raw, "Claude", modelId))
                }
                Result.success("Connected to Anthropic")
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, "Claude"))
        }
    }

    override suspend fun fetchModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                ProviderException(ProviderError(ProviderErrorKind.INVALID_API_KEY, "Missing API key", "Enter your Anthropic API key first to load models.", true)),
            )
        }
        try {
            val req = Request.Builder()
                .url("${descriptor.defaultBaseUrl.trimEnd('/')}/v1/models")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .get().build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(ProviderErrorMapper.fromHttp(resp.code, raw, "Claude", modelId))
                }
                val models = ModelListParser.parseAnthropicModels(raw)
                if (models.isEmpty()) {
                    Result.failure(ProviderException(ProviderError(ProviderErrorKind.EMPTY_RESPONSE, "No models found", "Anthropic returned an empty model list.")))
                } else {
                    Result.success(models)
                }
            }
        } catch (t: Throwable) {
            Result.failure(ProviderErrorMapper.fromThrowable(t, "Claude"))
        }
    }
}

object ProviderFactory {
    fun create(descriptor: ProviderDescriptor, cred: ProviderCredential?): VisionCompositionProvider {
        val model = cred?.modelId?.takeIf { it.isNotBlank() } ?: descriptor.defaultModelId
        val base = cred?.customBaseUrl?.takeIf { it.isNotBlank() } ?: descriptor.defaultBaseUrl
        val key = cred?.apiKey.orEmpty()
        return when (descriptor.protocol) {
            ProviderProtocol.FRAME_AI_COMING_SOON -> FrameAiProvider()
            ProviderProtocol.GEMINI_NATIVE -> GeminiNativeAdapter(descriptor, key, model)
            ProviderProtocol.OPENAI_COMPATIBLE -> OpenAICompatAdapter(descriptor, key, base, model)
            ProviderProtocol.ANTHROPIC_MESSAGES -> AnthropicMessagesAdapter(descriptor, key, model)
        }
    }
}

private fun estimateCost(providerId: String, modelId: String, inTok: Int?, outTok: Int?): Double? {
    if (inTok == null || outTok == null) return null
    val (inPerM, outPerM) = when {
        providerId in setOf("nvidia_build", "custom_openai") || modelId.endsWith(":free") -> 0.0 to 0.0
        modelId.contains("flash-lite") -> 0.15 to 0.60
        modelId.contains("haiku") -> 0.10 to 0.50
        modelId.contains("4.1-mini") -> 0.40 to 1.60
        modelId.contains("qwen3-vl") -> 0.30 to 0.90
        else -> return null
    }
    return (inTok * inPerM + outTok * outPerM) / 1_000_000.0
}
