package com.lopa.app.ui.theme

import androidx.compose.ui.graphics.Color

/** Every colour of the app, which is always dark for now. */
object Palette {
  val ground = Color(0xFF1E1C20)
  val deep = Color(0xFF19171B)
  val surface = Color(0xFF2A272D)
  val raised = Color(0xFF3B373F)
  val hairline = Color(0x1AFFF6F1)
  val lane = Color(0xFF6B626E)

  val text = Color(0xFFFFF7F2)
  val textSecond = Color(0xFFC9BDC0)
  val textFaint = Color(0xFFA89CA2)

  /** Text and icons on [run], [walk], [amber], [red] and [cream]. */
  val onBright = Color(0xFF1F0A06)
  val cream = Color(0xFFFFF7F2)

  val run = Color(0xFFFF7A1F)
  val walk = Color(0xFF8CCBEB)
  val amber = Color(0xFFFFC043)
  val red = Color(0xFFFF3B3F)
  val redDark = Color(0xFF4A1D28)
  val slow = Color(0xFFC8475A)

  val glass = Color(0xFF38333D)

  val mapLand = Color(0xFF232127)
  val mapRoad = Color(0xFF433E49)
}
