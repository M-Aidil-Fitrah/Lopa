package com.lopa.server

import com.lopa.wire.WireItem
import javax.sql.DataSource

/** Goals and other small things. */
class Items(private val database: DataSource) {

  /** Returns false, and changes nothing, when a newer version is already here. */
  fun save(item: WireItem): Boolean =
    database.connection.use { connection ->
      connection.prepareStatement(SAVE).use {
        it.setString(1, item.kind)
        it.setString(2, item.id)
        it.setLong(3, item.updatedAtMs)
        // Postgres has no way to store this one character.
        it.setString(4, item.body?.replace("\u0000", ""))
        it.executeUpdate() == 1
      }
    }

  /** Everything, with the deleted ones. */
  fun all(): List<WireItem> =
    database.connection.use { connection ->
      connection.prepareStatement("SELECT * FROM item ORDER BY updated_at_ms, kind, id").use {
        val rows = it.executeQuery()
        generateSequence {
            if (!rows.next()) return@generateSequence null
            WireItem(
              rows.getString("kind"),
              rows.getString("id"),
              rows.getLong("updated_at_ms"),
              rows.getString("body"),
            )
          }
          .toList()
      }
    }

  private companion object {
    const val SAVE =
      """
      INSERT INTO item (kind, id, updated_at_ms, body) VALUES (?, ?, ?, ?)
      ON CONFLICT (kind, id) DO UPDATE SET
        updated_at_ms = excluded.updated_at_ms, body = excluded.body, received_at = now()
      WHERE item.updated_at_ms <= excluded.updated_at_ms
      """
  }
}
