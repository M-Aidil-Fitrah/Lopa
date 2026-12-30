package com.lopa.app.ui.parts

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lopa.app.ui.theme.Palette

/** What lies behind the glass: a live picture of the content of a screen. */
class GlassSource internal constructor(internal val layer: GraphicsLayer) {
  internal var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassSource(): GlassSource {
  val layer = rememberGraphicsLayer()
  return remember(layer) { GlassSource(layer) }
}

/** Marks the content that glass above it bends and blurs. The glass itself must sit outside it. */
fun Modifier.behindGlass(source: GlassSource): Modifier =
  onGloballyPositioned { source.origin = it.positionInRoot() }
    .drawWithContent {
      source.layer.record { this@drawWithContent.drawContent() }
      drawLayer(source.layer)
    }

/**
 * A pane of glass with rounded corners. It blurs and bends [source] from Android 13, only blurs on
 * Android 12, and is nearly solid below that or without a [source], such as over a live map.
 */
fun Modifier.glass(source: GlassSource?, radius: Dp, lifted: Boolean = true): Modifier = composed {
  val shape = RoundedCornerShape(radius)
  val clear =
    source != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !LocalInspectionMode.current
  val base =
    if (lifted) shadow(12.dp, shape, ambientColor = Color.Black, spotColor = Color.Black) else this
  val pane =
    if (clear) base.clip(shape).refracted(source, radius)
    else base.clip(shape).drawBehind { drawRect(Palette.glass, alpha = SOLID_ALPHA) }
  pane.border(1.dp, edge, shape)
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun Modifier.refracted(source: GlassSource, radius: Dp): Modifier {
  val layer = rememberGraphicsLayer()
  var origin by remember { mutableStateOf(Offset.Zero) }
  val lens = remember { Lens() }
  return onGloballyPositioned { origin = it.positionInRoot() }
    .drawBehind {
      layer.renderEffect = lens.effect(size, radius.toPx(), density).asComposeRenderEffect()
      layer.record {
        drawRect(Palette.ground)
        translate(source.origin.x - origin.x, source.origin.y - origin.y) { drawLayer(source.layer) }
      }
      drawLayer(layer)
      drawRect(Palette.glass, alpha = CLEAR_ALPHA)
    }
}

/** Keeps the effect until the pane changes size. */
@RequiresApi(Build.VERSION_CODES.S)
private class Lens {
  private var size = Size.Unspecified
  private var made: RenderEffect? = null

  fun effect(size: Size, radius: Float, density: Float): RenderEffect {
    made?.let { if (size == this.size) return it }
    this.size = size
    val blur = RenderEffect.createBlurEffect(6 * density, 6 * density, Shader.TileMode.CLAMP)
    val effect =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RenderEffect.createChainEffect(bend(size, radius, density), blur)
      } else {
        blur
      }
    made = effect
    return effect
  }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun bend(size: Size, radius: Float, density: Float): RenderEffect {
  val shader = RuntimeShader(LENS)
  shader.setFloatUniform("size", size.width, size.height)
  shader.setFloatUniform("radius", radius.coerceAtMost(size.minDimension / 2))
  shader.setFloatUniform("depth", 18 * density)
  shader.setFloatUniform("strength", 22 * density)
  return RenderEffect.createRuntimeShaderEffect(shader, "content")
}

/** Near the edge the pane curves, so it shows what lies further in, and catches some light. */
private const val LENS =
  """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float strength;

float outside(float2 p) {
  float2 q = abs(p - size * 0.5) - size * 0.5 + radius;
  return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

half4 main(float2 p) {
  float d = outside(p);
  float t = clamp(1.0 + d / depth, 0.0, 1.0);
  float2 slope = float2(outside(p + float2(1, 0)) - d, outside(p + float2(0, 1)) - d);
  float bend = (1.0 - sqrt(max(1.0 - t * t, 0.0))) * strength;
  half4 color = content.eval(p - slope * bend);
  float light = max(dot(slope, float2(-0.7, -0.7)), 0.0) * t * t * t * 0.16;
  return half4(min(color.rgb + light, 1.0), 1.0);
}
"""

private const val CLEAR_ALPHA = .42f
private const val SOLID_ALPHA = .88f

private val edge =
  Brush.verticalGradient(listOf(Color.White.copy(alpha = .26f), Color.White.copy(alpha = .08f)))
