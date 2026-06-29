package com.openclawsandbox.db

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.sql.Connection
import java.sql.DriverManager

class Database private constructor(val connection: Connection) : AutoCloseable {
    override fun close() = connection.close()

    companion object {
        fun connect(dataDir: Path = System.getenv("OPENCLAW_SANDBOX_DATA_DIR")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) } ?: Paths.get("data")): Database {
            Files.createDirectories(dataDir)
            val dbPath = dataDir.resolve("openclaw-sandbox.db")
            val connection = DriverManager.getConnection("jdbc:sqlite:${dbPath.toAbsolutePath()}")
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA foreign_keys = ON")
                statement.execute("PRAGMA busy_timeout = 5000")
            }
            initSchema(connection)
            return Database(connection)
        }

        private fun initSchema(connection: Connection) {
            connection.createStatement().use { statement ->
                statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS sessions (
                        id TEXT PRIMARY KEY,
                        client_id TEXT NOT NULL,
                        status TEXT NOT NULL,
                        container_id TEXT,
                        workspace_path TEXT,
                        snapshot_path TEXT,
                        gateway_port INTEGER,
                        gateway_token TEXT,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        ready_at TEXT,
                        last_user_activity_at TEXT,
                        last_runtime_activity_at TEXT,
                        last_browser_seen_at TEXT,
                        expires_at TEXT,
                        stopped_at TEXT,
                        failure_reason TEXT
                    )
                    """.trimIndent(),
                )
                statement.execute("CREATE INDEX IF NOT EXISTS idx_sessions_client_status ON sessions(client_id, status)")
                statement.execute("CREATE INDEX IF NOT EXISTS idx_sessions_expires_at ON sessions(expires_at)")

                statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        type TEXT NOT NULL,
                        session_id TEXT,
                        occurred_at_ms INTEGER NOT NULL,
                        details TEXT NOT NULL DEFAULT '',
                        FOREIGN KEY(session_id) REFERENCES sessions(id) ON DELETE SET NULL
                    )
                    """.trimIndent(),
                )
                statement.execute("CREATE INDEX IF NOT EXISTS idx_events_session_time ON events(session_id, occurred_at_ms)")
            }
        }
    }
}
