package com.lopa.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatPace
import com.lopa.app.format.paceSecPerKm
import com.lopa.app.imports.ArchiveProblem
import com.lopa.app.imports.ArchiveProgress
import com.lopa.app.imports.Arrival
import com.lopa.app.imports.PickedFiles
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.kilo.MovingKilo
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.recording.previewRun
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun ImportRoute(onBack: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val imports = app.imports
  val files by imports.files.collectAsStateWithLifecycle()
  val archive by imports.archive.collectAsStateWithLifecycle()
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  DisposableEffect(Unit) { onDispose { imports.forgetFiles() } }
  // Goes on when this screen closes.
  val pickFiles =
    rememberLauncherForActivityResult(OpenMultipleDocuments()) { places ->
      if (places.isNotEmpty()) app.scope.launch { imports.addFiles(places.map(Uri::toString)) }
    }
  val pickArchive =
    rememberLauncherForActivityResult(OpenDocument()) { it?.let { imports.beginArchive("$it") } }
  ImportScreen(
    recordings?.run { firstOrNull { it.activity == ActivityType.RUN } ?: firstOrNull() },
    files,
    archive,
    // Phones know no type for GPX and FIT, so any other choice would hide some files.
    onPickFiles = { pickFiles.launch(arrayOf("*/*")) },
    onPickArchive = { pickArchive.launch(arrayOf("*/*")) },
    onStop = imports::stopArchive,
    onContinue = imports::continueArchive,
    onBack = onBack,
  )
}

@Composable
private fun ImportScreen(
  last: RecordingEntity?,
  files: PickedFiles? = null,
  archive: ArchiveProgress? = null,
  onPickFiles: () -> Unit = {},
  onPickArchive: () -> Unit = {},
  onStop: () -> Unit = {},
  onContinue: () -> Unit = {},
  onBack: () -> Unit = {},
) {
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding()) {
    ScreenTitle(
      R.drawable.ic_back,
      stringResource(R.string.back),
      stringResource(R.string.watch_and_import),
      onBack,
    )
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
      Watch(last)
      Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
        Arrangement.spacedBy(12.dp),
      ) {
        FromWatch(files, onPickFiles)
        FromStrava(archive, onPickArchive, onStop, onContinue)
      }
    }
  }
}

@Composable
private fun FromWatch(files: PickedFiles?, onPick: () -> Unit) {
  Card(stringResource(R.string.watch), stringResource(R.string.watch_intro)) {
    BigButton(
      stringResource(if (files?.isBusy == true) R.string.reading_files else R.string.pick_gpx),
      onPick,
      enabled = files?.isBusy != true,
      icon = R.drawable.ic_download,
    )
    if (files?.isBusy == false) Result(filesResult(files))
    Quiet(stringResource(R.string.watch_how))
  }
}

@Composable
private fun FromStrava(
  archive: ArchiveProgress?,
  onPick: () -> Unit,
  onStop: () -> Unit,
  onContinue: () -> Unit,
) {
  Card(stringResource(R.string.strava_archive), archiveTitle(archive)) {
    val of = archive?.of
    if (archive != null && of != null) {
      val moving = !archive.isDone && !archive.stopped && archive.problem == null
      Lane(archive.done, of, moving)
      if (archive.isDone) archiveDetail(archive)?.let { Quiet(it) }
    }
    when {
      archive == null || archive.isDone || archive.problem != null -> {
        BigButton(
          stringResource(if (archive?.isDone == true) R.string.pick_other_archive else R.string.pick_archive),
          onPick,
          color = Palette.raised,
          icon = R.drawable.ic_download,
        )
        if (archive?.isDone != true) Quiet(stringResource(R.string.strava_how))
      }
      archive.stopped -> BigButton(stringResource(R.string.go_on), onContinue)
      else ->
        TextLink(stringResource(R.string.stop_import), onStop, Modifier.align(Alignment.CenterHorizontally))
    }
  }
}

