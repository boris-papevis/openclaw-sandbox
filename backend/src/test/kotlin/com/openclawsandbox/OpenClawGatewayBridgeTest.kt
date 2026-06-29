package com.openclawsandbox

import com.openclawsandbox.chat.parseOpenClawReply
import kotlin.test.Test
import kotlin.test.assertEquals

class OpenClawGatewayBridgeTest {
    @Test
    fun `parses chat completion message content`() {
        val text = parseOpenClawReply(
            """{"choices":[{"message":{"role":"assistant","content":"HELLO"}}]}""",
        )

        assertEquals("HELLO", text)
    }

    @Test
    fun `parses array content parts`() {
        val text = parseOpenClawReply(
            """{"choices":[{"message":{"role":"assistant","content":[{"type":"text","text":"HEL"},{"type":"text","text":"LO"}]}}]}""",
        )

        assertEquals("HELLO", text)
    }

    @Test
    fun `surfaces provider error message`() {
        val text = parseOpenClawReply(
            """{"error":{"message":"402 Insufficient credits"}}""",
        )

        assertEquals("402 Insufficient credits", text)
    }
}
