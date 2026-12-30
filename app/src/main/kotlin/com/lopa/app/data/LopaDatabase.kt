package com.lopa.app.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.lopa.app.route.RoutePoint
import kotlinx.coroutines.flow.Flow

@Database(
  entities = [RecordingEntity::class, PointEntity::class, SplitEntity::class],
  version = 2,
  autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class LopaDatabase : RoomDatabase() {
  abstract fun recordings(): RecordingDao
}

@Dao
interface RecordingDao {
  @Insert suspend fun insert(recording: RecordingEntity)

  @Insert suspend fun insertPoints(points: List<PointEntity>)

  /** A finished kilometre never changes, so splits that are already saved stay as they are. */
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertSplits(splits: List<SplitEntity>)

  @Query(
    """
    UPDATE recording
    SET distanceM = :distanceM, movingMs = :movingMs, pointCount = :pointCount,
      longestGapMs = :longestGapMs, steps = :steps, updatedAtMs = :now
    WHERE id = :id
    """
  )
  suspend fun updateTotals(
    id: String,
    distanceM: Double,
    movingMs: Long,
    pointCount: Int,
    longestGapMs: Long,
    steps: Int,
    now: Long,
  )

  @Query("UPDATE recording SET endedAtMs = :endedAtMs WHERE id = :id")
  suspend fun markEnded(id: String, endedAtMs: Long)

  @Transaction
  suspend fun save(id: String, points: List<PointEntity>, totals: Checkpoint, now: Long) {
    insertPoints(points)
    insertSplits(totals.splits.map { SplitEntity(id, it.km, it.movingMs) })
    updateTotals(
      id,
      totals.distanceM,
      totals.movingMs,
      totals.pointCount,
      totals.longestGapMs,
      totals.steps,
      now,
    )
  }

  @Transaction
  suspend fun finish(id: String, endedAtMs: Long, totals: Checkpoint, now: Long) {
    save(id, emptyList(), totals, now)
    markEnded(id, endedAtMs)
  }

  @Query("DELETE FROM recording WHERE id = :id AND endedAtMs IS NULL")
  suspend fun deleteUnfinished(id: String)

  @Query("SELECT * FROM recording WHERE endedAtMs IS NULL ORDER BY startedAtMs DESC LIMIT 1")
  suspend fun unfinished(): RecordingEntity?

  @Query("SELECT MAX(segment) FROM point WHERE recordingId = :id")
  suspend fun lastSegment(id: String): Int?

  /** Auto-pause cuts the wait from the time, so points from that wait move back to the cut. */
  @Query("UPDATE point SET movingMs = :movingMs WHERE recordingId = :id AND movingMs > :movingMs")
  suspend fun cutPointTimes(id: String, movingMs: Long)

  @Query("SELECT MAX(movingMs) FROM point WHERE recordingId = :id")
  suspend fun lastPointMs(id: String): Long

  @Query("SELECT * FROM split WHERE recordingId = :id ORDER BY km")
  suspend fun splits(id: String): List<SplitEntity>

  @Query("SELECT segment, lat, lon FROM point WHERE recordingId = :id ORDER BY id")
  suspend fun route(id: String): List<RoutePoint>

  @Query("SELECT COUNT(*) FROM point WHERE recordingId = :id")
  suspend fun pointCount(id: String): Int

  @Query(
    "SELECT * FROM recording WHERE id = :id AND endedAtMs IS NOT NULL AND deletedAtMs IS NULL"
  )
  fun recording(id: String): Flow<RecordingEntity?>

  @Query(
    "UPDATE recording SET activity = :activity, name = :name, feel = :feel, updatedAtMs = :now WHERE id = :id"
  )
  suspend fun edit(id: String, activity: ActivityType, name: String?, feel: Feel?, now: Long)

  /** Keeps the row as a mark for sync, but nothing the runner wrote and no route. */
  @Transaction
  suspend fun delete(id: String, now: Long) {
    deletePoints(id)
    deleteSplits(id)
    markDeleted(id, now)
  }

  @Query("DELETE FROM point WHERE recordingId = :id") suspend fun deletePoints(id: String)

  @Query("DELETE FROM split WHERE recordingId = :id") suspend fun deleteSplits(id: String)

  @Query(
    "UPDATE recording SET deletedAtMs = :now, updatedAtMs = :now, name = NULL, feel = NULL WHERE id = :id"
  )
  suspend fun markDeleted(id: String, now: Long)

  @Query("SELECT * FROM recording WHERE id = :id")
  suspend fun withDeleted(id: String): RecordingEntity?

  @Query(
    "SELECT * FROM recording WHERE endedAtMs IS NOT NULL AND deletedAtMs IS NULL ORDER BY startedAtMs DESC"
  )
  fun finished(): Flow<List<RecordingEntity>>
}
