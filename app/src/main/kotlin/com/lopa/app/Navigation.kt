package com.lopa.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.lopa.app.data.ActivityType
import com.lopa.app.record.RunStatus
import com.lopa.app.training.SessionKind
import com.lopa.app.ui.MainRoute
import com.lopa.app.ui.progress.BadgesRoute
import com.lopa.app.ui.progress.GoalRoute
import com.lopa.app.ui.progress.RecapRoute
import com.lopa.app.ui.purpose.PurposeRoute
import com.lopa.app.ui.record.RecordRoute
import com.lopa.app.ui.recording.DetailRoute
import com.lopa.app.ui.recording.EditRoute
import com.lopa.app.ui.recording.SaveRoute
import com.lopa.app.ui.route.DrawRouteRoute
import com.lopa.app.ui.route.MeasureRoute
import com.lopa.app.ui.route.RegularRouteRoute
import com.lopa.app.ui.route.RoutesRoute
import com.lopa.app.ui.settings.BackupRoute
import com.lopa.app.ui.settings.ImportRoute
import com.lopa.app.ui.settings.SettingsRoute
import com.lopa.app.ui.settings.SyncRoute
import com.lopa.app.ui.settings.WidgetsRoute
import com.lopa.app.ui.share.ShareRoute
import com.lopa.app.ui.shoes.ShoeRoute
import com.lopa.app.ui.training.DayGoalRoute
import com.lopa.app.ui.training.PlanRoute

