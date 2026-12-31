package com.lopa.app.ui.tour

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TourTest {

  private val screen = 900f

  @Test
  fun theBalloonHangsBelowSomethingAtTheTopWithRoomForKilo() {
    val place = placeBalloon(Rect(100f, 40f, 300f, 90f), balloon = 150f, kilo = 110f, screen)
    assertEquals(Place(top = 90f + 110f + 8f, below = true), place)
  }

  @Test
  fun theBalloonFloatsAboveSomethingAtTheBottom() {
    val place = placeBalloon(Rect(300f, 800f, 380f, 870f), balloon = 150f, kilo = 110f, screen)
    assertEquals(Place(top = 800f - 28f - 150f, below = false), place)
  }

  @Test
  fun theBalloonStaysOnAShortScreen() {
    val place = placeBalloon(Rect(0f, 100f, 400f, 520f), balloon = 170f, kilo = 110f, 640f)
    assertEquals(640f - 170f - 16f, place.top)
  }

  @Test
  fun everyStopLeadsToTheNextAndTheLastEnds() {
    assertEquals(TourStop.WEEK, TourStop.ACTIVITY.next())
    assertEquals(TourStop.RECORD, TourStop.WEEK.next())
    assertEquals(TourStop.PROGRESS, TourStop.RECORD.next())
    assertEquals(TourStop.MAP, TourStop.PROGRESS.next())
    assertNull(TourStop.MAP.next())
  }
}
