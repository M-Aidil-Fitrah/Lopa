package com.lopa.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class ActivityType {
  RUN,
  WALK,
}

/** The distances that have a record. */
enum class RaceDistance(val meters: Double) {
  ONE_KM(1_000.0),
  FIVE_KM(5_000.0),
  TEN_KM(10_000.0),
  HALF_MARATHON(21_097.5),
}

/** How the runner felt, picked after finishing. */
enum class Feel {
  EASY,
  RIGHT,
  HARD,
  VERY_HARD,
}

/** One run or walk. [name] stays empty until the runner picks one other than the usual name. [syncedAtMs] is the [updatedAtMs] of the version that the server has. */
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
  /** Which version of the calculation found the best efforts. This stays on the phone. */
  @ColumnInfo(defaultValue = "0") val effortsVersion: Int = 0,
  /** What was planned, as JSON. Null for a plain run or walk. */
  val workout: String? = null,
  val shoeId: String? = null,
  /** Leaves the first 200 metres out of everything that is shared. */
  @ColumnInfo(defaultValue = "1") val hidesStart: Boolean = true,
  /** The steps of every minute of moving, like "112,118". Older recordings do not know them. */
  val rhythm: String? = null,
)

/** What the runner can change about a finished recording. */
data class Edits(
  val activity: ActivityType,
  val name: String?,
  val feel: Feel?,
  val shoeId: String? = null,
  val hidesStart: Boolean = true,
)

fun RecordingEntity.edits() = Edits(activity, name, feel, shoeId, hidesStart)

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
data class SplitEntity(
  val recordingId: String,
  val km: Int,
  val movingMs: Long,
  val steps: Int? = null,
)

/** Why a lap ended where it did: planned as a part of intervals, or marked by the runner. */
enum class LapKind {
  WARM_UP,
  REPEAT,
  REST,
  COOL_DOWN,
  MARKED,
}

/** A finished lap. Laps follow each other without a gap, from the start of the recording. */
@Entity(
  tableName = "lap",
  primaryKeys = ["recordingId", "number"],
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
data class LapEntity(
  val recordingId: String,
  val number: Int,
  val kind: LapKind,
  val distanceM: Double,
  val movingMs: Long,
)

/** The shortest moving time over one distance, anywhere in a recording. */
@Entity(
  tableName = "effort",
  primaryKeys = ["recordingId", "distance"],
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
data class EffortEntity(val recordingId: String, val distance: RaceDistance, val movingMs: Long)

/** Running totals saved together with the points, so an interrupted recording can continue. */
data class Checkpoint(
  val distanceM: Double,
  val movingMs: Long,
  val pointCount: Int,
  val longestGapMs: Long,
  val steps: Int = 0,
  val splits: List<Split> = emptyList(),
  val laps: List<Lap> = emptyList(),
  /** The steps of every minute of moving. */
  val rhythm: List<Int> = emptyList(),
)

/** Moving time and steps spent on one full kilometre. Older ones do not know their steps. */
data class Split(val km: Int, val movingMs: Long, val steps: Int? = null)

/** One lap with its own distance and moving time. */
data class Lap(val kind: LapKind, val distanceM: Double, val movingMs: Long)

/** The totals to continue or finish an interrupted recording with. */
fun RecordingEntity.checkpoint(
  splits: List<Split> = emptyList(),
  laps: List<Lap> = emptyList(),
) =
  Checkpoint(
    distanceM,
    movingMs,
    pointCount,
    longestGapMs,
    steps,
    splits,
    laps,
    rhythm?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty(),
  )
