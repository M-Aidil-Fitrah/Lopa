package com.lopa.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ActivityType {
  RUN,
  WALK,
}

/** How the runner felt, picked after finishing. */
enum class Feel {
  EASY,
  RIGHT,
  HARD,
  VERY_HARD,
}

/** One run or walk. [name] stays empty until the runner picks one other than the usual name. [syncedAtMs] stays empty, or older than [updatedAtMs], until it is uploaded. */
@Entity(tableName = "recording")
data class RecordingEntity(
  @PrimaryKey val id: String,
  val activity: ActivityType,
  val startedAtMs: Long,
  val endedAtMs: Long? = null,
  val distanceM: Double = 0.0,
  val movingMs: Long = 0,
  val pointCount: Int = 0,
  val longestGapMs: Long = 0,
  val steps: Int = 0,
  val updatedAtMs: Long,
  val deletedAtMs: Long? = null,
  val syncedAtMs: Long? = null,
  val name: String? = null,
  val feel: Feel? = null,
)

/** A raw GPS point. [segment] goes up after every pause, so routes do not join across it. */
@Entity(
  tableName = "point",
  foreignKeys =
    [
      ForeignKey(
        entity = RecordingEntity::class,
        parentColumns = ["id"],
        childColumns = ["recordingId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index("recordingId")],
)
data class PointEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val recordingId: String,
  val segment: Int,
  val movingMs: Long,
  val wallMs: Long,
  val lat: Double,
  val lon: Double,
  val altM: Double?,
  val accuracyM: Float,
  val speedMps: Float?,
)

/** Moving time spent on one full kilometre of a recording. */
@Entity(
  tableName = "split",
  primaryKeys = ["recordingId", "km"],
  foreignKeys =
    [
      ForeignKey(
        entity = RecordingEntity::class,
        parentColumns = ["id"],
        childColumns = ["recordingId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
)
data class SplitEntity(val recordingId: String, val km: Int, val movingMs: Long)

/** Running totals saved together with the points, so an interrupted recording can continue. */
data class Checkpoint(
  val distanceM: Double,
  val movingMs: Long,
  val pointCount: Int,
  val longestGapMs: Long,
  val steps: Int = 0,
  val splits: List<Split> = emptyList(),
)

/** Moving time spent on one full kilometre. */
data class Split(val km: Int, val movingMs: Long)

/** The totals to continue or finish an interrupted recording with. */
fun RecordingEntity.checkpoint(splits: List<Split> = emptyList()) =
  Checkpoint(distanceM, movingMs, pointCount, longestGapMs, steps, splits)
