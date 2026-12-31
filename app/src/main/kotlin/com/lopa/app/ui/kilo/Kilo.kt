package com.lopa.app.ui.kilo

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.lopa.app.data.ActivityType
import com.lopa.app.ui.kilo.Joint.*
import com.lopa.app.training.WarmUpMove
import com.lopa.app.ui.motionAllowed
import com.lopa.app.ui.theme.Palette
import kotlinx.coroutines.delay

/** How Kilo stands still. ([x], [y]) is the centre of the body in a square of [POSE_SIZE]. */
enum class KiloPose(internal val x: Float, internal val y: Float, internal val angles: Angles) {
  STANDING(
    110f, 158f,
    anglesOf(TAIL to 10, HEAD to -4, EAR to 2, FAR_EAR to 14, RIBBON to -50, FAR_RIBBON to -58),
  ),
  RUNNING(
    110f, 158f,
    anglesOf(
      BODY to -6, FRONT_LEG to -36, FRONT_SHIN to 44, FAR_FRONT_LEG to -44, FAR_FRONT_SHIN to 20,
      BACK_LEG to 42, BACK_SHIN to 58, FAR_BACK_LEG to 30, FAR_BACK_SHIN to 66,
      TAIL to 16, HEAD to 4, EAR to -20, FAR_EAR to -10, RIBBON to 10, FAR_RIBBON to -10,
    ),
  ),
  CHEERING(
    110f, 174f,
    anglesOf(
      BODY to -46, FRONT_LEG to -104, FRONT_SHIN to -18, FAR_FRONT_LEG to -78, FAR_FRONT_SHIN to -30,
      BACK_LEG to 40, BACK_SHIN to 8, FAR_BACK_LEG to 52, FAR_BACK_SHIN to 0,
      TAIL to 26, HEAD to 34, EAR to -10, FAR_EAR to 4, RIBBON to -30, FAR_RIBBON to -40,
    ),
  ),
  RESTING(
    110f, 193f,
    anglesOf(
      BODY to -4, FRONT_LEG to -84, FRONT_SHIN to -2, FAR_FRONT_LEG to -74, FAR_FRONT_SHIN to -8,
      BACK_LEG to -62, BACK_SHIN to -24, FAR_BACK_LEG to -56, FAR_BACK_SHIN to -24,
      TAIL to -6, HEAD to 6, EAR to -16, FAR_EAR to 2, RIBBON to -48, FAR_RIBBON to -56,
    ),
  ),
  READY(
    110f, 158f,
    anglesOf(
      BODY to 6, FRONT_LEG to -34, FRONT_SHIN to 14, FAR_FRONT_LEG to 8, FAR_FRONT_SHIN to 4,
      BACK_LEG to 26, BACK_SHIN to 14, FAR_BACK_LEG to -14, FAR_BACK_SHIN to 26,
      TAIL to 14, HEAD to -8, EAR to -18, FAR_EAR to -8, RIBBON to -10, FAR_RIBBON to -20,
    ),
  ),
}

/** The side of the square every pose is drawn in, and where the ground is in it. */
private const val POSE_SIZE = 240f
private const val GROUND = 233f

@Composable
fun Kilo(pose: KiloPose, modifier: Modifier = Modifier) {
  Spacer(
    modifier.aspectRatio(1f).drawBehind {
      inPose(pose.x, pose.y) { drawKilo(pose.angles) }
    }
  )
}

/** Kilo running or walking on the spot, with the hooves on the bottom edge. Stands still while not [moving]. */
@Composable
fun MovingKilo(activity: ActivityType, modifier: Modifier = Modifier, moving: Boolean = true) {
  val run = if (activity == ActivityType.RUN) 1f else 0f
  val strideMs = if (activity == ActivityType.RUN) RUN_STRIDE_MS else WALK_STRIDE_MS
  LoopingKilo(strideMs, modifier, moving) { goForward(it, run) }
}

