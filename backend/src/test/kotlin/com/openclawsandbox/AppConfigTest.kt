package com.openclawsandbox

import com.openclawsandbox.config.AppConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppConfigTest {
    @Test
    fun `uses safe defaults when env is empty`() {
        val config = AppConfig.fromEnv(emptyMap())

        assertEquals("127.0.0.1", config.host)
        assertEquals(8080, config.port)
        assertEquals(3, config.maxActiveSessions)
        assertEquals("ghcr.io/openclaw/openclaw@sha256:af7ea052cf216f581fb18fabada01552356c53717461c0399b623cba7ecad4b1", config.openClawImage)
        assertFalse(config.providers.anyConfigured)
    }

    @Test
    fun `parses configured values and provider presence`() {
        val config = AppConfig.fromEnv(
            mapOf(
                "HOST" to "0.0.0.0",
                "PORT" to "9090",
                "ADMIN_TOKEN" to " secret ",
                "MAX_ACTIVE_SESSIONS" to "7",
                "SESSION_HARD_TTL_MINUTES" to "120",
                "SESSION_IDLE_TTL_MINUTES" to "15",
                "OPENCLAW_IMAGE" to "openclaw:test",
                "ANTHROPIC_API_KEY" to " key ",
                "OPENAI_API_KEY" to "   ",
            ),
        )

        assertEquals("0.0.0.0", config.host)
        assertEquals(9090, config.port)
        assertEquals("secret", config.adminToken)
        assertEquals(7, config.maxActiveSessions)
        assertEquals(120, config.sessionHardTtl.toMinutes())
        assertEquals(15, config.sessionIdleTtl.toMinutes())
        assertEquals("openclaw:test", config.openClawImage)
        assertFalse(config.providers.openAi)
        assertTrue(config.providers.anthropic)
        assertFalse(config.providers.openRouter)
        assertTrue(config.providers.anyConfigured)
    }

    @Test
    fun `rejects non-positive integer config`() {
        assertFailsWith<IllegalArgumentException> {
            AppConfig.fromEnv(mapOf("PORT" to "0"))
        }
    }
}
