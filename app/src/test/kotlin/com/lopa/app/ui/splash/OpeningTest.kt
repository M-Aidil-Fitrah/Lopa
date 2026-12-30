package com.lopa.app.ui.splash

import com.lopa.app.ui.kilo.Joint
import com.lopa.app.ui.kilo.get
import com.lopa.app.ui.kilo.reachDown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningTest {

  /** Measured in the design: where Kilo is, how stretched, and a few joints in degrees. */
  private class Shot(
    val t: Float, val x: Float, val y: Float, val wide: Float, val tall: Float,
    val frontLeg: Float, val backShin: Float, val body: Float, val head: Float,
    val ear: Float, val ribbon: Float, val tail: Float, val blink: Float,
  )

  private val design =
    listOf(
      Shot(0.00f, 200.26f, 430.64f, 3.50f, 3.50f, -24.00f, 9.35f, 0.00f, -3.45f, -0.16f, -49.29f, 7.85f, 0.00f),
      Shot(0.50f, 203.55f, 500.72f, 2.50f, 2.56f, 22.66f, 28.51f, 1.20f, 0.73f, -23.55f, -28.58f, -8.72f, 0.00f),
      Shot(1.00f, 205.80f, 509.44f, 1.86f, 1.86f, -27.17f, 26.31f, 0.25f, 0.03f, -25.82f, -11.76f, 3.11f, 0.00f),
      Shot(1.75f, 208.56f, 547.03f, 1.54f, 1.27f, -34.00f, 66.00f, 7.00f, 2.19f, -27.56f, 6.53f, 14.21f, 0.00f),
      Shot(1.95f, 143.96f, 248.55f, 1.23f, 1.34f, -74.00f, 10.00f, -22.00f, 5.69f, 9.53f, -32.30f, 40.87f, 0.00f),
      Shot(2.30f, 90.96f, 367.60f, 1.06f, 0.92f, -35.06f, 49.65f, 11.84f, 0.83f, -65.93f, 49.70f, -15.30f, 0.00f),
      Shot(2.80f, 268.91f, 356.50f, 1.00f, 1.00f, -33.53f, 31.93f, -5.41f, 4.06f, -25.88f, 4.06f, 17.69f, 0.00f),
      Shot(3.59f, 292.70f, 354.96f, 1.00f, 1.00f, -3.00f, -2.00f, 0.00f, -11.10f, -10.32f, -48.64f, 8.23f, 0.98f),
      Shot(3.80f, 292.23f, 354.94f, 1.00f, 1.00f, -3.00f, -2.00f, 0.00f, -10.98f, 2.83f, -51.21f, 7.96f, 0.00f),
    )

  @Test
  fun kiloMovesAsDesigned() {
    val kilo = OpeningKilo()
    design.forEach { shot ->
      kilo.moveTo(shot.t)
      val at = "at ${shot.t}"
      assertEquals("x $at", shot.x, kilo.x, .3f)
      assertEquals("y $at", shot.y, kilo.y, .5f)
      assertEquals("wide $at", shot.wide, kilo.wide, .02f)
      assertEquals("tall $at", shot.tall, kilo.tall, .02f)
      assertEquals("front leg $at", shot.frontLeg, kilo.angles[Joint.FRONT_LEG], .5f)
      assertEquals("back shin $at", shot.backShin, kilo.angles[Joint.BACK_SHIN], .5f)
      assertEquals("body $at", shot.body, kilo.angles[Joint.BODY], .3f)
      assertEquals("head $at", shot.head, kilo.angles[Joint.HEAD], 1f)
      assertEquals("ear $at", shot.ear, kilo.angles[Joint.EAR], 1.5f)
      assertEquals("ribbon $at", shot.ribbon, kilo.angles[Joint.RIBBON], 1.5f)
      assertEquals("tail $at", shot.tail, kilo.angles[Joint.TAIL], 1.5f)
      assertEquals("blink $at", shot.blink, kilo.blink, .05f)
    }
  }

  @Test
  fun droppedFramesDoNotChangeTheMove() {
    val smooth = OpeningKilo().apply { for (i in 0..456) moveTo(i / 120f) }
    val jumping = OpeningKilo().apply { moveTo(OPENING_S) }
    assertEquals(jumping.x, smooth.x, .01f)
    assertEquals(jumping.angles[Joint.EAR], smooth.angles[Joint.EAR], .01f)
  }

  @Test
  fun kiloEndsWithTheHoovesOnTheLastLetter() {
    val kilo = OpeningKilo().apply { moveTo(OPENING_S) }
    assertEquals(LETTER_TOP, kilo.y + kilo.angles.reachDown() * kilo.tall, .5f)
    assertTrue(kilo.x in 285f..392f)
  }

  @Test
  fun lanesMoveAsDesigned() {
    assertLane(1, .5f, y = -523.5f, x = -4f, wide = 1.202f, cut = 0f, cream = 0f)
    assertLane(3, 1.2f, y = 515f, x = 12f, wide = 1.202f, cut = 0f, cream = 0f)
    assertLane(1, 2.1f, y = -16.3f, x = -.541f, wide = 1.027f, cut = .446f, cream = 0f)
    assertLane(0, 2.3f, y = 18.4f, x = 0f, wide = 1f, cut = 0f, cream = .558f)
    assertLane(2, 2.7f, y = 9.26f, x = 0f, wide = 1f, cut = 1f, cream = .704f)
  }

  @Test
  fun theLettersAreFinishedAtTheEnd() {
    (0..3).forEach { assertLane(it, OPENING_S, y = 0f, x = 0f, wide = 1f, cut = 1f, cream = 1f) }
    assertEquals(0f, floorDrop(OPENING_S, extra = 0f), .01f)
  }

  /** On a taller screen the lanes still start and end out of sight. */
  @Test
  fun lanesReachPastTallScreens() {
    assertEquals(515f + 80f, lane(3, .5f, extra = 80f).y, .1f)
    assertTrue(lane(3, 1.77f, extra = 80f).y < -430f - 80f)
  }

  private fun assertLane(
    index: Int, t: Float, y: Float, x: Float, wide: Float, cut: Float, cream: Float,
  ) {
    val lane = lane(index, t, extra = 0f)
    val at = "lane $index at $t"
    assertEquals("y $at", y, lane.y, .2f)
    assertEquals("x $at", x, lane.x, .02f)
    assertEquals("wide $at", wide, lane.wide, .005f)
    assertEquals("cut $at", cut, lane.cut, .01f)
    assertEquals("cream $at", cream, lane.cream, .01f)
  }
}
