package com.lopa.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A photo of a recording, whose picture is a file. A deleted one stays as a mark until the server
 * knows. It is not tied to its recording by the database, which would drop it whenever a newer
 * version of the recording comes from the server.
 */
@Entity(tableName = "photo", indices = [Index("recordingId")])
data class PhotoEntity(
  @PrimaryKey val id: String,
  val recordingId: String,
  val addedAtMs: Long,
  val deletedAtMs: Long? = null,
  /** Whether the server has it as it is here. */
  val sent: Boolean = false,
)

@Dao
interface PhotoDao {
  @Query(
    "SELECT * FROM photo WHERE recordingId = :recordingId AND deletedAtMs IS NULL ORDER BY addedAtMs, id"
  )
  fun of(recordingId: String): Flow<List<PhotoEntity>>

  @Query("SELECT * FROM photo") suspend fun all(): List<PhotoEntity>

  @Query("SELECT id FROM photo WHERE deletedAtMs IS NULL") fun kept(): Flow<List<String>>

  @Query("SELECT * FROM photo WHERE NOT sent ORDER BY addedAtMs")
  suspend fun unsent(): List<PhotoEntity>

  @Query("SELECT COUNT(*) FROM photo WHERE NOT sent") fun unsentCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(photo: PhotoEntity)

  @Query("UPDATE photo SET deletedAtMs = :now, sent = 0 WHERE id = :id AND deletedAtMs IS NULL")
  suspend fun markDeleted(id: String, now: Long)

  /** Only when it was not deleted while it was on its way. */
  @Query("UPDATE photo SET sent = 1 WHERE id = :id AND (deletedAtMs IS NOT NULL) = :deleted")
  suspend fun markSent(id: String, deleted: Boolean)

  @Query("UPDATE photo SET sent = 0 WHERE id = :id") suspend fun markUnsent(id: String)
}
