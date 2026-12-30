package com.lopa.app.permission

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingReadinessTest {

  @Test
  fun everythingMissingIsListedMostImportantFirst() {
    val missing =
      missingFor(
        fineLocation = false,
        gpsOn = false,
        steps = false,
        notifications = false,
        batteryExempt = false,
      )
    assertEquals(
      listOf(
        Missing.FINE_LOCATION,
        Missing.GPS_OFF,
        Missing.STEPS,
        Missing.NOTIFICATIONS,
        Missing.BATTERY,
      ),
      missing,
    )
  }

  @Test
  fun nothingMissingWhenAllIsAllowed() {
    val missing =
      missingFor(
        fineLocation = true,
        gpsOn = true,
        steps = true,
        notifications = true,
        batteryExempt = true,
      )
    assertEquals(emptyList<Missing>(), missing)
  }

  @Test
  fun onlyLocationAndGpsPreventStarting() {
    assertFalse(canStart(listOf(Missing.FINE_LOCATION)))
    assertFalse(canStart(listOf(Missing.GPS_OFF, Missing.BATTERY)))
    assertTrue(canStart(listOf(Missing.STEPS, Missing.NOTIFICATIONS, Missing.BATTERY)))
    assertTrue(canStart(emptyList()))
  }
}
