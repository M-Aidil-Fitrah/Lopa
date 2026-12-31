package com.lopa.app.steps

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.lopa.app.MainActivity
import com.lopa.app.R
import com.lopa.app.format.formatCount
import com.lopa.app.ui.theme.Palette

/** Tells someone who has been sitting for an hour to get up. */
fun showMoveReminder(context: Context, steps: Int) {
  val manager = context.getSystemService(NotificationManager::class.java)
  manager.createNotificationChannel(
    NotificationChannel(
      CHANNEL,
      context.getString(R.string.move_channel),
      NotificationManager.IMPORTANCE_DEFAULT,
    )
  )
  val open =
    PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
  manager.notify(
    ID,
    NotificationCompat.Builder(context, CHANNEL)
      .setSmallIcon(R.drawable.ic_walk)
      .setColor(Palette.walk.toArgb())
      .setContentTitle(context.getString(R.string.time_to_move))
      .setContentText(context.getString(R.string.time_to_move_detail, formatCount(steps)))
      .setContentIntent(open)
      .setAutoCancel(true)
      .setTimeoutAfter(AN_HOUR_MS)
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .build(),
  )
}

private const val ID = 2
private const val CHANNEL = "move"
private const val AN_HOUR_MS = 3_600_000L
