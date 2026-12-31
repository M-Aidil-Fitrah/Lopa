package com.lopa.app.route

/** A made-up spot, in metres north and east of the middle of the test world. */
fun at(segment: Int, northM: Int, eastM: Int) = at(segment, 0, 0, northM.toDouble(), eastM.toDouble())

fun at(segment: Int, lat: Int, lon: Int, northM: Double, eastM: Double) =
  RoutePoint(segment, lat + northM / 110_574, lon + eastM / 111_320)
