package com.lopa.app.share

import com.lopa.app.data.ActivityType
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RecordingEntity
import com.lopa.app.route.at
import java.time.LocalDate
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element

class GpxTest {
  private val run =
    RecordingEntity("1", ActivityType.RUN, startedAtMs = 1_798_583_040_000, endedAtMs = 1, updatedAtMs = 0)

  private fun point(segment: Int, second: Int, northM: Int, altM: Double? = 12.34) =
    at(segment, northM, 0).let {
      PointEntity(0, "1", segment, second * 1_000L, run.startedAtMs + second * 1_000L, it.lat, it.lon, altM, 4f, null)
    }

  private fun gpx(points: List<PointEntity>, name: String = "Lari pagi", recording: RecordingEntity = run) =
    StringBuilder().also { writeGpx(it, recording, name, points) }.toString()

  private fun read(gpx: String): Element =
    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(gpx.byteInputStream()).documentElement

  private fun Element.all(tag: String) = getElementsByTagName(tag).let { found -> List(found.length) { found.item(it) as Element } }

  @Test
  fun otherAppsCanReadIt() {
    val root = read(gpx(listOf(point(0, 0, 0), point(0, 1, 3), point(1, 9, 20, altM = null))))
    assertEquals("http://www.topografix.com/GPX/1/1", root.getAttribute("xmlns"))
    assertEquals("1.1", root.getAttribute("version"))
    assertEquals("running", root.all("type").single().textContent)
    assertEquals(listOf(2, 1), root.all("trkseg").map { it.all("trkpt").size })
    val second = root.all("trkpt")[1]
    assertEquals(3 / 110_574.0, second.getAttribute("lat").toDouble(), 1e-7)
    assertEquals("12.3", second.all("ele").single().textContent)
    assertEquals("2026-12-29T22:24:01Z", second.all("time").single().textContent)
    assertEquals(0, root.all("trkpt")[2].all("ele").size)
    assertEquals("walking", read(gpx(listOf(point(0, 0, 0)), recording = run.copy(activity = ActivityType.WALK))).all("type").single().textContent)
  }

  @Test
  fun aNameMayHaveAnyCharacter() {
    val name = "5 < 10 & \"cepat\" 🦌\u0000\u0008"
    assertEquals("5 < 10 & \"cepat\" 🦌", read(gpx(listOf(point(0, 0, 0)), name)).all("name").single().textContent)
  }

  /** What stage eleven promises: the first 200 metres are not in the file. */
  @Test
  fun aHiddenStartIsNotInTheFile() {
    val points = (0..100).map { point(0, it * 3, it * 10) }
    val shared = shareable(run.copy(hidesStart = true), points)
    val lats = read(gpx(shared)).all("trkpt").map { it.getAttribute("lat").toDouble() }
    assertFalse(lats.any { it * 110_574 < 199.9 })
    assertEquals(points.size, shareable(run.copy(hidesStart = false), points).size)
  }

  @Test
  fun theFileIsNamedAfterTheDayAndTheRun() {
    val day = LocalDate.of(2026, 12, 30)
    assertEquals("2026-12-30-lari-pagi", fileName(day, "Lari pagi"))
    assertEquals("2026-12-30-5-km-taman-kota", fileName(day, " 5 km / Taman\nKota! "))
    assertEquals("2026-12-30", fileName(day, "🦌"))
  }
}