@Composable
fun MainNavigation() {
  val app = LocalContext.current.applicationContext as LopaApp
  val run by app.session.state.collectAsStateWithLifecycle()
  val running = run.status != RunStatus.IDLE
  val first = remember {
    when {
      running -> arrayOf(Main, Record())
      app.settings.isNew() -> arrayOf<NavKey>(ChoosePurpose)
      else -> arrayOf<NavKey>(Main)
    }
  }
  val screens = rememberNavBackStack(*first)
  LaunchedEffect(running) { if (running) screens.showRecording() }

  val ask by app.ask.collectAsStateWithLifecycle()
  LaunchedEffect(ask) {
    val asked = ask ?: return@LaunchedEffect
    app.ask.value = null
    if (running) return@LaunchedEffect
    if (asked == Ask.RUN) app.settings.pick(ActivityType.RUN)
    if (asked == Ask.STEPS) app.settings.pick(ActivityType.WALK)
    screens.answer(asked)
  }

  val justFinished by app.session.justFinished.collectAsStateWithLifecycle()
  LaunchedEffect(justFinished) {
    justFinished?.let {
      app.session.saveScreenOpened()
      screens.showSaving(it)
    }
  }

  NavDisplay(
    backStack = screens,
    onBack = { if (screens.size > 1) screens.removeAt(screens.lastIndex) },
    entryProvider =
      entryProvider {
        entry<Main> { key ->
          MainRoute(
            onRecord = { screens.open(key, Record()) },
            onOpen = { id -> screens.open(key, RecordingDetail(id)) },
            onOpenSettings = { screens.open(key, Preferences) },
            onGoal = { screens.open(key, EditTimeGoal(it)) },
            onWeekGoal = { screens.open(key, EditWeekGoal) },
            onDayGoal = { screens.open(key, EditDayGoal) },
            onTraining = { screens.open(key, Training) },
            onRoutes = { screens.open(key, Routes) },
            onBadges = { screens.open(key, Badges) },
            onRecap = { screens.open(key, YearRecap) },
            onDraw = { screens.open(key, DrawRoute()) },
            onMeasure = { screens.open(key, MeasureDistance) },
          )
        }
        entry<ChoosePurpose> { key ->
          PurposeRoute(onDone = { if (screens.size > 1) screens.close(key) else screens.replace(key, Main) })
        }
        entry<EditTimeGoal> { key ->
          GoalRoute(key.distance, weekly = false, onClose = { screens.close(key) })
        }
        entry<EditWeekGoal> { key -> GoalRoute(null, weekly = true, onClose = { screens.close(key) }) }
        entry<EditDayGoal> { key -> DayGoalRoute(onClose = { screens.close(key) }) }
        entry<Record> { key -> RecordRoute(key.workout, onClose = { screens.close(key) }) }
        entry<DrawRoute> { key ->
          DrawRouteRoute(
            key.id,
            onRecord = { screens.open(key, Record()) },
            onSaved = { if (key.id == null) screens.replace(key, Routes) else screens.close(key) },
            onClose = { screens.close(key) },
          )
        }
        entry<MeasureDistance> { key ->
          MeasureRoute(
            onIntervals = {
              app.settings.pick(ActivityType.RUN)
              screens.open(key, Record(it))
            },
            onClose = { screens.close(key) },
          )
        }
        entry<Routes> { key ->
          RoutesRoute(
            onRegular = { screens.open(key, RegularRouteDetail(it)) },
            onOwn = { screens.open(key, DrawRoute(it)) },
            onDraw = { screens.open(key, DrawRoute()) },
            onBack = { screens.close(key) },
          )
        }
        entry<RegularRouteDetail> { key ->
          RegularRouteRoute(key.id, onBack = { screens.close(key) })
        }
        entry<Training> { key ->
          PlanRoute(
            onStart = {
              app.settings.pick(if (it.kind == SessionKind.WALK) ActivityType.WALK else ActivityType.RUN)
              screens.open(key, Record(it.workout))
            },
            onOpen = { screens.open(key, RecordingDetail(it)) },
            onGoal = { screens.open(key, EditTimeGoal(null)) },
            onBack = { screens.close(key) },
          )
        }
        entry<SaveRecording> { key ->
          SaveRoute(
            key.id,
            onSaved = { screens.replace(key, RecordingDetail(key.id)) },
            onGone = { screens.close(key) },
          )
        }
        entry<RecordingDetail> { key ->
          DetailRoute(
            key.id,
            onBack = { screens.close(key) },
            onEdit = { screens.open(key, EditRecording(key.id)) },
            onShare = { screens.open(key, ShareRecording(key.id)) },
            onShoe = { screens.open(key, ShoeDetail(it)) },
          )
        }
        entry<ShareRecording> { key -> ShareRoute(key.id, onClose = { screens.close(key) }) }
        entry<EditRecording> { key -> EditRoute(key.id, onBack = { screens.close(key) }) }
        entry<Preferences> { key ->
          SettingsRoute(
            onPurpose = { screens.open(key, ChoosePurpose) },
            onShoe = { screens.open(key, ShoeDetail(it)) },
            onImport = { screens.open(key, ImportRuns) },
            onBackup = { screens.open(key, BackupPreferences) },
            onWidgets = { screens.open(key, Widgets) },
            onTour = { screens.close(key) },
            onBack = { screens.close(key) },
          )
        }
        entry<ShoeDetail> { key -> ShoeRoute(key.id, onClose = { screens.close(key) }) }
        entry<Widgets> { key -> WidgetsRoute(onBack = { screens.close(key) }) }
        entry<Badges> { key -> BadgesRoute(onBack = { screens.close(key) }) }
        entry<YearRecap> { key -> RecapRoute(onClose = { screens.close(key) }) }
        entry<ImportRuns> { key -> ImportRoute(onBack = { screens.close(key) }) }
        entry<BackupPreferences> { key ->
          BackupRoute(
            onServer = { screens.open(key, SyncPreferences) },
            onBack = { screens.close(key) },
          )
        }
        entry<SyncPreferences> { key -> SyncRoute(onBack = { screens.close(key) }) }
      },
  )
}

// A screen can still be tapped while it slides away, so it may only act while it is on top.

internal fun MutableList<NavKey>.open(from: NavKey, to: NavKey) {
  if (last() == from) add(to)
}

internal fun MutableList<NavKey>.close(screen: NavKey) {
  if (last() == screen) removeAt(lastIndex)
}

internal fun MutableList<NavKey>.replace(screen: NavKey, with: NavKey) {
  if (last() == screen) this[lastIndex] = with
}

/** A recording that runs is the only thing that matters, whatever was open before. */
internal fun MutableList<NavKey>.showRecording() {
  if (last() is Record) return
  while (size > 1) removeAt(lastIndex)
  add(Record())
}

/** Goes where a widget leads, unless something is not finished here. */
internal fun MutableList<NavKey>.answer(ask: Ask) {
  if (first() != Main || any { it is SaveRecording }) return
  while (size > 1) removeAt(lastIndex)
  if (ask == Ask.RUN) add(Record())
}

internal fun MutableList<NavKey>.showSaving(id: String) {
  removeAll { it is Record }
  if (last() != SaveRecording(id)) add(SaveRecording(id))
}
