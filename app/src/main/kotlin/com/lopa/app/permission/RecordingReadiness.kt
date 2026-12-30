package com.lopa.app.permission

enum class Missing(val preventsStarting: Boolean) {
  FINE_LOCATION(preventsStarting = true),
  GPS_OFF(preventsStarting = true),
  STEPS(preventsStarting = false),
  NOTIFICATIONS(preventsStarting = false),
  BATTERY(preventsStarting = false),
}

fun missingFor(
  fineLocation: Boolean,
  gpsOn: Boolean,
  steps: Boolean,
  notifications: Boolean,
  batteryExempt: Boolean,
): List<Missing> = buildList {
  if (!fineLocation) add(Missing.FINE_LOCATION)
  if (!gpsOn) add(Missing.GPS_OFF)
  if (!steps) add(Missing.STEPS)
  if (!notifications) add(Missing.NOTIFICATIONS)
  if (!batteryExempt) add(Missing.BATTERY)
}

fun canStart(missing: List<Missing>): Boolean = missing.none { it.preventsStarting }
