package com.openclawsandbox

import com.openclawsandbox.cleanup.CleanupDecision
import com.openclawsandbox.cleanup.CleanupPolicy
import com.openclawsandbox.cleanup.CleanupReason
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class CleanupPolicyTest {
    private val createdAt = Instant.parse("2026-06-21T10:00:00Z")
    private val policy = CleanupPolicy(
        hardTtl = Duration.ofMinutes(60),
        idleTtl = Duration.ofMinutes(10),
    )

    @Test
    fun `keeps session before hard and idle ttl`() {
        val decision = policy.decide(
            createdAt = createdAt,
            lastActivityAt = createdAt.plus(Duration.ofMinutes(5)),
            now = createdAt.plus(Duration.ofMinutes(14)),
        )

        assertEquals(CleanupDecision.Keep, decision)
    }

    @Test
    fun `stops session when idle ttl is reached`() {
        val decision = policy.decide(
            createdAt = createdAt,
            lastActivityAt = createdAt.plus(Duration.ofMinutes(5)),
            now = createdAt.plus(Duration.ofMinutes(15)),
        )

        assertEquals(CleanupDecision.Stop(CleanupReason.IdleTtl), decision)
    }

    @Test
    fun `uses created time as activity when no activity exists`() {
        val decision = policy.decide(
            createdAt = createdAt,
            lastActivityAt = null,
            now = createdAt.plus(Duration.ofMinutes(10)),
        )

        assertEquals(CleanupDecision.Stop(CleanupReason.IdleTtl), decision)
    }

    @Test
    fun `hard ttl wins when both limits are reached`() {
        val decision = policy.decide(
            createdAt = createdAt,
            lastActivityAt = createdAt,
            now = createdAt.plus(Duration.ofMinutes(60)),
        )

        assertEquals(CleanupDecision.Stop(CleanupReason.HardTtl), decision)
    }
}
