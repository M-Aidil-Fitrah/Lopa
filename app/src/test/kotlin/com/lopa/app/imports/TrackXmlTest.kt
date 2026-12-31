package com.lopa.app.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TrackXmlTest {

  private fun read(text: String) = readRuns(text.encodeToByteArray().inputStream())

  @Test
  fun aGpxFromStrava() {
    val run = readRuns(gpx(seconds = 2, cadence = 85).inputStream()).single()
    assertEquals("Lari pagi", run.name)
    assertEquals(Sport.RUN, run.sport)
    assertEquals(3, run.points.size)
    val second = run.points[1]
    assertEquals(START_MS + 1_000, second.wallMs)
    assertEquals(north(2.5), second.lat!!, 1e-9)
    assertEquals(106.8, second.lon!!, 1e-9)
    assertEquals(12.5, second.altM!!, 1e-9)
    assertEquals(85, second.cadence)
    assertNull(second.distanceM)
  }

  @Test
  fun everyStretchOfAGpxIsItsOwn() {
    val point = { second: Int -> """<trkpt lat="-6.2" lon="106.8"><time>${time(second)}</time></trkpt>""" }
    val run =
      read("<gpx><trk><trkseg>${point(0)}${point(1)}</trkseg><trkseg>${point(60)}</trkseg></trk></gpx>").single()
    assertEquals(listOf(0, 0, 1), run.points.map { it.segment })
    assertNull(run.name)
    assertNull(run.sport)
  }

  @Test
  fun aTimeMayHaveAnotherZone() {
    val run =
      read(
          """<gpx><trk><trkseg><trkpt lat="1" lon="2"><time>2026-12-30T05:24:00+07:00</time></trkpt>
          <trkpt lat="1" lon="2"><time>2026-12-29T22:24:01.500Z</time></trkpt></trkseg></trk></gpx>"""
        )
        .single()
    assertEquals(listOf(START_MS, START_MS + 1_500), run.points.map { it.wallMs })
  }

  /** A route that was drawn on a map. */
  @Test
  fun withoutTimesItIsNoRecording() {
    assertEquals(emptyList<ForeignRun>(), read("""<gpx><trk><trkseg><trkpt lat="1" lon="2"/></trkseg></trk></gpx>"""))
    assertEquals(emptyList<ForeignRun>(), read("""<gpx><rte><rtept lat="1" lon="2"/></rte></gpx>"""))
  }

  /** Strava puts spaces before the first line of its TCX files, which XML does not allow. */
  @Test
  fun aTcxFromStrava() {
    val run =
      read(
          """          <?xml version="1.0" encoding="UTF-8"?>
<TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2" xmlns:x="http://www.garmin.com/xmlschemas/ActivityExtension/v2">
<Activities><Activity Sport="Running"><Id>${time(0)}</Id>
<Lap StartTime="${time(0)}"><DistanceMeters>9999</DistanceMeters><Track>
<Trackpoint><Time>${time(0)}</Time><Position><LatitudeDegrees>-6.2</LatitudeDegrees><LongitudeDegrees>106.8</LongitudeDegrees></Position><AltitudeMeters>10</AltitudeMeters><DistanceMeters>0</DistanceMeters></Trackpoint>
<Trackpoint><Time>${time(4)}</Time><DistanceMeters>11.5</DistanceMeters><Extensions><x:TPX><x:Speed>2.9</x:Speed><x:RunCadence>84</x:RunCadence></x:TPX></Extensions></Trackpoint>
</Track></Lap>
<Lap StartTime="${time(5)}"><Track>
<Trackpoint><Time>${time(5)}</Time><Position><LatitudeDegrees>-6.1</LatitudeDegrees><LongitudeDegrees>106.9</LongitudeDegrees></Position><Cadence>86</Cadence></Trackpoint>
</Track></Lap></Activity></Activities></TrainingCenterDatabase>"""
        )
        .single()
    assertEquals(Sport.RUN, run.sport)
    assertEquals(listOf(-6.2, null, -6.1), run.points.map { it.lat })
    assertEquals(listOf(0.0, 11.5, null), run.points.map { it.distanceM })
    assertEquals(listOf(null, 84, 86), run.points.map { it.cadence })
    // A lap ends without a pause.
    assertEquals(listOf(0, 0, 0), run.points.map { it.segment })
  }

  @Test
  fun aPackedFileIsUnpacked() {
    assertEquals(3, readRuns(gzip(gpx(seconds = 2)).inputStream()).single().points.size)
  }

  @Test
  fun everythingElseIsRefused() {
    for (bytes in listOf("", "halo", "<html><body/></html>", "<kml/>")) {
      assertThrows(NotARunException::class.java) { read(bytes) }
    }
    // Cut off halfway.
    val whole = gpx(seconds = 5)
    assertThrows(NotARunException::class.java) { readRuns(whole.copyOf(whole.size / 2).inputStream()) }
    assertThrows(NotARunException::class.java) { readRuns(gzip(whole).copyOf(80).inputStream()) }
  }

  /** A file from somewhere else may not make the phone open others. */
  @Test
  fun nothingOutsideTheFileIsRead() {
    val run =
      try {
        read(
          """<!DOCTYPE gpx [<!ENTITY x SYSTEM "file:///etc/hostname">]><gpx><trk><name>a&x;b</name><trkseg>
          <trkpt lat="1" lon="2"><time>${time(0)}</time></trkpt></trkseg></trk></gpx>"""
        )
      } catch (_: NotARunException) {
        return
      }
    assertEquals("ab", run.single().name)
  }

  @Test
  fun sportsInManyWords() {
    for (word in listOf("running", "Run", "Trail Run", "VirtualRun", "Lari", "Lari Virtual", "9")) {
      assertEquals(word, Sport.RUN, sportOf(word))
    }
    for (word in listOf("walking", "Walk", "Hike", "hiking", "Jalan", "Jalan Kaki", "Mendaki")) {
      assertEquals(word, Sport.WALK, sportOf(word))
    }
    for (word in listOf("cycling", "Ride", "Biking", "Swim", "Bersepeda", "Renang", "E-Bike Ride", "Yoga", "Workout")) {
      assertEquals(word, Sport.OTHER, sportOf(word))
    }
    for (word in listOf(null, "", "Other", "Perjalanan", "57")) assertNull(word, sportOf(word))
  }
}
