package com.lopa.app.training

import com.lopa.app.data.Lap
import com.lopa.app.data.LapKind
import com.lopa.app.format.paceSecPerKm

/** The lap that goes on now. [part] is null when nothing was planned for it. */
data class CurrentLap(
  val number: Int = 1,
  val part: Part? = null,
  val meters: Double = 0.0,
  val ms: Long = 0,
) {
  val leftM: Double?
    get() = part?.meters?.let { (it - meters).coerceAtLeast(0.0) }

  val leftMs: Long?
    get() = part?.ms?.let { (it - ms).coerceAtLeast(0) }

  /** How much of the part is done, from 0 to 1. */
  val fill: Float
    get() =
      when {
        part?.meters != null -> (meters / part.meters).toFloat()
        part?.ms != null -> ms.toFloat() / part.ms
        else -> 0f
      }.coerceIn(0f, 1f)

  val paceSecPerKm: Int?
    get() = paceSecPerKm(meters, ms)
}

/** Turns running totals into laps: the [parts] of a workout in their order, and what is marked by hand. */
class LapTracker(private val parts: List<Part> = emptyList(), done: List<Lap> = emptyList()) {
  var laps: List<Lap> = done
    private set

  private var startM = done.sumOf { it.distanceM }
  private var startMs = done.sumOf { it.movingMs }
  private var lastM = startM
  private var lastMs = startMs

  /** Call with every new distance. */
  fun update(distanceM: Double, movingMs: Long) {
    val nowMs = maxOf(movingMs, lastMs)
    while (true) {
      val part = parts.getOrNull(laps.size) ?: break
      if (part.meters != null) {
        val endM = startM + part.meters
        if (distanceM < endM) break
        val share = if (distanceM > lastM) (endM - lastM) / (distanceM - lastM) else 1.0
        finish(part.kind, endM, lastMs + (share.coerceIn(0.0, 1.0) * (nowMs - lastMs)).toLong())
      } else {
        val endMs = startMs + (part.ms ?: 0)
        if (nowMs < endMs) break
        val share = if (nowMs > lastMs) (endMs - lastMs).toDouble() / (nowMs - lastMs) else 1.0
        finish(part.kind, lastM + share.coerceIn(0.0, 1.0) * (distanceM - lastM), endMs)
      }
    }
    lastM = distanceM
    lastMs = nowMs
  }

  /** Call when only time went by, which ends a rest. */
  fun tick(distanceM: Double, movingMs: Long) {
    val part = parts.getOrNull(laps.size) ?: return
    val endMs = startMs + (part.ms ?: return)
    if (movingMs >= endMs) finish(part.kind, distanceM, endMs)
  }

  /** Ends the lap here, whatever was planned. */
  fun mark(distanceM: Double, movingMs: Long) {
    if (movingMs - startMs < SHORTEST_MS) return
    finish(parts.getOrNull(laps.size)?.kind ?: LapKind.MARKED, distanceM, movingMs)
  }

  fun current(distanceM: Double, movingMs: Long) =
    CurrentLap(
      laps.size + 1,
      parts.getOrNull(laps.size),
      (distanceM - startM).coerceAtLeast(0.0),
      (movingMs - startMs).coerceAtLeast(0),
    )

  private fun finish(kind: LapKind, atM: Double, atMs: Long) {
    laps = laps + Lap(kind, atM - startM, atMs - startMs)
    startM = atM
    startMs = atMs
    lastM = atM
    lastMs = atMs
  }

  private companion object {
    /** Tapping twice makes one lap. */
    const val SHORTEST_MS = 1_000
  }
}
