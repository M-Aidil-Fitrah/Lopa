package com.lopa.app.steps

import com.lopa.app.data.ItemDao
import com.lopa.app.data.ItemEntity
import com.lopa.app.data.STEPS_KIND
import com.lopa.wire.wireJson
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** Keeps the steps of every day and how many there should be. Calls [onChange] once a day is over. */
class StepDays(
  private val items: ItemDao,
  private val zone: () -> ZoneId = ZoneId::systemDefault,
  private val now: () -> Long = System::currentTimeMillis,
  private val onChange: () -> Unit = {},
) {
  private val writing = Mutex()

  val days: Flow<Map<LocalDate, StepDay>> =
    items.ofKind(STEPS_KIND).map { all -> all.mapNotNull(::read).toMap() }

  val goal: Flow<Int> =
    items.ofKind(GOAL_KIND).map { all ->
      all.firstNotNullOfOrNull { parse<DayGoal>(it.body) }?.steps ?: DEFAULT_STEP_GOAL
    }

  /** Returns how many steps are new. */
  suspend fun add(reading: StepReading, bootedAtMs: Long): Int =
    writing.withLock {
      val today = Instant.ofEpochMilli(reading.atMs).atZone(zone()).toLocalDate()
      val stored = items.ofKind(STEPS_KIND).first().take(RECENT) + listOfNotNull(find(today))
      val before = stored.mapNotNull(::read).toMap()
      val changed = before.withReading(reading, bootedAtMs, goal.first(), zone())
      val bodies = changed.entries.associate { "${it.key}" to wireJson.encodeToString(it.value) }
      items.writeAll(STEPS_KIND, bodies, now())
      if (before.isNotEmpty() && today !in before) onChange()
      changed.entries.sumOf { (date, day) -> day.steps - (before[date]?.steps ?: 0) }
    }

  /** Counts from today on. The days before keep the goal they had. */
  suspend fun setGoal(steps: Int) {
    writing.withLock {
      items.write(GOAL_KIND, "day", wireJson.encodeToString(DayGoal(steps)), now())
      val newest = days.first().maxByOrNull { it.key } ?: return@withLock
      val body = wireJson.encodeToString(newest.value.copy(goal = steps))
      items.write(STEPS_KIND, "${newest.key}", body, now())
    }
    onChange()
  }

  private suspend fun find(date: LocalDate) = items.find(STEPS_KIND, "$date")

  private fun read(item: ItemEntity): Pair<LocalDate, StepDay>? =
    parse<StepDay>(item.body)?.let { LocalDate.parse(item.id) to it }

  private inline fun <reified T> parse(body: String?): T? =
    try {
      body?.let { wireJson.decodeFromString<T>(it) }
    } catch (_: SerializationException) {
      null
    }

  private companion object {
    const val GOAL_KIND = "day-goal"

    /** The day with the last reading is always among the ones written last. */
    const val RECENT = 5
  }
}

/** To walk this many [steps] every day. */
@Serializable internal data class DayGoal(val steps: Int)
