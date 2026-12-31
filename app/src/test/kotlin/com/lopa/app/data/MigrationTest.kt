package com.lopa.app.data

import android.content.Context
import android.content.ContextWrapper
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.lopa.app.progress.Efforts
import com.lopa.app.progress.TrackedRun
import java.io.File
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Opens a database file made by an older version of the app. */
class MigrationTest {

  @get:Rule val folder = TemporaryFolder()

  @Test
  fun recordingsFromVersionOneSurvive() = runBlocking {
    val file = File(folder.root, "lopa.db")
    val old = BundledSQLiteDriver().open(file.path)
    createStatements(version = 1).forEach { old.execSQL(it) }
    old.execSQL(
      "INSERT INTO recording VALUES ('old', 'WALK', 1000, 2000, 4630.5, 1500000, 1, 900, 6100, 2000, NULL, NULL)"
    )
    old.execSQL("INSERT INTO point VALUES (1, 'old', 0, 1000, 1000, 5.5, 95.3, NULL, 2.0, 1.4)")
    old.execSQL("INSERT INTO split VALUES ('old', 1, 340000)")
    old.execSQL("PRAGMA user_version = 1")
    old.close()

    val db = open(file)
    val store = RecordingStore(db.recordings())
    val run = store.finished().first().single()
    assertEquals("old", run.id)
    assertEquals(4630.5, run.distanceM, 0.0)
    assertEquals(6_100, run.steps)
    assertNull(run.name)
    assertNull(run.feel)
    assertEquals(1, db.recordings().pointCount("old"))
    assertEquals(listOf(Split(1, 340_000)), store.splits("old"))
    db.close()
  }

  /** Runs that were recorded before there were records get theirs too. */
  @Test
  fun runsFromVersionTwoGetTheirRecords() = runBlocking {
    val run = TrackedRun().apply { run(1_050.0, 315) }
    val file = File(folder.root, "lopa.db")
    val old = BundledSQLiteDriver().open(file.path)
    createStatements(version = 2).forEach { old.execSQL(it) }
    old.execSQL(
      "INSERT INTO recording VALUES ('old', 'RUN', 1000, 320000, ${run.totals.distanceM}, ${run.totals.movingMs}, ${run.points.size}, 1000, 940, 2000, NULL, 2000, 'Taman', 'EASY')"
    )
    old.execSQL("BEGIN")
    run.points.forEach {
      old.execSQL(
        "INSERT INTO point VALUES (NULL, 'old', 0, ${it.movingMs}, ${it.wallMs}, ${it.lat}, ${it.lon}, NULL, 4.0, NULL)"
      )
    }
    old.execSQL("COMMIT")
    old.execSQL("PRAGMA user_version = 2")
    old.close()

    val db = open(file)
    val efforts = Efforts(db.efforts(), db.recordings())
    val keeping = launch { efforts.keepUp() }
    val found = withTimeout(5_000) { efforts.ofRuns.first { it.isNotEmpty() } }.single()
    keeping.cancelAndJoin()
    assertEquals(300_000.0, found.movingMs.toDouble(), 1_000.0)
    val kept = db.recordings().finished().first().single()
    assertEquals("Taman", kept.name)
    assertEquals(Feel.EASY, kept.feel)
    assertEquals(0, db.recordings().unsentCount().first())
    assertEquals(run.points.size, db.recordings().pointCount("old"))
    db.close()
  }

  /** Laps and workouts are new in version four, and old recordings have neither. */
  @Test
  fun recordingsFromVersionThreeCanStillBeContinued() = runBlocking {
    val file = File(folder.root, "lopa.db")
    val old = BundledSQLiteDriver().open(file.path)
    createStatements(version = 3).forEach { old.execSQL(it) }
    old.execSQL(
      "INSERT INTO recording VALUES ('old', 'RUN', 1000, NULL, 1200.0, 400000, 0, 900, 1100, 2000, NULL, NULL, NULL, NULL, 0)"
    )
    old.execSQL("INSERT INTO split VALUES ('old', 1, 340000)")
    old.execSQL("INSERT INTO item VALUES ('week-goal', 'week', '{}', 5, NULL)")
    old.execSQL("PRAGMA user_version = 3")
    old.close()

    val db = open(file)
    val store = RecordingStore(db.recordings())
    val run = store.unfinished()!!
    assertNull(run.workout)
    assertEquals(emptyList<Lap>(), store.laps("old"))
    val lap = Lap(LapKind.MARKED, 1_250.0, 420_000)
    store.save("old", emptyList(), run.checkpoint(store.splits("old"), listOf(lap)))
    assertEquals(listOf(lap), store.laps("old"))
    assertEquals(1, db.items().all().size)
    db.close()
  }

