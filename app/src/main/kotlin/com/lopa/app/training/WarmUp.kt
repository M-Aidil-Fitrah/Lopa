package com.lopa.app.training

/** What Kilo shows before a run, in this order. */
enum class WarmUpMove(val ms: Int) {
  WALK_ON_THE_SPOT(50_000),
  SWING_LEFT(50_000),
  SWING_RIGHT(50_000),
  SQUAT(50_000),
  HIGH_KNEES(50_000),
  LIGHT_JUMPS(50_000),
}

/** Where the warm-up is. [share] is how much of the move is done. */
data class WarmUpNow(
  val index: Int,
  val leftMs: Long,
  val share: Float,
  val minutesLeft: Int,
  val nextAtMs: Long,
) {
  val move: WarmUpMove
    get() = WarmUpMove.entries[index]
}

/** Null once all moves are done. */
fun warmUpAt(ms: Long): WarmUpNow? {
  var endMs = 0L
  val totalMs = WarmUpMove.entries.sumOf { it.ms }
  WarmUpMove.entries.forEachIndexed { index, move ->
    endMs += move.ms
    if (ms < endMs) {
      val leftMs = endMs - ms
      val minutesLeft = ((totalMs - ms + 59_999) / 60_000).toInt()
      return WarmUpNow(index, leftMs, 1f - leftMs.toFloat() / move.ms, minutesLeft, endMs)
    }
  }
  return null
}
