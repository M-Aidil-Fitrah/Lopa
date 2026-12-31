package com.lopa.app.route

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadsTest {
  // The tile whose corner is at latitude and longitude 0 or just below, where a unit is 0.6 m.
  private val x = 8_192
  private val y = 8_192

  @Test
  fun aWayFollowsTheRoadsAroundTheBlock() {
    val roads = roads(road("minor", 0 to 0, 1_000 to 0, 1_000 to 1_000))
    val way = way(roads, spot(0, 0), spot(1_000, 1_000))!!
    assertEquals(2_000 * UNIT_M, way.lengthM(), 5.0)
    assertEquals(3, way.size)
  }

  @Test
  fun roadsThatMeetInTheMiddleAreJoined() {
    // The first road has no point where the second one ends on it.
    val roads = roads(road("minor", 0 to 500, 2_000 to 500), road("path", 1_000 to 500, 1_000 to 0))
    val way = way(roads, spot(0, 500), spot(1_000, 0))!!
    assertEquals(1_500 * UNIT_M, way.lengthM(), 5.0)
  }

  @Test
  fun crossingRoadsAreJoined() {
    val roads = roads(road("minor", 0 to 500, 2_000 to 500), road("minor", 1_000 to 1_000, 1_000 to 0))
    assertEquals(1_500 * UNIT_M, way(roads, spot(0, 500), spot(1_000, 0))!!.lengthM(), 5.0)
  }

  @Test
  fun aBridgeIsNotACrossing() {
    val roads =
      roads(
        road("minor", 0 to 500, 2_000 to 500, 2_000 to 0, 1_000 to 0),
        road("minor", 1_000 to 1_000, 1_000 to 0, brunnel = "bridge"),
      )
    val way = way(roads, spot(0, 500), spot(1_000, 900))!!
    assertEquals((2_000 + 500 + 1_000 + 900) * UNIT_M, way.lengthM(), 8.0)
  }

  @Test
  fun aRoadGoesOnInTheNextTile() {
    val source =
      Tiles(
        (x to y) to tile(road("minor", 3_000 to 100, 4_160 to 100)),
        (x + 1 to y) to tile(road("minor", -64 to 100, 900 to 100)),
      )
    val way = runBlocking { Roads(source).way(spot(3_000, 100), spot(4_096 + 900, 100)) }!!
    assertEquals(1_996 * UNIT_M, way.lengthM(), 5.0)
  }

  @Test
  fun aQuietRoadIsWorthADetourAndAMotorwayIsNoRoad() {
    val roads =
      roads(
        road("trunk", 0 to 0, 2_000 to 0),
        road("minor", 0 to 0, 0 to 300, 2_000 to 300, 2_000 to 0),
        road("motorway", 0 to 0, 2_000 to 0),
        road("rail", 0 to 0, 2_000 to 0),
      )
    assertEquals(2_600 * UNIT_M, way(roads, spot(0, 0), spot(2_000, 0))!!.lengthM(), 5.0)
  }

  @Test
  fun aSpotBesideTheRoadMovesOntoIt() = runBlocking {
    val roads = roads(road("minor", 0 to 500, 2_000 to 500))
    val snapped = roads.snap(spot(700, 540))!!
    assertTrue(awayFrom(listOf(spot(700, 500)), snapped) < 1.0)
    assertNull(roads.snap(spot(700, 1_500)))
  }

  @Test
  fun aLoosePieceOfRoadIsNotAPlaceToBe() = runBlocking {
    val roads = roads(road("minor", 0 to 500, 4_000 to 500), road("service", 700 to 520, 740 to 520))
    val snapped = roads.snap(spot(720, 522))!!
    assertTrue(awayFrom(listOf(spot(720, 500)), snapped) < 1.0)
  }

  @Test
  fun withoutTilesThereIsNoWay() = runBlocking {
    val roads = Roads(Tiles())
    assertNull(roads.snap(spot(0, 0)))
    assertNull(roads.way(spot(0, 0), spot(500, 0)))
  }

  @Test
  fun aBrokenTileIsNoTile() {
    assertEquals(emptyList<Road>(), roadsIn(byteArrayOf(26, 127, 1, 2, 3), 0, 0))
    assertEquals(emptyList<Road>(), roadsIn("bukan ubin".toByteArray(), 0, 0))
  }

  @Test
  fun spotsFarApartAreNotAsked() = runBlocking {
    val source = Tiles()
    assertNull(Roads(source).way(spot(0, 0), spot(80_000, 80_000)))
    assertEquals(0, source.asked)
  }

  @Test
  fun tilesAreReadOnce() = runBlocking {
    val source = Tiles((x to y) to tile(road("minor", 1_000 to 1_000, 2_000 to 1_000)))
    val roads = Roads(source)
    assertNotNull(roads.way(spot(1_100, 1_000), spot(1_900, 1_000)))
    val asked = source.asked
    assertNotNull(roads.way(spot(1_200, 1_000), spot(1_800, 1_000)))
    assertEquals(asked, source.asked)
  }

  private fun way(roads: Roads, from: RoutePoint, to: RoutePoint) = runBlocking { roads.way(from, to) }

  private fun roads(vararg roads: TestRoad) = Roads(Tiles((x to y) to tile(*roads)))

  private fun spot(px: Int, py: Int) = placeOf(x * TILE_UNITS + px.toDouble(), y * TILE_UNITS + py.toDouble())

  private class Tiles(vararg val tiles: Pair<Pair<Int, Int>, ByteArray>) : TileSource {
    var asked = 0

    override suspend fun tile(x: Int, y: Int): ByteArray? {
      asked++
      // Without any tiles this is a phone without internet, otherwise the rest is open sea.
      if (tiles.isEmpty()) return null
      return tiles.firstOrNull { it.first == x to y }?.second ?: ByteArray(0)
    }
  }

  private companion object {
    const val UNIT_M = 40_075_016.7 / 16_384 / 4_096
  }
}
