package com.openclawsandbox.docker

import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlin.io.path.absolute

class OpenClawRuntimeManager(
    private val docker: DockerCli = DockerCli(),
    private val dataDir: Path = System.getenv("OPENCLAW_SANDBOX_DATA_DIR")?.takeIf { it.isNotBlank() }?.let { Path.of(it) } ?: Path.of("data"),
    private val image: String = System.getenv("OPENCLAW_IMAGE")?.takeIf { it.isNotBlank() }
        ?: "ghcr.io/openclaw/openclaw@sha256:af7ea052cf216f581fb18fabada01552356c53717461c0399b623cba7ecad4b1",
    private val memoryLimit: String = System.getenv("OPENCLAW_MEMORY")?.takeIf { it.isNotBlank() } ?: "1g",
    private val cpuLimit: String = System.getenv("OPENCLAW_CPUS")?.takeIf { it.isNotBlank() } ?: "1",
    private val processLimit: Int = System.getenv("OPENCLAW_PIDS_LIMIT")?.toIntOrNull() ?: 256,
    private val model: String = System.getenv("OPENCLAW_MODEL")?.takeIf { it.isNotBlank() }
        ?: "openrouter/deepseek/deepseek-chat",
) {
    fun isDockerAvailable(): Boolean = docker.checkAvailable().ok

    fun start(request: StartOpenClawRequest): StartedOpenClawRuntime {
        val safeSessionId = safeId(request.sessionId)
        val stateDir = dataDir.resolve("openclaw").resolve(safeSessionId).absolute()
        val workspace = stateDir.resolve("workspace")
        Files.createDirectories(workspace)
        writeOpenClawConfig(stateDir)

        val name = containerName(safeSessionId)
        val result = docker.runDetached(runArgs(request, safeSessionId, stateDir, name))
        if (!result.ok) {
            throw OpenClawRuntimeException("Failed to start OpenClaw container $name: ${result.stderr.ifBlank { result.stdout }}")
        }

        return StartedOpenClawRuntime(
            sessionId = safeSessionId,
            containerName = name,
            containerId = result.stdout.trim(),
            workspace = workspace,
            gatewayHostPort = request.gatewayHostPort,
        )
    }

    fun stop(sessionId: String): DockerCli.Result {
        val name = containerName(safeId(sessionId))
        val stopped = docker.stop(name)
        return if (stopped.ok) docker.rm(name) else docker.rmForce(name)
    }

    fun removeContainer(container: String): DockerCli.Result = docker.rmForce(container)

    fun workspace(sessionId: String): Path = dataDir.resolve("openclaw").resolve(safeId(sessionId)).resolve("workspace").absolute()

    fun snapshot(sessionId: String): Path = dataDir.resolve("snapshots").resolve("${safeId(sessionId)}.tar.gz").absolute()

    fun isRunning(sessionId: String): Boolean =
        docker.inspectRunning(containerName(safeId(sessionId))).stdout.trim() == "true"

    fun listManagedContainers(): List<ManagedOpenClawContainer> {
        val result = docker.listManagedContainersByLabel()
        if (!result.ok || result.stdout.isBlank()) return emptyList()
        return result.stdout.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3) return@mapNotNull null
            ManagedOpenClawContainer(
                id = parts[0],
                name = parts[1],
                status = parts[2],
                labels = parts.getOrNull(3).orEmpty(),
            )
        }.toList()
    }

    private fun runArgs(request: StartOpenClawRequest, safeSessionId: String, stateDir: Path, name: String): List<String> = buildList {
        addAll(
            listOf(
                "--name", name,
                "--label", "openclaw_sandbox.managed=true",
                "--label", "openclaw_sandbox.session_id=$safeSessionId",
                "--label", "openclaw_sandbox.created_at=${Instant.now()}",
                "--memory", memoryLimit,
                "--cpus", cpuLimit,
                "--pids-limit", processLimit.toString(),
                "--volume", "${stateDir}:/home/node/.openclaw",
                // prototype: local-only shortcut; production should avoid passing secrets in process args.
                "--env", "OPENCLAW_GATEWAY_TOKEN=${request.gatewayToken}",
                "--env", "OPENCLAW_WORKSPACE_DIR=/home/node/.openclaw/workspace",
            ),
        )

        request.gatewayHostPort?.let { port -> addAll(listOf("--publish", "127.0.0.1:$port:18789")) }

        request.providerEnv
            .filterKeys { it in allowedProviderEnv }
            .filterValues { it.isNotBlank() }
            .forEach { (key, value) ->
                // prototype: local-only shortcut; production should pass provider secrets outside argv.
                addAll(listOf("--env", "$key=$value"))
            }

        addAll(listOf(image, "node", "dist/index.js", "gateway", "--bind", "lan", "--port", "18789"))
    }

    private fun writeOpenClawConfig(stateDir: Path) {
        val escaped = model.replace("\\", "\\\\").replace("\"", "\\\"")
        Files.writeString(
            stateDir.resolve("openclaw.json"),
            """
            {
              "gateway": {
                "mode": "local",
                "bind": "lan",
                "auth": { "mode": "token", "token": "${'$'}{OPENCLAW_GATEWAY_TOKEN}" },
                "http": { "endpoints": { "chatCompletions": { "enabled": true } } }
              },
              "agents": {
                "defaults": {
                  "model": { "primary": "$escaped" },
                  "models": { "$escaped": {} }
                }
              }
            }
            """.trimIndent(),
        )
    }

    private fun containerName(sessionId: String): String = "openclaw-sandbox-session-$sessionId"

    private fun safeId(raw: String): String = raw
        .lowercase()
        .map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '-' }
        .joinToString("")
        .trim('-')
        .take(48)
        .ifBlank { throw IllegalArgumentException("sessionId must contain at least one letter or digit") }

    private companion object {
        val allowedProviderEnv = setOf("OPENAI_API_KEY", "ANTHROPIC_API_KEY", "OPENROUTER_API_KEY")
    }
}

data class StartOpenClawRequest(
    val sessionId: String,
    val gatewayToken: String,
    val gatewayHostPort: Int? = null,
    val providerEnv: Map<String, String> = emptyMap(),
)

data class StartedOpenClawRuntime(
    val sessionId: String,
    val containerName: String,
    val containerId: String,
    val workspace: Path,
    val gatewayHostPort: Int?,
)

data class ManagedOpenClawContainer(
    val id: String,
    val name: String,
    val status: String,
    val labels: String,
)

class OpenClawRuntimeException(message: String) : RuntimeException(message)
