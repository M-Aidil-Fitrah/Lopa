package com.lopa.app.shoes

import com.lopa.app.data.ItemDao
import com.lopa.app.data.RecordingEntity
import com.lopa.app.training.Intervals
import com.lopa.app.training.workoutOf
import com.lopa.wire.wireJson
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** A pair of shoes that lasts for [limitKm], of which [startKm] were run before Lopa. */
data class Shoe(
  val id: String,
  val name: String,
  val limitKm: Int,
  val startKm: Int = 0,
  val retired: Boolean = false,
) {
  /** How far they went, with every one of [recordings] they were worn for. */
  fun wornM(recordings: List<RecordingEntity>): Double =
    startKm * 1_000.0 + recordings.filter { it.shoeId == id }.sumOf { it.distanceM }
}

class ShoeStore(
  private val items: ItemDao,
  private val now: () -> Long = System::currentTimeMillis,
  private val onChange: () -> Unit = {},
) {
  /** The one that was changed last comes first. */
  val all: Flow<List<Shoe>> =
    items.ofKind(KIND).map { all -> all.mapNotNull { read(it.id, it.body) } }

  /** Keeps a new shoe when its id is empty. Gives the id back. */
  suspend fun save(shoe: Shoe): String {
    val id = shoe.id.ifEmpty { UUID.randomUUID().toString() }
    val body = ShoeBody(shoe.name, shoe.limitKm, shoe.startKm, shoe.retired)
    items.write(KIND, id, wireJson.encodeToString(body), now())
    onChange()
    return id
  }

  suspend fun delete(id: String) {
    items.write(KIND, id, null, now())
    onChange()
  }

  private fun read(id: String, body: String?): Shoe? =
    try {
      body
        ?.let { wireJson.decodeFromString<ShoeBody>(it) }
        ?.let { Shoe(id, it.name, it.limitKm, it.startKm, it.retired) }
    } catch (_: SerializationException) {
      null
    }

  private companion object {
    const val KIND = "shoe"
  }
}

@Serializable
private class ShoeBody(
  val name: String,
  val limitKm: Int,
  val startKm: Int = 0,
  val retired: Boolean = false,
)

/** What was most likely worn for [recording]: the same as the last time for something like it. */
fun usualShoe(
  recording: RecordingEntity,
  recordings: List<RecordingEntity>,
  shoes: List<Shoe>,
): Shoe? {
  val inUse = shoes.filter { !it.retired }
  val before =
    recordings
      .filter { it.startedAtMs < recording.startedAtMs && it.activity == recording.activity }
      .sortedByDescending { it.startedAtMs }
  fun lastWorn(among: List<RecordingEntity>) =
    among.firstNotNullOfOrNull { worn -> inUse.find { it.id == worn.shoeId } }
  val alike = before.filter { it.isIntervals() == recording.isIntervals() }
  return lastWorn(alike) ?: lastWorn(before) ?: inUse.singleOrNull()
}

private fun RecordingEntity.isIntervals() = workoutOf(workout) is Intervals
