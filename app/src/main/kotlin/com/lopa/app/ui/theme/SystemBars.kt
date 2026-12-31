package com.lopa.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** The clock and battery in dark ink, for as long as a bright screen is open. */
@Composable
fun DarkStatusBarInk() {
  val view = LocalView.current
  DisposableEffect(view) {
    val window = view.context.activity()?.window ?: return@DisposableEffect onDispose {}
    val bars = WindowCompat.getInsetsController(window, view)
    val before = bars.isAppearanceLightStatusBars
    bars.isAppearanceLightStatusBars = true
    onDispose { bars.isAppearanceLightStatusBars = before }
  }
}

private tailrec fun Context.activity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
  }
