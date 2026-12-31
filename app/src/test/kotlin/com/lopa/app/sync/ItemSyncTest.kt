package com.lopa.app.sync

import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.RaceDistance.FIVE_KM
import com.lopa.app.data.RaceDistance.TEN_KM
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.photo.MemoryFiles
import com.lopa.app.photo.Photos
import com.lopa.app.progress.GoalStore
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.WeekGoal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Two phones with one server. */
class ItemSyncTest {

  private inner class Phone {
    val database: LopaDatabase = inMemoryDatabase()
    val goals = GoalStore(database.items(), now = { now })
    val sync = Sync(database.recordings(), database.items(), Photos(database.photos(), MemoryFiles()))

    suspend fun waiting() = database.items().unsentCount().first()
  }

  private var now = 10L
  private val server = FakeServer()
  private val old = Phone()
  private val new = Phone()
  private val five = TimeGoal(FIVE_KM, 1_500_000)

  @After
  fun close() {
    old.database.close()
    new.database.close()
  }

  @Test
  fun aNewPhoneGetsTheGoalsWhenItConnects() = runBlocking {
    old.goals.set(five)
    old.goals.set(WeekGoal(runM = 20_000))
    old.sync.sendAll(server)
    assertEquals(0, old.waiting())

    assertEquals(0, new.sync.compare(server))
    assertEquals(listOf(five), new.goals.times.first())
    assertEquals(WeekGoal(runM = 20_000), new.goals.week.first())
    assertEquals(0, new.waiting())
  }

  @Test
  fun aRemovedGoalStaysRemoved() = runBlocking {
    old.goals.set(five)
    old.sync.sendAll(server)
    new.sync.compare(server)
    now = 20
    new.goals.remove(five)
    new.sync.sendAll(server)
    assertNull(server.items.values.single().body)
    old.sync.compare(server)
    assertEquals(emptyList<TimeGoal>(), old.goals.times.first())
  }

  @Test
  fun theNewestGoalWinsOnBothSides() = runBlocking {
    old.goals.set(five)
    now = 20
    new.goals.set(five.copy(movingMs = 1_440_000))
    new.sync.sendAll(server)
    // Sending the older one brings the newer one back.
    old.sync.sendAll(server)
    assertEquals(1_440_000, old.goals.times.first().single().movingMs)
    assertEquals(0, old.waiting())
    now = 30
    old.goals.set(five.copy(movingMs = 1_380_000))
    old.sync.compare(server)
    assertEquals(1_380_000, old.goals.times.first().single().movingMs)
    old.sync.sendAll(server)
    new.sync.compare(server)
    assertEquals(1_380_000, new.goals.times.first().single().movingMs)
  }

  @Test
  fun whatTheServerLostIsSentAgain() = runBlocking {
    old.goals.set(five)
    old.goals.set(TimeGoal(TEN_KM, 3_000_000))
    old.goals.remove(TimeGoal(TEN_KM, 3_000_000))
    old.sync.sendAll(server)
    server.items.clear()
    old.sync.compare(server)
    assertEquals(1, old.waiting())
    old.sync.sendAll(server)
    assertEquals(listOf("FIVE_KM"), server.items.values.map { it.id })
  }

  @Test
  fun aRefusedGoalHoldsUpNothing() = runBlocking {
    old.goals.set(five)
    old.goals.set(TimeGoal(TEN_KM, 3_000_000))
    server.refuses = "FIVE_KM"
    assertEquals(1, old.sync.sendAll(server))
    assertEquals(listOf("TEN_KM"), server.items.values.map { it.id })
  }
}
