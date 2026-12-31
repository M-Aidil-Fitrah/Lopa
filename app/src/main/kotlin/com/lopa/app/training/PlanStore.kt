package com.lopa.app.training

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.ItemDao
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.monday
import com.lopa.app.history.date
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.estimates
import com.lopa.app.progress.recordsOf
import com.lopa.wire.wireJson
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException

/** The plan the runner follows, if any. */
class PlanStore(
  private val items: ItemDao,
  private val now: () -> Long = System::currentTimeMillis,
  private val onChange: () -> Unit = {},
) {
  val plan: Flow<TrainingPlan?> =
    items.ofKind(KIND).map { all -> all.firstNotNullOfOrNull { read(it.body) } }

  suspend fun start(plan: TrainingPlan) = write(wireJson.encodeToString(plan))

  suspend fun stop() = write(null)

  private suspend fun write(body: String?) {
    items.write(KIND, "plan", body, now())
    onChange()
  }

  private fun read(body: String?): TrainingPlan? =
    try {
      body?.let { wireJson.decodeFromString<TrainingPlan>(it) }
    } catch (_: SerializationException) {
      null
    }

  private companion object {
    const val KIND = "plan"
  }
}

/** Eight weeks towards [goal], from the next Monday on and from what the runner can do now. */
fun planFor(
  goal: TimeGoal,
  efforts: List<Effort>,
  recordings: List<RecordingEntity>,
  today: LocalDate,
  zone: ZoneId,
): TrainingPlan {
  val nowMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
  val now =
    recordsOf(efforts)[goal.distance]?.movingMs
      ?: estimates(efforts, recordings, nowMs)[goal.distance]
      ?: (goal.movingMs * 11 / 10)
  val since = today.minusDays(RECENT_DAYS)
  val longest =
    recordings
      .filter { it.activity == ActivityType.RUN && it.date(zone) > since }
      .maxOfOrNull { it.distanceM }
  val monday = today.monday().let { if (it == today) it else it.plusWeeks(1) }
  return TrainingPlan(
    goal.distance,
    goal.movingMs,
    now.coerceAtLeast(goal.movingMs),
    monday.toEpochDay(),
    longest?.toInt() ?: 0,
  )
}

private const val RECENT_DAYS = 42L
