package com.lopa.app.sync

import com.lopa.app.data.ActivityType
import com.lopa.app.data.Checkpoint
import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.RecordingStore
import com.lopa.app.data.inMemoryDatabase
import com.lopa.app.photo.MemoryFiles
import com.lopa.app.photo.Photos
import com.lopa.app.progress.GoalStore
import com.lopa.app.progress.WeekGoal
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SyncCenterTest {

  private val phone = inMemoryDatabase()
  private val store = RecordingStore(phone.recordings())
  private val server = FakeServer()
  private val prefs = FakePreferences()
  private var key = newKey()
  private val asked = mutableListOf<Pair<String, String>>()
  private var scheduled = 0
  private val center = center()

  @After fun close() = phone.close()

  @Test
  fun connectingTriesTheServerFirst() = runBlocking {
    finishedRun()
    center.connect(" Lopa.example.com/ ", " token-1 \n")
    assertEquals(listOf("https://lopa.example.com" to "token-1"), asked)
    assertEquals("https://lopa.example.com", center.status.value.address)
    assertNull(center.work.value.problem)
    assertEquals(1, scheduled)
  }

  @Test
  fun whatDoesNotWorkIsNotKept() = runBlocking {
    center.connect("http://lopa.example.com", "token-1")
    assertEquals(SyncProblem.BAD_ADDRESS, center.work.value.problem)
    // A header cannot hold these, so there is no need to ask.
    center.connect("lopa.example.com", "tokén")
    assertEquals(SyncProblem.WRONG_TOKEN, center.work.value.problem)
    center.connect("lopa.example.com", "")
    assertEquals(SyncProblem.WRONG_TOKEN, center.work.value.problem)
    assertEquals(0, asked.size)

    server.problem = SyncProblem.UNREACHABLE
    center.connect("lopa.example.com", "token-1")
    assertEquals(SyncProblem.UNREACHABLE, center.work.value.problem)
    assertEquals(SyncStatus(), center.status.value)
    assertEquals(0, scheduled)
  }

  @Test
  fun theTokenIsKeptLockedAndSurvivesARestart() = runBlocking {
    connect()
    assertFalse(prefs.values.values.any { "token-1" in it.toString() })
    val again = center()
    assertEquals("https://lopa.example.com", again.status.value.address)
    asked.clear()
    finishedRun()
    assertNull(again.send())
    assertEquals("token-1", asked.single().second)
    assertEquals(1, server.kept.size)
  }

  @Test
  fun sendingRemembersHowItWent() = runBlocking {
    connect()
    finishedRun()
    server.problem = SyncProblem.UNREACHABLE
    assertEquals(SyncProblem.UNREACHABLE, center.send())
    assertEquals(SyncProblem.UNREACHABLE, center.status.value.problem)
    assertNull(center.status.value.lastSentAtMs)

    server.problem = null
    assertNull(center.send())
    assertEquals(SyncStatus("https://lopa.example.com", lastSentAtMs = 77), center.status.value)
    assertEquals(center.status.value, center().status.value)

    server.refuses = finishedRun()
    assertNull(center.send())
    assertEquals(1, center.status.value.refused)
  }

  @Test
  fun nothingIsSentWithoutAServer() = runBlocking {
    finishedRun()
    center.changed()
    assertNull(center.send())
    assertEquals(0, scheduled)
    assertEquals(0, asked.size)
  }

  @Test
  fun aLostKeyAsksForTheTokenAgain() = runBlocking {
    connect()
    key = newKey()
    assertEquals(SyncProblem.WRONG_TOKEN, center.send())
    assertEquals(SyncProblem.WRONG_TOKEN, center.status.value.problem)
  }

  @Test
  fun openingTheAppSendsWhatWaited() = runBlocking {
    connect()
    center.sendWaiting()
    assertEquals(0, scheduled)
    finishedRun()
    center.sendWaiting()
    assertEquals(1, scheduled)
  }

  @Test
  fun sendingByHandAlsoFindsWhatTheServerLost() = runBlocking {
    connect()
    val id = finishedRun()
    center.send()
    server.kept.clear()
    center.sendNow()
    assertEquals(setOf(id), server.kept.keys)
    assertEquals(SyncWork(), center.work.value)
  }

  @Test
  fun aGoalWaitsToBeSentLikeARecording() = runBlocking {
    connect()
    GoalStore(phone.items(), onChange = center::changed).set(WeekGoal(runM = 20_000))
    assertEquals(1, scheduled)
    assertEquals(1, center.waiting.first())
    assertNull(center.send())
    assertEquals(0, center.waiting.first())
    assertEquals(1, server.items.size)
  }

  @Test
  fun restoringTellsHowManyCame() = runBlocking {
    connect()
    finishedRun()
    finishedRun()
    center.send()
    val newPhone = inMemoryDatabase()
    prefs.values.clear()
    val newCenter = center(newPhone)
    newCenter.connect("lopa.example.com", "token-1")
    assertEquals(2, newCenter.work.value.canRestore)
    newCenter.restore()
    assertEquals(SyncWork(restored = 2), newCenter.work.value)
    assertEquals(2, newPhone.recordings().finished().first().size)
    server.problem = SyncProblem.SERVER_TROUBLE
    newCenter.restore()
    assertEquals(SyncWork(problem = SyncProblem.SERVER_TROUBLE), newCenter.work.value)
    newPhone.close()
  }

  @Test
  fun disconnectingForgetsTheTokenButKeepsTheRecordings() = runBlocking {
    connect()
    finishedRun()
    center.disconnect()
    assertEquals(SyncStatus(), center.status.value)
    assertEquals(0, prefs.values.size)
    assertEquals(1, store.finished().first().size)
  }

  private suspend fun connect() {
    center.connect("lopa.example.com", "token-1")
    scheduled = 0
  }

  private fun center(database: LopaDatabase = phone) =
    SyncCenter(
      database.recordings(),
      database.items(),
      Photos(database.photos(), MemoryFiles()),
      SyncAccount(prefs, SecretBox { key }),
      schedule = { scheduled++ },
      serverAt = { address, token -> server.also { asked += address to token } },
      now = { 77 },
    )

  private suspend fun finishedRun(): String {
    val id = store.begin(ActivityType.RUN, startedAtMs = 1)
    store.finish(id, endedAtMs = 2, Checkpoint(1_000.0, 300_000, 0, 0))
    return id
  }

  private fun newKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
