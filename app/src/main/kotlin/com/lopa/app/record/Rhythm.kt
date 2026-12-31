package com.lopa.app.record

import kotlin.math.roundToInt

/** Counts the steps of every minute of moving. */
class RhythmMeter(before: List<Int> = emptyList()) {
  private val counted = before.toMutableList()

  val minutes: List<Int>
    get() = counted.toList()

  fun step(movingMs: Long) {
    val minute = (movingMs / MINUTE_MS).toInt()
    while (counted.size <= minute) counted += 0
    counted[minute]++
  }
}

/** Steps per minute over a recording, in a few [bars]. */
data class Rhythm(val bars: List<Int>, val fastestMinute: Int)

/** Reads the steps of every minute, or null when there is nothing worth a picture. */
fun rhythmOf(text: String?, movingMs: Long): Rhythm? {
  val counted = text?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
  val restMs = movingMs % MINUTE_MS
  val whole = (movingMs / MINUTE_MS).toInt()
  val lengths = List(whole) { MINUTE_MS } + listOf(restMs).filter { it >= MINUTE_MS / 2 }
  val size = (lengths.size + MOST_BARS - 1) / MOST_BARS
  if (lengths.size < FEWEST_BARS || counted.sum() == 0) return null
  val bars =
    lengths.indices.chunked(size) { part ->
      val steps = part.sumOf { counted.getOrElse(it) { 0 } }
      (steps * MINUTE_MS.toDouble() / part.sumOf { lengths[it] }).roundToInt()
    }
  return Rhythm(bars, bars.indexOf(bars.max()) * size + size / 2 + 1)
}

fun List<Int>.toRhythmText(): String? = ifEmpty { null }?.joinToString(",")

private const val MINUTE_MS = 60_000L
private const val MOST_BARS = 19
private const val FEWEST_BARS = 3
