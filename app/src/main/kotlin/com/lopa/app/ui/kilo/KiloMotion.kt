package com.lopa.app.ui.kilo

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** The angle of every joint in degrees, by [Joint.ordinal]. */
typealias Angles = FloatArray

internal operator fun Angles.get(joint: Joint): Float = this[joint.ordinal]

internal operator fun Angles.set(joint: Joint, degrees: Float) {
  this[joint.ordinal] = degrees
}

fun anglesOf(vararg joints: Pair<Joint, Number>): Angles =
  FloatArray(Joint.entries.size).also { angles ->
    joints.forEach { (joint, degrees) -> angles[joint] = degrees.toFloat() }
  }

/** One leg: its joints, where in the stride it lands, and where it hangs from the body. */
internal enum class Leg(
  val thigh: Joint,
  val shin: Joint,
  val walkPhase: Float,
  val runPhase: Float,
  val front: Boolean,
  val hipX: Float,
  val hipY: Float,
  val kneeX: Float,
  val kneeY: Float,
) {
  FRONT(Joint.FRONT_LEG, Joint.FRONT_SHIN, 0f, 0f, true, 33f, 12f, 0f, 25f),
  FAR_FRONT(Joint.FAR_FRONT_LEG, Joint.FAR_FRONT_SHIN, .5f, -.10f, true, 40f, 10f, 0f, 25f),
  BACK(Joint.BACK_LEG, Joint.BACK_SHIN, .72f, .44f, false, -36f, 9f, 2f, 27f),
  FAR_BACK(Joint.FAR_BACK_LEG, Joint.FAR_BACK_SHIN, .22f, .34f, false, -30f, 8f, 2f, 27f),
}

/** Sets the legs at [phase] of a stride. [run] goes from 0, walking, to 1, running. */
internal fun Angles.step(phase: Float, run: Float) {
  for (leg in Leg.entries) {
    val shifted = phase - lerp(leg.walkPhase, leg.runPhase, run)
    val at = shifted - kotlin.math.floor(shifted)
    val onGround = lerp(.60f, .34f, run)
    val reach = lerp(24f, if (leg.front) 50f else 44f, run)
    val push = lerp(24f, if (leg.front) 38f else 48f, run)
    if (at < onGround) {
      val s = at / onGround
      this[leg.thigh] = lerp(-reach, push, s)
      this[leg.shin] =
        lerp(4f, 10f, run) + sin(PI.toFloat() * s) * lerp(5f, 16f, run) + s.pow(4) * lerp(8f, 18f, run)
    } else {
      val s = (at - onGround) / (1 - onGround)
      val eased = s * s * (3 - 2 * s)
      this[leg.thigh] = lerp(push, -reach, eased) - sin(PI.toFloat() * s) * lerp(2f, 10f, run)
      this[leg.shin] =
        lerp(12f, 28f, run) * (1 - s) +
          sin(PI.toFloat() * s.pow(.72f)) * lerp(46f, 92f, run) +
          lerp(4f, 10f, run) * s
    }
  }
}

/** How far below the centre of the body the lowest hoof is. */
internal fun Angles.reachDown(): Float {
  var lowest = -Float.MAX_VALUE
  for (leg in Leg.entries) {
    val thigh = radians(this[leg.thigh])
    val shin = radians(this[leg.thigh] + this[leg.shin])
    val body = radians(this[Joint.BODY])
    val kneeX = leg.hipX + leg.kneeX * cos(thigh) - leg.kneeY * sin(thigh)
    val kneeY = leg.hipY + leg.kneeX * sin(thigh) + leg.kneeY * cos(thigh)
    for (toeX in floatArrayOf(-9f, 20f)) {
      val x = kneeX + toeX * cos(shin) - 38f * sin(shin)
      val y = kneeY + toeX * sin(shin) + 38f * cos(shin)
      lowest = max(lowest, x * sin(body) + y * cos(body))
    }
  }
  return lowest
}

/** Kilo going forward on the spot. Returns how high the body is above the ground. */
internal fun Angles.goForward(phase: Float, run: Float): Float {
  val turn = 2 * PI.toFloat()
  step(phase, run)
  this[Joint.BODY] = lerp(1.2f * sin(2 * turn * phase), -3f + 8f * sin(turn * (phase - .30f)), run)
  val bounce = sin(turn * (phase - .42f))
  this[Joint.HEAD] = lerp(-4f + 2 * sin(2 * turn * phase), 2f - this[Joint.BODY] * .5f, run)
  this[Joint.EAR] = lerp(0f, -24f, run) + lerp(3f, 9f, run) * bounce
  this[Joint.FAR_EAR] = lerp(12f, -14f, run) + lerp(3f, 8f, run) * bounce
  this[Joint.RIBBON] = lerp(-44f, 6f, run) + lerp(4f, 11f, run) * sin(turn * (phase - .52f))
  this[Joint.FAR_RIBBON] = lerp(-54f, -8f, run) + lerp(4f, 11f, run) * sin(turn * (phase - .60f))
  this[Joint.TAIL] = lerp(8f, 18f, run) + lerp(3f, 8f, run) * bounce
  return reachDown() + run * 7f * max(0f, sin(turn * (phase - .60f)))
}

internal fun lerp(from: Float, to: Float, at: Float): Float = from + (to - from) * at

private fun radians(degrees: Float) = degrees * PI.toFloat() / 180f