@Composable
private fun Card(
  title: String,
  text: String,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 16.dp, vertical = 20.dp),
    Arrangement.spacedBy(16.dp),
  ) {
    Column(Modifier.padding(horizontal = 4.dp)) {
      Text(title, color = Palette.text, style = MaterialTheme.typography.titleLarge)
      Text(
        text,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyLarge,
      )
    }
    content()
  }
}

@Composable
private fun Quiet(text: String) {
  Text(
    text,
    Modifier.padding(horizontal = 4.dp),
    color = Palette.textSecond,
    style = MaterialTheme.typography.bodyMedium,
  )
}

@Composable
private fun Result(text: String) {
  Text(
    text,
    Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    color = Palette.accentText,
    style = MaterialTheme.typography.titleMedium,
  )
}

/** Kilo runs along with the runs that are in. */
@Composable
private fun Lane(done: Int, of: Int, moving: Boolean) {
  val share by animateFloatAsState(if (of == 0) 1f else done.toFloat() / of)
  BoxWithConstraints(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(KILO + LANE / 2).semantics {
      progressBarRangeInfo = ProgressBarRangeInfo(done.toFloat(), 0f..of.toFloat().coerceAtLeast(1f))
    }
  ) {
    Spacer(
      Modifier.align(Alignment.BottomStart)
        .fillMaxWidth()
        .height(LANE)
        .clip(RoundedCornerShape(10.dp))
        .background(Palette.raised)
        .drawBehind {
          drawRect(Palette.run, size = size.copy(width = size.width * share))
          drawRect(Palette.ground, Offset(0f, size.height / 2 - 1.dp.toPx()), Size(size.width, 2.dp.toPx()))
        }
    )
    val end = maxWidth - KILO
    MovingKilo(
      ActivityType.RUN,
      Modifier.offset { IntOffset((maxWidth * share - KILO / 2).coerceIn(0.dp, end).roundToPx(), 0) }
        .size(KILO),
      moving,
    )
  }
}

private val KILO = 92.dp
private val LANE = 24.dp

@Composable
private fun filesResult(files: PickedFiles): String {
  val parts =
    listOf(
        Arrival.ADDED to R.string.files_added,
        Arrival.KNOWN to R.string.files_known,
        Arrival.OTHER_SPORT to R.string.files_other_sport,
        Arrival.EMPTY to R.string.files_empty,
        Arrival.BROKEN to R.string.files_broken,
      )
      .mapNotNull { (arrival, text) -> files.arrived[arrival]?.let { stringResource(text, it) } }
  return parts.joinToString(", ")
}

@Composable
private fun archiveTitle(archive: ArchiveProgress?): String {
  val of = archive?.of
  return when {
    archive == null -> stringResource(R.string.strava_archive_intro)
    archive.problem != null -> stringResource(archive.problem.text)
    of == null -> stringResource(R.string.reading_archive)
    archive.isDone && archive.added == 0 -> stringResource(R.string.archive_nothing_new)
    archive.isDone -> stringResource(R.string.archive_done, archive.added)
    archive.stopped -> stringResource(R.string.archive_stopped, archive.done, of)
    else -> stringResource(R.string.archive_progress, archive.done, of)
  }
}

/** What did not come in, and why. */
@Composable
private fun archiveDetail(archive: ArchiveProgress): String? =
  listOf(
      archive.known to R.string.files_known,
      archive.otherSports to R.string.files_other_sport,
      archive.withoutFile to R.string.files_without_track,
      archive.broken to R.string.files_broken,
    )
    .mapNotNull { (count, text) -> if (count > 0) stringResource(text, count) else null }
    .joinToString(", ")
    .takeIf { it.isNotEmpty() }

@get:StringRes
private val ArchiveProblem.text
  get() =
    when (this) {
      ArchiveProblem.GONE -> R.string.archive_gone
      ArchiveProblem.NOT_AN_ARCHIVE -> R.string.not_an_archive
      ArchiveProblem.NO_RUNS -> R.string.archive_without_runs
    }

