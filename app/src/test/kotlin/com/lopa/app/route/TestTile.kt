package com.lopa.app.route

import java.io.ByteArrayOutputStream

class TestRoad(val tags: List<Pair<String, String>>, val points: List<Pair<Int, Int>>)

fun road(kind: String, vararg points: Pair<Int, Int>, brunnel: String? = null) =
  TestRoad(listOfNotNull("class" to kind, brunnel?.let { "brunnel" to it }), points.toList())

/** Writes a vector tile the way the map server does, with a layer of buildings before the roads. */
fun tile(vararg roads: TestRoad): ByteArray {
  val keys = roads.flatMap { road -> road.tags.map { it.first } }.distinct()
  val values = roads.flatMap { road -> road.tags.map { it.second } }.distinct()
  val layer = Proto()
  layer.text(1, "transportation")
  for (road in roads) {
    val feature = Proto()
    feature.packed(2, road.tags.flatMap { listOf(keys.indexOf(it.first), values.indexOf(it.second)) })
    feature.number(3, 2)
    feature.packed(4, geometry(road.points))
    layer.bytes(2, feature.done())
  }
  keys.forEach { layer.text(3, it) }
  values.forEach { layer.bytes(4, Proto().apply { text(1, it) }.done()) }
  layer.number(5, 4_096)
  layer.number(15, 2)
  val buildings = Proto().apply { text(1, "building"); number(5, 4_096); number(15, 2) }
  return Proto().apply { bytes(3, buildings.done()); bytes(3, layer.done()) }.done()
}

private fun geometry(points: List<Pair<Int, Int>>): List<Int> {
  fun zigzag(n: Int) = (n shl 1) xor (n shr 31)
  val steps = (listOf(0 to 0) + points).zipWithNext { a, b -> listOf(zigzag(b.first - a.first), zigzag(b.second - a.second)) }
  return listOf(1 or (1 shl 3)) + steps.first() + listOf(2 or ((points.size - 1) shl 3)) + steps.drop(1).flatten()
}

private class Proto {
  private val out = ByteArrayOutputStream()

  fun done(): ByteArray = out.toByteArray()

  fun number(field: Int, value: Int) {
    varint(field shl 3)
    varint(value)
  }

  fun bytes(field: Int, value: ByteArray) {
    varint(field shl 3 or 2)
    varint(value.size)
    out.write(value)
  }

  fun text(field: Int, value: String) = bytes(field, value.toByteArray())

  fun packed(field: Int, values: List<Int>) = bytes(field, Proto().apply { values.forEach { varint(it) } }.done())

  private fun varint(value: Int) {
    var rest = value
    while (rest and 0x7f.inv() != 0) {
      out.write(rest and 0x7f or 0x80)
      rest = rest ushr 7
    }
    out.write(rest)
  }
}
