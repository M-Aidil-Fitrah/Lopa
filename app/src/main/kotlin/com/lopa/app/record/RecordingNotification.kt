package com.lopa.app.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.lopa.app.MainActivity
import com.lopa.app.R
import com.lopa.app.data.ActivityType
import com.lopa.app.data.LapKind
import com.lopa.app.format.formatDistanceKm
import com.lopa.app.format.formatDuration
import com.lopa.app.format.formatPace
import com.lopa.app.training.Intervals
import com.lopa.app.ui.theme.color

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

  fun build(state: RunState): Notification {
    val paused = state.status == RunStatus.PAUSED || state.status == RunStatus.AUTO_PAUSED
    val title =
      when {
        state.status == RunStatus.AUTO_PAUSED -> R.string.recording_auto_paused
        paused -> R.string.recording_paused
        state.activity == ActivityType.WALK -> R.string.recording_walk
        else -> R.string.recording_run
      }
    val numbers =
      context.getString(
        R.string.recording_numbers,
        formatDistanceKm(state.distanceM),
        formatDuration(state.movingMs),
        formatPace(state.avgPaceSecPerKm),
      )
    val action = if (paused) RecordingService.ACTION_RESUME else RecordingService.ACTION_PAUSE
    val label = context.getString(if (paused) R.string.resume else R.string.pause)
    val part = partOf(state).takeIf { !paused }
    val lap = if (state.lap.part == null) R.string.mark_lap else R.string.next_part
    return NotificationCompat.Builder(context, CHANNEL)
      .setSmallIcon(R.drawable.ic_recording)
      .setColor(state.activity.color.toArgb())
      .setContentTitle(part ?: context.getString(title))
      .setContentText(numbers)
      .setContentIntent(openApp())
      .addAction(0, label, command(action))
      .apply {
        if (!paused) addAction(0, context.getString(lap), command(RecordingService.ACTION_LAP))
      }
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setCategory(NotificationCompat.CATEGORY_WORKOUT)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .build()
  }

  /** "Ulangan 3 dari 6, 180 m lagi" */
  private fun partOf(state: RunState): String? {
    val part = state.lap.part ?: return null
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
