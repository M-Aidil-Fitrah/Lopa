package com.lopa.app

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.lopa.app.ui.record.RecordRoute
import com.lopa.app.ui.runs.RunsRoute

@Composable
fun MainNavigation() {
  val backStack = rememberNavBackStack(Record)
  val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

  NavDisplay(
    backStack = backStack,
    onBack = back,
    entryProvider =
      entryProvider {
        entry<Record> { RecordRoute(onOpenRecordings = { backStack.add(Recordings) }) }
        entry<Recordings> { RunsRoute(onBack = back) }
      },
  )
}
