package com.openclawsandbox.provider

data class ProviderStatusItem(
    val id: String,
    val label: String,
    val envVar: String,
    val configured: Boolean,
    val status: String,
)

data class ProviderStatusReport(
    val providers: List<ProviderStatusItem>,
    val anyConfigured: Boolean,
)

object ProviderStatusModel {
    private val providers = listOf(
        ProviderDefinition("openai", "OpenAI / Codex", "OPENAI_API_KEY"),
        ProviderDefinition("anthropic", "Anthropic / Claude", "ANTHROPIC_API_KEY"),
        ProviderDefinition("openrouter", "OpenRouter", "OPENROUTER_API_KEY"),
    )

    fun fromEnvironment(env: Map<String, String?> = System.getenv()): ProviderStatusReport {
        val statuses = providers.map { provider ->
            val configured = !env[provider.envVar].isNullOrBlank()
            ProviderStatusItem(
                id = provider.id,
                label = provider.label,
                envVar = provider.envVar,
                configured = configured,
                status = if (configured) "configured" else "missing",
            )
        }

        return ProviderStatusReport(
            providers = statuses,
            anyConfigured = statuses.any { it.configured },
        )
    }

    private data class ProviderDefinition(
        val id: String,
        val label: String,
        val envVar: String,
    )
}
