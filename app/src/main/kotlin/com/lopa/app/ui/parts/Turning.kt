package com.lopa.app.ui.parts

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job

/** Where a wheel stands, in rows from its first value, while a finger or its own weight turns it. */
class Turning(position: Int, private val last: Int, private val loops: Boolean) {
  var at by mutableFloatStateOf(position.toFloat())
    private set

  private var settling: Job? = null

  /** Moves at once. A move that waited its turn could come after [letGo] and undo it. */
  fun drag(rows: Float) {
    settling?.cancel()
    at = if (loops) at + rows else (at + rows).coerceIn(-PULL, last + PULL)
  }

  /** Rolls on and comes to rest on a value. */
  suspend fun letGo(rowsPerSecond: Float) {
    turnTo(roll.calculateTargetValue(at, rowsPerSecond).roundToInt(), rowsPerSecond)
  }

  suspend fun turnTo(row: Int, rowsPerSecond: Float = 0f) = coroutineScope {
    settling?.cancel()
    settling = coroutineContext.job
    val target = if (loops) row else row.coerceIn(0, last)
    animate(at, target.toFloat(), rowsPerSecond, settle) { value, _ -> at = value }
  }
}

/** How far a wheel gives way past its first and last value. */
private const val PULL = .4f

private val roll = exponentialDecay<Float>(frictionMultiplier = 1.6f)
private val settle = spring<Float>(dampingRatio = .9f, stiffness = Spring.StiffnessLow)
