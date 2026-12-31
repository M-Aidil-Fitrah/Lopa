package com.lopa.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import com.lopa.app.Ask
import com.lopa.app.LopaApp
import com.lopa.app.MainActivity
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.ui.share.pictureOf
import com.lopa.app.ui.theme.Colors
import com.lopa.app.ui.theme.DarkColors
import com.lopa.app.ui.theme.LightColors
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Draws one [kind] of widget whenever the launcher asks for it. */
abstract class LopaWidget(private val kind: WidgetKind) : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
    draw(context, ids)

  override fun onAppWidgetOptionsChanged(
    context: Context,
    manager: AppWidgetManager,
    id: Int,
    options: Bundle,
  ) = draw(context, intArrayOf(id))

  private fun draw(context: Context, ids: IntArray) {
    val app = context.applicationContext as LopaApp
    val result = goAsync()
    app.scope.launch {
      try {
        app.drawWidgets(kind, ids, app.widgetFacts())
      } finally {
        result.finish()
      }
    }
  }
}

class WeekWidget : LopaWidget(WidgetKind.WEEK)

class StartWidget : LopaWidget(WidgetKind.START)

class StepsWidget : LopaWidget(WidgetKind.STEPS)

private val WidgetKind.provider: Class<out LopaWidget>
  get() =
    when (this) {
      WidgetKind.WEEK -> WeekWidget::class.java
      WidgetKind.START -> StartWidget::class.java
      WidgetKind.STEPS -> StepsWidget::class.java
    }

/** What a tap on the widget opens. */
private val WidgetKind.ask: Ask
  get() =
    when (this) {
      WidgetKind.WEEK -> Ask.HOME
      WidgetKind.START -> Ask.RUN
      WidgetKind.STEPS -> Ask.STEPS
    }

/** Draws every widget that is on the home screen again. */
suspend fun LopaApp.refreshWidgets() {
  val manager = AppWidgetManager.getInstance(this) ?: return
  val placed = WidgetKind.entries.associateWith { manager.getAppWidgetIds(ComponentName(this, it.provider)) }
  if (placed.values.all { it.isEmpty() }) return
  val facts = widgetFacts()
  placed.forEach { (kind, ids) -> drawWidgets(kind, ids, facts) }
}

internal suspend fun LopaApp.widgetFacts(): WidgetFacts {
  val counts = dailySteps.source.isAvailable && dailySteps.source.isAllowed()
  return widgetFacts(
    recordings = store.finished().first(),
    weekGoal = goals.week.first(),
    days = if (counts) dailySteps.days.days.first() else null,
    stepGoal = dailySteps.days.goal.first(),
    activity = settings.purpose.value?.startsWith ?: ActivityType.RUN,
    today = LocalDate.now(),
    zone = ZoneId.systemDefault(),
  )
}

private suspend fun LopaApp.drawWidgets(kind: WidgetKind, ids: IntArray, facts: WidgetFacts) {
  val manager = AppWidgetManager.getInstance(this) ?: return
  for (id in ids) {
    val options = manager.getAppWidgetOptions(id)
    // Upright, a widget is as narrow and as high as it gets.
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: kind.width
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: kind.height
    val density = resources.displayMetrics.density
    // Android allows a widget only so many bytes, so there is just the one picture.
    val picture =
      withContext(Dispatchers.Default) {
        pictureOf(this@drawWidgets, (width * density).roundToInt(), (height * density).roundToInt()) {
          drawWidget(kind, facts, colors(), this@drawWidgets, it)
        }
      }
    val views = RemoteViews(packageName, R.layout.widget)
    views.setImageViewBitmap(R.id.widget_picture, picture)
    views.setContentDescription(R.id.widget_picture, describe(kind, facts))
    views.setOnClickPendingIntent(R.id.widget_picture, open(kind))
    manager.updateAppWidget(id, views)
  }
}

private fun LopaApp.colors(): Colors {
  val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
  val light = settings.look.value.isLight(night != Configuration.UI_MODE_NIGHT_YES)
  return if (light) LightColors else DarkColors
}

private fun Context.open(kind: WidgetKind): PendingIntent =
  PendingIntent.getActivity(
    this,
    0,
    Intent(this, MainActivity::class.java).setAction(kind.ask.action),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
  )

/** Asks the launcher to put the widget on the home screen. False when it cannot be asked. */
internal fun Context.placeWidget(kind: WidgetKind): Boolean {
  val manager = AppWidgetManager.getInstance(this) ?: return false
  return manager.isRequestPinAppWidgetSupported &&
    manager.requestPinAppWidget(ComponentName(this, kind.provider), null, null)
}
