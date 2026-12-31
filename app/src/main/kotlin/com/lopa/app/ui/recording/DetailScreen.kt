package com.lopa.app.ui.recording

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.Effort
import com.lopa.app.data.Lap
import com.lopa.app.data.PointEntity
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.data.Split
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatFullDate
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.history.PaceBar
import com.lopa.app.history.SHORTEST_BAR
import com.lopa.app.history.paceBars
import com.lopa.app.photo.Photo
import com.lopa.app.progress.recordsOf
import com.lopa.app.record.rhythmOf
import com.lopa.app.route.Moment
import com.lopa.app.route.Padding
import com.lopa.app.route.Replay
import com.lopa.app.route.RoutePoint
import com.lopa.app.share.fileName
import com.lopa.app.share.shareable
import com.lopa.app.share.writeGpx
import com.lopa.app.steps.Streak
import com.lopa.app.steps.streakOn
import com.lopa.app.training.Chase
import com.lopa.app.training.StepGoal
import com.lopa.app.training.workoutOf
import com.lopa.app.ui.map.MapCredit
import com.lopa.app.ui.map.RoutePicture
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.Figure
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.RoundButton
import com.lopa.app.ui.parts.TopShade
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.glass
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.photo.PhotosOf
import com.lopa.app.ui.record.resultOf
import com.lopa.app.ui.shoes.ShoeCard
import com.lopa.app.ui.shoes.WornShoe
import com.lopa.app.ui.shoes.previewShoes
import com.lopa.app.ui.shoes.rememberShoes
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.theme.color
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DetailRoute(
  id: String,
  onBack: () -> Unit,
  onEdit: () -> Unit,
  onShare: () -> Unit,
  onShoe: (String) -> Unit,
) {
  val app = LocalContext.current.applicationContext as LopaApp
  val photos by remember(id) { app.photos.of(id) }.collectAsStateWithLifecycle(emptyList())
  WithRecording(id, onGone = onBack) { recording ->
    val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(emptyList())
    val splits by produceState<List<Split>?>(null, id) { value = app.store.splits(id) }
    val laps by produceState(emptyList<Lap>(), id) { value = app.store.laps(id) }
    val replay by produceState<Replay?>(null, recording.distanceM) { value = app.store.replay(recording) }
    val exportGpx = rememberGpxExport(recording, nameOf(recording))
    DetailScreen(
      recording,
      splits?.let { paceBars(it, recording.distanceM, recording.movingMs) }.orEmpty(),
      rememberRoute(id),
      efforts,
      laps,
      splits.orEmpty(),
      replay,
      photos,
      rememberShoes()?.find { it.shoe.id == recording.shoeId },
      rememberStreak(recording),
      onDeletePhoto = { app.scope.launch { app.photos.delete(it.id) } },
      onBack = onBack,
      onEdit = onEdit,
      onShare = onShare,
      onShoe = onShoe,
      onExport = exportGpx.takeIf { recording.pointCount > 0 },
    )
  }
}

