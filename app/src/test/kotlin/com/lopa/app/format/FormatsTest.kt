package com.lopa.app.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatsTest {

  @Test
  fun distanceRoundsDownWithComma() {
    assertEquals("0,00", formatDistanceKm(0.0))
    assertEquals("3,46", formatDistanceKm(3469.9))
    assertEquals("12,05", formatDistanceKm(12050.0))
  }

  @Test
  fun durationShowsHoursOnlyWhenNeeded() {
    assertEquals("0:34", formatDuration(34_000))
    assertEquals("18:56", formatDuration(1_136_999))
    assertEquals("59:59", formatDuration(3_599_999))
    assertEquals("1:02:09", formatDuration(3_729_000))
  }

  @Test
  fun paceMatchesDesignNumbers() {
    assertEquals("5:28", formatPace(paceSecPerKm(3460.0, 1_136_000)))
    assertEquals("5:28", formatPace(paceSecPerKm(4000.0, 1_311_000)))
    assertEquals("5:20", formatPace(paceSecPerKm(8020.0, 2_563_000)))
  }

  @Test
  fun paceRoundsUpToTheNextMinute() {
    assertEquals("6:00", formatPace(paceSecPerKm(1000.0, 359_600)))
  }

  @Test
  fun paceIsBlankBeforeFiftyMetres() {
    assertEquals("--:--", formatPace(paceSecPerKm(49.9, 20_000)))
    assertEquals("6:40", formatPace(paceSecPerKm(50.0, 20_000)))
  }

  @Test
  fun kilometreInProgressStartsAtOne() {
    assertEquals(1, kilometreInProgress(0.0))
    assertEquals(1, kilometreInProgress(999.9))
    assertEquals(5, kilometreInProgress(4630.0))
  }

  @Test
  fun countsAreGroupedByThousands() {
    assertEquals("950", formatCount(950))
    assertEquals("4.290", formatCount(4_290))
    assertEquals("12.000", formatCount(12_000))
  }

  @Test
  fun onlyAChosenNameIsSaved() {
    assertEquals("Lomba 10K", nameToSave("  Lomba 10K ", usual = "Lari pagi"))
    assertEquals(null, nameToSave("Lari pagi", usual = "Lari pagi"))
    assertEquals(null, nameToSave("   ", usual = "Lari pagi"))
    assertEquals(null, nameToSave(null, usual = "Lari pagi"))
  }

  @Test
  fun shortDistancesHaveOneDecimal() {
    assertEquals("5,4", formatShortKm(5_490.0))
    assertEquals("0,0", formatShortKm(40.0))
    assertEquals("12,0", formatShortKm(12_000.0))
  }

  @Test
  fun cadenceIsStepsPerMinuteOfMoving() {
    assertEquals(116, stepsPerMinute(2_140, ms = 1_104_000))
    assertNull(stepsPerMinute(12, ms = 9_000))
  }

  @Test
  fun aWholeKilometreHasNoDecimals() {
    assertEquals("20", formatRoundKm(20_000.0))
    assertEquals("7,5", formatRoundKm(7_500.0))
    assertEquals("21,1", formatRoundKm(21_097.5))
  }

  @Test
  fun hoursAndMinutesHaveNoSeconds() {
    assertEquals("1:12", formatHours(4_350_000))
    assertEquals("0:05", formatHours(300_000))
  }

  @Test
  fun aLongWayNeedsNoTenths() {
    assertEquals("7,5", formatWholeKm(7_500.0))
    assertEquals("99,9", formatWholeKm(99_900.0))
    assertEquals("226", formatWholeKm(226_300.0))
    assertEquals("1.204", formatWholeKm(1_204_000.0))
  }

  @Test
  fun sizes() {
    assertEquals("0 KB", formatSize(0))
    assertEquals("1 KB", formatSize(12))
    assertEquals("641 KB", formatSize(640_100))
    assertEquals("1 MB", formatSize(1_000_000))
    assertEquals("38 MB", formatSize(37_600_000))
    assertEquals("1,2 GB", formatSize(1_240_000_000))
  }
}
