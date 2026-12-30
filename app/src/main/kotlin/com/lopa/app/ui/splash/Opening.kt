package com.lopa.app.ui.splash

import com.lopa.app.ui.kilo.Angles
import com.lopa.app.ui.kilo.Joint
import com.lopa.app.ui.kilo.Joint.*
import com.lopa.app.ui.kilo.anglesOf
import com.lopa.app.ui.kilo.get
import com.lopa.app.ui.kilo.lerp
import com.lopa.app.ui.kilo.reachDown
import com.lopa.app.ui.kilo.set
import com.lopa.app.ui.kilo.step
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// Kilo gallops towards you while a lane shoots up at every beat, then leaps. The lanes drop and
// become the letters, and Kilo runs over them. Times are in seconds since the start, sizes in units
// of a screen of 412 by 915.

internal const val OPENING_S = 3.8f
internal const val SCREEN_WIDTH = 412f
internal const val SCREEN_HEIGHT = 915f

/** The letters stand between these heights. */
internal const val LETTER_TOP = 430f
internal const val LETTER_BOTTOM = 640f
internal const val LETTER_WIDTH = 87f
internal const val FIRST_LETTER = 20f
internal const val LETTER_STEP = 95f

/** The sky turns dark while the lanes cover it. */
internal const val NIGHT_S = 1.72f

/** When a hoof hits the ground, and which lane shoots up then. */
internal val beats = floatArrayOf(.40f, .78f, 1.08f, 1.34f, 1.57f)
private val laneOfBeat = listOf(1, 2, 0, 3)

private const val LEAP = 1.80f
private const val LANDING = 2.26f
private const val STOP = 2.86f
private val landings = floatArrayOf(LANDING, 2.44f, 2.64f, STOP)

/** One lane, and later its letter. [wide] stretches it, [cut] and [cream] go from 0 to 1. */
internal class Lane(val y: Float, val x: Float, val wide: Float, val cut: Float, val cream: Float)

/** [extra] is how much of the screen there is above and below the design. */
internal fun lane(index: Int, t: Float, extra: Float): Lane {
  val beat = beats[laneOfBeat.indexOf(index)]
  val above = -LETTER_TOP - 30 - extra
  val below = SCREEN_HEIGHT - LETTER_TOP + 30 + extra
  val rising = t - beat + .02f
  var y =
    if (rising < 0) below
    else lerp(below, above, 1 - exp(-15 * rising) * (cos(17 * rising) * .96f + .04f))
  val falling = t - LEAP - abs(index - 1) * .04f
  if (falling > 0) {
    val fall = (falling / .24f).coerceAtMost(1f)
    y = if (fall < 1) lerp(above, 0f, fall * fall) else swing(falling - .24f, -30f, 24f, 10f)
  }
  val narrow = smooth(1.90f, 2.16f, t)
  return Lane(
    y = y + sink(index, t),
    x = lerp((index - 1.5f) * 8, 0f, narrow),
    wide = lerp(104.6f / LETTER_WIDTH, 1f, narrow),
    cut =
      if (index == 0) arrive(2.46f, 2.74f, t)
      else arrive(2.02f + index * .03f, 2.30f + index * .03f, t),
    cream = arrive(landings[index] - .01f, landings[index] + .20f, t),
  )
}

/** How far below the letters the floor still is. It rises to cut the lanes off. */
internal fun floorDrop(t: Float, extra: Float): Float =
  lerp(SCREEN_HEIGHT - LETTER_BOTTOM + 20 + extra, 0f, arrive(1.86f, 2.08f, t))

/** How far a letter gives way under the hooves. */
private fun sink(index: Int, t: Float): Float {
  var down = 0f
  landings.forEachIndexed { letter, at ->
    val away = abs(index - letter)
    val force = floatArrayOf(26f, 16f, 16f, 30f)[letter]
    if (away < 2) down += swing(t - at - away * .02f, if (away == 0) force else force * .3f, 26f, 9f)
  }
  return down
}

