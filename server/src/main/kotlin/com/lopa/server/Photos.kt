package com.lopa.server

import com.lopa.wire.WirePhoto
import java.sql.ResultSet
import java.sql.Types
import java.util.Base64
import java.util.UUID
import javax.sql.DataSource

/** The photos of recordings. A photo never changes, it can only be deleted. */
class Photos(private val database: DataSource) {

  /** [jpeg] is null for a deleted one. */
  fun save(photo: WirePhoto, jpeg: ByteArray?) {
    database.connection.use { connection ->
      connection.prepareStatement(SAVE).use {
        it.setObject(1, UUID.fromString(photo.id))
        it.setObject(2, UUID.fromString(photo.recordingId))
        it.setLong(3, photo.addedAtMs)
        it.setObject(4, photo.deletedAtMs, Types.BIGINT)
        it.setBytes(5, jpeg)
        it.executeUpdate()
      }
    }
  }

  /** Everything without the pictures, with the deleted ones. */
  fun all(): List<WirePhoto> =
    database.connection.use { connection ->
      connection.prepareStatement("SELECT $SUMMARY FROM photo ORDER BY added_at_ms, id").use {
        val rows = it.executeQuery()
        generateSequence { if (rows.next()) rows.summary() else null }.toList()
      }
    }

  fun find(id: UUID): WirePhoto? =
    database.connection.use { connection ->
      connection.prepareStatement("SELECT $SUMMARY, jpeg FROM photo WHERE id = ?").use {
        it.setObject(1, id)
        val row = it.executeQuery()
        if (!row.next()) return null
        row.summary().copy(jpeg = row.getBytes("jpeg")?.let(Base64.getEncoder()::encodeToString))
      }
    }

  private fun ResultSet.summary() =
    WirePhoto(
      id = getString("id"),
      recordingId = getString("recording_id"),
      addedAtMs = getLong("added_at_ms"),
      deletedAtMs = getObject("deleted_at_ms") as Long?,
    )

  private companion object {
    const val SUMMARY = "id, recording_id, added_at_ms, deleted_at_ms"

    /** Once deleted it stays deleted, also when an older message arrives late. */
    const val SAVE =
      """
      INSERT INTO photo (id, recording_id, added_at_ms, deleted_at_ms, jpeg) VALUES (?, ?, ?, ?, ?)
      ON CONFLICT (id) DO UPDATE
      SET deleted_at_ms = excluded.deleted_at_ms, jpeg = excluded.jpeg, received_at = now()
      WHERE photo.deleted_at_ms IS NULL
      """
  }
}
