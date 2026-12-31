package com.lopa.app.record

import android.app.Notification
import android.app.Notification.Metric
import android.app.Notification.Metric.FixedText
import android.app.Notification.Metric.TimeDifference
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lopa.app.MainActivity
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.LapKind
import com.lopa.app.format.formatDuration
import com.lopa.app.training.Intervals
import com.lopa.app.ui.theme.color
import java.time.Duration

/** The ongoing notification, which also shows the run on the lock screen. */
class RecordingNotification(private val context: Context) {
  private val manager = context.getSystemService(NotificationManager::class.java)

  init {
    val name = context.getString(R.string.recording_channel)
    manager.createNotificationChannel(
      NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_LOW)
    )
  }

  fun show(state: RunState) = manager.notify(ID, build(state))

  /**
   * Phones that show live updates get large figures that stay on top of the lock screen. All others
   * get the same figures in a view of our own.
   */
  fun build(state: RunState): Notification {
    val notice = noticeOf(state)
    val live = Build.VERSION.SDK_INT >= 37 && NotificationManagerCompat.from(context).canPostPromotedNotifications()
    val title = partOf(state) ?: context.getString(titleOf(state))
    val builder = plain(state, title, notice)
    if (live) {
      return Notification.Builder.recoverBuilder(context, builder.setRequestPromotedOngoing(true).build())
        .setStyle(figures(notice))
        .build()
    }
    return builder
      .setStyle(NotificationCompat.DecoratedCustomViewStyle())
      .setCustomContentView(view(R.layout.notice_small, state, notice))
      .setCustomBigContentView(
        view(R.layout.notice, state, notice).apply {
          setTextViewText(R.id.notice_title, title)
          setProgressBar(R.id.notice_run, 100, notice.percent, false)
          setProgressBar(R.id.notice_walk, 100, notice.percent, false)
          val walks = state.activity == ActivityType.WALK
          setViewVisibility(R.id.notice_run, if (walks) View.GONE else View.VISIBLE)
          setViewVisibility(R.id.notice_walk, if (walks) View.VISIBLE else View.GONE)
        }
      )
      .build()
  }

  private fun plain(state: RunState, title: String, notice: RunNotice): NotificationCompat.Builder {
    val paused = state.isPaused
    val lap = if (state.lap.part == null) R.string.mark_lap else R.string.next_part
    val numbers =
      if (notice.pace == null) context.getString(R.string.recording_walk_numbers, notice.distance, formatDuration(notice.movingMs), notice.steps)
      else context.getString(R.string.recording_numbers, notice.distance, formatDuration(notice.movingMs), notice.pace)
    return NotificationCompat.Builder(context, CHANNEL)
      .setSmallIcon(if (state.activity == ActivityType.WALK) R.drawable.ic_walk else R.drawable.ic_run)
      .setColor(state.activity.color.toArgb())
      .setContentTitle(title)
      .setContentText(numbers)
      .setSubText(gpsOf(state))
      .setContentIntent(openApp())
      .apply {
        if (paused) {
          addAction(R.drawable.ic_play, context.getString(R.string.resume), command(RecordingService.ACTION_RESUME))
        } else {
          addAction(R.drawable.ic_pause, context.getString(R.string.pause), command(RecordingService.ACTION_PAUSE))
          addAction(R.drawable.ic_interval, context.getString(lap), command(RecordingService.ACTION_LAP))
        }
      }
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setCategory(NotificationCompat.CATEGORY_WORKOUT)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
  }

  private fun titleOf(state: RunState): Int =
    when {
      state.status == RunStatus.AUTO_PAUSED -> R.string.recording_auto_paused
      state.isPaused -> R.string.recording_paused
      state.activity == ActivityType.WALK -> R.string.recording_walk
      else -> R.string.recording_run
    }

  /** "GPS 4 m" */
  private fun gpsOf(state: RunState): String {
    val accuracy = state.accuracyM
    return when {
      state.signal == GpsSignal.SEARCHING || accuracy == null -> context.getString(R.string.gps_searching)
      state.signal == GpsSignal.LOST -> context.getString(R.string.gps_weak)
      else -> context.getString(R.string.gps_metres, accuracy.toInt().coerceAtMost(999))
    }
  }

  @RequiresApi(37)
  private fun figures(notice: RunNotice): Notification.MetricStyle {
    val clock =
      if (notice.ticks) {
        TimeDifference.forStopwatch(SystemClock.elapsedRealtime() - notice.movingMs, TimeDifference.FORMAT_CHRONOMETER)
      } else {
        TimeDifference.forPausedStopwatch(Duration.ofMillis(notice.movingMs), TimeDifference.FORMAT_CHRONOMETER)
      }
    val last =
      if (notice.pace == null) Metric(FixedText(notice.steps.orEmpty()), context.getString(R.string.steps))
      else Metric(FixedText(notice.pace, context.getString(R.string.per_km)), context.getString(R.string.pace))
    return Notification.MetricStyle()
      .addMetric(Metric(FixedText(notice.distance, context.getString(R.string.km)), context.getString(R.string.distance)))
      .addMetric(Metric(clock, context.getString(R.string.time)))
      .addMetric(last)
      // Next to the clock at the top of the screen there is only room for the distance.
      .setCriticalMetric(0)
  }

  private fun view(@LayoutRes layout: Int, state: RunState, notice: RunNotice) =
    RemoteViews(context.packageName, layout).apply {
      setTextViewText(R.id.notice_distance, notice.distance)
      val zero = SystemClock.elapsedRealtime() - notice.movingMs
      setChronometer(R.id.notice_time, zero, null, notice.ticks)
      setTextViewText(R.id.notice_last, notice.pace ?: notice.steps)
      val unit = if (state.activity == ActivityType.WALK) R.string.steps_unit else R.string.per_km
      setTextViewText(R.id.notice_last_unit, context.getString(unit))
    }

  /** "Ulangan 3 dari 6, 180 m lagi" */
  private fun partOf(state: RunState): String? {
    val part = state.lap.part?.takeIf { !state.isPaused } ?: return null
    val left =
      state.lap.leftM?.let { context.getString(R.string.metres_left, it.toInt()) }
        ?: context.getString(R.string.time_left, formatDuration(state.lap.leftMs ?: 0))
    val name =
      when (part.kind) {
        LapKind.WARM_UP -> context.getString(R.string.warm_up)
        LapKind.REST -> context.getString(R.string.rest)
        LapKind.COOL_DOWN -> context.getString(R.string.cool_down)
        else -> {
          val repeats = (state.workout as? Intervals)?.repeats ?: part.repeat
          context.getString(R.string.repeat_of, part.repeat, repeats)
        }
      }
    return "$name, $left"
  }

  private fun openApp(): PendingIntent =
    PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

  private fun command(action: String): PendingIntent =
    PendingIntent.getService(
      context,
      0,
      Intent(context, RecordingService::class.java).setAction(action),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

  companion object {
    const val ID = 1
    private const val CHANNEL = "recording"
  }
}

private val RunState.isPaused: Boolean
  get() = status == RunStatus.PAUSED || status == RunStatus.AUTO_PAUSED
