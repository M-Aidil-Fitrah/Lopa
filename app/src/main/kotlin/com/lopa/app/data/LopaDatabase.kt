package com.lopa.app.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.lopa.app.record.toRhythmText
import com.lopa.app.route.RoutePoint
import kotlinx.coroutines.flow.Flow

@Database(
  entities =
    [
      RecordingEntity::class,
      PointEntity::class,
      SplitEntity::class,
      LapEntity::class,
      EffortEntity::class,
      ItemEntity::class,
      TrackEntity::class,
      PhotoEntity::class,
    ],
  version = 7,
  autoMigrations =
    [
      AutoMigration(from = 1, to = 2),
      AutoMigration(from = 2, to = 3),
      AutoMigration(from = 3, to = 4),
      AutoMigration(from = 4, to = 5),
      AutoMigration(from = 5, to = 6),
      AutoMigration(from = 6, to = 7),
    ],
)
abstract class LopaDatabase : RoomDatabase() {
  abstract fun recordings(): RecordingDao

  abstract fun efforts(): EffortDao

  abstract fun items(): ItemDao

  abstract fun tracks(): TrackDao

  abstract fun photos(): PhotoDao
}

@Dao
interface RecordingDao {
  @Insert suspend fun insert(recording: RecordingEntity)

  @Insert suspend fun insertPoints(points: List<PointEntity>)

  /** A finished kilometre never changes, so splits that are already saved stay as they are. */
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertSplits(splits: List<SplitEntity>)

  /** Neither does a finished lap. */
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertLaps(laps: List<LapEntity>)

