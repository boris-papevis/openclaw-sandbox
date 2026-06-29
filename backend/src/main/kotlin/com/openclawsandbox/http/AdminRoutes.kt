package com.openclawsandbox.http

import com.openclawsandbox.config.AppConfig
import com.openclawsandbox.docker.ManagedOpenClawContainer
import com.openclawsandbox.provider.ProviderStatusModel
import com.openclawsandbox.provider.ProviderStatusReport
import com.openclawsandbox.session.Session
import com.openclawsandbox.session.SessionRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.plugins.origin
import io.ktor.server.request.ApplicationRequest
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

fun Route.adminRoutes(
    config: AppConfig,
    sessions: SessionRepository,
    providerStatus: () -> ProviderStatusReport = { ProviderStatusModel.fromEnvironment() },
    containers: () -> List<ManagedOpenClawContainer> = { emptyList() },
    removeContainer: (String) -> Boolean = { false },
) {
    get("/api/admin/status") {
        if (!call.isAdminAllowed(config)) return@get
        val providers = providerStatus()
        val sessionList = sessions.list(500)
        val active = sessionList.count { it.status.isActive }
        val containerList = containers()
        call.respondJson(
            "{\"providers\":${providers.providersJson()},\"anyConfigured\":${providers.anyConfigured},\"sessions\":[${sessionList.joinToString(",") { it.toAdminJson() }}],\"containers\":[${containerList.joinToString(",") { it.toJson() }}],\"activeSessions\":$active,\"maxActiveSessions\":${config.maxActiveSessions}}",
        )
    }

    get("/api/admin/providers") {
        if (!call.isAdminAllowed(config)) return@get
        call.respondJson(providerStatus().toJson())
    }

    get("/api/admin/sessions") {
        if (!call.isAdminAllowed(config)) return@get
        call.respondJson("{\"sessions\":[${sessions.list(500).joinToString(",") { it.toAdminJson() }}]}")
    }

    get("/api/admin/containers") {
        if (!call.isAdminAllowed(config)) return@get
        call.respondJson("{\"containers\":[${containers().joinToString(",") { it.toJson() }}]}")
    }

    post("/api/admin/containers/{id}/remove") {
        if (!call.isAdminAllowed(config)) return@post
        val id = call.parameters["id"]
        if (id.isNullOrBlank()) {
            call.respondJson(HttpStatusCode.BadRequest, "{\"error\":\"container_id_required\"}")
            return@post
        }
        val managed = containers().any { it.id == id || it.name == id || it.id.startsWith(id) }
        if (!managed) {
            call.respondJson(HttpStatusCode.NotFound, "{\"error\":\"managed_container_not_found\"}")
            return@post
        }
        if (!removeContainer(id)) {
            call.respondJson(HttpStatusCode.InternalServerError, "{\"error\":\"container_remove_failed\"}")
            return@post
        }
        call.respondJson("{\"ok\":true}")
    }
}

private suspend fun io.ktor.server.application.ApplicationCall.isAdminAllowed(config: AppConfig): Boolean {
    if (config.host in setOf("127.0.0.1", "localhost", "::1") || request.isLocalhost()) return true

    val expected = config.adminToken
    if (expected.isNullOrBlank()) {
        respondJson(HttpStatusCode.Forbidden, "{\"error\":\"admin_token_required\"}")
        return false
    }

    val actual = request.headers["X-Admin-Token"]
    if (actual == expected) return true

    respondJson(HttpStatusCode.Unauthorized, "{\"error\":\"admin_unauthorized\"}")
    return false
}

private fun ApplicationRequest.isLocalhost(): Boolean = origin.remoteHost in setOf(
    "127.0.0.1",
    "::1",
    "0:0:0:0:0:0:0:1",
    "localhost",
)

private suspend fun io.ktor.server.application.ApplicationCall.respondJson(json: String) =
    respondText(json, ContentType.Application.Json)

private suspend fun io.ktor.server.application.ApplicationCall.respondJson(status: HttpStatusCode, json: String) =
    respondText(json, ContentType.Application.Json, status)

private fun ProviderStatusReport.toJson(): String =
    "{\"anyConfigured\":$anyConfigured,\"providers\":${providersJson()}}"

private fun ProviderStatusReport.providersJson(): String =
    "[${providers.joinToString(",") { provider ->
        "{\"id\":\"${provider.id.escapeJson()}\",\"label\":\"${provider.label.escapeJson()}\",\"envVar\":\"${provider.envVar.escapeJson()}\",\"configured\":${provider.configured},\"status\":\"${provider.status.escapeJson()}\"}"
    }}]"

private fun Session.toAdminJson(): String =
    """
    {"id":"${id.escapeJson()}","clientId":"${clientId.escapeJson()}","status":"${status.name}","containerId":${containerId.jsonOrNull()},"gatewayPort":${gatewayPort ?: "null"},"createdAt":"$createdAt","updatedAt":"$updatedAt","readyAt":${readyAt?.toString().jsonOrNull()},"stoppedAt":${stoppedAt?.toString().jsonOrNull()},"expiresAt":${expiresAt?.toString().jsonOrNull()}}
    """.trimIndent()

private fun ManagedOpenClawContainer.toJson(): String =
    "{\"id\":\"${id.escapeJson()}\",\"name\":\"${name.escapeJson()}\",\"status\":\"${status.escapeJson()}\"}"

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
