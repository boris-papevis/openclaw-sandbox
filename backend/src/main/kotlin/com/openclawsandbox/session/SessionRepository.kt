package com.openclawsandbox.session

import java.sql.Connection
import java.sql.ResultSet
import java.sql.Types
import java.time.Instant
import java.util.UUID

class SessionRepository(
    private val connectionProvider: () -> Connection,
) {
    fun getOrCreateActive(clientId: String, now: Instant = Instant.now()): Session =
        connectionProvider().use { connection ->
            findActiveByClientId(connection, clientId) ?: insert(connection, clientId, now)
        }

    fun list(limit: Int = 100): List<Session> =
        connectionProvider().use { connection ->
            connection.prepareStatement(
                """
                SELECT id, client_id, status, container_id, gateway_port, gateway_token, created_at, updated_at, ready_at, stopped_at, expires_at
                FROM sessions
                ORDER BY created_at DESC
                LIMIT ?
                """.trimIndent(),
            ).use { statement ->
                statement.setInt(1, limit.coerceIn(1, 500))
                statement.executeQuery().use { rows -> rows.toSessions() }
            }
        }

    fun updateStatusAndContainer(
        id: String,
        status: SessionStatus,
        containerId: String?,
        gatewayPort: Int? = null,
        gatewayToken: String? = null,
        now: Instant = Instant.now(),
    ): Session? =
        connectionProvider().use { connection ->
            connection.prepareStatement(
                """
                UPDATE sessions
                SET status = ?, container_id = COALESCE(?, container_id), gateway_port = COALESCE(?, gateway_port), gateway_token = COALESCE(?, gateway_token), updated_at = ?, ready_at = CASE WHEN ? = 'READY' THEN ? ELSE ready_at END
                WHERE id = ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, status.name)
                statement.setString(2, containerId)
                if (gatewayPort == null) statement.setNull(3, Types.INTEGER) else statement.setInt(3, gatewayPort)
                statement.setString(4, gatewayToken)
                statement.setString(5, now.toString())
                statement.setString(6, status.name)
                statement.setString(7, now.toString())
                statement.setString(8, id)
                statement.executeUpdate()
            }
            findById(connection, id)
        }

    fun markStopped(id: String, now: Instant = Instant.now()): Session? =
        markTerminal(id, SessionStatus.STOPPED, now)

    fun markStoppedByContainerId(containerId: String, now: Instant = Instant.now()): Int =
        connectionProvider().use { connection ->
            connection.prepareStatement(
                """
                UPDATE sessions
                SET status = ?, updated_at = ?, stopped_at = ?
                WHERE status IN ('CREATED', 'STARTING', 'READY') AND container_id LIKE ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, SessionStatus.STOPPED.name)
                statement.setString(2, now.toString())
                statement.setString(3, now.toString())
                statement.setString(4, "$containerId%")
                statement.executeUpdate()
            }
        }

    fun markExpired(id: String, now: Instant = Instant.now()): Session? =
        markTerminal(id, SessionStatus.EXPIRED, now)

    fun setExpiresAt(id: String, expiresAt: Instant?, now: Instant = Instant.now()): Session? =
        connectionProvider().use { connection ->
            connection.prepareStatement(
                """
                UPDATE sessions
                SET expires_at = ?, updated_at = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, expiresAt?.toString())
                statement.setString(2, now.toString())
                statement.setString(3, id)
                statement.executeUpdate()
            }
            findById(connection, id)
        }

    fun touch(id: String, now: Instant = Instant.now()): Session? =
        connectionProvider().use { connection ->
            connection.prepareStatement("UPDATE sessions SET updated_at = ? WHERE id = ?").use { statement ->
                statement.setString(1, now.toString())
                statement.setString(2, id)
                statement.executeUpdate()
            }
            findById(connection, id)
        }

    private fun markTerminal(id: String, status: SessionStatus, now: Instant): Session? =
        connectionProvider().use { connection ->
            connection.prepareStatement(
                """
                UPDATE sessions
                SET status = ?, updated_at = ?, stopped_at = ?
                WHERE id = ?
                """.trimIndent(),
            ).use { statement ->
                statement.setString(1, status.name)
                statement.setString(2, now.toString())
                statement.setString(3, now.toString())
                statement.setString(4, id)
                statement.executeUpdate()
            }
            findById(connection, id)
        }

    private fun findActiveByClientId(connection: Connection, clientId: String): Session? =
        connection.prepareStatement(
            """
            SELECT id, client_id, status, container_id, gateway_port, gateway_token, created_at, updated_at, ready_at, stopped_at, expires_at
            FROM sessions
            WHERE client_id = ? AND status IN ('CREATED', 'STARTING', 'READY')
            ORDER BY created_at DESC
            LIMIT 1
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, clientId)
            statement.executeQuery().use { rows -> if (rows.next()) rows.toSession() else null }
        }

    private fun findById(connection: Connection, id: String): Session? =
        connection.prepareStatement(
            """
            SELECT id, client_id, status, container_id, gateway_port, gateway_token, created_at, updated_at, ready_at, stopped_at, expires_at
            FROM sessions
            WHERE id = ?
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, id)
            statement.executeQuery().use { rows -> if (rows.next()) rows.toSession() else null }
        }

    private fun insert(connection: Connection, clientId: String, now: Instant): Session {
        val id = UUID.randomUUID().toString()
        connection.prepareStatement(
            """
            INSERT INTO sessions (id, client_id, status, container_id, gateway_port, gateway_token, created_at, updated_at, ready_at, stopped_at, expires_at)
            VALUES (?, ?, ?, NULL, NULL, NULL, ?, ?, NULL, NULL, NULL)
            """.trimIndent(),
        ).use { statement ->
            statement.setString(1, id)
            statement.setString(2, clientId)
            statement.setString(3, SessionStatus.CREATED.name)
            statement.setString(4, now.toString())
            statement.setString(5, now.toString())
            statement.executeUpdate()
        }
        return findById(connection, id) ?: error("inserted session was not found: $id")
    }

    private fun ResultSet.toSessions(): List<Session> = buildList {
        while (next()) add(toSession())
    }

    private fun ResultSet.toSession(): Session = Session(
        id = getString("id"),
        clientId = getString("client_id"),
        status = SessionStatus.valueOf(getString("status")),
        containerId = getString("container_id"),
        gatewayPort = getObject("gateway_port")?.let { (it as Number).toInt() },
        gatewayToken = getString("gateway_token"),
        createdAt = Instant.parse(getString("created_at")),
        updatedAt = Instant.parse(getString("updated_at")),
        readyAt = getString("ready_at")?.let(Instant::parse),
        stoppedAt = getString("stopped_at")?.let(Instant::parse),
        expiresAt = getString("expires_at")?.let(Instant::parse),
    )
}
