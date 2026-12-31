package com.lopa.server

import com.lopa.wire.WireRecording
import com.lopa.wire.wireJson
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types
import java.util.UUID
import javax.sql.DataSource

/** Everything the server keeps. */
class Recordings(private val database: DataSource) {

  fun alive(): Boolean =
    try {
      database.connection.use { it.isValid(2) }
    } catch (_: java.sql.SQLException) {
      false
    }

  /** Returns false, and changes nothing, when a newer version is already here. */
  fun save(recording: WireRecording): Boolean {
    val id = UUID.fromString(recording.id)
    val deleted = recording.deletedAtMs != null
    val kept =
      if (deleted) {
        recording.copy(
          name = null,
          feel = null,
          splits = emptyList(),
          points = emptyList(),
          workout = null,
          laps = emptyList(),
          shoe = null,
          rhythm = null,
        )
      } else {
        recording
      }
    return inTransaction { connection ->
      // One statement decides and writes, so two versions that arrive together cannot mix.
      val saved =
        connection.prepareStatement(SAVE).use {
          it.fill(id, kept)
          it.executeUpdate() == 1
        }
      if (saved) {
        if (deleted) {
          connection.prepareStatement("DELETE FROM track WHERE recording_id = ?").use {
            it.setObject(1, id)
            it.executeUpdate()
          }
          connection.prepareStatement(DELETE_PHOTOS).use {
            it.setLong(1, recording.deletedAtMs)
            it.setObject(2, id)
            it.executeUpdate()
          }
        } else {
          connection.prepareStatement(SAVE_TRACK).use {
            it.setObject(1, id)
            it.setBytes(2, gzip(wireJson.encodeToString(kept.points)))
            it.executeUpdate()
          }
        }
      }
      saved
    }
  }

  /** Summaries of what changed on the phone after [sinceMs], oldest change first. */
  fun changedSince(sinceMs: Long): List<WireRecording> =
    database.connection.use { connection ->
      connection
        .prepareStatement("SELECT * FROM recording WHERE updated_at_ms > ? ORDER BY updated_at_ms, id")
        .use {
          it.setLong(1, sinceMs)
          val rows = it.executeQuery()
          generateSequence { if (rows.next()) rows.summary() else null }.toList()
        }
    }

  fun find(id: UUID): WireRecording? =
    database.connection.use { connection ->
      connection.prepareStatement(FIND).use {
        it.setObject(1, id)
        val row = it.executeQuery()
        if (!row.next()) return null
        val points = row.getBytes("points")
        row.summary().copy(
          splits = wireJson.decodeFromString(row.getString("splits")),
          laps = wireJson.decodeFromString(row.getString("laps")),
          points =
            if (points == null) emptyList()
            else wireJson.decodeFromString(gunzip(points, MOST_UNPACKED_BYTES)),
        )
      }
    }

  private fun <T> inTransaction(block: (Connection) -> T): T =
    database.connection.use { connection ->
      connection.autoCommit = false
      try {
        block(connection).also { connection.commit() }
      } catch (failure: Throwable) {
        connection.rollback()
        throw failure
      } finally {
        connection.autoCommit = true
      }
    }

  private fun PreparedStatement.fill(id: UUID, recording: WireRecording) {
    setObject(1, id)
    setString(2, recording.activity)
    setLong(3, recording.startedAtMs)
    setLong(4, recording.endedAtMs)
    setDouble(5, recording.distanceM)
    setLong(6, recording.movingMs)
    setInt(7, recording.pointCount)
    setLong(8, recording.longestGapMs)
    setInt(9, recording.steps)
    setLong(10, recording.updatedAtMs)
    setObject(11, recording.deletedAtMs, Types.BIGINT)
    // Postgres has no way to store this one character.
    setString(12, recording.name?.replace("\u0000", ""))
    setString(13, recording.feel)
    setString(14, wireJson.encodeToString(recording.splits))
    setString(15, recording.workout?.replace("\u0000", ""))
    setString(16, wireJson.encodeToString(recording.laps))
    setString(17, recording.shoe?.replace("\u0000", ""))
    setObject(18, recording.hidesStart, Types.BOOLEAN)
    setString(19, recording.rhythm?.replace("\u0000", ""))
  }

  private fun ResultSet.summary() =
    WireRecording(
      id = getString("id"),
      activity = getString("activity"),
      startedAtMs = getLong("started_at_ms"),
      endedAtMs = getLong("ended_at_ms"),
      distanceM = getDouble("distance_m"),
      movingMs = getLong("moving_ms"),
      pointCount = getInt("point_count"),
      longestGapMs = getLong("longest_gap_ms"),
      steps = getInt("steps"),
      updatedAtMs = getLong("updated_at_ms"),
      deletedAtMs = getObject("deleted_at_ms") as Long?,
      name = getString("name"),
      feel = getString("feel"),
      workout = getString("workout"),
      shoe = getString("shoe"),
      hidesStart = getObject("hides_start") as Boolean?,
      rhythm = getString("rhythm"),
    )

  private companion object {
    val COLUMNS =
      listOf(
        "activity", "started_at_ms", "ended_at_ms", "distance_m", "moving_ms", "point_count",
        "longest_gap_ms", "steps", "updated_at_ms", "deleted_at_ms", "name", "feel", "splits",
        "workout", "laps", "shoe", "hides_start", "rhythm",
      )
    val SAVE =
      """
      INSERT INTO recording (id, ${COLUMNS.joinToString()})
      VALUES (?, ${COLUMNS.joinToString { if (it == "splits" || it == "laps") "?::jsonb" else "?" }})
      ON CONFLICT (id) DO UPDATE
      SET ${COLUMNS.joinToString { "$it = excluded.$it" }}, received_at = now()
      WHERE recording.updated_at_ms <= excluded.updated_at_ms
      """
    const val SAVE_TRACK =
      """
      INSERT INTO track (recording_id, points) VALUES (?, ?)
      ON CONFLICT (recording_id) DO UPDATE SET points = excluded.points
      """
    const val DELETE_PHOTOS =
      "UPDATE photo SET deleted_at_ms = ?, jpeg = NULL WHERE recording_id = ? AND deleted_at_ms IS NULL"
    const val FIND =
      "SELECT * FROM recording LEFT JOIN track ON recording_id = recording.id WHERE recording.id = ?"
  }
}
