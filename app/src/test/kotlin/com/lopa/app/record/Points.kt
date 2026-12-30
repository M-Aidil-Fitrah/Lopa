package com.lopa.app.record

private const val DEGREES_PER_METER = 9.0426357e-6

/** A point [northM] metres north of a fixed spot in Jakarta, [second] seconds after boot. */
fun point(northM: Double, second: Int, accuracy: Float = 4f, speed: Float? = null) =
  GpsPoint(
    elapsedMs = second * 1000L,
    wallMs = 1_700_000_000_000 + second * 1000L,
    lat = -6.2 + northM * DEGREES_PER_METER,
    lon = 106.8,
    altM = null,
    accuracyM = accuracy,
    speedMps = speed,
  )
