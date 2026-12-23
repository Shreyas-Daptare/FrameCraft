package com.framecraft.core.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CompositionCrop(
    val label: String,
    @SerialName("aspect_ratio") val aspectRatio: String = "3:4",
    @SerialName("box_2d") val box2d: List<Int>, // [ymin, xmin, ymax, xmax] normalized 0..1000
    @SerialName("composition_rule") val compositionRule: String = "rule_of_thirds",
    @SerialName("recommended_lens") val recommendedLens: String = "1x",
    val confidence: Float = 0.8f,
    val tip: String = "",
)

@Serializable
data class CompositionResponse(
    val crops: List<CompositionCrop> = emptyList(),
)

data class ScanResult(
    val crops: List<CompositionCrop>,
    val providerId: String,
    val modelId: String,
    val latencyMs: Long,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val estimatedCostUsd: Double? = null,
)

enum class ProviderProtocol {
    FRAME_AI_COMING_SOON,
    GEMINI_NATIVE,
    OPENAI_COMPATIBLE,
    ANTHROPIC_MESSAGES,
}

enum class ProviderTier { MANAGED_CLOUD, FREE_BYOK, PAID_BYOK, LOCAL_SELF_HOSTED }

@Serializable
data class ProviderDescriptor(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val protocol: ProviderProtocol,
    val tier: ProviderTier,
    val defaultBaseUrl: String,
    val defaultModelId: String,
    val requiresApiKey: Boolean = true,
    val isComingSoon: Boolean = false,
    val badgeText: String? = null,
    val warningNote: String? = null,
    val signupUrl: String? = null,
    val pricingHint: String = "",
    val supportsCustomBaseUrl: Boolean = false,
)

enum class ProviderErrorKind {
    OFFLINE,
    TIMEOUT,
    SSL,
    INVALID_API_KEY,
    ACCESS_DENIED,
    MODEL_UNAVAILABLE,
    RATE_LIMITED,
    SAFETY_UNAVAILABLE,
    PROVIDER_UNAVAILABLE,
    BAD_REQUEST,
    EMPTY_RESPONSE,
    COMING_SOON,
    UNKNOWN,
}

data class ProviderError(
    val kind: ProviderErrorKind,
    val title: String,
    val message: String,
    val openSettingsSuggested: Boolean = false,
)

class ProviderException(
    val error: ProviderError,
    cause: Throwable? = null,
) : RuntimeException(error.message, cause)

interface VisionCompositionProvider {
    val descriptor: ProviderDescriptor
    suspend fun scanScene(
        jpegBytes: ByteArray,
        aspectRatio: String,
        availableZoomStops: List<String>,
    ): Result<ScanResult>

    suspend fun testConnection(): Result<String>

    /** Dynamically fetches available model IDs from the provider (no hardcoded lists). */
    suspend fun fetchModels(): Result<List<String>> = Result.failure(
        ProviderException(
            ProviderError(
                kind = ProviderErrorKind.MODEL_UNAVAILABLE,
                title = "Model list unavailable",
                message = "${descriptor.displayName} does not expose a model list here. Enter a model ID manually.",
            ),
        ),
    )
}

object ProviderCatalog {
    const val SYSTEM_PROMPT = """You are an expert photography composition coach.
Analyze the scene and propose 1 to 2 compelling tighter crop compositions inside the image.
Return STRICT JSON ONLY (no markdown fences, no commentary) matching:
{
  "crops": [
    {
      "label": "short subject title",
      "aspect_ratio": "3:4",
      "box_2d": [ymin, xmin, ymax, xmax],
      "composition_rule": "rule_of_thirds | leading_lines | natural_framing | symmetry | negative_space",
      "recommended_lens": "0.5x | 1x | 2x | 3x",
      "confidence": 0.0,
      "tip": "max 10 word coaching cue"
    }
  ]
}
Rules:
- box_2d uses normalized integers 0..1000 (origin top-left).
- ymin < ymax and xmin < xmax.
- Area between 6% and 88% of the frame.
- Match the requested aspect ratio closely."""

    val FRAME_AI = ProviderDescriptor(
        id = "frame_ai",
        displayName = "FrameAI Cloud",
        subtitle = "No API key needed · Our composition-trained vision model",
        protocol = ProviderProtocol.FRAME_AI_COMING_SOON,
        tier = ProviderTier.MANAGED_CLOUD,
        defaultBaseUrl = "",
        defaultModelId = "framecraft-comp-v1",
        requiresApiKey = false,
        isComingSoon = true,
        badgeText = "COMING SOON",
        pricingHint = "Zero image retention",
    )

