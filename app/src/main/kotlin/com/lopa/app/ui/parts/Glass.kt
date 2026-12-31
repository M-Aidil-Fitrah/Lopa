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
 * Android 12, and is nearly solid below that or without a [source]. A [bright] pane stands out on
 * another one.
 */
fun Modifier.glass(
  source: GlassSource?,
  radius: Dp,
  lifted: Boolean = true,
  bright: Boolean = false,
): Modifier = composed {
  val shape = RoundedCornerShape(radius)
  val clear =
    source != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !LocalInspectionMode.current
  val light = Palette.isLight
  val shade = Color.Black.copy(alpha = if (light) .3f else 1f)
  val base = if (lifted) shadow(16.dp, shape, ambientColor = shade, spotColor = shade) else this
  val pane =
    when {
      clear -> base.clip(shape).refracted(source, radius, bright)
      bright ->
        base.clip(shape).drawBehind {
          if (light) drawRect(Palette.raised) else drawRect(Color.White, alpha = .12f)
        }
      else -> base.clip(shape).drawBehind { drawRect(Palette.glass, alpha = SOLID_ALPHA) }
    }
  pane.drawBehind { drawRect(sheen) }.border(1.dp, if (light) rimByDay else rim, shape)
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun Modifier.refracted(source: GlassSource, radius: Dp, bright: Boolean): Modifier {
  val layer = rememberGraphicsLayer()
  var origin by remember { mutableStateOf(Offset.Zero) }
  val light = Palette.isLight
  val lens = remember(bright, light) { Lens(bright, light) }
  val bends = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
  return onGloballyPositioned { origin = it.positionInRoot() }
    .drawBehind {
      layer.renderEffect = lens.effect(size, radius.toPx(), density).asComposeRenderEffect()
      layer.record {
        drawRect(Palette.ground)
        translate(source.origin.x - origin.x, source.origin.y - origin.y) { drawLayer(source.layer) }
      }
      drawLayer(layer)
      // Where the glass bends, it colours the light itself.
      if (!bends) {
        val color = if (bright && !light) Color.White else Palette.glass
        drawRect(color, alpha = if (light) .5f else if (bright) .14f else .42f)
      }
    }
}

/** Keeps the effect until the pane changes size. */
@RequiresApi(Build.VERSION_CODES.S)
private class Lens(private val bright: Boolean, private val light: Boolean) {
  private var size = Size.Unspecified
  private var made: RenderEffect? = null

  fun effect(size: Size, radius: Float, density: Float): RenderEffect {
    made?.let { if (size == this.size) return it }
    this.size = size
    val soft = (if (bright) 2 else 3) * density
    val blur = RenderEffect.createBlurEffect(soft, soft, Shader.TileMode.CLAMP)
    val effect =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RenderEffect.createChainEffect(bend(size, radius, density, bright, light), blur)
      } else {
        blur
      }
    made = effect
    return effect
  }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun bend(
  size: Size,
  radius: Float,
  density: Float,
  bright: Boolean,
  light: Boolean,
): RenderEffect {
  val shader = RuntimeShader(LENS)
  val depth = (26 * density).coerceAtMost(size.minDimension * .42f)
  shader.setFloatUniform("size", size.width, size.height)
  shader.setFloatUniform("radius", radius.coerceAtMost(size.minDimension / 2))
  shader.setFloatUniform("depth", depth)
  shader.setFloatUniform("strength", depth * 1.7f)
  shader.setFloatUniform("rim", 5 * density)
  shader.setFloatUniform("lift", if (bright) .15f else .055f)
  shader.setFloatUniform("milk", if (!light) 0f else if (bright) .28f else .5f)
  return RenderEffect.createRuntimeShaderEffect(shader, "content")
}

/**
 * Near the edge the pane curves: it shows what lies further in, turned around at the very rim, and
 * splits its colours a little. Dark things behind it come out clearer and bright ones calmer, so
 * the words on the glass stay readable. Light falls in from the upper left.
 */
private const val LENS =
  """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float depth;
uniform float strength;
uniform float rim;
uniform float lift;
uniform float milk;

float outside(float2 p) {
  float2 q = abs(p - size * 0.5) - size * 0.5 + radius;
  return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

half4 main(float2 p) {
  float d = outside(p);
  float t = clamp(1.0 + d / depth, 0.0, 1.0);
  float2 slope = float2(outside(p + float2(1, 0)) - d, outside(p + float2(0, 1)) - d);
  float bend = (1.0 - sqrt(max(1.0 - t * t, 0.0))) * strength;
  float3 color = content.eval(p - slope * bend).rgb;
  if (bend > 1.0) {
    color.r = content.eval(p - slope * bend * 0.965).r;
    color.b = content.eval(p - slope * bend * 1.035).b;
  }

  float grey = dot(color, float3(0.3, 0.59, 0.11));
  color = max(mix(float3(grey), color, 1.25), 0.0);
  float3 night = color * 1.25 / (0.85 + grey) * 0.8 + float3(lift, lift * 0.95, lift * 1.08);
  // By day the pane is milky, so dark words stay readable on it. A bright pane is a little darker.
  float3 day = mix(color, float3(1.0, 0.985, 0.975), milk) - (lift > 0.1 ? 0.07 : 0.0);
  color = milk > 0.0 ? day : night;

  float near = clamp(1.0 + d / rim, 0.0, 1.0);
  float lit = max(dot(slope, float2(-0.6, -0.8)), 0.0);
  float back = max(dot(slope, float2(0.6, 0.8)), 0.0);
  color += near * near * (lit * lit * 0.34 + back * back * 0.2);
  if (milk > 0.0) color -= near * near * 0.08;
  return half4(half3(min(color, 1.0)), 1.0);
}
"""

private const val SOLID_ALPHA = .88f

/** The light on the pane itself, strongest where it comes in. */
private val sheen =
  Brush.verticalGradient(
    0f to Color.White.copy(alpha = .07f),
    .5f to Color.Transparent,
    1f to Color.White.copy(alpha = .02f),
  )

/** On a light ground the edge only shows as a thin shade. */
private val rimByDay =
  Brush.linearGradient(
    0f to Color.White.copy(alpha = .9f),
    .3f to Color(0xFF1C1011).copy(alpha = .1f),
    .65f to Color(0xFF1C1011).copy(alpha = .14f),
    1f to Color.White.copy(alpha = .7f),
  )

/** The polished edge: bright at the upper left, and again where the light leaves. */
private val rim =
  Brush.linearGradient(
    0f to Color.White.copy(alpha = .62f),
    .3f to Color.White.copy(alpha = .2f),
    .65f to Color.White.copy(alpha = .1f),
    1f to Color.White.copy(alpha = .42f),
  )