@Composable
private fun DetailScreen(
  recording: RecordingEntity,
  bars: List<PaceBar>,
  route: List<RoutePoint>?,
  efforts: List<Effort> = emptyList(),
  laps: List<Lap> = emptyList(),
  splits: List<Split> = emptyList(),
  replay: Replay? = null,
  photos: List<Photo> = emptyList(),
  shoe: WornShoe? = null,
  streak: Streak? = null,
  onDeletePhoto: (Photo) -> Unit = {},
  onBack: () -> Unit = {},
  onEdit: () -> Unit = {},
  onShare: () -> Unit = {},
  onShoe: (String) -> Unit = {},
  onExport: (() -> Unit)? = null,
) {
  val again = rememberReplaying(replay)
  val name = nameOf(recording)
  val rhythm = remember(recording) { rhythmOf(recording.rhythm, recording.movingMs) }
  val glass = rememberGlassSource()
  val scroll = rememberScrollState()
  Box(Modifier.fillMaxSize()) {
    Column(
      Modifier.fillMaxSize()
        .behindGlass(glass)
        .background(Palette.ground)
        .verticalScroll(scroll)
        .navigationBarsPadding()
    ) {
      Way(recording, route, again)
      Column(
        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        Arrangement.spacedBy(20.dp),
      ) {
        Column {
          Text(name, color = Palette.text, style = MaterialTheme.typography.headlineMedium)
          Text(
            formatFullDate(recording.startedAtMs, LocalDate.now(), ZoneId.systemDefault()),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyLarge,
          )
        }
        val moment = again.moment
        Totals(
          if (moment == null) recording
          else recording.copy(distanceM = moment.distanceM, movingMs = moment.movingMs)
        )
        if (photos.isNotEmpty()) PhotosOf(photos, null, onDeletePhoto)
        recordsOf(efforts, recording.id).firstOrNull()?.let { RecordCard(it) }
        streak?.let { StreakCard(it, dateOf(recording)) }
        if (recording.activity == ActivityType.WALK) {
          rhythm?.let { RhythmCard(it, recording.steps, recording.movingMs) }
        }
        if (laps.isNotEmpty()) LapsCard(laps)
        if (bars.any { it.km != null }) PaceChart(bars, recording.activity)
        if (efforts.any { it.recordingId == recording.id }) BestParts(recording, efforts)
        More(recording, splits)
        shoe?.let { ShoeCard(it) { onShoe(it.shoe.id) } }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          onExport?.let {
            BigButton(stringResource(R.string.export_gpx), it, Modifier.weight(1f), Palette.raised, height = 56.dp)
          }
          BigButton(stringResource(R.string.share), onShare, Modifier.weight(1f), recording.activity.color, height = 56.dp)
        }
      }
    }
    // The map may lie under the clock, the words below it may not.
    TopShade { (scroll.value / 160.dp.toPx()).coerceIn(0f, 1f) }
    Row(
      Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
      Arrangement.spacedBy(12.dp),
    ) {
      RoundButton(R.drawable.ic_back, stringResource(R.string.back), onBack, glass = glass)
      Spacer(Modifier.weight(1f))
      RoundButton(R.drawable.ic_edit, stringResource(R.string.edit), onEdit, glass = glass)
      RoundButton(R.drawable.ic_share, stringResource(R.string.share), onShare, glass = glass)
    }
  }
}

private fun dateOf(recording: RecordingEntity): LocalDate =
  Instant.ofEpochMilli(recording.startedAtMs).atZone(ZoneId.systemDefault()).toLocalDate()

/** The streak a walk belongs to. Null for a run, and when it is no streak yet. */
@Composable
private fun rememberStreak(recording: RecordingEntity): Streak? {
  if (recording.activity == ActivityType.RUN) return null
  val app = LocalContext.current.applicationContext as LopaApp
  val days by app.dailySteps.days.days.collectAsStateWithLifecycle(null)
  val goal by app.dailySteps.days.goal.collectAsStateWithLifecycle(null)
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  return remember(recording, days, goal, recordings) {
    streakOn(
        dateOf(recording),
        days ?: return@remember null,
        recordings ?: return@remember null,
        goal ?: return@remember null,
        ZoneId.systemDefault(),
      )
      ?.takeIf { it.days > 1 }
  }
}

/** Asks where to keep the way as a file, and writes it there. */
@Composable
private fun rememberGpxExport(recording: RecordingEntity, name: String): () -> Unit {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val save =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(GPX)) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      app.scope.launch {
        val points = shareable(recording, app.store.points(recording.id))
        val done =
          withContext(Dispatchers.IO) {
            try {
              // "wt" empties a file that is written over.
              context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use {
                writeGpx(it, recording, name, points)
              } != null
            } catch (_: IOException) {
              false
            }
          }
        val said = if (done) R.string.gpx_saved else R.string.gpx_failed
        Toast.makeText(app, said, Toast.LENGTH_LONG).show()
      }
    }
  return { save.launch("${fileName(dateOf(recording), name)}.gpx") }
}

private const val GPX = "application/gpx+xml"

/** Runs the recording again in a few seconds. */
@Stable
private class Replaying(private val replay: Replay?, private val scope: CoroutineScope) {
  private val share = Animatable(0f)
  private var running by mutableStateOf<Job?>(null)

  val isPossible = replay != null
  val isOn: Boolean
    get() = running != null

  /** Null while nothing is replayed. */
  val moment: Moment?
    get() = if (isOn) replay?.at(share.value) else null

  fun toggle() {
    val before = running
    running =
      if (before != null) {
        before.cancel()
        null
      } else {
        scope.launch {
          share.snapTo(0f)
          share.animateTo(1f, tween(REPLAY_MS, easing = LinearEasing))
          delay(700)
          running = null
        }
      }
  }
}

private const val REPLAY_MS = 12_000

