package com.lopa.app.route

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** The parts of the map that the roads are read from: one more zoom would have the same detail. */
internal const val TILE_ZOOM = 14

/** How finely a tile is divided. Places are counted in these units from the corner of the world. */
internal const val TILE_UNITS = 4_096

private const val WORLD_UNITS = TILE_UNITS.toDouble() * (1 shl TILE_ZOOM)

/**
 * A road that can be run on, as x and y of its points in turn. [cost] is how much longer a metre of
 * it feels, and only roads of the same [level] cross each other.
 */
internal class Road(val points: IntArray, val cost: Float, val level: Int)

internal fun unitX(point: RoutePoint) = (point.lon + 180) / 360 * WORLD_UNITS

internal fun unitY(point: RoutePoint): Double {
  val radians = Math.toRadians(point.lat)
  return (1 - ln(tan(radians) + 1 / cos(radians)) / PI) / 2 * WORLD_UNITS
}

internal fun placeOf(unitX: Double, unitY: Double) =
  RoutePoint(
    0,
    Math.toDegrees(atan(sinh(PI * (1 - 2 * unitY / WORLD_UNITS)))),
    unitX / WORLD_UNITS * 360 - 180,
  )

/** The roads in a vector tile. What cannot be read has none. */
internal fun roadsIn(tile: ByteArray, x: Int, y: Int): List<Road> =
  try {
    val roads = mutableListOf<Road>()
    Reader(tile).fields { field -> if (field == 3) roads += layer(bytes(), x, y) else skip() }
    roads
  } catch (_: IndexOutOfBoundsException) {
    emptyList()
  } catch (_: IllegalArgumentException) {
    emptyList()
  }

private fun layer(layer: Reader, x: Int, y: Int): List<Road> {
  var name = ""
  var extent = TILE_UNITS
  val features = mutableListOf<Reader>()
  val keys = mutableListOf<String>()
  val values = mutableListOf<String>()
  layer.fields { field ->
    when (field) {
      1 -> name = text()
      2 -> features += bytes()
      3 -> keys += text()
      4 -> values += value(bytes())
      5 -> extent = varint().toInt()
      else -> skip()
    }
  }
  if (name != "transportation") return emptyList()
  return features.flatMap { feature ->
    val tags = mutableMapOf<String, String>()
    var kind = 0
    var shape: Reader? = null
    feature.fields { field ->
      when (field) {
        2 -> bytes().run { while (more()) tags[keys[varint().toInt()]] = values[varint().toInt()] }
        3 -> kind = varint().toInt()
        4 -> shape = bytes()
        else -> skip()
      }
    }
    val cost = costOf(tags)
    if (kind != LINE || cost == null) return@flatMap emptyList()
    val scale = TILE_UNITS.toFloat() / extent
    lines(shape ?: return@flatMap emptyList()).map { line ->
      for (i in line.indices) {
        line[i] = (line[i] * scale).toInt() + (if (i % 2 == 0) x else y) * TILE_UNITS
      }
      Road(line, cost, levelOf(tags))
    }
  }
}

private fun lines(shape: Reader): List<IntArray> {
  val lines = mutableListOf<MutableList<Int>>()
  var x = 0
  var y = 0
  while (shape.more()) {
    val command = shape.varint().toInt()
    if (command and 7 == CLOSE) continue
    repeat(command ushr 3) {
      x += shape.signed()
      y += shape.signed()
      if (command and 7 == MOVE) lines += mutableListOf<Int>()
      lines.last() += x
      lines.last() += y
    }
  }
  return lines.filter { it.size > 2 }.map { it.toIntArray() }
}

/** Null for what nobody runs on. A quiet road is worth a detour around a busy one. */
private fun costOf(tags: Map<String, String>): Float? =
  when (tags["class"]) {
    "minor" -> 1f
    "path" ->
      when (tags["subclass"]) {
        "platform",
        "corridor" -> null
        "steps" -> 1.5f
        else -> 1f
      }
    "track" -> 1.05f
    "service" -> 1.1f
    "tertiary" -> 1.1f
    "secondary" -> 1.2f
    "primary" -> 1.35f
    "trunk" -> 1.6f
    else -> null
  }.takeIf { tags["access"] != "no" && tags["foot"] != "no" }

private fun levelOf(tags: Map<String, String>): Int {
  val layer = tags["layer"]?.toIntOrNull() ?: 0
  return when (tags["brunnel"]) {
    "bridge" -> layer.coerceAtLeast(1)
    "tunnel" -> layer.coerceAtMost(-1)
    else -> 0
  }
}

private fun value(value: Reader): String {
  var text = ""
  value.fields { field ->
    when (field) {
      1 -> text = text()
      4,
      5 -> text = varint().toString()
      6 -> text = varint().let { (it ushr 1) xor -(it and 1) }.toString()
      7 -> text = (varint() != 0L).toString()
      else -> skip()
    }
  }
  return text
}

private const val LINE = 2
private const val MOVE = 1
private const val CLOSE = 7

/** Reads the few parts of the protobuf format that a tile uses. */
private class Reader(
  private val data: ByteArray,
  private var at: Int = 0,
  private val end: Int = data.size,
) {
  private var wire = 0

  fun more() = at < end

  /** Calls [read] with the number of every field, which has to read or skip it. */
  inline fun fields(read: Reader.(Int) -> Unit) {
    while (more()) {
      val tag = varint().toInt()
      wire = tag and 7
      read(tag ushr 3)
    }
  }

  fun varint(): Long {
    var value = 0L
    var shift = 0
    while (true) {
      require(at < end && shift < 64)
      val byte = data[at++].toInt()
      value = value or ((byte and 0x7f).toLong() shl shift)
      if (byte >= 0) return value
      shift += 7
    }
  }

  fun signed(): Int = varint().toInt().let { (it ushr 1) xor -(it and 1) }

  fun bytes(): Reader {
    require(wire == 2)
    val size = varint()
    require(size in 0..end - at)
    return Reader(data, at, at + size.toInt()).also { at += size.toInt() }
  }

  fun text(): String = bytes().run { data.decodeToString(at, end) }

  fun skip() {
    when (wire) {
      0 -> varint()
      1 -> at += 8
      2 -> bytes()
      5 -> at += 4
      else -> throw IllegalArgumentException()
    }
    require(at <= end)
  }
}