    val all: List<ProviderDescriptor> = listOf(
        FRAME_AI,
        ProviderDescriptor(
            id = "gemini_ai_studio",
            displayName = "Google AI Studio (Gemini)",
            subtitle = "Best default · Free tier (no card) & native 0–1000 boxes",
            protocol = ProviderProtocol.GEMINI_NATIVE,
            tier = ProviderTier.FREE_BYOK,
            defaultBaseUrl = "https://generativelanguage.googleapis.com",
            defaultModelId = "gemini-3.5-flash-lite",
            badgeText = "RECOMMENDED",
            warningNote = "Free tier may allow Google to use prompts/images to improve products outside EEA/UK. Upgrade to Paid tier for zero-training privacy.",
            signupUrl = "https://aistudio.google.com/apikey",
            pricingHint = "Free tier / ~\$0.00013–\$0.00056 per scan paid",
        ),
        ProviderDescriptor(
            id = "openrouter",
            displayName = "OpenRouter",
            subtitle = "One key for Qwen3-VL, Gemini, Claude & 25+ :free vision models",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            tier = ProviderTier.FREE_BYOK,
            defaultBaseUrl = "https://openrouter.ai/api/v1",
            defaultModelId = "qwen/qwen3-vl-32b-instruct",
            badgeText = "MULTI-MODEL",
            signupUrl = "https://openrouter.ai/keys",
            pricingHint = ":free pool \$0 (50/day) · Qwen3-VL ~\$0.0003/scan",
            supportsCustomBaseUrl = true,
        ),
        ProviderDescriptor(
            id = "nvidia_build",
            displayName = "NVIDIA Build (NIM)",
            subtitle = "Free dev prototyping via integrate.api.nvidia.com (~40 RPM)",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            tier = ProviderTier.FREE_BYOK,
            defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
            defaultModelId = "nvidia/nemotron-3.5-super-vl-120b-a12b",
            warningNote = "Free hosted tier is non-commercial prototyping only; occasional transient safety-filter 503s may occur.",
            signupUrl = "https://build.nvidia.com/",
            pricingHint = "Free dev rate limits (~40 RPM)",
        ),
        ProviderDescriptor(
            id = "opencode_go",
            displayName = "OpenCode Go",
            subtitle = "Use your personal OpenCode Go API key",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            tier = ProviderTier.PAID_BYOK,
            defaultBaseUrl = "https://opencode.ai/inference/go/v1",
            defaultModelId = "gemini-4-argon",
            signupUrl = "https://opencode.ai/console",
            pricingHint = "Included in your Go rolling 5-hr quota",
            supportsCustomBaseUrl = true,
        ),
        ProviderDescriptor(
            id = "openai",
            displayName = "OpenAI",
            subtitle = "Strict JSON schema · Use gpt-4.1-mini or gpt-5-mini",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            tier = ProviderTier.PAID_BYOK,
            defaultBaseUrl = "https://api.openai.com/v1",
            defaultModelId = "gpt-4.1-mini",
            warningNote = "Avoid gpt-4o-mini with detail='high' — its 33.33x legacy tile multiplier costs ~5x more than gpt-4.1-mini!",
            signupUrl = "https://platform.openai.com/api-keys",
            pricingHint = "~\$0.00063–\$0.00081 per scan",
        ),
        ProviderDescriptor(
            id = "anthropic",
            displayName = "Anthropic Claude",
            subtitle = "Great aesthetic coaching · Claude Haiku 5.5 / Sonnet 5.5",
            protocol = ProviderProtocol.ANTHROPIC_MESSAGES,
            tier = ProviderTier.PAID_BYOK,
            defaultBaseUrl = "https://api.anthropic.com",
            defaultModelId = "claude-haiku-5-5",
            signupUrl = "https://console.anthropic.com/settings/keys",
            pricingHint = "~\$0.000194 per scan (Haiku 5.5)",
        ),
        ProviderDescriptor(
            id = "groq",
            displayName = "Groq (LPU)",
            subtitle = "Fastest raw TTFT (~100–250 ms) · Llama 4 Scout/Maverick",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            tier = ProviderTier.PAID_BYOK,
            defaultBaseUrl = "https://api.groq.com/openai/v1",
            defaultModelId = "meta-llama/llama-4-scout-17b-16e-instruct",
            warningNote = "Lower fine-grained bounding-box accuracy than Qwen3-VL / Gemini.",
            signupUrl = "https://console.groq.com/keys",
            pricingHint = "~\$0.00018–\$0.00043 per scan",
        ),
        ProviderDescriptor(
            id = "together",
            displayName = "Together AI",
            subtitle = "Open-weight Qwen3-VL with constrained JSON decoding",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            tier = ProviderTier.PAID_BYOK,
            defaultBaseUrl = "https://api.together.xyz/v1",
            defaultModelId = "Qwen/Qwen3-VL-32B-Instruct",
            signupUrl = "https://api.together.ai/",
            pricingHint = "~\$0.00027–\$0.00046 per scan",
        ),
        ProviderDescriptor(
            id = "custom_openai",
            displayName = "Custom / Ollama / LM Studio",
            subtitle = "Any OpenAI-compatible HTTPS endpoint (Tailscale Serve recommended)",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            tier = ProviderTier.LOCAL_SELF_HOSTED,
            defaultBaseUrl = "https://your-host.ts.net/v1",
            defaultModelId = "qwen3-vl:4b",
            requiresApiKey = false,
            warningNote = "API 37+ requires local network permission for LAN IPs. Prefer HTTPS via Tailscale Serve.",
            pricingHint = "\$0 (self-hosted)",
            supportsCustomBaseUrl = true,
        ),
    )

    fun byId(id: String): ProviderDescriptor = all.firstOrNull { it.id == id } ?: all[1]
}
