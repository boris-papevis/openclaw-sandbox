package com.openclawsandbox

import com.openclawsandbox.db.Database
import com.openclawsandbox.http.sessionRoutes
import com.openclawsandbox.session.Session
import com.openclawsandbox.session.SessionRepository
import com.openclawsandbox.session.SessionStatus
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.install
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.ktor.server.websocket.WebSockets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class SessionRoutesSecurityTest {
    @TempDir
    lateinit var tempDir: Path

    private fun repository() = SessionRepository { Database.connect(tempDir).connection }

    @Test
    fun `new session cookie is httpOnly and sameSite lax`() = testApplication {
        val sessions = repository()
        application { install(WebSockets); routing { testRoutes(sessions) } }

        val response = client.post("/api/sessions/current")
        val setCookie = response.headers[HttpHeaders.SetCookie].orEmpty()

        assertEquals(HttpStatusCode.Created, response.status)
        assertTrue(setCookie.contains("HttpOnly"), setCookie)
        assertTrue(setCookie.contains("SameSite=Lax"), setCookie)
    }

    @Test
    fun `session APIs only return sessions owned by client cookie`() = testApplication {
        val sessions = repository()
        application { install(WebSockets); routing { testRoutes(sessions) } }

        val alice = client.post("/api/sessions/current") { header(HttpHeaders.Cookie, "client_id=alice") }.bodyAsText()
        val bob = client.post("/api/sessions/current") { header(HttpHeaders.Cookie, "client_id=bob") }.bodyAsText()
        val bobId = bob.idFromJson()

        val current = client.get("/api/sessions/current") { header(HttpHeaders.Cookie, "client_id=alice") }
        val stopBobAsAlice = client.post("/api/sessions/$bobId/stop") { header(HttpHeaders.Cookie, "client_id=alice") }

        assertTrue(current.bodyAsText().contains(alice.idFromJson()))
        assertFalse(current.bodyAsText().contains(bobId))
        assertEquals(HttpStatusCode.NotFound, stopBobAsAlice.status)
    }

    @Test
    fun `session JSON never exposes gateway token`() = testApplication {
        val sessions = repository()
        application { install(WebSockets); routing { testRoutes(sessions) } }

        val body = client.post("/api/sessions/current") { header(HttpHeaders.Cookie, "client_id=alice") }.bodyAsText()

        assertFalse(body.contains("gatewayToken"), body)
        assertFalse(body.contains("secret-token"), body)
    }

    private fun io.ktor.server.routing.Route.testRoutes(sessions: SessionRepository) = sessionRoutes(
        sessions = sessions,
        providerConfigured = { true },
        startSession = { session: Session ->
            Result.success(
                sessions.updateStatusAndContainer(
                    id = session.id,
                    status = SessionStatus.READY,
                    containerId = "container-${session.clientId}",
                    gatewayPort = 12345,
                    gatewayToken = "secret-token",
                ) ?: session,
            )
        },
    )

    private fun String.idFromJson(): String = Regex(""""id":"([^"]+)"""").find(this)?.groupValues?.get(1)
        ?: error("id not found in $this")
}
