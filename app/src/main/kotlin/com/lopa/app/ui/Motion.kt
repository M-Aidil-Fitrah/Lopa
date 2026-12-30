package com.lopa.app.ui

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** False when the phone is set to remove animations. */
@Composable
fun motionAllowed(): Boolean {
  val context = LocalContext.current
  return remember {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
  }
}

/** The one curve for things that arrive: fast, then settling. */
val Arriving = CubicBezierEasing(.2f, .8f, .2f, 1f)
