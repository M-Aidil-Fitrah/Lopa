package com.lopa.app.record

import com.lopa.app.data.Split
import kotlin.math.roundToInt

/** By how many whole seconds [km] was faster than the one before. Negative when it was slower. */
fun secondsFaster(splits: List<Split>, km: Int): Int? {
  val before = splits.getOrNull(km - 2) ?: return null
  val split = splits.getOrNull(km - 1) ?: return null
  return ((before.movingMs - split.movingMs) / 1000.0).roundToInt()
}

/** Whether the kilometre that was just finished is the fastest so far. */
fun latestIsFastest(splits: List<Split>): Boolean =
  splits.size > 1 && splits.last().movingMs < splits.dropLast(1).minOf { it.movingMs }
