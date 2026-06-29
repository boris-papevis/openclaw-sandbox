package com.openclawsandbox.cleanup

import java.time.Duration
import java.time.Instant

data class CleanupPolicy(
    val hardTtl: Duration,
    val idleTtl: Duration,
) {
    fun decide(
        createdAt: Instant,
        lastActivityAt: Instant?,
        now: Instant = Instant.now(),
    ): CleanupDecision {
        if (!now.isBefore(createdAt.plus(hardTtl))) {
            return CleanupDecision.Stop(CleanupReason.HardTtl)
        }

        val activityAt = lastActivityAt ?: createdAt
        if (!now.isBefore(activityAt.plus(idleTtl))) {
            return CleanupDecision.Stop(CleanupReason.IdleTtl)
        }

        return CleanupDecision.Keep
    }
}

sealed interface CleanupDecision {
    data object Keep : CleanupDecision
    data class Stop(val reason: CleanupReason) : CleanupDecision
}

enum class CleanupReason {
    HardTtl,
    IdleTtl,
}
