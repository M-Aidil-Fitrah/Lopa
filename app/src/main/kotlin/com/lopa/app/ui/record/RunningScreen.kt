package com.lopa.app.ui.record

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Split
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.record.Climb
import com.lopa.app.record.CurrentKilometre
import com.lopa.app.record.GpsPoint
import com.lopa.app.record.GpsSignal
import com.lopa.app.record.RunState
import com.lopa.app.record.RunStatus
import com.lopa.app.route.RoutePoint
import com.lopa.app.training.Chase
import com.lopa.app.training.Intervals
import com.lopa.app.training.StepGoal
import com.lopa.app.ui.kilo.MovingKilo
import com.lopa.app.ui.map.LiveMap
import com.lopa.app.ui.map.LiveMapState
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.parts.Figure
import com.lopa.app.ui.parts.GlassSource
import com.lopa.app.ui.parts.HugeFigure
import com.lopa.app.ui.parts.KilometreBar
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import com.lopa.app.ui.theme.steady
import kotlinx.coroutines.delay

private enum class Face {
  NUMBERS,
  INTERVAL,
  CHASE,
  MAP,
  KILOMETRE,
  PAUSED,
}

@Composable
internal fun RunningScreen(
  run: RunState,
  route: List<RoutePoint>,
  position: GpsPoint?,
  voice: Boolean,
  weightKg: Int? = null,
  planned: List<RoutePoint> = emptyList(),
  offRoute: Boolean = false,
  onVoice: (Boolean) -> Unit = {},
  onPause: () -> Unit = {},
  onResume: () -> Unit = {},
  onFinish: () -> Unit = {},
) {
  var onMap by rememberSaveable { mutableStateOf(false) }
  var locked by rememberSaveable { mutableStateOf(false) }
  val cheering = rememberCheering(run)
  val chase = (run.workout as? Chase)?.takeIf { it.finishMs(run.splits) == null }
  val face =
    when {
      run.status != RunStatus.RECORDING -> Face.PAUSED
      run.lap.part != null -> Face.INTERVAL
      cheering.on -> Face.KILOMETRE
      onMap -> Face.MAP
      chase != null -> Face.CHASE
      else -> Face.NUMBERS
    }
  if (locked) BackHandler {}

  val middle: @Composable (GlassSource?) -> Unit = { glass ->
    if (locked) LockedPill() else NumbersOrMap(onMap, glass) { onMap = it }
  }
  val bottom: @Composable (GlassSource?) -> Unit = { glass ->
    if (locked) SlideToUnlock({ locked = false })
    else Controls(voice, { locked = true }, onPause, onVoice, glass = glass)
  }
  AnimatedContent(
    face,
    transitionSpec = { fadeIn(tween(220, 40)) togetherWith fadeOut(tween(140)) },
  ) { shown ->
    when (shown) {
      Face.NUMBERS -> NumbersFace(run, weightKg, { middle(null) }, { bottom(null) })
      // While a face fades out, its workout may already be over.
      Face.INTERVAL ->
        (run.workout as? Intervals)?.let {
          IntervalFace(run, it, { if (locked) LockedPill() }, { bottom(null) })
        }
      Face.CHASE ->
        (run.workout as? Chase)?.let { ChaseFace(run, it, { middle(null) }, { bottom(null) }) }
      Face.MAP -> MapFace(run, route, position, planned, offRoute, locked, middle, bottom)
      Face.KILOMETRE -> KilometreScreen(run, cheering::end) { bottom(null) }
      Face.PAUSED -> PausedScreen(run, locked, { locked = false }, onResume, onFinish)
    }
  }
}

private class Cheering(private val finishedKm: () -> Int) {
  private var greeted by mutableIntStateOf(finishedKm())
  var on by mutableStateOf(false)
    private set

  /** Coming back to the app long after a kilometre is no moment to cheer for it. */
  suspend fun look(metersIntoNext: Double) {
    if (finishedKm() <= greeted) return
    greeted = finishedKm()
    if (metersIntoNext > STILL_FRESH_M) return
    on = true
    delay(CHEER_MS)
    on = false
  }

  fun end() {
    on = false
  }

  private companion object {
    const val STILL_FRESH_M = 60.0
    const val CHEER_MS = 6_000L
  }
}

/** Shows the finished kilometre for a few seconds. */
@Composable
private fun rememberCheering(run: RunState): Cheering {
  val current by rememberUpdatedState(run)
  val cheering = remember { Cheering { current.splits.size } }
  LaunchedEffect(run.splits.size) { cheering.look(run.kilometre.meters) }
  return cheering
}

/** What the numbers need besides the huge digits. */
internal val NUMBERS_REST = 322.dp

