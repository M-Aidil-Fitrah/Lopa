package com.lopa.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.widget.WidgetFacts
import com.lopa.app.widget.WidgetKind
import com.lopa.app.widget.describe
import com.lopa.app.widget.drawWidget
import com.lopa.app.widget.placeWidget
import com.lopa.app.widget.widgetFacts

/** How the run looks on the lock screen. */
internal enum class LockScreen(@param:StringRes val detail: Int) {
  /** With large figures that stay on top. */
  LIVE(R.string.lock_screen_live),
  PLAIN(R.string.lock_screen_plain),
  OFF(R.string.lock_screen_off),
}

@Composable
fun WidgetsRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val facts by produceState<WidgetFacts?>(null) { value = app.widgetFacts() }
  var refused by remember { mutableStateOf(false) }
  var lock by remember { mutableStateOf(context.lockScreen()) }
  LifecycleResumeEffect(Unit) {
    lock = context.lockScreen()
    onPauseOrDispose {}
  }
  facts?.let {
    WidgetsScreen(
      it,
      refused,
      lock,
      onPlace = { kind -> refused = !context.placeWidget(kind) },
      onLock = context::openLockScreenSettings,
      onBack = onBack,
    )
  }
}

private fun Context.lockScreen(): LockScreen {
  val manager = NotificationManagerCompat.from(this)
  return when {
    !manager.areNotificationsEnabled() -> LockScreen.OFF
    manager.canPostPromotedNotifications() -> LockScreen.LIVE
    else -> LockScreen.PLAIN
  }
}

private fun Context.openLockScreenSettings() {
  val pages = buildList {
    if (Build.VERSION.SDK_INT >= 36 && lockScreen() == LockScreen.PLAIN) {
      add(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
    }
    add(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
  }
  for (page in pages) {
    try {
      return startActivity(Intent(page).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    } catch (_: ActivityNotFoundException) {
      // Not every phone has the page about live updates.
    }
  }
}

@Composable
private fun WidgetsScreen(
  facts: WidgetFacts,
  refused: Boolean = false,
  lock: LockScreen = LockScreen.LIVE,
  onPlace: (WidgetKind) -> Unit = {},
  onLock: () -> Unit = {},
  onBack: () -> Unit = {},
) {
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding()) {
    ScreenTitle(
      R.drawable.ic_back,
      stringResource(R.string.back),
      stringResource(R.string.widgets_and_lock_screen),
      onBack,
    )
    Column(
      Modifier.verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
      Arrangement.spacedBy(24.dp),
    ) {
      if (refused) Problem(stringResource(R.string.widget_refused), R.drawable.ic_home)
      Widget(WidgetKind.WEEK, facts, Modifier.fillMaxWidth(), onPlace)
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Widget(WidgetKind.START, facts, Modifier.weight(1f), onPlace)
        Widget(WidgetKind.STEPS, facts, Modifier.weight(1f), onPlace)
      }
      Group(stringResource(R.string.on_lock_screen)) {
        Open(R.drawable.ic_lock, stringResource(R.string.lock_screen_run), stringResource(lock.detail), onLock)
      }
    }
  }
}

/** The widget as it will look, and a way to put it on the home screen. */
@Composable
private fun Widget(
  kind: WidgetKind,
  facts: WidgetFacts,
  modifier: Modifier,
  onPlace: (WidgetKind) -> Unit,
) {
  Column(modifier, Arrangement.spacedBy(8.dp)) {
    WidgetPicture(kind, facts, Modifier.fillMaxWidth().border(1.dp, Palette.hairline, RoundedCornerShape(32.dp)))
    Row(
      Modifier.fillMaxWidth()
        .pressable(true, { onPlace(kind) }, RoundedCornerShape(16.dp))
        .background(Palette.raised)
        .padding(vertical = 12.dp),
      Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      Alignment.CenterVertically,
    ) {
      LopaIcon(R.drawable.ic_add, 20.dp, Palette.text)
      Text(
        stringResource(R.string.place_widget),
        color = Palette.text,
        style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
private fun WidgetPicture(kind: WidgetKind, facts: WidgetFacts, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val text = rememberTextMeasurer()
  val colors = Palette.colors
  Spacer(
    modifier
      .aspectRatio(kind.width.toFloat() / kind.height)
      .semantics { contentDescription = context.describe(kind, facts) }
      .drawBehind { drawWidget(kind, facts, colors, context, text) }
  )
}

private val previewFacts =
  WidgetFacts(ActivityType.RUN, 13_420.0, 20_000, listOf(.67f, .52f, .48f, .33f), 3, 6, 9_310, 12_000)

@Preview(name = "widget dan layar kunci", widthDp = 412, heightDp = 834)
@Composable
private fun WidgetsPreview() = LopaTheme { WidgetsScreen(previewFacts) }

@Preview(name = "widget lain", widthDp = 412, heightDp = 834)
@Composable
private fun OtherWidgetsPreview() = LopaTheme {
  WidgetsScreen(
    WidgetFacts(ActivityType.WALK, 104_050.0, null, listOf(.1f, 1f, .2f, .7f), 5, 0, null, 8_000),
    refused = true,
    LockScreen.OFF,
  )
}

@Preview(name = "contoh minggu ini", widthDp = 372, heightDp = 176)
@Composable
private fun WeekPicture() = LopaTheme { WidgetPicture(WidgetKind.WEEK, previewFacts) }

@Preview(name = "contoh mulai lari", widthDp = 180, heightDp = 180)
@Composable
private fun StartPicture() = LopaTheme { WidgetPicture(WidgetKind.START, previewFacts) }

@Preview(name = "contoh langkah", widthDp = 180, heightDp = 180)
@Composable
private fun StepsPicture() = LopaTheme { WidgetPicture(WidgetKind.STEPS, previewFacts) }

@Preview(name = "widget kecil", widthDp = 160, heightDp = 200)
@Composable
private fun OddSizePicture() = LopaTheme {
  val context = LocalContext.current
  val text = rememberTextMeasurer()
  Column {
    WidgetKind.entries.forEach { kind ->
      Spacer(
        Modifier.size(160.dp, 66.dp).drawBehind {
          drawWidget(kind, previewFacts, Palette.colors, context, text)
        }
      )
    }
  }
}