/** Kilo showing how a warm-up move goes. */
@Composable
fun WarmingKilo(move: WarmUpMove, modifier: Modifier = Modifier, moving: Boolean = true) =
  LoopingKilo(move.loopMs, modifier, moving) { warmUp(move, it) }

/** [pose] sets the joints for a moment of the loop, and returns how high the body is. */
@Composable
private fun LoopingKilo(
  loopMs: Int,
  modifier: Modifier,
  moving: Boolean,
  pose: Angles.(phase: Float) -> Float,
) {
  val animated = moving && motionAllowed()
  var phase by remember { mutableFloatStateOf(RESTING_PHASE) }
  // Thirty frames a second are enough for the legs, and save battery during a long run.
  LaunchedEffect(animated, loopMs) {
    while (animated) {
      delay(FRAME_MS)
      phase = (phase + FRAME_MS.toFloat() / loopMs) % 1f
    }
  }
  val angles = remember { anglesOf() }
  Spacer(
    modifier.aspectRatio(1f).drawBehind {
      val height = angles.pose(phase)
      inPose(110f, GROUND - height) { drawKilo(angles) }
    }
  )
}

private const val FRAME_MS = 33L
private const val RUN_STRIDE_MS = 620
private const val WALK_STRIDE_MS = 1_050
private const val RESTING_PHASE = .12f

/** Kilo's face in a ring, which marks where the runner is. [side] is the side of its square. */
internal fun DrawScope.drawMarker(side: Float, ring: Color) {
  val middle = Offset(side / 2, side / 2)
  drawCircle(ring, side * 28f / 64f, middle)
  drawCircle(Palette.raised, side * 24f / 64f, middle)
  val inside = Path().apply { addOval(Rect(middle, side * 24f / 64f)) }
  clipPath(inside) {
    scale(side / 64f, Offset.Zero) {
      translate(27f, 46f) { scale(.45f, Offset.Zero) { drawHead(head) } }
    }
  }
}

private val head = kiloParts.filterIsInstance<Limb>().first { it.joint == HEAD }

private fun DrawScope.drawHead(head: Limb) {
  translate(-LIMB_CENTRE, -LIMB_CENTRE) { head.parts.forEach { drawPart(it, facePose, 0f) } }
}

private val facePose = anglesOf(EAR to 2, FAR_EAR to 14)

private inline fun DrawScope.inPose(x: Float, y: Float, crossinline draw: DrawScope.() -> Unit) {
  scale(size.width / POSE_SIZE, Offset.Zero) { translate(x, y) { draw() } }
}

/** Draws Kilo into a square of [side] that starts at [at]. */
internal fun DrawScope.drawKilo(pose: KiloPose, at: Offset, side: Float) =
  translate(at.x, at.y) {
    scale(side / POSE_SIZE, Offset.Zero) { translate(pose.x, pose.y) { drawKilo(pose.angles) } }
  }

/** Draws Kilo around the centre of the body, in the units of the design. */
internal fun DrawScope.drawKilo(angles: Angles, blink: Float = 0f) {
  rotate(angles[BODY], Offset.Zero) {
    translate(-BODY_CENTRE, -BODY_CENTRE) { kiloParts.forEach { drawPart(it, angles, blink) } }
  }
}

private fun DrawScope.drawPart(part: Part, angles: Angles, blink: Float) {
  when (part) {
    is Shape ->
      translate(part.x, part.y) {
        if (part.blinks && blink > 0f) {
          val middle = Offset(0f, part.path.getBounds().center.y)
          scale(1f, (1f - blink).coerceAtLeast(.08f), middle) { drawPath(part.path, part.color) }
        } else {
          drawPath(part.path, part.color)
        }
      }
    is Limb ->
      translate(part.x, part.y) {
        rotate(angles[part.joint], Offset.Zero) {
          translate(-LIMB_CENTRE, -LIMB_CENTRE) {
            part.parts.forEach { drawPart(it, angles, blink) }
          }
        }
      }
  }
}
