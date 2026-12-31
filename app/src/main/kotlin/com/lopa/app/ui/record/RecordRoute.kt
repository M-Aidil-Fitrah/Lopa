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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lopa.app.LopaApp
import com.lopa.app.data.ActivityType
import com.lopa.app.data.LapKind.WARM_UP
import com.lopa.app.permission.Missing
import com.lopa.app.permission.canStart
import com.lopa.app.record.RecordingService
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import com.lopa.app.training.Chase
import com.lopa.app.training.Intervals
import com.lopa.app.training.SessionKind.INTERVALS
import com.lopa.app.training.Workout
import com.lopa.app.ui.kilo.set
import com.lopa.app.ui.route.PickRoute
import com.lopa.app.ui.training.ChaseSetup
import com.lopa.app.ui.training.IntervalSetup
import com.lopa.app.ui.training.StepGoalSetup
import com.lopa.app.ui.training.WarmUpRoute
import java.time.LocalDate
import kotlin.coroutines.resume
import kotlinx.coroutines.delay

/** The one view model of the recording, shared by the home screen and the recording screen. */
@Composable
fun recordViewModel(): RecordViewModel {
  val app = LocalContext.current.applicationContext as LopaApp
  return viewModel {
    RecordViewModel(app.store, app.session) { activity, resumeId, workout ->
      RecordingService.start(app, activity, resumeId, workout)
    }
  }
}

private const val ENDING_MS = 1_500L

private enum class Scene {
  LOADING,
  PERMISSION,
  READY,
  SET_UP,
  COUNTDOWN,
  RUNNING,
}

/** What can be opened before the start. */
internal enum class SetUpStep {
  INTERVALS,
  CHASE,
  STEP_GOAL,
  WARM_UP,
  ROUTE,
}

/** Everything from choosing what to record to the end. [planned] opens set up and ready to start. */
@Composable
fun RecordRoute(planned: Workout? = null, onClose: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val viewModel = recordViewModel()
  val ui by viewModel.ui.collectAsStateWithLifecycle()
  val readiness = rememberReadiness(app.location, app.steps)
  val fix = rememberFixer()
  val activity by app.settings.activity.collectAsStateWithLifecycle()
  val stepGoal by app.settings.stepGoal.value.collectAsStateWithLifecycle()
  var setUp by rememberSaveable {
    mutableStateOf(
      when (planned) {
        is Intervals -> SetUpStep.INTERVALS
        is Chase -> SetUpStep.CHASE
        else -> null
      }
    )
  }
  var workout by remember { mutableStateOf<Workout?>(null) }
  var counting by remember { mutableStateOf(false) }
  val running = ui.run.status != RunStatus.IDLE
  // The save screen slides over this one, which must not go back to the start meanwhile.
  var ending by remember { mutableStateOf(false) }
  LaunchedEffect(running) {
    if (running) {
      counting = false
      setUp = null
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
      setUp != null -> Scene.SET_UP
      else -> Scene.READY
    }
  fun begin(with: Workout?) {
    if (canStart(readiness.missing)) {
      workout = with
      counting = true
    } else {
      fix(Missing.GPS_OFF)
    }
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
        val guide by app.settings.guide.collectAsStateWithLifecycle()
        val regular by app.tracks.regular.collectAsStateWithLifecycle(emptyList())
        val own by app.routes.all.collectAsStateWithLifecycle(emptyList())
        ReadyScreen(
          activity = activity,
          missing = readiness.missing,
          position = rememberGpsPoint(app.location, enabled = canStart(readiness.missing)),
          start = remember { app.location.lastKnown() },
          voice = voice,
          autoPause = autoPause,
          intervals = app.settings.intervals.value.collectAsStateWithLifecycle().value,
          chasePace = app.settings.chase.value.collectAsStateWithLifecycle().value?.paceSecPerKm,
          stepGoal = stepGoal,
          guide = guide,
          hasRoutes = guide != null || regular.isNotEmpty() || own.isNotEmpty(),
          onSetUp = { setUp = it },
          onPick = app.settings::pick,
          onVoice = app.settings.voice::set,
          onAutoPause = app.settings.autoPause::set,
          onFix = fix,
          onStart = { begin(stepGoal.takeIf { activity == ActivityType.WALK }) },
          onClose = onClose,
        )
      }
      Scene.SET_UP ->
        SetUpScene(app, setUp, planned, onPlan = { begin(it) }, onBack = { setUp = null })
      Scene.COUNTDOWN ->
        CountdownScreen(
          activity = activity,
          onCancel = { counting = false },
          onDone = { viewModel.start(activity, workout) },
        )
      Scene.RUNNING -> Running(app, ui.run)
    }
  }
}

@Composable
private fun SetUpScene(
  app: LopaApp,
  step: SetUpStep?,
  planned: Workout?,
  onPlan: (Workout) -> Unit,
  onBack: () -> Unit,
) {
  // Stays while the scene fades out.
  val shown = remember { step } ?: return
  when (shown) {
    SetUpStep.INTERVALS ->
      IntervalSetup(
        planned as? Intervals ?: remember { app.settings.intervals.value.value },
        onStart = {
          app.settings.intervals.set(it)
          onPlan(it)
        },
        onBack = onBack,
      )
    SetUpStep.CHASE -> {
      val goals by app.goals.times.collectAsStateWithLifecycle(null)
      val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(null)
      val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
      ChaseSetup(
        planned as? Chase ?: remember { app.settings.chase.value.value },
        goals ?: return,
        efforts ?: return,
        recordings ?: return,
        remember { LocalDate.now() },
        onStart = {
          app.settings.chase.set(it)
          onPlan(it)
        },
        onBack = onBack,
      )
    }
    SetUpStep.STEP_GOAL ->
      StepGoalSetup(
        remember { app.settings.stepGoal.value.value },
        onSave = {
          app.settings.stepGoal.set(it)
          onBack()
        },
        onBack = onBack,
      )
    SetUpStep.ROUTE -> PickRoute(onDone = onBack)
    SetUpStep.WARM_UP -> {
      KeepScreenOn(true)
      WarmUpRoute(remember { app.settings.voice.on.value }, onDone = onBack)
    }
  }
}

@Composable
private fun Running(app: LopaApp, run: RunState) {
  val route by app.session.route.collectAsStateWithLifecycle()
  val position by app.session.position.collectAsStateWithLifecycle()
  val voice by app.settings.voice.on.collectAsStateWithLifecycle()
  val keepScreenOn by app.settings.keepScreenOn.on.collectAsStateWithLifecycle()
  val weightKg by app.settings.weightKg.collectAsStateWithLifecycle()
  val guide by app.settings.guide.collectAsStateWithLifecycle()
  val offRoute by app.session.offRoute.collectAsStateWithLifecycle()
  KeepScreenOn(keepScreenOn)
  // Leaving the screen must not end the recording, so Back only puts the app away.
  val window = LocalActivity.current
  BackHandler { window?.moveTaskToBack(true) }
  RunningScreen(
    run = run,
    route = route,
    position = position,
    voice = voice,
    weightKg = weightKg,
    planned = guide?.route.orEmpty(),
    offRoute = offRoute,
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