  @Query(
    """
    UPDATE recording
    SET distanceM = :distanceM, movingMs = :movingMs, pointCount = :pointCount,
      longestGapMs = :longestGapMs, steps = :steps, rhythm = :rhythm, updatedAtMs = :now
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
    rhythm: String?,
    now: Long,
  )

  @Query("UPDATE recording SET endedAtMs = :endedAtMs WHERE id = :id")
  suspend fun markEnded(id: String, endedAtMs: Long)

  @Transaction
  suspend fun save(id: String, points: List<PointEntity>, totals: Checkpoint, now: Long) {
    insertPoints(points)
    insertSplits(totals.splits.map { SplitEntity(id, it.km, it.movingMs, it.steps) })
    insertLaps(totals.laps.mapIndexed { i, it -> LapEntity(id, i + 1, it.kind, it.distanceM, it.movingMs) })
    updateTotals(
      id,
      totals.distanceM,
      totals.movingMs,
      totals.pointCount,
      totals.longestGapMs,
      totals.steps,
      totals.rhythm.toRhythmText(),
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

  @Query("SELECT * FROM lap WHERE recordingId = :id ORDER BY number")
  suspend fun laps(id: String): List<LapEntity>

  @Query("SELECT segment, lat, lon FROM point WHERE recordingId = :id ORDER BY id")
  suspend fun route(id: String): List<RoutePoint>

  @Query("SELECT COUNT(*) FROM point WHERE recordingId = :id")
  suspend fun pointCount(id: String): Int

  @Query(
    "SELECT * FROM recording WHERE id = :id AND endedAtMs IS NOT NULL AND deletedAtMs IS NULL"
  )
  fun recording(id: String): Flow<RecordingEntity?>

  @Query(
    """
    UPDATE recording
    SET activity = :activity, name = :name, feel = :feel, shoeId = :shoeId,
      hidesStart = :hidesStart, updatedAtMs = $NEWER
    WHERE id = :id
    """
  )
  suspend fun edit(
    id: String,
    activity: ActivityType,
    name: String?,
    feel: Feel?,
    shoeId: String?,
    hidesStart: Boolean,
    now: Long,
  )

  @Query("UPDATE recording SET shoeId = :shoeId, updatedAtMs = $NEWER WHERE id = :id")
  suspend fun wear(id: String, shoeId: String?, now: Long)

  /** Keeps the row as a mark for sync, but nothing the runner wrote and no route. */
  @Transaction
  suspend fun delete(id: String, now: Long) {
    deletePoints(id)
    deleteSplits(id)
    deleteLaps(id)
    deleteEfforts(id)
    deleteTrack(id)
    deletePhotos(id, now)
    markDeleted(id, now)
  }

  @Query("DELETE FROM point WHERE recordingId = :id") suspend fun deletePoints(id: String)

  @Query("DELETE FROM split WHERE recordingId = :id") suspend fun deleteSplits(id: String)

  @Query("DELETE FROM lap WHERE recordingId = :id") suspend fun deleteLaps(id: String)

  @Query("DELETE FROM effort WHERE recordingId = :id") suspend fun deleteEfforts(id: String)

  @Query("DELETE FROM track WHERE recordingId = :id") suspend fun deleteTrack(id: String)

  @Query(
    "UPDATE photo SET deletedAtMs = :now, sent = 0 WHERE recordingId = :id AND deletedAtMs IS NULL"
  )
  suspend fun deletePhotos(id: String, now: Long)

  @Query(
    """
    UPDATE recording
    SET deletedAtMs = :now, updatedAtMs = $NEWER, name = NULL, feel = NULL, workout = NULL,
      shoeId = NULL, rhythm = NULL
    WHERE id = :id
    """
  )
  suspend fun markDeleted(id: String, now: Long)

  @Query("SELECT * FROM recording WHERE id = :id")
  suspend fun withDeleted(id: String): RecordingEntity?

  @Query(
    "SELECT * FROM recording WHERE endedAtMs IS NOT NULL AND deletedAtMs IS NULL ORDER BY startedAtMs DESC"
  )
  fun finished(): Flow<List<RecordingEntity>>

  @Query("SELECT * FROM recording WHERE $UNSENT ORDER BY startedAtMs")
  suspend fun unsent(): List<RecordingEntity>

  @Query("SELECT COUNT(*) FROM recording WHERE $UNSENT") fun unsentCount(): Flow<Int>

  @Query("SELECT * FROM point WHERE recordingId = :id ORDER BY id")
  suspend fun points(id: String): List<PointEntity>

  @Query("SELECT id, updatedAtMs, deletedAtMs FROM recording") suspend fun versions(): List<Version>

  @Query("SELECT id, updatedAtMs, deletedAtMs FROM recording WHERE endedAtMs IS NOT NULL")
  suspend fun finishedVersions(): List<Version>

  @Query("SELECT COUNT(*) FROM recording WHERE endedAtMs IS NOT NULL AND updatedAtMs >= :sinceMs")
  fun changedSince(sinceMs: Long): Flow<Int>

  /** Finished recordings that have a moment in common with this time, also deleted ones. */
  @Query(
    "SELECT startedAtMs, endedAtMs, deletedAtMs FROM recording WHERE startedAtMs < :until AND endedAtMs > :from"
  )
  suspend fun during(from: Long, until: Long): List<Span>

  @Query("UPDATE recording SET syncedAtMs = :version WHERE id = :id")
  suspend fun markSent(id: String, version: Long)

  @Query("UPDATE recording SET syncedAtMs = NULL WHERE id = :id") suspend fun markUnsent(id: String)

  @Transaction suspend fun markUnsent(ids: List<String>) = ids.forEach { markUnsent(it) }

  /** Puts [recording] in the place of an older version of it. */
  @Transaction
  suspend fun replaceOlder(
    recording: RecordingEntity,
    points: List<PointEntity>,
    splits: List<SplitEntity>,
    laps: List<LapEntity> = emptyList(),
  ) {
    val here = withDeleted(recording.id)
    if (here != null && here.updatedAtMs >= recording.updatedAtMs) return
    deleteForever(recording.id)
    insert(recording)
    insertPoints(points)
    insertSplits(splits)
    insertLaps(laps)
  }

  @Query("DELETE FROM recording WHERE id = :id") suspend fun deleteForever(id: String)

  companion object {
    /** Every version is newer than the one before, also when the clock of the phone runs back. */
    private const val NEWER = "MAX(:now, updatedAtMs + 1)"
    private const val UNSENT =
      "endedAtMs IS NOT NULL AND (syncedAtMs IS NULL OR syncedAtMs < updatedAtMs)"
  }
}

data class Version(val id: String, val updatedAtMs: Long, val deletedAtMs: Long?)

/** When a recording took place. */
data class Span(val startedAtMs: Long, val endedAtMs: Long, val deletedAtMs: Long? = null)
