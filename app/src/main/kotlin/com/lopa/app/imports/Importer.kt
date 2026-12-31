package com.lopa.app.imports

import com.lopa.app.data.RecordingDao
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.Span
import com.lopa.app.data.SplitEntity
import com.lopa.app.record.toRhythmText
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What became of a run in a file. */
enum class Arrival {
  ADDED,
  /** It was here already, from the same file or recorded in another way. */
  KNOWN,
  OTHER_SPORT,
  /** There is no way in it, such as a route that was only drawn. */
  EMPTY,
  BROKEN,
}

/** Turns runs from other apps and watches into recordings. */
class Importer(
  private val recordings: RecordingDao,
  private val now: () -> Long = System::currentTimeMillis,
) {
  /**
   * [name] and [sport] are what is known about the [file] from elsewhere, and win from what is in
   * it. A run that was deleted from Lopa only comes back with [bringBack].
   */
  suspend fun add(
    file: InputStream,
    name: String? = null,
    sport: Sport? = null,
    bringBack: Boolean = false,
  ): List<Arrival> {
    val runs =
      try {
        withContext(Dispatchers.IO) { readRuns(file) }
      } catch (_: NotARunException) {
        return listOf(Arrival.BROKEN)
      }
    if (runs.isEmpty()) return listOf(Arrival.EMPTY)
    return runs.map { add(ForeignRun(name ?: it.name, sport ?: it.sport, it.points), bringBack) }
  }

  private suspend fun add(run: ForeignRun, bringBack: Boolean): Arrival {
    if (run.sport == Sport.OTHER) return Arrival.OTHER_SPORT
    val measured = withContext(Dispatchers.Default) { measure(run) } ?: return Arrival.EMPTY
    val activity = measured.activity ?: return Arrival.OTHER_SPORT
    val span = Span(measured.startedAtMs, measured.endedAtMs)
    val same = recordings.during(span.startedAtMs, span.endedAtMs).filter { it.isSameRunAs(span) }
    if (same.any { !bringBack || it.deletedAtMs == null }) return Arrival.KNOWN

    // Made from the moment it began, so another phone gives the same run the same id.
    val id = UUID.nameUUIDFromBytes("import ${measured.startedAtMs}".encodeToByteArray()).toString()
    val updatedAtMs = maxOf(now(), (recordings.withDeleted(id)?.updatedAtMs ?: 0) + 1)
    val totals = measured.totals
    recordings.replaceOlder(
      RecordingEntity(
        id = id,
        activity = activity,
        startedAtMs = measured.startedAtMs,
        endedAtMs = measured.endedAtMs,
        distanceM = totals.distanceM,
        movingMs = totals.movingMs,
        pointCount = totals.pointCount,
        longestGapMs = totals.longestGapMs,
        steps = totals.steps,
        updatedAtMs = updatedAtMs,
        name = measured.name?.trim()?.take(LONGEST_NAME)?.ifEmpty { null },
        rhythm = totals.rhythm.toRhythmText(),
      ),
      measured.points.map { it.copy(recordingId = id) },
      totals.splits.map { SplitEntity(id, it.km, it.movingMs, it.steps) },
    )
    return Arrival.ADDED
  }

  private companion object {
    const val LONGEST_NAME = 80
  }
}

/** A watch and a phone never start at the same moment, but half of the time is hardly chance. */
private fun Span.isSameRunAs(other: Span): Boolean {
  val both = minOf(endedAtMs, other.endedAtMs) - maxOf(startedAtMs, other.startedAtMs)
  return both * 2 >= minOf(endedAtMs - startedAtMs, other.endedAtMs - other.startedAtMs)
}