@Composable
private fun rememberReplaying(replay: Replay?): Replaying {
  val scope = rememberCoroutineScope()
  return remember(replay) { Replaying(replay, scope) }
}

@Composable
private fun ReplayButton(again: Replaying, modifier: Modifier) {
  Row(
    modifier
      .glass(null, 24.dp)
      .pressable(onClick = again::toggle, shape = CircleShape)
      .heightIn(min = 48.dp)
      .padding(horizontal = 16.dp),
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(if (again.isOn) R.drawable.ic_close else R.drawable.ic_play, 20.dp, Palette.accent)
    Text(
      stringResource(if (again.isOn) R.string.stop_replay else R.string.replay),
      color = Palette.text,
      style = MaterialTheme.typography.titleMedium,
    )
  }
}

/** The route on the map, fading into the page. Without a route there is only room for the buttons. */
@Composable
private fun Way(recording: RecordingEntity, route: List<RoutePoint>?, again: Replaying) {
  if (route != null && route.isEmpty()) {
    Spacer(Modifier.statusBarsPadding().height(72.dp))
    return
  }
  Box(Modifier.fillMaxWidth().height(468.dp)) {
    RoutePicture(
      route.orEmpty(),
      recording.activity,
      Modifier.fillMaxSize(),
      Padding(top = 112f, side = 48f, bottom = 100f),
      again::moment,
    )
    Spacer(
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            0f to Palette.ground.copy(alpha = .6f),
            .16f to Color.Transparent,
            .74f to Color.Transparent,
            1f to Palette.ground,
          )
        )
    )
    Row(
      Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
      Arrangement.spacedBy(12.dp),
      Alignment.CenterVertically,
    ) {
      MapCredit(Modifier.weight(1f))
      if (again.isPossible) ReplayButton(again, Modifier)
    }
  }
}

@Composable
private fun Totals(recording: RecordingEntity) {
  val run = recording.activity == ActivityType.RUN
  Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
    Figure(
      stringResource(R.string.distance),
      formatDistanceKm(recording.distanceM),
      unit = stringResource(R.string.km),
      style = Numbers.large,
    )
    // A run of an hour or more needs smaller figures to stay on one line.
    val long = recording.movingMs >= 3_600_000 || recording.distanceM >= 10_000
    val style = if (long) Numbers.small.copy(fontSize = 34.sp, lineHeight = 48.sp) else Numbers.medium
    Figure(stringResource(R.string.time), formatDuration(recording.movingMs), style = style)
    if (run) {
      Figure(
        stringResource(R.string.pace),
        formatPace(paceSecPerKm(recording.distanceM, recording.movingMs)),
        unit = stringResource(R.string.per_km),
        style = style,
      )
    } else {
      Figure(stringResource(R.string.steps), formatCount(recording.steps), style = style)
    }
  }
}

@Composable
private fun PaceChart(bars: List<PaceBar>, activity: ActivityType) {
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 16.dp),
    Arrangement.spacedBy(8.dp),
  ) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.SpaceBetween) {
      Text(
        stringResource(R.string.pace_by_km),
        Modifier.alignByBaseline(),
        color = Palette.text,
        style = MaterialTheme.typography.titleLarge,
      )
      Text(
        stringResource(R.string.longer_is_faster),
        Modifier.alignByBaseline(),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    bars.forEach { PaceRow(it, activity) }
  }
}

@Composable
private fun PaceRow(bar: PaceBar, activity: ActivityType) {
  Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
  ) {
    Text(
      bar.km?.toString() ?: formatDistanceKm(bar.meters),
      Modifier.widthIn(min = 28.dp),
      color = Palette.textSecond,
      style = MaterialTheme.typography.bodyMedium,
    )
    Box(Modifier.weight(1f)) {
      Box(
        Modifier.fillMaxWidth(bar.fill)
          .height(32.dp)
          .background(paceColor(bar, activity), RoundedCornerShape(10.dp))
      )
    }
    Text(
      formatPace(bar.paceSecPerKm),
      Modifier.widthIn(min = 56.dp),
      color = Palette.text,
      textAlign = TextAlign.End,
      style = Numbers.small,
    )
  }
}

/** Slow kilometres are dull, and the fastest one has the full colour. */
private fun paceColor(bar: PaceBar, activity: ActivityType): Color {
  val slowest = if (activity == ActivityType.RUN) Palette.slow else lerp(Palette.raised, Palette.walk, .5f)
  val share = ((bar.fill - SHORTEST_BAR) / (1 - SHORTEST_BAR)).coerceIn(0f, 1f)
  return if (bar.fill == 1f) activity.color else lerp(slowest, activity.color, share * .7f)
}

