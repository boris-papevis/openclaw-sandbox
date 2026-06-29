package com.openclawsandbox

import com.openclawsandbox.cleanup.CleanupDecision
import com.openclawsandbox.cleanup.CleanupPolicy
import com.openclawsandbox.cleanup.Snapshot
import com.openclawsandbox.config.AppConfig
import com.openclawsandbox.db.Database
import com.openclawsandbox.docker.OpenClawRuntimeManager
import com.openclawsandbox.docker.StartOpenClawRequest
import com.openclawsandbox.http.adminRoutes
import com.openclawsandbox.http.sessionRoutes
import com.openclawsandbox.provider.ProviderStatusModel
import com.openclawsandbox.session.EventRepository
import com.openclawsandbox.session.SessionRepository
import com.openclawsandbox.session.SessionStatus
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URI
import java.time.Instant
import java.util.UUID
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import kotlinx.serialization.json.Json
import kotlin.concurrent.thread

fun main() {
    val config = AppConfig.fromEnv()
    require(config.host.isLocalBind() || config.adminToken != null) {
        "ADMIN_TOKEN is required when HOST is not localhost"
    }

    embeddedServer(Netty, host = config.host, port = config.port) {
        openClawSandboxModule(config)
    }.start(wait = true)
}

fun Application.openClawSandboxModule(config: AppConfig = AppConfig.fromEnv()) {
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(WebSockets)

    val sessions = SessionRepository { Database.connect().connection }
    val runtimeManager = OpenClawRuntimeManager(image = config.openClawImage)
    reconcileActiveSessions(sessions, runtimeManager)
    startCleanupLoop(config, sessions, runtimeManager)

    routing {
        get("/healthz") {
            call.respondText("""{"status":"ok"}""", ContentType.Application.Json)
        }

        get("/readyz") {
            val dbReady = runCatching { Database.connect().close() }.isSuccess
            val dockerReady = runtimeManager.isDockerAvailable()
            val ready = dbReady && dockerReady && config.providers.anyConfigured
            val body = """{"status":"${if (ready) "ready" else "not_ready"}","db":${dbReady},"docker":${dockerReady},"providerConfigured":${config.providers.anyConfigured}}"""
            call.respondText(
                body,
                ContentType.Application.Json,
                if (ready) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable,
            )
        }

        get("/metrics") {
            call.respondText(metrics(config, sessions, runtimeManager), ContentType.parse("text/plain; version=0.0.4"))
        }

        sessionRoutes(
            sessions = sessions,
            providerConfigured = { config.providers.anyConfigured },
            maxActiveSessions = { config.maxActiveSessions },
            isSessionRunning = { runtimeManager.isRunning(it) },
            startSession = { session ->
                runCatching {
                    recordEvent("session.starting", session.id)
                    sessions.updateStatusAndContainer(session.id, SessionStatus.STARTING, null)
                    val port = freeLocalPort()
                    val token = UUID.randomUUID().toString()
                    sessions.setExpiresAt(session.id, Instant.now().plus(config.sessionHardTtl))
                    val started = runtimeManager.start(
                        StartOpenClawRequest(
                            sessionId = session.id,
                            gatewayToken = token,
                            gatewayHostPort = port,
                            providerEnv = providerEnv(),
                        ),
                    )
                    sessions.updateStatusAndContainer(session.id, SessionStatus.STARTING, started.containerId, port, token)
                    waitForOpenClawGateway(port, token)
                    sessions.updateStatusAndContainer(session.id, SessionStatus.READY, started.containerId, port, token)
                        ?: error("started session disappeared")
                }.onSuccess {
                    recordEvent("session.ready", session.id)
                }.onFailure { error ->
                    runtimeManager.stop(session.id)
                    sessions.updateStatusAndContainer(session.id, SessionStatus.FAILED, session.containerId)
                    recordEvent("session.failed", session.id, mapOf("reason" to error.javaClass.simpleName))
                }
            },
            stopSession = { id ->
                snapshotSession(runtimeManager, id)
                runtimeManager.stop(id)
                sessions.markStopped(id).also { recordEvent("session.stopped", id) }
            },
        )
        adminRoutes(
            config = config,
            sessions = sessions,
            providerStatus = { ProviderStatusModel.fromEnvironment() },
            containers = { runtimeManager.listManagedContainers() },
            removeContainer = { containerId ->
                val removed = runtimeManager.removeContainer(containerId).ok
                if (removed) sessions.markStoppedByContainerId(containerId)
                removed
            },
        )
    }
}

private fun reconcileActiveSessions(sessions: SessionRepository, runtimeManager: OpenClawRuntimeManager) {
    sessions.list(500)
        .filter { it.status.isActive && !runtimeManager.isRunning(it.id) }
        .forEach {
            sessions.markStopped(it.id)
            recordEvent("session.reconciled_stopped", it.id)
        }
}