  /** The steps of a kilometre are new in version five. */
  @Test
  fun kilometresFromVersionFourSurvive() = runBlocking {
    val file = File(folder.root, "lopa.db")
    val old = BundledSQLiteDriver().open(file.path)
    createStatements(version = 4).forEach { old.execSQL(it) }
    old.execSQL(
      "INSERT INTO recording VALUES ('old', 'WALK', 1000, NULL, 1200.0, 700000, 0, 900, 1500, 2000, NULL, NULL, NULL, NULL, 0, NULL)"
    )
    old.execSQL("INSERT INTO split VALUES ('old', 1, 690000)")
    old.execSQL("PRAGMA user_version = 4")
    old.close()

    val db = open(file)
    val store = RecordingStore(db.recordings())
    val before = store.splits("old")
    assertEquals(listOf(Split(1, 690_000)), before)
    val second = Split(2, 710_000, 1_390)
    store.save("old", emptyList(), store.unfinished()!!.checkpoint(before + second))
    assertEquals(listOf(Split(1, 690_000), second), store.splits("old"))
    db.close()
  }

  /** Tracks are new in version six, and are made for every recording that is already there. */
  @Test
  fun recordingsFromVersionFiveGetATrack() = runBlocking {
    val file = File(folder.root, "lopa.db")
    val old = BundledSQLiteDriver().open(file.path)
    createStatements(version = 5).forEach { old.execSQL(it) }
    old.execSQL(
      "INSERT INTO recording VALUES ('old', 'RUN', 1000, 9000, 1200.0, 700000, 0, 900, 1500, 2000, NULL, NULL, NULL, NULL, 0, NULL)"
    )
    old.execSQL("PRAGMA user_version = 5")
    old.close()

    val db = open(file)
    assertEquals(listOf("old"), db.tracks().waiting(1).first())
    db.close()
  }

  /** Shoes, photos and hiding the start are new in version seven. */
  @Test
  fun recordingsFromVersionSixHideTheirStart() = runBlocking {
    val file = File(folder.root, "lopa.db")
    val old = BundledSQLiteDriver().open(file.path)
    createStatements(version = 6).forEach { old.execSQL(it) }
    old.execSQL(
      "INSERT INTO recording VALUES ('old', 'RUN', 1000, 9000, 1200.0, 700000, 0, 900, 1500, 2000, NULL, 2000, 'Taman', NULL, 0, NULL)"
    )
    old.execSQL("PRAGMA user_version = 6")
    old.close()

    val db = open(file)
    val run = RecordingStore(db.recordings()).finished().first().single()
    assertEquals("Taman", run.name)
    assertEquals(true, run.hidesStart)
    assertNull(run.shoeId)
    assertNull(run.rhythm)
    assertEquals(0, db.recordings().unsentCount().first())
    assertEquals(0, db.photos().unsentCount().first())
    db.close()
  }

  private fun open(file: File): LopaDatabase {
    val context =
      object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this

        override fun getDatabasePath(name: String): File = file
      }
    return Room.databaseBuilder(context, LopaDatabase::class.java, file.name)
      .setDriver(BundledSQLiteDriver())
      .build()
  }

  /** The exact tables of [version], from the schema that Room saved when that version was built. */
  private fun createStatements(version: Int): List<String> {
    val schema = File("schemas/${LopaDatabase::class.java.name}/$version.json").readText()
    val table = Regex("\"tableName\": \"(\\w+)\",\\s+\"createSql\": \"(.+?)\"")
    val index = Regex("\"createSql\": \"(CREATE INDEX .+?)\"")
    val setup = Regex("\"((?:CREATE TABLE IF NOT EXISTS|INSERT OR REPLACE INTO) room_master_table .+?)\"")
    return table.findAll(schema).map { it.groupValues[2].replace("\${TABLE_NAME}", it.groupValues[1]) }.toList() +
      index.findAll(schema).map { it.groupValues[1].replace("\${TABLE_NAME}", "point") } +
      setup.findAll(schema).map { it.groupValues[1] }
  }
}
