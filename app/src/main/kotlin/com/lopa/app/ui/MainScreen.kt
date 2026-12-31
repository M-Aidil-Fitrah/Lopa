package com.lopa.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.data.ActivityType
import com.lopa.app.data.RaceDistance
import com.lopa.app.ui.history.HistoryRoute
import com.lopa.app.ui.home.HomeRoute
import com.lopa.app.ui.home.UnfinishedSheet
import com.lopa.app.ui.parts.NavBar
import com.lopa.app.ui.parts.Tab
import com.lopa.app.ui.parts.TopShade
import com.lopa.app.ui.parts.behindGlass
import com.lopa.app.ui.parts.rememberGlassSource
import com.lopa.app.ui.progress.ProgressRoute
import com.lopa.app.ui.record.recordViewModel
import com.lopa.app.ui.route.MapRoute
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.tour.LocalTourPlaces
import com.lopa.app.ui.tour.Tour
import com.lopa.app.ui.tour.TourPlaces

@Composable
fun MainRoute(
  onRecord: () -> Unit,
  onOpen: (String) -> Unit,
  onOpenSettings: () -> Unit,
  onGoal: (RaceDistance?) -> Unit,
  onWeekGoal: () -> Unit,
  onDayGoal: () -> Unit,
  onTraining: () -> Unit,
  onRoutes: () -> Unit,
  onBadges: () -> Unit,
  onRecap: () -> Unit,
  onDraw: () -> Unit,
  onMeasure: () -> Unit,
) {
  val settings = (LocalContext.current.applicationContext as LopaApp).settings
  val activity by settings.activity.collectAsStateWithLifecycle()
  val viewModel = recordViewModel()
  val ui by viewModel.ui.collectAsStateWithLifecycle()
  val tourSeen by settings.tourSeen.on.collectAsStateWithLifecycle()
  val places = remember { TourPlaces() }
  CompositionLocalProvider(LocalTourPlaces provides places.takeIf { !tourSeen }) {
    MainScreen(activity, onRecord) { tab ->
      when (tab) {
        Tab.HOME ->
          HomeRoute(
            activity,
            settings::pick,
            onOpen,
            onOpenSettings,
            onGoal,
            onWeekGoal,
            onDayGoal,
            onTraining,
          )
        Tab.HISTORY -> HistoryRoute(onOpen)
        Tab.PROGRESS -> ProgressRoute(onOpen, onGoal, onTraining, onRoutes, onBadges, onRecap)
        Tab.MAP -> MapRoute(onDraw, onMeasure)
      }
    }
  }
  if (!tourSeen && ui.loaded && ui.unfinished == null) {
    Tour(places) { settings.tourSeen.set(true) }
  }
  ui.unfinished?.let {
    UnfinishedSheet(
      it,
      onContinue = viewModel::continueUnfinished,
      onKeep = viewModel::keepUnfinished,
      onDiscard = viewModel::discardUnfinished,
    )
  }
}

/** The tabs with the glass bar over them. The bar stays where it is while the content scrolls. */
@Composable
fun MainScreen(
  activity: ActivityType,
  onRecord: () -> Unit,
  first: Tab = Tab.HOME,
  content: @Composable (Tab) -> Unit,
) {
  var tab by rememberSaveable { mutableStateOf(first) }
  val kept = rememberSaveableStateHolder()
  val glass = rememberGlassSource()
  BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }
  Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().behindGlass(glass).background(Palette.ground)) {
      AnimatedContent(
        tab,
        transitionSpec = { fadeIn(tween(200, 60)) togetherWith fadeOut(tween(90)) },
      ) { shown ->
        kept.SaveableStateProvider(shown.name) { content(shown) }
      }
      TopShade()
    }
    NavBar(tab, activity, glass, { tab = it }, onRecord, Modifier.align(Alignment.BottomCenter))
  }
}
