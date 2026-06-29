package com.openclawsandbox.docker

import java.io.IOException
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class DockerCli(
    private val binary: String = "docker",
    private val timeout: Duration = Duration.ofSeconds(30),
) {
    data class Result(
        val exitCode: Int?,
        val stdout: String,
        val stderr: String,
        val timedOut: Boolean = false,
    ) {
        val ok: Boolean get() = exitCode == 0 && !timedOut
    }

    fun checkAvailable(): Result = docker("--version")

    fun runDetached(args: List<String>): Result = docker(listOf("run", "--detach") + args)

    fun stop(container: String): Result = docker("stop", container)

    fun rm(container: String): Result = docker("rm", container)

    fun rmForce(container: String): Result = docker("rm", "-f", container)

    fun inspectRunning(container: String): Result =
        docker("inspect", "--format", "{{.State.Running}}", container)

    fun listManagedContainersByLabel(label: String = "openclaw_sandbox.managed=true"): Result =
        docker(
            "ps",
            "--all",
            "--filter",
            "label=$label",
            "--format",
            "{{.ID}}\t{{.Names}}\t{{.Status}}\t{{.Labels}}",
        )

    private fun docker(vararg args: String): Result = docker(args.toList())

    private fun docker(args: List<String>): Result {
        val command = listOf(binary) + args
        return try {
            val process = ProcessBuilder(command).start()
            val stdout = StringBuilder()
            val stderr = StringBuilder()
            val stdoutReader = thread(start = true, isDaemon = true) {
                stdout.append(process.inputStream.bufferedReader().readText())
            }
            val stderrReader = thread(start = true, isDaemon = true) {
                stderr.append(process.errorStream.bufferedReader().readText())
            }

            val finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                process.waitFor(1_000, TimeUnit.MILLISECONDS)
            }
            stdoutReader.join(1_000)
            stderrReader.join(1_000)

            Result(
                exitCode = if (finished) process.exitValue() else null,
                stdout = stdout.toString().trimEnd(),
                stderr = stderr.toString().trimEnd(),
                timedOut = !finished,
            )
        } catch (e: IOException) {
            Result(
                exitCode = null,
                stdout = "",
                stderr = e.message ?: e::class.simpleName.orEmpty(),
            )
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            Result(exitCode = null, stdout = "", stderr = "interrupted")
        }
    }
}
