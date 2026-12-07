package com.example.model

enum class AiProvider(
    val displayName: String,
    val shortLabel: String,
    val defaultModel: String,
    val availableModels: List<String>,
    val requiresApiKey: Boolean,
    val description: String,
    val endpointHint: String
) {
    GEMINI_FIREBASE(
        displayName = "Google Gemini (Firebase AI)",
        shortLabel = "Gemini Built-in",
        defaultModel = "gemini-4-hydrogen",
        availableModels = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash"),
        requiresApiKey = false,
        description = "Análise multimodal nativa via Firebase AI Logic (App Check), sem necessidade de chave manual.",
        endpointHint = "Firebase AI Logic • App Check"
    ),
    GEMINI_API(
        displayName = "Google Gemini API (Chave Própria)",
        shortLabel = "Gemini API",
        defaultModel = "gemini-2.5-flash",
        availableModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.5-flash-lite"),
        requiresApiKey = true,
        description = "Conexão direta com a API do Google AI Studio utilizando sua própria chave.",
        endpointHint = "generativelanguage.googleapis.com"
    ),
    OPENAI(
        displayName = "OpenAI API",
        shortLabel = "OpenAI",
        defaultModel = "gpt-4o-mini",
        availableModels = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "o4-mini"),
        requiresApiKey = true,
        description = "Análise visual de quadros e transcrição inteligente com GPT + Whisper.",
        endpointHint = "api.openai.com/v1"
    ),
    GROK(
        displayName = "Grok API (xAI)",
        shortLabel = "Grok xAI",
        defaultModel = "grok-3-mini",
        availableModels = listOf("grok-3-mini", "grok-3", "grok-2-vision-1212"),
        requiresApiKey = true,
        description = "Identificação de humor, tendências virais e ganchos dinâmicos via xAI.",
        endpointHint = "api.x.ai/v1"
    ),
    DEEPSEEK(
        displayName = "DeepSeek API",
        shortLabel = "DeepSeek",
        defaultModel = "deepseek-chat",
        availableModels = listOf("deepseek-chat", "deepseek-reasoner"),
        requiresApiKey = true,
        description = "Raciocínio estruturado de alta eficiência para roteiros e cortes.",
        endpointHint = "api.deepseek.com"
    ),
    ANTHROPIC(
        displayName = "Anthropic Claude API",
        shortLabel = "Claude",
        defaultModel = "claude-sonnet-4-20250514",
        availableModels = listOf("claude-sonnet-4-20250514", "claude-3-5-haiku-20241022"),
        requiresApiKey = true,
        description = "Análise multimodal e precisão semântica com modelos Claude.",
        endpointHint = "api.anthropic.com/v1"
    );

    companion object {
        fun fromRaw(raw: String): AiProvider =
            entries.firstOrNull { it.name == raw } ?: GEMINI_FIREBASE
    }
}

data class ApiConfiguration(
    val selectedProvider: AiProvider = AiProvider.GEMINI_FIREBASE,
    val selectedModels: Map<AiProvider, String> = AiProvider.entries.associateWith { it.defaultModel },
    val apiKeys: Map<AiProvider, String> = emptyMap()
) {
    val activeModel: String
        get() = selectedModels[selectedProvider] ?: selectedProvider.defaultModel

    val activeApiKey: String
        get() = apiKeys[selectedProvider].orEmpty()

    fun hasKeyFor(provider: AiProvider): Boolean =
        !provider.requiresApiKey || !apiKeys[provider].isNullOrBlank()
}

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val provider: AiProvider, val message: String, val latencyMs: Long) : ConnectionTestState
    data class Error(val provider: AiProvider, val message: String) : ConnectionTestState
}
