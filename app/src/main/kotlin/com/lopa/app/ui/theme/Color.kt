package com.lopa.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** The colours that are not the same in the dark and in the light. */
class Colors(
  val ground: Color,
  val surface: Color,
  val raised: Color,
  val hairline: Color,
  val lane: Color,
  val text: Color,
  val textSecond: Color,
  val textFaint: Color,
  val strong: Color,
  val onStrong: Color,
  val accent: Color,
  val accentText: Color,
  val walkAccent: Color,
  val amber: Color,
  val red: Color,
  val redDark: Color,
  val slow: Color,
  val glass: Color,
  val mapLand: Color,
  val mapRoad: Color,
)

val DarkColors =
  Colors(
    ground = Color(0xFF1E1C20),
    surface = Color(0xFF2A272D),
    raised = Color(0xFF3B373F),
    hairline = Color(0x1AFFF6F1),
    lane = Color(0xFF6B626E),
    text = Color(0xFFFFF7F2),
    textSecond = Color(0xFFC9BDC0),
    textFaint = Color(0xFFA89CA2),
    strong = Color(0xFFFFF7F2),
    onStrong = Color(0xFF19171B),
    accent = Color(0xFFFFC043),
    accentText = Color(0xFFFFC043),
    walkAccent = Color(0xFF8CCBEB),
    amber = Color(0xFFFFC043),
    red = Color(0xFFFF3B3F),
    redDark = Color(0xFF4A1D28),
    slow = Color(0xFFC8475A),
    glass = Color(0xFF38333D),
    mapLand = Color(0xFF232127),
    mapRoad = Color(0xFF433E49),
  )

val LightColors =
  Colors(
    ground = Color(0xFFF8F4F2),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFEFE7E4),
    hairline = Color(0x1A1C1011),
    lane = Color(0xFFC9B7B3),
    text = Color(0xFF1C1011),
    textSecond = Color(0xFF5E4B4A),
    textFaint = Color(0xFF75605E),
    strong = Color(0xFF1C1011),
    onStrong = Color(0xFFFFF7F2),
    accent = Color(0xFFFF7A1F),
    accentText = Color(0xFFA33A00),
    walkAccent = Color(0xFF2F86B5),
    amber = Color(0xFFFFB52E),
    red = Color(0xFFF5313A),
    redDark = Color(0xFFFFD9CC),
    slow = Color(0xFFD98A8A),
    glass = Color(0xFFFFFFFF),
    mapLand = Color(0xFFEFE9E5),
    mapRoad = Color(0xFFFFFFFF),
  )

/** Every colour of the app, in the dark or in the light. Everything that reads one follows. */
object Palette {
  var isLight by mutableStateOf(false)
    internal set

  val colors
    get() = if (isLight) LightColors else DarkColors

  val ground get() = colors.ground
  val surface get() = colors.surface
  val raised get() = colors.raised
  val hairline get() = colors.hairline
  val lane get() = colors.lane

  val text get() = colors.text
  val textSecond get() = colors.textSecond
  val textFaint get() = colors.textFaint

  /** The one thing that stands out most, and what is written on it. */
  val strong get() = colors.strong
  val onStrong get() = colors.onStrong

  /** Icons and marks on a surface, words on one, and icons that belong to walking. */
  val accent get() = colors.accent
  val accentText get() = colors.accentText
  val walkAccent get() = colors.walkAccent

  val amber get() = colors.amber
  val red get() = colors.red
  val redDark get() = colors.redDark
  val slow get() = colors.slow
  val glass get() = colors.glass
  val mapLand get() = colors.mapLand
  val mapRoad get() = colors.mapRoad

  val run = Color(0xFFFF7A1F)
  val walk = Color(0xFF8CCBEB)

  /** Text and icons on [run], [walk], [amber], [red] and [cream]. */
  val onBright = Color(0xFF1F0A06)
  val cream = Color(0xFFFFF7F2)
  val deep = Color(0xFF19171B)
}
