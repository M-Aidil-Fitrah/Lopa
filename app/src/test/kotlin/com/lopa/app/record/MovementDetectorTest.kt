package com.lopa.app.record

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MovementDetectorTest {

  private val detector = MovementDetector().apply { reset(0) }

  @Test
  fun stillForMoreThanFiveSeconds() {
    for (second in 1..10) detector.onPoint(point(second * 3.0, second, speed = 3f))
    for (second in 11..15) detector.onPoint(point(30.0, second, speed = 0.1f))
    assertNull(detector.stillSince(15_000))
    detector.onPoint(point(30.0, 16, speed = 0.1f))
    assertEquals(10_000L, detector.stillSince(16_000))
  }

  @Test
  fun settingOffGetsMoreTime() {
    for (second in 1..15) detector.onPoint(point(0.0, second, speed = 0f))
    assertNull(detector.stillSince(15_000))
    detector.onPoint(point(0.0, 16, speed = 0f))
    assertEquals(0L, detector.stillSince(16_000))
  }

  @Test
  fun shakingBodyIsMoving() {
    for (second in 1..66) {
      detector.onMotion(Motion(second * 1000L, strength = if (second <= 60) 1.2 else 0.05))
      if (second <= 65) assertNull(detector.stillSince(second * 1000L))
    }
    assertEquals(60_000L, detector.stillSince(66_000))
  }

  @Test
  fun shakingBodyMovesAgainAtOnce() {
    detector.onMotion(Motion(20_000, strength = 1.2))
    assertNull(detector.movingAgainSince())
    detector.onMotion(Motion(21_000, strength = 1.2))
    assertEquals(20_000L, detector.movingAgainSince())
  }

  @Test
  fun touchingThePhoneIsNotMoving() {
    for (second in 1..10) detector.onMotion(Motion(second * 1000L, strength = 1.2))
    for (second in 11..20) {
      detector.onMotion(Motion(second * 1000L, strength = if (second == 14) 1.5 else 0.05))
    }
    assertEquals(10_000L, detector.stillSince(20_000))
    assertNull(detector.movingAgainSince())
  }

  @Test
  fun lostGpsAloneIsNotStandingStill() {
    detector.onPoint(point(0.0, 1, speed = 3f))
    assertNull(detector.stillSince(60_000))
  }

  @Test
  fun stepsKeepItMovingWithoutGps() {
    for (second in 1..60) detector.onStep(second * 1000L)
    assertNull(detector.stillSince(62_000))
    assertEquals(60_000L, detector.stillSince(66_000))
  }

  @Test
  fun slowWalkIsMoving() {
    for (second in 1..30) detector.onPoint(point(second * 0.8, second, speed = 0.8f))
    assertNull(detector.stillSince(30_000))
  }

  @Test
  fun inaccuratePointsSayNothing() {
    detector.onPoint(point(0.0, 1, speed = 3f))
    for (second in 2..20) detector.onPoint(point(0.0, second, accuracy = 40f, speed = 0f))
    assertNull(detector.stillSince(20_000))
  }

  @Test
  fun withoutSpeedThePositionDecides() {
    for (second in 1..10) detector.onPoint(point(second * 3.0, second))
    assertNull(detector.stillSince(10_000))
    for (second in 11..20) detector.onPoint(point(30.0, second))
    assertEquals(10_000L, detector.stillSince(20_000))
  }

  @Test
  fun oneStraySignIsNotMovingAgain() {
    detector.onPoint(point(0.0, 20, speed = 1.5f))
    assertNull(detector.movingAgainSince())
    detector.onPoint(point(0.0, 21, speed = 0f))
    detector.onPoint(point(0.0, 22, speed = 1.5f))
    assertNull(detector.movingAgainSince())
    detector.onPoint(point(2.0, 23, speed = 1.5f))
    assertEquals(22_000L, detector.movingAgainSince())
  }

  @Test
  fun signsFarApartDoNotAddUp() {
    detector.onStep(20_000)
    detector.onStep(40_000)
    assertNull(detector.movingAgainSince())
    detector.onStep(40_500)
    assertEquals(40_000L, detector.movingAgainSince())
  }
}
