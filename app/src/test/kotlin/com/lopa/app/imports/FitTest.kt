package com.lopa.app.imports

import com.lopa.app.imports.FitFile.Companion.cadence
import com.lopa.app.imports.FitFile.Companion.distance
import com.lopa.app.imports.FitFile.Companion.height
import com.lopa.app.imports.FitFile.Companion.lat
import com.lopa.app.imports.FitFile.Companion.lon
import com.lopa.app.imports.FitFile.Companion.sport
import com.lopa.app.imports.FitFile.Companion.stamp
import com.lopa.app.imports.FitFile.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class FitTest {

  private fun moment(second: Int) =
    listOf(stamp(second), lat(second * 3.0), lon(), distance(second * 3.0), height(20.0), cadence(88))

  private fun FitFile.read() = readRuns(bytes().inputStream())

  @Test
  fun aRunFromAWatch() {
    for (bigEndian in listOf(false, true)) {
      val file = FitFile(bigEndian)
      // Things that say nothing about the way, such as who made the watch.
      file.message(0, listOf(Field(0, 1, 0x00, 4), Field(3, 4, 0x8C, 99)), local = 3)
      file.define(1, 20, moment(0))
      repeat(3) { file.data(1, moment(it)) }
      file.message(18, listOf(stamp(3), sport(1)), local = 2)
      val run = file.read().single()
      assertEquals(Sport.RUN, run.sport)
      assertNull(run.name)
      assertEquals(listOf(START_MS, START_MS + 1_000, START_MS + 2_000), run.points.map { it.wallMs })
      val last = run.points.last()
      assertEquals(north(6.0), last.lat!!, 1e-6)
      assertEquals(106.8, last.lon!!, 1e-6)
      assertEquals(6.0, last.distanceM!!, 1e-9)
      assertEquals(20.0, last.altM!!, 1e-9)
      assertEquals(88, last.cadence)
    }
  }

  @Test
  fun whatTheWatchDidNotKnowIsLeftOut() {
    val file = FitFile()
    file.message(
      20,
      listOf(
        stamp(0),
        Field(0, 4, 0x85, 0x7FFFFFFF),
        Field(1, 4, 0x85, 0x7FFFFFFF),
        Field(2, 2, 0x84, 0xFFFF),
        Field(5, 4, 0x86, 0xFFFFFFFF),
        Field(4, 1, 0x02, 0xFF),
      ),
    )
    assertEquals(ForeignPoint(0, START_MS), file.read().single().points.single())
  }

  @Test
  fun theFinerHeightWins() {
    val file = FitFile()
    file.message(20, listOf(stamp(0), height(20.0), Field(78, 4, 0x86, (531.4 * 5).toLong())))
    assertEquals(31.4, file.read().single().points.single().altM!!, 1e-9)
  }

  @Test
  fun aPauseStartsANewStretch() {
    val file = FitFile()
    val timer = { second: Int, type: Int -> listOf(stamp(second), Field(0, 1, 0x00, 0), Field(1, 1, 0x00, type.toLong())) }
    file.message(21, timer(0, 0))
    file.message(20, moment(0))
    file.message(21, timer(1, 4))
    file.message(21, timer(90, 0))
    file.message(20, moment(90))
    assertEquals(listOf(0, 1), file.read().single().points.map { it.segment })
  }

  /** Small watches save room: the time is five bits of the header, counted on from the last one. */
  @Test
  fun aShortTimeIsCountedOn() {
    val file = FitFile()
    file.message(20, listOf(stamp(0)), local = 0)
    file.define(1, 20, listOf(distance(0.0)))
    val offset = (START_MS / 1_000 - FitFile.EPOCH_S).toInt() and 0x1F
    listOf(5, 30, 40).forEach { file.data(0x80 or (1 shl 5) or ((offset + it) and 0x1F), listOf(distance(it.toDouble()))) }
    assertEquals(
      listOf(0L, 5_000, 30_000, 40_000),
      file.read().single().points.map { it.wallMs - START_MS },
    )
  }

  @Test
  fun fieldsOfTheMakerAreSkipped() {
    val file = FitFile()
    file.define(0, 20, moment(0), developer = 3)
    repeat(2) { file.data(0, moment(it), developer = 3) }
    assertEquals(listOf(0.0, 3.0), file.read().single().points.map { it.distanceM })
  }

  @Test
  fun sports() {
    val names = mapOf(1 to Sport.RUN, 11 to Sport.WALK, 17 to Sport.WALK, 2 to Sport.OTHER, 0 to null)
    for ((number, sport) in names) {
      val file = FitFile()
      file.message(20, moment(0))
      file.message(18, listOf(stamp(1), sport(number)))
      assertEquals("$number", sport, file.read().single().sport)
    }
  }

  @Test
  fun aFileThatWasCutOffIsRefused() {
    val file = FitFile()
    repeat(20) { file.message(20, moment(it)) }
    assertThrows(NotARunException::class.java) { readRuns(file.bytes().copyOf(200).inputStream()) }
    // Data without a description of it.
    val lost = FitFile().apply { data(0, moment(0)) }
    assertThrows(NotARunException::class.java) { lost.read() }
  }

  @Test
  fun aFileWithoutMomentsIsNoRecording() {
    assertEquals(emptyList<ForeignRun>(), FitFile().apply { message(18, listOf(stamp(1), sport(1))) }.read())
  }
}
