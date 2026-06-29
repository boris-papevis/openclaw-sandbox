package com.openclawsandbox

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains

class OpenClawReadinessTest {
    @Test
    fun `reports provider quota failures from gateway response`() {
        val message = openClawReadinessFailureMessage(
            402,
            """{"error":{"message":"402 Insufficient credits"}}""",
            IOException("Unexpected end of file from server"),
        )

        assertContains(message, "provider quota or rate limit")
        assertContains(message, "HTTP 402")
        assertContains(message, "Insufficient credits")
    }

    @Test
    fun `reports gateway auth failures`() {
        val message = openClawReadinessFailureMessage(401, "bad token", null)

        assertContains(message, "gateway authentication/configuration failed")
        assertContains(message, "HTTP 401")
    }

    @Test
    fun `falls back to connection error when gateway never responds`() {
        val message = openClawReadinessFailureMessage(null, null, IOException("connection refused"))

        assertContains(message, "OpenClaw Gateway did not become HTTP-ready")
        assertContains(message, "connection refused")
    }
}
