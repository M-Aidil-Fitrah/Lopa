package com.lopa.app.ui.tour

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Rect
import com.lopa.app.R

/** What the tour shows, in this order. */
enum class TourStop(@param:StringRes val title: Int, @param:StringRes val text: Int) {
  ACTIVITY(R.string.tour_activity, R.string.tour_activity_text),
  WEEK(R.string.tour_week, R.string.tour_week_text),
  RECORD(R.string.tour_record, R.string.tour_record_text),
  PROGRESS(R.string.tour_progress, R.string.tour_progress_text),
  MAP(R.string.tour_map, R.string.tour_map_text);

  fun next(): TourStop? = entries.getOrNull(ordinal + 1)
}

/** Where the balloon goes, and whether that is [below] what it points at. */
internal data class Place(val top: Float, val below: Boolean)

/** Keeps the balloon off [target]. Kilo stands on the balloon, so below it needs room for both. */
internal fun placeBalloon(target: Rect, balloon: Float, kilo: Float, screen: Float): Place {
  val below = target.center.y < screen / 2
  val top = if (below) target.bottom + kilo + 8 else target.top - 28 - balloon
  return Place(top.coerceIn(kilo, (screen - balloon - 16).coerceAtLeast(kilo)), below)
}
