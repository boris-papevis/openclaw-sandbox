package com.openclawsandbox.http

import com.openclawsandbox.chat.OpenClawGatewayBridge
import com.openclawsandbox.session.Session
import com.openclawsandbox.session.SessionRepository
import com.openclawsandbox.session.SessionStatus
import io.ktor.http.ContentType
import io.ktor.http.Cookie
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import java.util.UUID

fun Route.sessionRoutes(
    sessions: SessionRepository,
    providerConfigured: () -> Boolean,
    maxActiveSessions: () -> Int = { Int.MAX_VALUE },
    isSessionRunning: (String) -> Boolean = { true },
    startSession: (Session) -> Result<Session> = { Result.success(it) },
    stopSession: (String) -> Session? = { sessions.markStopped(it) },
) {
    get("/api/sessions/current") {
        val clientId = call.request.cookies[CLIENT_COOKIE]
        val session = clientId?.let { id -> sessions.list().firstOrNull { it.clientId == id && it.status.isActive } }
        if (session == null) {
            call.respondJson(HttpStatusCode.NotFound, "{\"error\":\"session_not_found\"}")
            return@get
        }
        if (!isSessionRunning(session.id)) {
            sessions.markStopped(session.id)
            call.respondJson(HttpStatusCode.NotFound, "{\"error\":\"session_not_found\"}")
            return@get
        }
        call.respondJson(session.toJson())
    }

    post("/api/sessions/current") {
        if (!providerConfigured()) {
            call.respondJson(HttpStatusCode.Conflict, "{\"error\":\"provider_not_configured\"}")
            return@post
        }

        val clientId = call.getOrSetClientId()
        val activeSessions = sessions.list(500).filter { it.status.isActive }
        val current = activeSessions.firstOrNull { it.clientId == clientId }
        if (current != null) {
            call.respondJson(current.toJson())
            return@post
        }

        if (activeSessions.size >= maxActiveSessions()) {
            call.respondJson(HttpStatusCode.TooManyRequests, "{\"error\":\"too_many_active_sessions\"}")
            return@post
        }

        val created = sessions.getOrCreateActive(clientId)
        val started = startSession(created)
        if (started.isFailure) {
            call.respondJson(
                HttpStatusCode.InternalServerError,
                "{\"error\":\"runtime_start_failed\",\"message\":\"${started.exceptionOrNull()?.message.orEmpty().escapeJson()}\"}",
            )
            return@post
        }
        call.respondJson(HttpStatusCode.Created, started.getOrThrow().toJson())
    }

    post("/api/sessions/{id}/stop") {
        val sessionId = call.parameters["id"]
        val clientId = call.request.cookies[CLIENT_COOKIE]
        val active = sessions.list(500).firstOrNull { it.id == sessionId && it.clientId == clientId && it.status.isActive }
        if (sessionId == null || active == null) {
            call.respondJson(HttpStatusCode.NotFound, "{\"error\":\"session_not_found\"}")
            return@post
        }

        val stopped = stopSession(sessionId)
        call.respondJson((stopped ?: active).toJson())
    }

    webSocket("/api/sessions/{id}/chat") {
        val sessionId = call.parameters["id"]
        val clientId = call.request.cookies[CLIENT_COOKIE]
        val session = sessions.list(500).firstOrNull { it.id == sessionId && it.clientId == clientId }
        if (session == null || session.status != SessionStatus.READY) {
            send(Frame.Text("{\"type\":\"error\",\"message\":\"session_not_ready\"}"))
            close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "session_not_ready"))
            return@webSocket
        }

        val port = session.gatewayPort
        val token = session.gatewayToken
        if (port == null || token.isNullOrBlank()) {
            send(Frame.Text("{\"type\":\"error\",\"message\":\"gateway_not_available\"}"))
            close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "gateway_not_available"))
            return@webSocket
        }

        runCatching { OpenClawGatewayBridge(port, token) { sessions.touch(session.id) }.run(this) }
            .onFailure { send(Frame.Text("{\"type\":\"error\",\"message\":\"${it.message.orEmpty().escapeJson()}\"}")) }
    }
}

private const val CLIENT_COOKIE = "client_id"

private fun io.ktor.server.application.ApplicationCall.getOrSetClientId(): String {
    request.cookies[CLIENT_COOKIE]?.takeIf { it.isNotBlank() }?.let { return it }
    val clientId = UUID.randomUUID().toString()
    response.cookies.append(Cookie(CLIENT_COOKIE, clientId, path = "/", httpOnly = true, extensions = mapOf("SameSite" to "Lax")))
    return clientId
}

private suspend fun io.ktor.server.application.ApplicationCall.respondJson(json: String) =
    respondText(json, ContentType.Application.Json)

private suspend fun io.ktor.server.application.ApplicationCall.respondJson(status: HttpStatusCode, json: String) =
    respondText(json, ContentType.Application.Json, status)

private fun Session.toJson(): String =
    """
    {"id":"$id","status":"${status.name}","containerId":${containerId.jsonOrNull()},"createdAt":"$createdAt","updatedAt":"$updatedAt","readyAt":${readyAt?.toString().jsonOrNull()},"stoppedAt":${stoppedAt?.toString().jsonOrNull()},"expiresAt":${expiresAt?.toString().jsonOrNull()}}
    """.trimIndent()

private fun String?.jsonOrNull(): String = this?.let { "\"${it.escapeJson()}\"" } ?: "null"

private fun String.escapeJson(): String = buildString(length) {
    for (char in this@escapeJson) {
        when (char) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(char)
        }
    }
}
