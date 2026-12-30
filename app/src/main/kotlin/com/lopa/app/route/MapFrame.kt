package com.lopa.app.route

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

data class Spot(val x: Float, val y: Float)

/** Room to leave free around the route, in dp. */
data class Padding(val top: Float = 0f, val side: Float = 0f, val bottom: Float = 0f)

/**
 * A map picture of [width] by [height] dp. It uses the same Mercator projection as the map, so a
 * line drawn with [place] lies exactly on the roads of a map with the same centre and zoom.
 */
data class MapFrame(
  val centreLat: Double,
  val centreLon: Double,
  val zoom: Double,
  val width: Float,
  val height: Float,
) {
  private val world = WORLD_DP * 2.0.pow(zoom)

  fun place(lat: Double, lon: Double) =
    Spot(
      ((mercatorX(lon) - mercatorX(centreLon)) * world).toFloat() + width / 2,
      ((mercatorY(lat) - mercatorY(centreLat)) * world).toFloat() + height / 2,
    )
}

/** The closest frame that shows all of [route] inside [padding]. [route] must not be empty. */
fun frameOf(
  route: List<RoutePoint>,
  width: Float,
  height: Float,
  padding: Padding,
): MapFrame {
  val left = mercatorX(route.minOf { it.lon })
  val right = mercatorX(route.maxOf { it.lon })
  val top = mercatorY(route.maxOf { it.lat })
  val bottom = mercatorY(route.minOf { it.lat })
  val freeWidth = (width - 2 * padding.side).coerceAtLeast(1f)
  val freeHeight = (height - padding.top - padding.bottom).coerceAtLeast(1f)
  val world = min(freeWidth / (right - left), freeHeight / (bottom - top))
  val zoom = log2(world / WORLD_DP).coerceAtMost(CLOSEST_ZOOM)
  // The middle of the free part is not the middle of the picture.
  val shift = (padding.top - padding.bottom) / 2 / (WORLD_DP * 2.0.pow(zoom))
  return MapFrame(
    centreLat = latitude((top + bottom) / 2 - shift),
    centreLon = longitude((left + right) / 2),
    zoom = zoom,
    width = width,
    height = height,
  )
}

private fun mercatorX(lon: Double) = (lon + 180) / 360

private fun mercatorY(lat: Double): Double {
  val radians = Math.toRadians(lat)
  return (1 - ln(tan(radians) + 1 / cos(radians)) / PI) / 2
}

private fun longitude(x: Double) = x * 360 - 180

private fun latitude(y: Double) = Math.toDegrees(atan(sinh(PI * (1 - 2 * y))))

/** The side of the whole world at zoom 0. */
private const val WORLD_DP = 512.0

/** Closer than this a short walk would look like a long one. */
private const val CLOSEST_ZOOM = 17.0