/** The one figure that matters now, as big as the phone allows. */
@Composable
private fun NumbersFace(
  run: RunState,
  weightKg: Int?,
  middle: @Composable () -> Unit,
  bottom: @Composable () -> Unit,
) {
  val running = run.activity == ActivityType.RUN
  val goal = (run.workout as? StepGoal)?.steps
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    TopRow(run, middle = middle)
    BoxWithConstraints(Modifier.weight(1f)) {
      val short = maxHeight < 440.dp
      val digits = (maxHeight - NUMBERS_REST).coerceIn(80.dp, Tall.digits)
      Column(Modifier.padding(horizontal = 20.dp)) {
        Heading(
          if (running) stringResource(R.string.pace_of_km, run.kilometre.km)
          else stringResource(R.string.steps),
          if (running) stringResource(R.string.minutes_per_km)
          else goal?.let { stringResource(R.string.target_is, formatCount(it)) },
        )
        HugeFigure(
          if (running) formatPace(run.kilometre.paceSecPerKm) else formatCount(run.steps),
          Modifier.padding(top = Tall.gap).height(digits),
        )
        if (goal == null) KilometreTrack(run) else StepTrack(run, goal)
        ThreeFigures(run, Modifier.padding(top = if (short) 8.dp else 20.dp))
        if (run.distanceFromSteps && !short) {
          WeakSignal(Modifier.padding(top = 16.dp))
        }
        if (!running) {
          WalkFacts(run, weightKg, Modifier.padding(top = 16.dp))
        } else if (run.splits.isNotEmpty()) {
          LazyColumn(
            Modifier.padding(top = 16.dp)
              .weight(1f, fill = false)
              .clip(RoundedCornerShape(28.dp))
              .background(Palette.surface)
              .padding(horizontal = 20.dp, vertical = 6.dp)
          ) {
            items(run.splits.asReversed(), key = { it.km }) { SplitRow(it, run.splits) }
          }
        }
      }
    }
    bottom()
  }
}

@Composable
internal fun Heading(
  title: String,
  detail: String?,
  modifier: Modifier = Modifier,
  color: Color = Palette.text,
  quiet: Color = Palette.textSecond,
) {
  Row(modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) {
    Text(
      title,
      Modifier.alignByBaseline(),
      color = color,
      style = MaterialTheme.typography.titleLarge,
    )
    if (detail != null) {
      Text(
        detail,
        Modifier.alignByBaseline(),
        color = quiet,
        textAlign = TextAlign.End,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

/** The current kilometre as a track, with Kilo running along it. */
@Composable
private fun KilometreTrack(run: RunState) {
  val meters = run.kilometre.meters.toInt().coerceIn(0, 1000)
  KiloTrack(
    run.activity,
    (run.kilometre.meters / 1000).toFloat(),
    stringResource(R.string.metres, meters),
    stringResource(R.string.metres_left, 1000 - meters),
  )
}

/** The way to a number of steps. */
@Composable
private fun StepTrack(run: RunState, goal: Int) {
  KiloTrack(
    run.activity,
    run.steps.toFloat() / goal,
    stringResource(R.string.percent, (run.steps * 100L / goal).toInt()),
    if (run.steps >= goal) stringResource(R.string.target_done)
    else stringResource(R.string.steps_left, formatCount(goal - run.steps)),
  )
}

@Composable
private fun KiloTrack(activity: ActivityType, share: Float, done: String, left: String) {
  val fill = share.coerceIn(0f, 1f)
  Column {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
      val room = maxWidth - KILO
      MovingKilo(
        activity,
        Modifier.offset(x = (maxWidth * fill - KILO * .6f).coerceIn(0.dp, room), y = 2.dp).size(KILO),
      )
    }
    KilometreBar(fill, activity.color)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) {
      Text(done, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      Text(left, color = Palette.textSecond, style = MaterialTheme.typography.bodyLarge)
    }
  }
}

private val KILO = 96.dp

@Composable
private fun MapFace(
  run: RunState,
  route: List<RoutePoint>,
  position: GpsPoint?,
  planned: List<RoutePoint>,
  offRoute: Boolean,
  locked: Boolean,
  middle: @Composable (GlassSource?) -> Unit,
  bottom: @Composable (GlassSource?) -> Unit,
) {
  val map = remember { LiveMapState() }
  val glass = rememberGlassSource()
  Box(Modifier.fillMaxSize()) {
    LiveMap(
      route,
      position,
      run.activity,
      map,
      Modifier.fillMaxSize().behindGlass(glass),
      top = 232.dp,
      bottom = 196.dp,
      planned = planned,
    )
    Column(Modifier.fillMaxSize()) {
      TopRow(run) { middle(glass) }
      MapFigures(run, glass)
      Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, start = 20.dp, end = 20.dp).weight(1f)
      ) {
        if (offRoute) OffRoute(glass)
        Spacer(Modifier.weight(1f))
        if (!locked) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RoundButton(
              R.drawable.ic_gps,
              stringResource(R.string.back_to_me),
              map::follow,
              size = 52.dp,
              glass = glass,
            )
            RoundButton(
              R.drawable.ic_map,
              stringResource(R.string.whole_way),
              map::showWhole,
              size = 52.dp,
              glass = glass,
            )
          }
        }
      }
      Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
        if (run.distanceFromSteps) WeakSignal(glass = glass)
        MapCredit()
        KilometreBar(
          (run.kilometre.meters / 1000).toFloat(),
          run.activity.color,
          height = 16.dp,
          lanes = 1,
        )
      }
      bottom(glass)
    }
    if (locked) Shield(Modifier.padding(bottom = 140.dp))
  }
}

