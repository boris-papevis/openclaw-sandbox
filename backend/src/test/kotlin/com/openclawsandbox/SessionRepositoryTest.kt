package com.openclawsandbox

import com.openclawsandbox.db.Database
import com.openclawsandbox.session.SessionRepository
import com.openclawsandbox.session.SessionStatus
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SessionRepositoryTest {
    @TempDir
    lateinit var tempDir: Path

    private fun repository() = SessionRepository { Database.connect(tempDir).connection }

    @Test
    fun `creates one active session per client`() {
        val sessions = repository()

        val first = sessions.getOrCreateActive("client-1")
        val second = sessions.getOrCreateActive("client-1")

        assertEquals(first.id, second.id)
        assertEquals(SessionStatus.CREATED, second.status)
    }

    @Test
    fun `stores runtime metadata and preserves it when status changes`() {
        val sessions = repository()
        val created = sessions.getOrCreateActive("client-1")

        val ready = sessions.updateStatusAndContainer(
            id = created.id,
            status = SessionStatus.READY,
            containerId = "container-123",
            gatewayPort = 12345,
            gatewayToken = "token",
        )
        val failed = sessions.updateStatusAndContainer(created.id, SessionStatus.FAILED, null)

        assertNotNull(ready)
        assertEquals("container-123", failed?.containerId)
        assertEquals(12345, failed?.gatewayPort)
    }

    @Test
    fun `mark stopped by container prefix clears active session`() {
        val sessions = repository()
        val created = sessions.getOrCreateActive("client-1")
        sessions.updateStatusAndContainer(created.id, SessionStatus.READY, "abcdef123456")

        val changed = sessions.markStoppedByContainerId("abcdef")
        val active = sessions.getOrCreateActive("client-1")

        assertEquals(1, changed)
        assertEquals(SessionStatus.CREATED, active.status)
    }
}
