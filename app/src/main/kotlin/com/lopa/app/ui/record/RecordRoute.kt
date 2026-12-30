package com.lopa.app.ui.record

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lopa.app.LopaApp
import com.lopa.app.data.ActivityType
import com.lopa.app.permission.Missing
import com.lopa.app.permission.canStart
import com.lopa.app.record.RecordingService
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import kotlinx.coroutines.delay

/** The one view model of the recording, shared by the home screen and the recording screen. */
@Composable
fun recordViewModel(): RecordViewModel {
  val app = LocalContext.current.applicationContext as LopaApp
  return viewModel {
    RecordViewModel(app.store, app.session) { activity, resumeId ->
      RecordingService.start(app, activity, resumeId)
    }
  }
}

private const val ENDING_MS = 1_500L

private enum class Scene {
  LOADING,
  PERMISSION,
  READY,
  COUNTDOWN,
  RUNNING,
}

/** Everything from choosing what to record to the end of the recording. */
@Composable
fun RecordRoute(onClose: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val viewModel = recordViewModel()
  val ui by viewModel.ui.collectAsStateWithLifecycle()
  val readiness = rememberReadiness(app.location, app.steps)
  val fix = rememberFixer()
  val activity by app.settings.activity.collectAsStateWithLifecycle()
  var counting by remember { mutableStateOf(false) }
  val running = ui.run.status != RunStatus.IDLE
  // The save screen slides over this one, which must not go back to the start meanwhile.
  var ending by remember { mutableStateOf(false) }
  LaunchedEffect(running) {
    if (running) {
      counting = false
      ending = true
    } else if (ending) {
      delay(ENDING_MS)
      ending = false
    }
  }

  val scene =
    when {
      running -> Scene.RUNNING
      !ui.loaded || ending -> Scene.LOADING
      counting -> Scene.COUNTDOWN
      Missing.FINE_LOCATION in readiness.missing -> Scene.PERMISSION
      else -> Scene.READY
    }
  AnimatedContent(
    scene,
    transitionSpec = { fadeIn(tween(220, 40)) togetherWith fadeOut(tween(120)) },
  ) { shown ->
    when (shown) {
      Scene.LOADING -> {}
      Scene.PERMISSION ->
        PermissionScreen(
          onlyApproximate = readiness.onlyApproximate,
          onAllow = { fix(Missing.FINE_LOCATION) },
          onLater = onClose,
        )
      Scene.READY -> {
        val autoPause by app.settings.autoPause.on.collectAsStateWithLifecycle()
        val voice by app.settings.voice.on.collectAsStateWithLifecycle()
        ReadyScreen(
          activity = activity,
          missing = readiness.missing,
          position = rememberGpsPoint(app.location, enabled = canStart(readiness.missing)),
          start = remember { app.location.lastKnown() },
          voice = voice,
          autoPause = autoPause,
          onPick = app.settings::pick,
          onVoice = app.settings.voice::set,
          onAutoPause = app.settings.autoPause::set,
          onFix = fix,
          onStart = { counting = true },
          onClose = onClose,
        )
      }
      Scene.COUNTDOWN ->
        CountdownScreen(
          activity = activity,
          onCancel = { counting = false },
          onDone = { viewModel.start(activity) },
        )
      Scene.RUNNING -> Running(app, ui.run)
    }
  }
}

@Composable
private fun Running(app: LopaApp, run: RunState) {
  val route by app.session.route.collectAsStateWithLifecycle()
  val position by app.session.position.collectAsStateWithLifecycle()
  val voice by app.settings.voice.on.collectAsStateWithLifecycle()
  val keepScreenOn by app.settings.keepScreenOn.on.collectAsStateWithLifecycle()
  KeepScreenOn(keepScreenOn)
  // Leaving the screen must not end the recording, so Back only puts the app away.
  val window = LocalActivity.current
  BackHandler { window?.moveTaskToBack(true) }
  RunningScreen(
    run = run,
    route = route,
    position = position,
    voice = voice,
    onVoice = app.settings.voice::set,
    onPause = { RecordingService.pause(app) },
    onResume = { RecordingService.resume(app) },
    onFinish = { RecordingService.finish(app) },
  )
}

@Composable
private fun KeepScreenOn(on: Boolean) {
  val view = LocalView.current
  DisposableEffect(view, on) {
    view.keepScreenOn = on
    onDispose { view.keepScreenOn = false }
  }
}
