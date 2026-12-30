package com.lopa.app

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.lopa.app.ui.history.HistoryRoute
import com.lopa.app.ui.record.RecordRoute
import com.lopa.app.ui.recording.DetailRoute
import com.lopa.app.ui.recording.EditRoute
import com.lopa.app.ui.recording.SaveRoute
import com.lopa.app.ui.settings.SettingsRoute

@Composable
fun MainNavigation() {
  val screens = rememberNavBackStack(Record)

  NavDisplay(
    backStack = screens,
    onBack = { if (screens.size > 1) screens.removeAt(screens.lastIndex) },
    entryProvider =
      entryProvider {
        entry<Record> { key ->
          RecordRoute(
            onFinished = { id -> screens.open(key, SaveRecording(id)) },
            onOpenRecordings = { screens.open(key, Recordings) },
            onOpenSettings = { screens.open(key, Preferences) },
          )
        }
        entry<SaveRecording> { key ->
          SaveRoute(
            key.id,
            onSaved = { screens.replace(key, RecordingDetail(key.id)) },
            onGone = { screens.close(key) },
          )
        }
        entry<Recordings> { key ->
          HistoryRoute(
            onBack = { screens.close(key) },
            onOpen = { id -> screens.open(key, RecordingDetail(id)) },
          )
        }
        entry<RecordingDetail> { key ->
          DetailRoute(
            key.id,
            onBack = { screens.close(key) },
            onEdit = { screens.open(key, EditRecording(key.id)) },
          )
        }
        entry<EditRecording> { key -> EditRoute(key.id, onBack = { screens.close(key) }) }
        entry<Preferences> { key -> SettingsRoute(onBack = { screens.close(key) }) }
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
