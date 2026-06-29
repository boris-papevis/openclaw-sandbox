package com.openclawsandbox.chat

import io.ktor.websocket.DefaultWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URI

internal fun parseOpenClawReply(responseBody: String): String {
    val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(responseBody).jsonObject
    root["error"]?.jsonObject?.let { error ->
        val message = error["message"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return message ?: "OpenClaw returned an error."
    }

    val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
        ?: return "OpenClaw returned a response without choices."
    choice["text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let { return it }
    val message = choice["message"]?.jsonObject
        ?: return "OpenClaw returned a response without an assistant message."
    val content = message["content"] ?: return "OpenClaw returned an assistant message without content."
    runCatching { content.jsonPrimitive.contentOrNull }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
    val parts = runCatching {
        content.jsonArray.mapNotNull { part ->
            val obj = part.jsonObject
            obj["text"]?.jsonPrimitive?.contentOrNull ?: obj["content"]?.jsonPrimitive?.contentOrNull
        }.joinToString("")
    }.getOrNull()
    return parts?.takeIf { it.isNotBlank() } ?: "OpenClaw returned empty assistant content."
}

class OpenClawGatewayBridge(
    private val port: Int,
    private val token: String,
    private val onUserMessage: () -> Unit = {},
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun run(browser: DefaultWebSocketSession) {
        for (frame in browser.incoming) {
            if (frame !is Frame.Text) continue
            val text = extractText(frame.readText()) ?: continue
            onUserMessage()
            browser.send(Frame.Text(assistant(askOpenClaw(text))))
        }
    }

    private fun askOpenClaw(message: String): String {
        val body = Json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject {
                put("model", "openclaw/default")
                put("stream", false)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", message)
                    })
                })
            },
        )
        val (status, responseBody) = requestChatCompletion(body)
        if (status !in 200..299) return "OpenClaw error $status: $responseBody"
        return parseOpenClawReply(responseBody)
    }

    private fun requestChatCompletion(body: String): Pair<Int, String> {
        var last: IOException? = null
        repeat(3) { attempt ->
            try {
                val connection = URI.create("http://127.0.0.1:$port/v1/chat/completions").toURL().openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Connection", "close")
                connection.doOutput = true
                connection.connectTimeout = 5_000
                connection.readTimeout = 120_000
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { it.write(body) }
                val status = connection.responseCode
                val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                return status to text
            } catch (e: IOException) {
                last = e
                Thread.sleep(250L * (attempt + 1))
            }
        }
        throw last ?: IOException("OpenClaw request failed")
    }

    private fun extractText(raw: String): String? = runCatching {
        json.parseToJsonElement(raw).jsonObject["text"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun assistant(text: String): String = Json.encodeToString(
        JsonObject.serializer(),
        buildJsonObject {
            put("type", "assistant")
            put("text", text)
            put("final", true)
        },
    )
}
