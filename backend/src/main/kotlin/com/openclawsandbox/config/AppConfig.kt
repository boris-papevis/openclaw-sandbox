package com.openclawsandbox.config

import java.time.Duration

data class AppConfig(
    val host: String,
    val port: Int,
    val adminToken: String?,
    val maxActiveSessions: Int,
    val sessionHardTtl: Duration,
    val sessionIdleTtl: Duration,
    val openClawImage: String,
    val providers: ProviderEnv,
) {
    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): AppConfig = AppConfig(
            host = env.text("HOST", "127.0.0.1"),
            port = env.positiveInt("PORT", 8080),
            adminToken = env.textOrNull("ADMIN_TOKEN"),
            maxActiveSessions = env.positiveInt("MAX_ACTIVE_SESSIONS", 3),
            sessionHardTtl = Duration.ofMinutes(env.positiveLong("SESSION_HARD_TTL_MINUTES", 60)),
            sessionIdleTtl = Duration.ofMinutes(env.positiveLong("SESSION_IDLE_TTL_MINUTES", 10)),
            openClawImage = env.text("OPENCLAW_IMAGE", "ghcr.io/openclaw/openclaw@sha256:af7ea052cf216f581fb18fabada01552356c53717461c0399b623cba7ecad4b1"),
            providers = ProviderEnv.fromEnv(env),
        )
    }
}

data class ProviderEnv(
    val openAi: Boolean,
    val anthropic: Boolean,
    val openRouter: Boolean,
) {
    val anyConfigured: Boolean get() = openAi || anthropic || openRouter

    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): ProviderEnv = ProviderEnv(
            openAi = env.hasValue("OPENAI_API_KEY"),
            anthropic = env.hasValue("ANTHROPIC_API_KEY"),
            openRouter = env.hasValue("OPENROUTER_API_KEY"),
        )
    }
}

private fun Map<String, String>.text(name: String, default: String): String =
    textOrNull(name) ?: default

private fun Map<String, String>.textOrNull(name: String): String? =
    this[name]?.trim()?.takeIf { it.isNotEmpty() }

private fun Map<String, String>.hasValue(name: String): Boolean =
    textOrNull(name) != null

private fun Map<String, String>.positiveInt(name: String, default: Int): Int =
    positiveLong(name, default.toLong()).let {
        require(it <= Int.MAX_VALUE) { "$name must fit into Int" }
        it.toInt()
    }

private fun Map<String, String>.positiveLong(name: String, default: Long): Long {
    val raw = textOrNull(name) ?: return default
    val parsed = raw.toLongOrNull() ?: throw IllegalArgumentException("$name must be a positive integer")
    require(parsed > 0) { "$name must be positive" }
    return parsed
}
