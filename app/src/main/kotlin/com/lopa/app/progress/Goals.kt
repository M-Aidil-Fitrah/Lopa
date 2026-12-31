package com.lopa.app.progress

import com.lopa.app.data.Effort
import com.lopa.app.data.ItemDao
import com.lopa.app.data.RaceDistance
import com.lopa.wire.wireJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

// These two also lie on the server as they are, so a name never changes and a new one needs a default.

/** To run [distance] in [movingMs]. */
@Serializable data class TimeGoal(val distance: RaceDistance, val movingMs: Long)

/** What to reach every week. Null for what does not matter to the runner. */
@Serializable
data class WeekGoal(val runM: Int? = null, val walkM: Int? = null, val movingMs: Long? = null)

/** The goals of the runner: one time for every distance, and one for the week. */
class GoalStore(
  private val items: ItemDao,
  private val now: () -> Long = System::currentTimeMillis,
  private val onChange: () -> Unit = {},
) {
  /** The one that was set last comes first. */
  val times: Flow<List<TimeGoal>> =
    items.ofKind(TIME).map { all -> all.mapNotNull { read<TimeGoal>(it.body) } }

  val week: Flow<WeekGoal> =
    items.ofKind(WEEK).map { all -> all.firstNotNullOfOrNull { read<WeekGoal>(it.body) } ?: WeekGoal() }

  suspend fun set(goal: TimeGoal) = write(TIME, goal.distance.name, wireJson.encodeToString(goal))

  suspend fun remove(goal: TimeGoal) = write(TIME, goal.distance.name, null)

  suspend fun set(goal: WeekGoal) = write(WEEK, "week", wireJson.encodeToString(goal))

  private suspend fun write(kind: String, id: String, body: String?) {
    items.write(kind, id, body, now())
    onChange()
  }

  private inline fun <reified T> read(body: String?): T? =
    try {
      body?.let { wireJson.decodeFromString<T>(it) }
    } catch (_: SerializationException) {
      null
    }

  private companion object {
    const val TIME = "time-goal"
    const val WEEK = "week-goal"
  }
}

/** Where the runner is between the [first] time over the distance and the goal. */
data class GoalProgress(val goal: TimeGoal, val first: Effort?, val record: Effort?) {
  /** Null while the distance was never run. */
  val leftMs: Long? =
    record?.let { ((it.movingMs / 1000 - goal.movingMs / 1000) * 1000).coerceAtLeast(0) }

  val reached: Boolean = leftMs == 0L

  val share: Float =
    when {
      first == null || record == null -> 0f
      reached -> 1f
      else -> (first.movingMs - record.movingMs).toFloat() / (first.movingMs - goal.movingMs)
    }
}

/** [efforts] has the oldest run first. */
fun progressOf(goal: TimeGoal, efforts: List<Effort>) =
  GoalProgress(goal, efforts.firstOrNull { it.distance == goal.distance }, recordsOf(efforts)[goal.distance])
