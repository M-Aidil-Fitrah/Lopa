package com.lopa.app.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.Effort
import com.lopa.app.data.RaceDistance
import com.lopa.app.data.RecordingEntity
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatShortKm
import com.lopa.app.format.formatShortRecordDate
import com.lopa.app.format.formatWholeKm
import com.lopa.app.progress.BIG_MONTH_M
import com.lopa.app.progress.Badge
import com.lopa.app.progress.EARLY_RUNS
import com.lopa.app.progress.LONG_WALK_M
import com.lopa.app.progress.TimeGoal
import com.lopa.app.progress.badgesOf
import com.lopa.app.steps.Streak
import com.lopa.app.steps.streakNow
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Numbers
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun BadgesRoute(onBack: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(null)
  BadgesScreen(
    rememberBadges(recordings) ?: return,
    rememberStreakNow(recordings) ?: return,
    LocalDate.now(),
    onBack,
  )
}

/** Null while they are being read. */
@Composable
internal fun rememberBadges(recordings: List<RecordingEntity>?): List<Badge>? {
  val app = LocalContext.current.applicationContext as LopaApp
  val efforts by app.efforts.ofRuns.collectAsStateWithLifecycle(null)
  val goals by app.goals.times.collectAsStateWithLifecycle(null)
  return remember(recordings, efforts, goals) {
    badgesOf(
      recordings ?: return@remember null,
      efforts ?: return@remember null,
      goals ?: return@remember null,
      ZoneId.systemDefault(),
    )
  }
}

/** Null while it is being read. */
@Composable
private fun rememberStreakNow(recordings: List<RecordingEntity>?): Streak? {
  val app = LocalContext.current.applicationContext as LopaApp
  val days by app.dailySteps.days.days.collectAsStateWithLifecycle(null)
  val goal by app.dailySteps.days.goal.collectAsStateWithLifecycle(null)
  return remember(recordings, days, goal) {
    streakNow(
      LocalDate.now(),
      days ?: return@remember null,
      recordings ?: return@remember null,
      goal ?: return@remember null,
      ZoneId.systemDefault(),
    )
  }
}

@Composable
private fun BadgesScreen(badges: List<Badge>, streak: Streak, today: LocalDate, onBack: () -> Unit = {}) {
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    ScreenTitle(
      R.drawable.ic_back,
      stringResource(R.string.back),
      stringResource(R.string.badges),
      onBack,
    )
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
      GridCells.Fixed(2),
      contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottom + 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(span = { GridItemSpan(maxLineSpan) }) { StreakCard(streak) }
      items(badges) { BadgeCard(it, today) }
    }
  }
}

@Composable
private fun StreakCard(streak: Streak) {
  Box(
    Modifier.fillMaxWidth()
      .heightIn(min = 148.dp)
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.walk)
      .semantics(mergeDescendants = true) {}
  ) {
    Kilo(
      if (streak.days > 0) KiloPose.RUNNING else KiloPose.READY,
      Modifier.align(Alignment.CenterEnd).offset(x = (-4).dp).size(144.dp),
    )
    Column(Modifier.padding(start = 20.dp, top = 12.dp, bottom = 16.dp)) {
      Text(stringResource(R.string.days_count, streak.days), color = Palette.onBright, style = Numbers.large)
      Text(
        when {
          streak.best == 0 -> stringResource(R.string.streak_how)
          streak.days == streak.best -> stringResource(R.string.streak_is_best)
          else -> stringResource(R.string.streak_and_best, streak.best)
        },
        Modifier.padding(end = 140.dp),
        color = Palette.onBright,
        style = MaterialTheme.typography.bodyLarge,
      )
      Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp)) {
        repeat(7) {
          val color = if (it < streak.days) Palette.onBright else lerp(Palette.walk, Palette.onBright, .24f)
          Spacer(Modifier.size(16.dp).background(color, CircleShape))
        }
      }
    }
  }
}