/** Where Kilo is from left to right. */
internal fun kiloX(t: Float): Float {
  for (i in 1 until path.size) {
    if (t > path[i].t) continue
    val before = path[max(0, i - 2)]
    val from = path[i - 1]
    val to = path[i]
    val after = path[(i + 1).coerceAtMost(path.lastIndex)]
    val time = to.t - from.t
    val u = (t - from.t) / time
    val speedIn = (to.x - before.x) / max(.01f, to.t - before.t) * time
    val speedOut = (after.x - from.x) / max(.01f, after.t - from.t) * time
    val u2 = u * u
    val u3 = u2 * u
    return (2 * u3 - 3 * u2 + 1) * from.x +
      (if (i > 1) (u3 - 2 * u2 + u) * speedIn else 0f) +
      (-2 * u3 + 3 * u2) * to.x +
      (u3 - u2) * speedOut
  }
  return path.last().x
}

private class At(val t: Float, val x: Float)

private val path =
  listOf(
    At(-1f, 196f), At(1.1f, 206f), At(1.62f, 200f), At(LEAP, 204f), At(2.02f, 118f),
    At(LANDING, 84f), At(2.50f, 166f), At(2.70f, 234f), At(STOP, 284f), At(3.05f, 292f),
    At(4f, 292f),
  )

/** Kilo starts close by, and is a bit further away after every beat. */
internal fun kiloScale(t: Float): Float {
  var scale = 3.5f
  beats.forEachIndexed { i, beat ->
    scale = lerp(scale, SCALES[i], arrive(beat - .03f, beat + .24f, t, 4))
  }
  return lerp(scale, 1f, smooth(LEAP - .02f, 2.20f, t))
}

private val SCALES = floatArrayOf(2.45f, 1.86f, 1.62f, 1.50f, 1.42f)

/** Kilo in the opening. Ears, ribbon, tail and head hang on springs, so time only goes forward. */
internal class OpeningKilo {
  val angles: Angles = anglesOf()
  var x = 0f
    private set

  var y = 0f
    private set

  var wide = 1f
    private set

  var tall = 1f
    private set

  var blink = 0f
    private set

  private var tick = FIRST_TICK - 1
  private var lastHeight = Float.NaN
  private val speeds = FloatArray(Joint.entries.size)

  init {
    loose.forEach { angles[it.joint] = it.start }
  }

  fun moveTo(t: Float) {
    val target = (t * RATE).roundToInt().coerceAtMost((OPENING_S * RATE).roundToInt())
    while (tick < target) {
      tick++
      moveTick(tick / RATE)
    }
  }

  private fun moveTick(t: Float) {
    pose(t, angles)
    place(t)
    val scale = kiloScale(t)
    val height = y / scale
    val speed =
      if (lastHeight.isNaN()) 0f else ((height - lastHeight) * RATE).coerceIn(-900f, 900f)
    lastHeight = height
    swingLoose(t, speed)
    blink = if (t > 3.52f) max(0f, 1 - abs(t - 3.59f) / .07f) else 0f
  }

  /** Sets the place and the squash of the body, from the pose of the legs. */
  private fun place(t: Float) {
    val scale = kiloScale(t)
    x = kiloX(t)
    val contact = angles.reachDown()
    var sx = 1f
    var sy = 1f
    var lift = 0f
    if (t < LEAP) {
      val crouch = smooth(1.60f, 1.72f, t)
      lift = galloping(t) * 7 * max(0f, sin(TURN * (phase(t) - .60f))) * (1 - smooth(1.58f, 1.66f, t))
      sy = 1 - .10f * crouch
      sx = 1 + .08f * crouch
      for (beat in beats) {
        val hit = rebound(t - beat, .05f, 30f, 14f)
        sy -= hit
        sx += hit * .8f
      }
    }
    y = ground(t, x) - (contact + lift) * scale * sy
    if (t >= LEAP && t < LANDING) {
      val u = (t - LEAP) / (LANDING - LEAP)
      val fast = abs(1 - 2 * u) * smooth(0f, .12f, u)
      val push = 1 - smooth(0f, .10f, u)
      y = lerp(leapFrom, landOn, u) - LEAP_HEIGHT * 4 * u * (1 - u)
      sy = 1 + .16f * fast - .10f * push
      sx = 1 - .09f * fast + .08f * push
    }
    if (t >= LANDING) {
      val hit = rebound(t - LANDING, .17f, 20f, 9f)
      val halt = swing(t - STOP, .13f, 20f, 8f)
      sy = 1 - hit - halt
      sx = 1 + hit * .75f + halt * .6f
      lift =
        if (t < 2.72f) 5 * max(0f, sin(TURN * (phase(t) - .60f))) * smooth(2.40f, 2.48f, t) else 0f
      y = ground(t, x) - (contact + lift) * sy
    }
    wide = scale * sx
    tall = scale * sy
  }

