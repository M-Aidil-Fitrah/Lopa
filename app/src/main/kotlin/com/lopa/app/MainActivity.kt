package com.lopa.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.lopa.app.record.RunStatus
import com.lopa.app.ui.splash.WithOpening
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val bars = SystemBarStyle.dark(Color.TRANSPARENT)
    enableEdgeToEdge(bars, bars)
    val session = (application as LopaApp).session
    // Someone who comes back to a recording wants to see that, not the opening.
    val fresh =
      savedInstanceState == null &&
        session.state.value.status == RunStatus.IDLE &&
        session.justFinished.value == null
    if (fresh) (application as LopaApp).run { scope.launch { sync.sendWaiting() } }
    setContent {
      LopaTheme {
        Surface(Modifier.fillMaxSize(), color = Palette.ground) {
          WithOpening(fresh) { MainNavigation() }
        }
      }
    }
  }
}