@Composable
private fun OffRoute(glass: GlassSource) {
  Row(
    Modifier.height(52.dp)
      .glass(glass, 26.dp)
      .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
      .padding(horizontal = 16.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(R.drawable.ic_map, 20.dp, Palette.accent)
    Text(
      stringResource(R.string.off_route),
      color = Palette.text,
      style = MaterialTheme.typography.titleMedium,
    )
  }
}

/** Takes every touch, so a locked map does not move. */
@Composable
private fun Shield(modifier: Modifier) {
  Box(
    modifier.fillMaxSize().pointerInput(Unit) {
      awaitPointerEventScope {
        while (true) awaitPointerEvent().changes.forEach { it.consume() }
      }
    }
  )
}

@Composable
private fun MapFigures(run: RunState, glass: GlassSource) {
  val running = run.activity == ActivityType.RUN
  Row(
    Modifier.padding(horizontal = 20.dp)
      .fillMaxWidth()
      .glass(glass, 32.dp)
      .padding(horizontal = 20.dp, vertical = 10.dp),
    Arrangement.SpaceBetween,
    Alignment.Bottom,
  ) {
    Figure(
      if (running) stringResource(R.string.pace_of_km, run.kilometre.km)
      else stringResource(R.string.steps),
      if (running) formatPace(run.kilometre.paceSecPerKm) else formatCount(run.steps),
      style = Numbers.large,
    )
    Column(horizontalAlignment = Alignment.End) {
      Row {
        Text(
          formatDistanceKm(run.distanceM),
          Modifier.alignByBaseline(),
          color = Palette.text,
          style = Numbers.medium,
        )
        Text(
          stringResource(R.string.km),
          Modifier.alignByBaseline().padding(start = 3.dp),
          color = Palette.textSecond,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
      Text(formatDuration(run.movingMs), color = Palette.text, style = Numbers.medium.steady())
    }
  }
}

@Preview(name = "angka", widthDp = 412, heightDp = 915)
@Composable
private fun NumbersPreview() = LopaTheme { RunningScreen(previewRun, emptyList(), previewPoint, true) }

@Preview(name = "angka jalan", widthDp = 412, heightDp = 915)
@Composable
private fun WalkPreview() = LopaTheme { 
  RunningScreen(previewWalk.copy(workout = StepGoal(4_000)), emptyList(), previewPoint, false, 62)
 }

@Preview(name = "angka pendek", widthDp = 360, heightDp = 640)
@Composable
private fun SmallPhonePreview() = LopaTheme {
  RunningScreen(
    previewRun.copy(
      signal = GpsSignal.LOST,
      distanceFromSteps = true,
      kilometre = CurrentKilometre(14, 460.0, 1_312),
    ),
    emptyList(),
    previewPoint,
    true,
  )
}

@Preview(name = "dijeda", widthDp = 412, heightDp = 915)
@Composable
private fun PausedPreview() = LopaTheme {
  RunningScreen(
    previewRun.copy(status = RunStatus.AUTO_PAUSED, stoppedMs = 34_000),
    emptyList(),
    previewPoint,
    true,
  )
}

@Preview(name = "peta", widthDp = 412, heightDp = 915)
@Composable
private fun MapPreview() = LopaTheme {
  MapFace(
    previewRun.copy(distanceFromSteps = true, signal = GpsSignal.LOST),
    emptyList(),
    previewPoint,
    emptyList(),
    true,
    false,
    { NumbersOrMap(true, it) {} },
    { Controls(true, {}, {}, {}, glass = it) },
  )
}

@Preview(name = "terkunci", widthDp = 412, heightDp = 915)
@Composable
private fun LockedPreview() = LopaTheme {
  NumbersFace(previewRun, null, { LockedPill() }, { SlideToUnlock({}) })
}

@Preview(name = "km selesai", widthDp = 412, heightDp = 915)
@Composable
private fun KilometrePreview() = LopaTheme {
  KilometreScreen(
    previewRun.copy(
      splits = previewRun.splits + Split(4, 318_000),
      distanceM = 4_003.0,
      movingMs = 1_311_000,
    ),
    {},
    { Controls(true, {}, {}, {}) },
  )
}

internal val previewRun =
  RunState(
    status = RunStatus.RECORDING,
    distanceM = 3460.0,
    movingMs = 1_136_000,
    avgPaceSecPerKm = 328,
    accuracyM = 4f,
    signal = GpsSignal.GOOD,
    steps = 3_120,
    splits = listOf(Split(1, 340_000), Split(2, 332_000), Split(3, 321_000)),
    kilometre = CurrentKilometre(km = 4, meters = 460.0, paceSecPerKm = 312),
  )

private val previewWalk =
  previewRun.copy(
    activity = ActivityType.WALK,
    distanceM = 1_550.0,
    movingMs = 1_104_000,
    steps = 2_140,
    splits = listOf(Split(1, 708_000, 1_384)),
    climb = Climb(12, 2),
    kilometre = CurrentKilometre(km = 2, meters = 550.0, paceSecPerKm = 720),
  )