/** What was set up before the start, and how it ended. */
@Composable
private fun workoutResult(recording: RecordingEntity, splits: List<Split>): Pair<String, String>? =
  when (val workout = remember(recording.workout) { workoutOf(recording.workout) }) {
    is Chase ->
      stringResource(R.string.chase_kilo) to
        (workout.finishMs(splits)?.let { resultOf(workout, it) }
          ?: stringResource(
            R.string.not_finished,
            stringResource(R.string.kilometres, "${workout.distanceM / 1_000}"),
          ))
    is StepGoal ->
      stringResource(R.string.target) to
        stringResource(
          if (recording.steps >= workout.steps) R.string.goal_met else R.string.steps_value,
          formatCount(workout.steps),
        )
    else -> null
  }

/** Things to look up now and then. */
@Composable
private fun More(recording: RecordingEntity, splits: List<Split>) {
  val steps = stringResource(R.string.steps) to formatCount(recording.steps)
  val feel = recording.feel?.let { stringResource(R.string.feel) to stringResource(labelOf(it)) }
  val gps =
    stringResource(R.string.gps_points) to
      stringResource(
        R.string.points_and_gap,
        formatCount(recording.pointCount),
        recording.longestGapMs / 1000,
      )
  val rows = 
    listOfNotNull(
      steps.takeIf { recording.activity == ActivityType.RUN },
      workoutResult(recording, splits),
      feel,
      gps,
    )
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 20.dp, vertical = 8.dp)
  ) {
    rows.forEach { (label, value) ->
      Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
      ) {
        Text(
          label,
          Modifier.weight(1f),
          color = Palette.textSecond,
          style = MaterialTheme.typography.bodyLarge,
        )
        Text(value, color = Palette.text, style = MaterialTheme.typography.titleMedium)
      }
    }
  }
}

@Preview(name = "detail", widthDp = 412, heightDp = 2100)
@Composable
private fun DetailPreview() = LopaTheme {
  val splits =
    listOf(340, 332, 325, 318, 321, 312, 306, 298).mapIndexed { i, s -> Split(i + 1, s * 1_000L) }
  val efforts =
    listOf(
      Effort("0", RaceDistance.ONE_KM, 280_000, 1),
      Effort("0", RaceDistance.FIVE_KM, 1_581_000, 1),
      Effort("1", RaceDistance.ONE_KM, 286_000, 2),
      Effort("1", RaceDistance.FIVE_KM, 1_560_000, 2),
    )
  val run = previewRun.copy(endedAtMs = previewRun.startedAtMs + previewRun.movingMs + 87_000)
  DetailScreen(run, paceBars(splits, 8_460.0, 2_552_000 + 140_000), previewRoute, efforts, previewLaps, splits, previewReplay, shoe = previewShoes[1], onExport = {})
}

@Preview(name = "detail jalan", widthDp = 412, heightDp = 1500)
@Composable
private fun WalkDetailPreview() = LopaTheme {
  val walk =
    previewRun.copy(
      activity = ActivityType.WALK,
      distanceM = 14_460.0,
      movingMs = 9_330_000,
      steps = 18_240,
      feel = null,
    )
  val rhythm = List(155) { 104 + (14 * kotlin.math.sin(it / 50.0)).toInt() }.joinToString(",")
  DetailScreen(
    walk.copy(rhythm = rhythm),
    paceBars(emptyList(), walk.distanceM, walk.movingMs),
    previewRoute,
    shoe = previewShoes[0],
    streak = Streak(6, LocalDate.of(2026, 10, 12), 9),
    onExport = {},
  )
}

/** A lap around a park. */
internal val previewRoute =
  List(181) {
    val angle = Math.toRadians(it * 1.9)
    val wobble = 1 + .22 * kotlin.math.sin(angle * 3)
    RoutePoint(
      0,
      -6.2186 + .0062 * wobble * kotlin.math.cos(angle),
      106.8022 + .0046 * wobble * kotlin.math.sin(angle),
    )
  }

private val previewReplay =
  Replay(
    previewRoute.mapIndexed { i, it ->
      PointEntity(0, "0", 0, i * 14_000L, i * 14_000L, it.lat, it.lon, null, 4f, null)
    },
    8_460.0,
    2_552_000,
  )
