package com.example.ai

/**
 * The AI backend that powers the agent when Firebase AI Logic is unavailable.
 * Gemini stays the first/default provider; Groq and OpenRouter are free
 * alternatives so the app is not useless when Gemini is overloaded or down.
 *
 * Keys are always entered by the user inside the app and stored in DataStore —
 * no key is ever baked into the APK or the build.
 */
enum class AiProvider(
    val id: String,
    val displayName: String,
    /** Where the user gets a free key for this provider. */
    val keyUrl: String,
    /** Placeholder shown in the key field, e.g. "gsk_...". */
    val keyPlaceholder: String,
    /** OpenAI-compatible chat-completions config, or null for Gemini. */
    val openAiConfig: OpenAiCompatiblePlanner.ProviderConfig?
) {
    GEMINI(
        id = "gemini",
        displayName = "Gemini",
        keyUrl = "https://aistudio.google.com/apikey",
        keyPlaceholder = "AIza...",
        openAiConfig = null
    ),
    GROQ(
        id = "groq",
        displayName = "Groq",
        keyUrl = "https://console.groq.com/keys",
        keyPlaceholder = "gsk_...",
        openAiConfig = OpenAiCompatiblePlanner.ProviderConfig(
            baseUrl = "https://api.groq.com/openai/v1",
            // Vision-capable free model (Nov 2026). Do NOT use
            // llama-3.3-70b-versatile / llama-3.1-8b-instant: shut down
            // for free users in Aug 2026. gpt-oss models are text-only.
            model = "qwen/qwen3.8-27b",
            supportsVision = true
        )
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        keyUrl = "https://openrouter.ai/keys",
        keyPlaceholder = "sk-or-...",
        openAiConfig = OpenAiCompatiblePlanner.ProviderConfig(
            baseUrl = "https://openrouter.ai/api/v1",
            // Router that picks a free model automatically; the free list
            // rotates, so a fixed model name would go stale. Text-only:
            // the router may pick a text-only model, so no screenshot is
            // sent — the prompt already carries the page snapshot.
            model = "openrouter/free",
            supportsVision = false
        )
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.find { it.id == id } ?: GEMINI
    }
}