/** A watch on a running track, which shows the last run. */
@Composable
private fun Watch(last: RecordingEntity?) {
  Box(
    Modifier.fillMaxWidth().height(364.dp).drawBehind { track() }.clearAndSetSemantics {},
    Alignment.TopCenter,
  ) {
    Box(Modifier.padding(top = 20.dp).size(200.dp, 344.dp).drawBehind { watch() }) {
      if (last == null) {
        Kilo(KiloPose.RUNNING, Modifier.align(Alignment.TopCenter).padding(top = 72.dp).size(104.dp))
      } else {
        Column(
          Modifier.align(Alignment.TopCenter).padding(top = 92.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            formatPace(paceSecPerKm(last.distanceM, last.movingMs)),
            color = DarkColors.text,
            style = Numbers.large,
          )
          Text(
            "${formatDistanceKm(last.distanceM)} km",
            color = DarkColors.accentText,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

/** The bend of a track, which sinks away behind the cards. */
private fun DrawScope.track() {
  val middle = Offset(size.width / 2, 399.dp.toPx())
  val scale = size.width / 412.dp.toPx()
  val wide = Stroke(38.dp.toPx() * scale)
  clipPath(Path().apply { addRect(Rect(Offset.Zero, size)) }) {
    for (i in 0..4) {
      drawCircle(lerp(Palette.ground, Palette.lane, .3f - i * .05f), (372 - 44 * i).dp.toPx() * scale, middle, style = wide)
    }
  }
}

private fun DrawScope.watch() =
  scale(density, Offset.Zero) {
    val strap = Size(124f, 104f)
    drawRoundRect(Palette.raised, Offset(38f, 0f), strap, CornerRadius(20f))
    drawRoundRect(Palette.raised, Offset(38f, 240f), strap, CornerRadius(20f))
    drawRoundRect(Palette.textFaint, Offset(186f, 150f), Size(12f, 44f), CornerRadius(6f))
    val face = RoundRect(Rect(Offset(10f, 64f), Size(180f, 216f)), CornerRadius(52f))
    val inside = Path().apply { addRoundRect(face) }
    drawPath(inside, Palette.deep)
    clipPath(inside) {
      val lanes = listOf(DarkColors.amber to 96f, Palette.run to 74f, DarkColors.red to 52f)
      lanes.forEach { (color, radius) ->
        drawCircle(color, radius, Offset(100f, 324f), style = Stroke(18f))
      }
    }
    drawPath(inside, Palette.lane, style = Stroke(7f))
  }

@Preview(name = "jalan", widthDp = 412, heightDp = 915)
@Composable
private fun ImportPreview() = LopaTheme {
  ImportScreen(previewRun.copy(distanceM = 3_460.0, movingMs = 1_079_000), archive = ArchiveProgress("", 214, 128, 128))
}

@Preview(name = "kosong", widthDp = 375, heightDp = 1000)
@Composable
private fun NothingYetPreview() = LopaTheme { ImportScreen(null) }

@Preview(name = "selesai", widthDp = 412, heightDp = 1000)
@Composable
private fun ImportDonePreview() = LopaTheme {
  ImportScreen(
    previewRun,
    PickedFiles(false, mapOf(Arrival.ADDED to 3, Arrival.KNOWN to 1, Arrival.BROKEN to 1)),
    ArchiveProgress("", 214, 214, 200, known = 12, otherSports = 31, withoutFile = 4, broken = 2),
  )
}

@Preview(name = "gagal", widthDp = 412, heightDp = 1000)
@Composable
private fun ImportFailedPreview() = LopaTheme {
  ImportScreen(previewRun, PickedFiles(true), ArchiveProgress("", 214, 60, 60, problem = ArchiveProblem.GONE))
}

@Preview(name = "berhenti", widthDp = 412, heightDp = 1000)
@Composable
private fun ImportStoppedPreview() = LopaTheme {
  ImportScreen(previewRun, archive = ArchiveProgress("", 214, 3, 3, stopped = true))
}
