package com.openclawsandbox.cleanup

import java.nio.file.Files
import java.nio.file.Path

object Snapshot {
    fun create(workspace: Path, output: Path): Path? {
        if (!Files.isDirectory(workspace)) return null

        output.parent?.let(Files::createDirectories)
        val parent = workspace.parent ?: Path.of(".")
        val name = workspace.fileName.toString()
        val process = ProcessBuilder("tar", "-czf", output.toString(), "-C", parent.toString(), name)
            .redirectErrorStream(true)
            .start()
        val outputText = process.inputStream.bufferedReader().readText()
        val exitCode = process.waitFor()

        check(exitCode == 0) { "tar failed with exit code $exitCode: $outputText" }
        return output
    }
}