  /** Pulls everything that hangs loose towards where the speed of the body blows it. */
  private fun swingLoose(t: Float, speed: Float) {
    val wind =
      when {
        t < 1.6f -> galloping(t)
        t < LANDING -> .9f
        t < STOP -> 1f
        else -> max(0f, 1 - (t - STOP) / .10f)
      }
    val halt = if (t > STOP) rebound(t - STOP, 1f, 9f, 7f) else 0f
    loose.forEach { part ->
      val joint = part.joint
      var goal =
        when (joint) {
          EAR -> lerp(0f, -26f, wind) - (speed * .055f).coerceIn(-34f, 34f) + halt * 22
          FAR_EAR -> lerp(12f, -16f, wind) - (speed * .05f).coerceIn(-30f, 30f) + halt * 20
          RIBBON -> lerp(-50f, 6f, wind) + (speed * .06f).coerceIn(-40f, 40f) - halt * 30
          FAR_RIBBON -> lerp(-60f, -8f, wind) + (speed * .06f).coerceIn(-40f, 40f) - halt * 24
          TAIL -> lerp(8f, 18f, wind) - (speed * .04f).coerceIn(-26f, 26f)
          else ->
            lerp(-4f, 2f, wind) - angles[BODY] * .55f + (speed * .012f).coerceIn(-7f, 7f) + halt * 9
        }
      // At rest Kilo looks up at you and flicks an ear.
      if (joint == HEAD && t > 3.20f) goal += lerp(0f, -7f, smooth(3.20f, 3.34f, t))
      if (joint == FAR_EAR && t > 3.22f && t < 3.30f) goal += 40
      if (joint == EAR && t > 3.40f && t < 3.47f) goal -= 34
      val i = joint.ordinal
      speeds[i] += ((goal - angles[joint]) * part.pull - speeds[i] * part.drag) / RATE
      angles[joint] += speeds[i] / RATE
    }
  }
}

private const val RATE = 240f
private const val FIRST_TICK = -144

private class Loose(val joint: Joint, val start: Float, val pull: Float, val drag: Float)

private val loose =
  listOf(
    Loose(EAR, 0f, 190f, 13f),
    Loose(FAR_EAR, 8f, 150f, 11f),
    Loose(RIBBON, -40f, 120f, 9f),
    Loose(FAR_RIBBON, -48f, 95f, 8f),
    Loose(TAIL, 6f, 170f, 12f),
    Loose(HEAD, -4f, 260f, 22f),
  )

private const val LEAP_HEIGHT = 262f
private val leapFrom by lazy { 650 - reachAt(LEAP) * kiloScale(LEAP) * .9f }
private val landOn by lazy { LETTER_TOP - reachAt(LANDING) }

private fun reachAt(t: Float) = anglesOf().also { pose(t, it) }.reachDown()

/** The ground under Kilo: the lanes at first, then the letter tops. */
private fun ground(t: Float, x: Float): Float {
  if (t < 2.0f) return lerp(700f, 650f, smooth(beats[0], 1.1f, t))
  val along = ((x - FIRST_LETTER - LETTER_WIDTH / 2) / LETTER_STEP).coerceIn(0f, 3f)
  val letter = along.toInt()
  val next = (letter + 1).coerceAtMost(3)
  return LETTER_TOP + lerp(sink(letter, t), sink(next, t), along - letter)
}