private fun startCleanupLoop(config: AppConfig, sessions: SessionRepository, runtimeManager: OpenClawRuntimeManager) {
    val policy = CleanupPolicy(config.sessionHardTtl, config.sessionIdleTtl)
    thread(name = "openclaw-sandbox-cleanup", isDaemon = true) {
        while (true) {
            runCatching {
                sessions.list(500).filter { it.status.isActive }.forEach { session ->
                    when (policy.decide(session.createdAt, session.updatedAt)) {
                        CleanupDecision.Keep -> Unit
                        is CleanupDecision.Stop -> {
                            snapshotSession(runtimeManager, session.id)
                            runtimeManager.stop(session.id)
                            sessions.markExpired(session.id)
                            recordEvent("session.expired", session.id)
                        }
                    }
                }
            }
            Thread.sleep(60_000)
        }
    }
}

private fun snapshotSession(runtimeManager: OpenClawRuntimeManager, sessionId: String) {
    runCatching { Snapshot.create(runtimeManager.workspace(sessionId), runtimeManager.snapshot(sessionId)) }
        .onSuccess { output ->
            recordEvent(
                if (output == null) "session.snapshot_skipped" else "session.snapshot_created",
                sessionId,
                mapOf("path" to output?.toString()),
            )
        }
        .onFailure { error -> recordEvent("session.snapshot_failed", sessionId, mapOf("reason" to error.message)) }
}

private fun recordEvent(type: String, sessionId: String? = null, details: Map<String, String?> = emptyMap()) {
    runCatching { Database.connect().use { EventRepository(it.connection).record(type, sessionId, details) } }
}

private fun freeLocalPort(): Int = ServerSocket(0).use { it.localPort }

private fun waitForOpenClawGateway(port: Int, token: String) {
    val deadline = Instant.now().plusSeconds(60)
    var lastStatus: Int? = null
    var lastBody: String? = null
    var lastError: Exception? = null
    while (Instant.now().isBefore(deadline)) {
        try {
            val body = """{"model":"openclaw/default","stream":false,"messages":[{"role":"user","content":"Reply READY"}]}"""
            val connection = URI.create("http://127.0.0.1:$port/v1/chat/completions").toURL().openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Connection", "close")
            connection.doOutput = true
            connection.connectTimeout = 2_000
            connection.readTimeout = 30_000
            connection.outputStream.use { it.write(body.toByteArray()) }
            lastStatus = connection.responseCode
            lastBody = (if (lastStatus in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
            if (lastStatus in 200..299) return
        } catch (e: Exception) {
            lastError = e
        }
        Thread.sleep(1_000)
    }
    throw IllegalStateException(openClawReadinessFailureMessage(lastStatus, lastBody, lastError))
}

internal fun openClawReadinessFailureMessage(status: Int?, body: String?, lastError: Exception?): String {
    val response = listOfNotNull(status?.let { "HTTP $it" }, body?.trim()?.takeIf { it.isNotBlank() }?.take(500))
        .joinToString(": ")
    val cause = when (status) {
        401, 403 -> "gateway authentication/configuration failed"
        402, 429 -> "provider quota or rate limit blocked chat readiness"
        in 500..599 -> "OpenClaw Gateway or provider upstream failed"
        null -> "OpenClaw Gateway did not become HTTP-ready"
        else -> "OpenClaw Gateway chat readiness failed"
    }
    val detail = response.ifBlank { lastError?.message.orEmpty() }
    return if (detail.isBlank()) cause else "$cause: $detail"
}

private fun providerEnv(env: Map<String, String> = System.getenv()): Map<String, String> =
    listOf("OPENAI_API_KEY", "ANTHROPIC_API_KEY", "OPENROUTER_API_KEY")
        .mapNotNull { key -> env[key]?.takeIf { it.isNotBlank() }?.let { key to it } }
        .toMap()

private fun metrics(config: AppConfig, sessions: SessionRepository, runtimeManager: OpenClawRuntimeManager): String = buildString {
    val sessionList = sessions.list(500)
    appendLine("# HELP openclaw_sandbox_provider_configured Provider secret presence from environment")
    appendLine("# TYPE openclaw_sandbox_provider_configured gauge")
    appendLine("openclaw_sandbox_provider_configured{provider=\"openai\"} ${if (config.providers.openAi) 1 else 0}")
    appendLine("openclaw_sandbox_provider_configured{provider=\"anthropic\"} ${if (config.providers.anthropic) 1 else 0}")
    appendLine("openclaw_sandbox_provider_configured{provider=\"openrouter\"} ${if (config.providers.openRouter) 1 else 0}")
    appendLine("openclaw_sandbox_sessions_active ${sessionList.count { it.status.isActive }}")
    appendLine("openclaw_sandbox_sessions_ready ${sessionList.count { it.status == SessionStatus.READY }}")
    appendLine("openclaw_sandbox_sessions_failed ${sessionList.count { it.status == SessionStatus.FAILED }}")
    appendLine("openclaw_sandbox_containers_managed ${runtimeManager.listManagedContainers().size}")
    appendLine("openclaw_sandbox_max_active_sessions ${config.maxActiveSessions}")
}

private fun String.isLocalBind(): Boolean = this == "127.0.0.1" || this == "localhost" || this == "::1"
