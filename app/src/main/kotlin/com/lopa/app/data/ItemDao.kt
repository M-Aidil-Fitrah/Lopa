package com.lopa.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Something small that the runner made, such as a goal. [body] is JSON, or null once it is deleted.
 * [syncedAtMs] is the [updatedAtMs] of the version that the server has.
 */
@Entity(tableName = "item", primaryKeys = ["kind", "id"])
data class ItemEntity(
  val kind: String,
  val id: String,
  val body: String?,
  val updatedAtMs: Long,
  val syncedAtMs: Long? = null,
)

const val STEPS_KIND = "steps"

@Dao
interface ItemDao {
  /** Newest first. */
  @Query("SELECT * FROM item WHERE kind = :kind AND body IS NOT NULL ORDER BY updatedAtMs DESC, id")
  fun ofKind(kind: String): Flow<List<ItemEntity>>

  @Query("SELECT * FROM item WHERE kind = :kind AND id = :id")
  suspend fun find(kind: String, id: String): ItemEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(item: ItemEntity)

  /** Every version is newer than the one before, also when the clock of the phone runs back. */
  @Transaction
  suspend fun write(kind: String, id: String, body: String?, now: Long) {
    val old = find(kind, id)
    if (body == null && old?.body == null) return
    val updatedAtMs = maxOf(now, (old?.updatedAtMs ?: 0) + 1)
    put(ItemEntity(kind, id, body, updatedAtMs, old?.syncedAtMs))
  }

  @Transaction
  suspend fun writeAll(kind: String, bodies: Map<String, String>, now: Long) =
    bodies.forEach { (id, body) -> write(kind, id, body, now) }

  @Query("SELECT * FROM item") suspend fun all(): List<ItemEntity>

  @Query("SELECT * FROM item WHERE $UNSENT ORDER BY updatedAtMs") suspend fun unsent(): List<ItemEntity>

  /** Leaves the steps out: they change all day and go along with the next thing that is sent. */
  @Query("SELECT COUNT(*) FROM item WHERE $UNSENT AND kind != '$STEPS_KIND'")
  fun unsentCount(): Flow<Int>

  @Query("UPDATE item SET syncedAtMs = :version WHERE kind = :kind AND id = :id")
  suspend fun markSent(kind: String, id: String, version: Long?)

  /** Keeps [item] unless the version on the phone is as new. */
  @Transaction
  suspend fun replaceOlder(item: ItemEntity) {
    val here = find(item.kind, item.id)
    if (here == null || here.updatedAtMs < item.updatedAtMs) put(item)
  }

  private companion object {
    const val UNSENT = "(syncedAtMs IS NULL OR syncedAtMs < updatedAtMs)"
  }
}
