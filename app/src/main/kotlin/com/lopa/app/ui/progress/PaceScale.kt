package com.lopa.app.ui.progress

/** Where a pace lies in the chart, with the fastest on top, and which round paces get a line. */
class PaceScale(private val top: Float, private val bottom: Float, val marks: List<Int>) {
  /** 0 at the top and 1 at the bottom. */
  fun down(secPerKm: Int): Float = (secPerKm - top) / (bottom - top)
}

fun paceScale(paces: List<Int>): PaceScale {
  val middle = (paces.min() + paces.max()) / 2f
  val half = ((paces.max() - paces.min()) / 2f).coerceAtLeast(LEAST_SEC / 2)
  val top = middle - half
  val bottom = middle + half
  val round =
    steps.firstNotNullOf { step ->
      val first = kotlin.math.ceil(top / step).toInt()
      val last = kotlin.math.floor(bottom / step).toInt()
      (first..last).map { it * step }.takeIf { it.size <= 3 }
    }
  return PaceScale(top, bottom, setOf(round.first(), round.last()).toList())
}

/** A few seconds more or less are no mountain. */
private const val LEAST_SEC = 20f
private val steps = listOf(10, 30, 60, 120, 300)

/**
 * How steep a line is at each of its points so that it bends without going past them (Fritsch and
 * Carlson).
 */
fun slopes(x: FloatArray, y: FloatArray): FloatArray {
  val last = x.lastIndex
  if (last < 1) return FloatArray(x.size)
  val between = FloatArray(last) { (y[it + 1] - y[it]) / (x[it + 1] - x[it]) }
  return FloatArray(x.size) {
    val before = between[(it - 1).coerceAtLeast(0)]
    val after = between[it.coerceAtMost(last - 1)]
    if (before * after <= 0) 0f else 2 * before * after / (before + after)
  }
}
