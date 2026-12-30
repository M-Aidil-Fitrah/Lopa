package com.lopa.app.record

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// WGS84 ellipsoid. A spherical formula is 0.55% off north to south near the equator.
private const val EQUATOR_RADIUS_M = 6378137.0
private const val ECCENTRICITY_SQUARED = 0.00669437999014

/** Distance between two nearby points, accurate over the short steps of a run. */
fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
  val middle = Math.toRadians((lat1 + lat2) / 2)
  val w = 1 - ECCENTRICITY_SQUARED * sin(middle).pow(2)
  val north = Math.toRadians(lat2 - lat1) * EQUATOR_RADIUS_M * (1 - ECCENTRICITY_SQUARED) / w.pow(1.5)
  val east = Math.toRadians(lon2 - lon1) * EQUATOR_RADIUS_M / sqrt(w) * cos(middle)
  return hypot(north, east)
}
