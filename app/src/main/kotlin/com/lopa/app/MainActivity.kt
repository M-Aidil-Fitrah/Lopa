package com.lopa.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.record.RunStatus
import com.lopa.app.ui.splash.WithOpening
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.LightColors
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    showBars(light = false)
    val app = application as LopaApp
    val session = app.session
    // Someone who comes back to a recording wants to see that, not the opening.
    val fresh =
      savedInstanceState == null &&
        session.state.value.status == RunStatus.IDLE &&
        session.justFinished.value == null
    if (fresh) app.catchUp()
    setContent {
      val look by app.settings.look.collectAsStateWithLifecycle()
      val light = look.isLight(!isSystemInDarkTheme())
      LaunchedEffect(light) { showBars(light) }
      LopaTheme(light) {
        Surface(Modifier.fillMaxSize(), color = Palette.ground) {
          WithOpening(fresh) { MainNavigation() }
        }
      }
    }
  }

  /** The clock and battery in ink that can be read on the ground. */
  private fun showBars(light: Boolean) {
    val bars =
      if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
      else SystemBarStyle.dark(Color.TRANSPARENT)
    enableEdgeToEdge(bars, bars)
    val ground = if (light) LightColors.ground else DarkColors.ground
    window.setBackgroundDrawable(ground.toArgb().toDrawable())
  }
}
