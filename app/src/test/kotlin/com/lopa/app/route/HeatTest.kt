package com.lopa.app.route

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeatTest {

  @Test
  fun oneRunIsDrawnOnceAndCold() {
    val heat = heatOf(listOf(street(1_000)))
    assertEquals(1_000.0, heat.sumOf { it.route.lengthM() }, 25.0)
    assertTrue(heat.all { it.share == 0f })
  }

  @Test
  fun aStreetThatIsUsedOftenIsHotterAndStillOneLine() {
    val often = List(8) { street(1_000, eastM = it % 3 * 4) }
    val once = street(1_000, eastM = 400)
    val heat = heatOf(often + listOf(once))
    assertEquals(2_000.0, heat.sumOf { it.route.lengthM() }, 80.0)
    val hot = heat.filter { it.route.first().lon < 200 / 111_320.0 }
    assertTrue(hot.filter { it.share > .9f }.sumOf { it.route.lengthM() } > 900)
    assertTrue(heat.filter { it !in hot }.all { it.share == 0f })
  }

  @Test
  fun lapsOfOneRunAreNotAHabit() {
    val lap = (0..72).map { val a = it * Math.PI / 36; at(0, 0, 0, 80 * cos(a), 80 * sin(a)) }
    val heat = heatOf(listOf(List(10) { lap }.flatten()))
    assertTrue(heat.all { it.share == 0f })
    assertTrue(heat.sumOf { it.route.lengthM() } < 700)
  }

  @Test
  fun aSharedStretchIsHotterThanTheRest() {
    // Both go north for a kilometre, then one turns east and one goes on.
    val straight = street(2_000)
    val turning = street(1_000) + (1..100).map { at(0, 1_000, it * 10) }
    val heat = heatOf(listOf(straight, turning))
    val warm = heat.filter { it.share > 0 }.sumOf { it.route.lengthM() }
    assertEquals(1_000.0, warm, 80.0)
    assertEquals(3_000.0, heat.sumOf { it.route.lengthM() }, 100.0)
  }

  @Test
  fun pausesAreNotDrawn() {
    val heat = heatOf(listOf(street(300) + (0..30).map { at(1, 2_000 + it * 10, 0) }))
    assertEquals(600.0, heat.sumOf { it.route.lengthM() }, 40.0)
  }

  @Test
  fun threeHundredRunsAreReadyInAMoment() {
    val random = Random(7)
    val runs =
      List(300) { run ->
        val wide = 400 + run % 12 * 150
        val wobble = { random.nextDouble(-4.0, 4.0) }
        (0..360).map {
          val a = it * Math.PI / 180
          at(0, 0, 0, wide * cos(a) + wobble(), wide * 1.4 * sin(a) + wobble())
        }
      }
    val start = System.nanoTime()
    val heat = heatOf(runs)
    val ms = (System.nanoTime() - start) / 1_000_000
    val points = heat.sumOf { it.route.size }
    println("300 lari: $ms ms, ${heat.size} garis, $points titik")
    assertTrue("$ms ms", ms < 3_000)
    assertTrue("$points", points < 20_000)
  }

  private fun street(meters: Int, eastM: Int = 0) = (0..meters / 10).map { at(0, it * 10, eastM) }
}
