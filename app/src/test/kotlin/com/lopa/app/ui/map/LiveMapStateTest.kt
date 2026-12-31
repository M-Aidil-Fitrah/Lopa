package com.lopa.app.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveMapStateTest {

  private val state = LiveMapState()

  @Test
  fun theMapStaysOnTheRunnerUntilTheWholeWayIsAskedFor() {
    assertTrue(state.following)
    state.showWhole()
    assertFalse(state.following)
    state.follow()
    assertTrue(state.following)
  }

  @Test
  fun everyAskCountsSoAMovedMapGoesBack() {
    state.showWhole()
    state.showWhole()
    assertEquals(2, state.wholeAsked)
  }
}
