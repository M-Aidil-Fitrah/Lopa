package com.lopa.app

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.lopa.app.ui.record.RecordRoute
import com.lopa.app.ui.runs.RunsRoute
import com.lopa.app.ui.settings.SettingsRoute

@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Record)
  val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

  NavDisplay(
    backStack = backStack,
    onBack = back,
    entryProvider =
      entryProvider {
        entry<Record> {
          RecordRoute(
            onOpenRecordings = { backStack.add(Recordings) },
            onOpenSettings = { backStack.add(Preferences) },
          )
        }
        entry<Recordings> { RunsRoute(onBack = back) }
        entry<Preferences> { SettingsRoute(onBack = back) }
      },
  )
}
