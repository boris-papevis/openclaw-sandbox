package com.openclawsandbox.session

import java.time.Instant

enum class SessionStatus {
    CREATED,
    STARTING,
    READY,
    STOPPING,
    STOPPED,
    EXPIRED,
    FAILED;

    val isActive: Boolean
        get() = this == CREATED || this == STARTING || this == READY
}

data class Session(
    val id: String,
    val clientId: String,
    val status: SessionStatus,
    val containerId: String?,
    val gatewayPort: Int?,
    val gatewayToken: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val readyAt: Instant?,
    val stoppedAt: Instant?,
    val expiresAt: Instant?,
)
