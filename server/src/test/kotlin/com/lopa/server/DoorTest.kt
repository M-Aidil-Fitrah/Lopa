package com.lopa.server

import kotlin.test.Test
import kotlin.test.assertEquals

class DoorTest {

  @Test
  fun aMinuteLaterAWrongTokenIsJustWrongAgain() {
    var now = 0L
    val door = Door("right", now = { now })
    repeat(21) { door.knock("Bearer wrong") }
    assertEquals(Door.Answer.SLOW_DOWN, door.knock("Bearer wrong"))
    now += 61_000_000_000
    assertEquals(Door.Answer.WRONG, door.knock("Bearer wrong"))
    assertEquals(Door.Answer.IN, door.knock("Bearer right"))
    assertEquals(Door.Answer.WRONG, door.knock("right"))
  }
}