/** From walking, 0, to galloping, 1. */
private fun galloping(t: Float) = if (t < LANDING) smooth(.80f, 1.02f, t) else 1f

/** The stride, timed so that a front hoof lands on every beat. */
private fun phase(t: Float): Float {
  for (i in 1 until strides.size) {
    val (end, to) = strides[i]
    val (start, from) = strides[i - 1]
    if (t <= end) return lerp(from, to, (t - start) / (end - start))
  }
  return strides.last().second
}

private val strides =
  listOf(
    -.4f to -.5f, beats[0] to .5f, beats[1] to 1f, beats[2] to 2f, beats[3] to 3f, beats[4] to 4f,
    LEAP to 4.7f, LANDING to 6f, 2.44f to 7f, 2.64f to 8f, STOP to 8.8f, 4f to 9f,
  )

/** Sets the legs and the tilt of the body, and leaves everything loose alone. */
private fun pose(t: Float, angles: Angles) {
  val phase = phase(t)
  val run = galloping(t)
  angles.step(phase, run)
  angles[BODY] =
    lerp(1.2f * sin(2 * TURN * phase), -3f + 8f * sin(TURN * (phase - .30f)), run)
  if (t > 1.60f && t < LANDING + .02f) {
    angles.blend(CROUCHED, smooth(1.60f, 1.72f, t))
    angles.blend(FLYING, arrive(1.75f, 1.88f, t))
    angles.blend(FALLING, smooth(1.98f, 2.20f, t))
  } else if (t >= LANDING + .02f && t < 2.42f) {
    angles.blend(FALLING, 1 - smooth(LANDING + .02f, 2.38f, t))
  }
  if (t > 2.72f) {
    angles.blend(BRAKING, smooth(2.72f, 2.84f, t))
    angles.blend(STANDING, smooth(2.93f, 3.12f, t))
  }
}

private val posed =
  listOf(
    BODY, FRONT_LEG, FRONT_SHIN, FAR_FRONT_LEG, FAR_FRONT_SHIN, BACK_LEG, BACK_SHIN, FAR_BACK_LEG,
    FAR_BACK_SHIN,
  )

private fun Angles.blend(to: Angles, share: Float) {
  posed.forEach { this[it] = lerp(this[it], to[it], share) }
}

/** The angles in the order of [posed]. */
private fun posedAt(vararg degrees: Int) = anglesOf().also { angles ->
  posed.forEachIndexed { i, joint -> angles[joint] = degrees[i].toFloat() }
}

private val STANDING = posedAt(0, -3, 3, 5, 2, 2, -2, -6, 2)
private val CROUCHED = posedAt(7, -34, 62, -28, 58, -40, 66, -46, 70)
private val FLYING = posedAt(-22, -74, 22, -60, 46, 62, 10, 74, 4)
private val FALLING = posedAt(14, -40, 8, -30, 12, -6, 46, 4, 52)
private val BRAKING = posedAt(-9, -46, 4, -40, 4, -44, 34, -50, 36)

private const val TURN = 2 * PI.toFloat()

private fun share(from: Float, to: Float, t: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun smooth(from: Float, to: Float, t: Float): Float {
  val s = share(from, to, t)
  return s * s * (3 - 2 * s)
}

/** Starts fast and settles. */
private fun arrive(from: Float, to: Float, t: Float, power: Int = 3) =
  1 - (1 - share(from, to, t)).pow(power)

/** A spring that starts at rest where it belongs and gets a push. */
private fun swing(s: Float, size: Float, speed: Float, drag: Float) =
  if (s < 0) 0f else size * exp(-drag * s) * sin(speed * s)

/** A spring that starts pushed in by [size]. */
private fun rebound(s: Float, size: Float, speed: Float, drag: Float) =
  if (s < 0) 0f else size * exp(-drag * s) * cos(speed * s)
