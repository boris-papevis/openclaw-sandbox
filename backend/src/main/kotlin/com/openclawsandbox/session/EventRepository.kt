package com.openclawsandbox.session

import java.sql.Connection
import java.sql.ResultSet
import java.sql.Statement
import java.time.Clock
import java.time.Instant

private val EVENT_TYPE = Regex("^[a-zA-Z0-9._-]{1,80}$")
private val SAFE_DETAIL_KEY = Regex("^[a-zA-Z0-9._-]{1,40}$")
private val FORBIDDEN_DETAIL_KEY = Regex(".*(message|content|prompt|response|text|body).*", RegexOption.IGNORE_CASE)
private const val MAX_SESSION_ID = 96
private const val MAX_DETAIL_VALUE = 80
private const val MAX_DETAILS = 240

data class LifecycleEvent(
    val id: Long,
    val type: String,
    val sessionId: String?,
    val occurredAt: Instant,
    val details: String,
)

class EventRepository(
    private val connection: Connection,
    private val clock: Clock = Clock.systemUTC(),
) {
    fun initialize() {
        connection.createStatement().use { statement ->
            statement.executeUpdate(
                """
                create table if not exists events (
                    id integer primary key autoincrement,
                    type text not null,
                    session_id text,
                    occurred_at_ms integer not null,
                    details text not null
                )
                """.trimIndent(),
            )
            statement.executeUpdate("create index if not exists idx_events_session_time on events(session_id, occurred_at_ms)")
            statement.executeUpdate("create index if not exists idx_events_time on events(occurred_at_ms)")
        }
    }

    fun record(
        type: String,
        sessionId: String? = null,
        details: Map<String, String?> = emptyMap(),
        occurredAt: Instant = clock.instant(),
    ): Long {
        require(EVENT_TYPE.matches(type)) { "invalid event type" }
        require(sessionId == null || sessionId.length <= MAX_SESSION_ID) { "session id is too long" }
        val packedDetails = packDetails(details)

        connection.prepareStatement(
            "insert into events(type, session_id, occurred_at_ms, details) values (?, ?, ?, ?)",
            Statement.RETURN_GENERATED_KEYS,
        ).use { statement ->
            statement.setString(1, type)
            statement.setString(2, sessionId)
            statement.setLong(3, occurredAt.toEpochMilli())
            statement.setString(4, packedDetails)
            statement.executeUpdate()
            statement.generatedKeys.use { keys ->
                if (keys.next()) return keys.getLong(1)
            }
        }
        error("event insert did not return an id")
    }

    fun recent(limit: Int = 100, sessionId: String? = null): List<LifecycleEvent> {
        val boundedLimit = limit.coerceIn(1, 500)
        val sql = if (sessionId == null) {
            "select id, type, session_id, occurred_at_ms, details from events order by occurred_at_ms desc, id desc limit ?"
        } else {
            "select id, type, session_id, occurred_at_ms, details from events where session_id = ? order by occurred_at_ms desc, id desc limit ?"
        }

        connection.prepareStatement(sql).use { statement ->
            if (sessionId == null) {
                statement.setInt(1, boundedLimit)
            } else {
                statement.setString(1, sessionId)
                statement.setInt(2, boundedLimit)
            }
            statement.executeQuery().use { rows ->
                val events = mutableListOf<LifecycleEvent>()
                while (rows.next()) events += rows.toLifecycleEvent()
                return events
            }
        }
    }

    private fun packDetails(details: Map<String, String?>): String {
        if (details.isEmpty()) return ""
        val packed = details.entries.joinToString(" ") { (key, value) ->
            require(SAFE_DETAIL_KEY.matches(key)) { "invalid event detail key" }
            require(!FORBIDDEN_DETAIL_KEY.matches(key)) { "event details must not include chat content" }
            val safeValue = (value ?: "").replace(Regex("\\s+"), " ").take(MAX_DETAIL_VALUE)
            "$key=$safeValue"
        }
        return packed.take(MAX_DETAILS)
    }

    private fun ResultSet.toLifecycleEvent() = LifecycleEvent(
        id = getLong("id"),
        type = getString("type"),
        sessionId = getString("session_id"),
        occurredAt = Instant.ofEpochMilli(getLong("occurred_at_ms")),
        details = getString("details"),
    )
}
