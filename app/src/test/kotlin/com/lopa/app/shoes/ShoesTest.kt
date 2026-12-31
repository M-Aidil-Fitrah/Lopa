package com.lopa.app.shoes

import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.training.Intervals
import com.lopa.app.training.toJson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShoesTest {
  private val database = inMemoryDatabase()
  private var changes = 0
  private val store = ShoeStore(database.items(), now = { 5 }, onChange = { changes++ })

  @After fun close() = database.close()

  private val daily = Shoe("daily", "Sepatu harian", limitKm = 700, startKm = 300)
  private val fast = Shoe("fast", "Sepatu interval", limitKm = 500)

  private fun recording(
    id: Int,
    shoe: String?,
    activity: ActivityType = ActivityType.RUN,
    workout: String? = null,
    meters: Double = 6_000.0,
  ) =
    RecordingEntity(
      "$id", activity, startedAtMs = id * 1_000L, endedAtMs = 1, distanceM = meters, updatedAtMs = 0,
      shoeId = shoe, workout = workout,
    )

  @Test
  fun shoesAreKeptAndCanBeDeleted() = runBlocking {
    val id = store.save(Shoe("", "Sepatu harian", 700))
    assertEquals(listOf(Shoe(id, "Sepatu harian", 700)), store.all.first())
    store.save(Shoe(id, "Sepatu lama", 650, startKm = 40, retired = true))
    assertEquals(listOf(Shoe(id, "Sepatu lama", 650, 40, true)), store.all.first())
    store.delete(id)
    assertEquals(emptyList<Shoe>(), store.all.first())
    assertEquals(3, changes)
  }

  @Test
  fun aShoeCarriesEveryRecordingItWasWornFor() {
    val all = listOf(recording(1, "daily"), recording(2, "fast"), recording(3, "daily", ActivityType.WALK), recording(4, null))
    assertEquals(312_000.0, daily.wornM(all), 0.0)
    assertEquals(6_000.0, fast.wornM(all), 0.0)
  }

  @Test
  fun theUsualShoeIsTheOneFromTheLastTime() {
    val both = listOf(daily, fast)
    val before = listOf(recording(3, null), recording(2, "fast"), recording(1, "daily"))
    assertEquals(fast, usualShoe(recording(4, null), before, both))
    // Later ones and those of the other kind say nothing about this one.
    assertEquals(daily, usualShoe(recording(2, null), before, both))
    assertEquals(null, usualShoe(recording(4, null, ActivityType.WALK), before, both))
  }

  @Test
  fun intervalsHaveTheirOwnShoe() {
    val both = listOf(daily, fast)
    val intervals = Intervals().toJson()
    val before = listOf(recording(3, "daily"), recording(2, "fast", workout = intervals), recording(1, "daily"))
    assertEquals(fast, usualShoe(recording(4, null, workout = intervals), before, both))
    assertEquals(daily, usualShoe(recording(4, null), before.drop(1), both))
    assertEquals(daily, usualShoe(recording(4, null, workout = intervals), before.take(1), both))
  }

  @Test
  fun theOnlyShoeIsTheUsualOneButNotWhenItIsRetired() {
    assertEquals(daily, usualShoe(recording(1, null), emptyList(), listOf(daily)))
    val old = daily.copy(retired = true)
    assertNull(usualShoe(recording(4, null), listOf(recording(1, "daily")), listOf(old)))
    assertNull(usualShoe(recording(1, null), emptyList(), listOf(daily, fast)))
  }
}