@Composable
private fun BadgeCard(badge: Badge, today: LocalDate) {
  val earned = badge.earnedAtMs != null
  Column(
    Modifier.fillMaxWidth()
      .heightIn(min = 220.dp)
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(horizontal = 12.dp, vertical = 20.dp)
      .semantics(mergeDescendants = true) {},
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Medal(badge.figure, if (earned) badge.color else Palette.raised, earned)
    Text(
      badge.title(),
      Modifier.padding(top = 16.dp, bottom = 2.dp),
      color = if (earned) Palette.text else Palette.textSecond,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.titleMedium,
    )
    Text(
      badge.detail(today),
      color = Palette.textSecond,
      textAlign = TextAlign.Center,
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/** A round piece of a running track with the figure on it. */
@Composable
private fun Medal(figure: String, color: Color, earned: Boolean) {
  Box(
    Modifier.size(112.dp).clip(CircleShape).background(color).drawBehind {
      val lane = if (earned) lerp(color, Palette.onBright, .16f) else lerp(color, Palette.textFaint, .2f)
      val s = size.width / 112
      repeat(5) {
        drawCircle(lane, (98 - it * 20) * s, Offset(56 * s, 124 * s), style = Stroke(10 * s))
      }
    },
    Alignment.Center,
  ) {
    Text(figure, color = if (earned) Palette.onBright else Palette.textFaint, style = Numbers.medium)
  }
}

private val Badge.color: Color
  get() =
    when (this) {
      is Badge.First -> if (distance == RaceDistance.TEN_KM) Palette.red else Palette.run
      is Badge.Best -> Palette.amber
      is Badge.Early, is Badge.FirstWalk -> Palette.walk
      is Badge.BigMonth -> Palette.red
      is Badge.Under -> Palette.run
    }

private val Badge.figure: String
  get() =
    when (this) {
      is Badge.First -> "${(distance.meters / 1000).toInt()}"
      is Badge.Best -> "${movingMs / 60_000}"
      is Badge.Early -> "${maxOf(runs, 1)}".takeIf { earnedAtMs != null } ?: "$EARLY_RUNS"
      is Badge.FirstWalk -> "${(LONG_WALK_M / 1000).toInt()}"
      is Badge.BigMonth -> "${(BIG_MONTH_M / 1000).toInt()}"
      is Badge.Under -> "${goal.movingMs / 60_000}"
    }

@Composable
private fun Badge.title(): String =
  when (this) {
    is Badge.First -> stringResource(R.string.badge_first, nameOf(distance))
    is Badge.Best -> stringResource(R.string.badge_record, nameOf(distance))
    is Badge.Early -> stringResource(R.string.badge_early)
    is Badge.FirstWalk -> stringResource(R.string.badge_walk)
    is Badge.BigMonth -> stringResource(R.string.badge_month)
    is Badge.Under -> stringResource(R.string.badge_under, formatDuration(goal.movingMs))
  }

@Composable
private fun Badge.detail(today: LocalDate): String {
  val on =
    earnedAtMs?.let {
      formatShortRecordDate(it, today, ZoneId.systemDefault(), stringResource(R.string.today).lowercase())
    }
  return when (this) {
    is Badge.First -> on ?: farthest(farthestM)
    is Badge.Best -> "${formatDuration(movingMs)} $on"
    is Badge.Early ->
      if (on != null) stringResource(R.string.early_runs, runs)
      else stringResource(R.string.early_runs_left, runs, EARLY_RUNS)
    is Badge.FirstWalk -> on ?: farthest(farthestM)
    is Badge.BigMonth ->
      on ?: stringResource(R.string.km_of_month, formatWholeKm(bestM), formatWholeKm(BIG_MONTH_M))
    is Badge.Under ->
      when {
        on != null -> "${nameOf(goal.distance)}, $on"
        leftMs == null -> stringResource(R.string.never_run, nameOf(goal.distance))
        else -> stringResource(R.string.still_too_slow, nameOf(goal.distance), formatDuration(leftMs))
      }
  }
}

@Composable
private fun farthest(meters: Double) =
  if (meters == 0.0) stringResource(R.string.not_yet)
  else stringResource(R.string.farthest_yet, formatShortKm(meters))

@Preview(name = "lencana", widthDp = 412, heightDp = 1500)
@Composable
private fun BadgesPreview() = LopaTheme {
  val runs = previewRuns.map { it.copy(startedAtMs = it.startedAtMs - 30 * 60_000) }
  BadgesScreen(
    badgesOf(
      runs + runs.first().copy(id = "x", distanceM = 78_000.0, startedAtMs = runs.last().startedAtMs - 86_400_000),
      previewEfforts,
      listOf(TimeGoal(RaceDistance.FIVE_KM, 1_500_000)),
      ZoneId.systemDefault(),
    ),
    Streak(6, null, 11),
    previewToday,
  )
}

@Preview(name = "kosong", widthDp = 375, heightDp = 834)
@Composable
private fun NoBadgesPreview() = LopaTheme {
  BadgesScreen(
    badgesOf(emptyList(), emptyList<Effort>(), listOf(TimeGoal(RaceDistance.TEN_KM, 3_300_000)), ZoneId.systemDefault()),
    Streak(0, null, 0),
    previewToday,
  )
}
