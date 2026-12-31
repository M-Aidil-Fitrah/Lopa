package com.lopa.app.record

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lopa.app.LopaApp
import com.lopa.app.data.ActivityType
import com.lopa.app.route.Guide
import com.lopa.app.route.RoutePoint
import com.lopa.app.training.Buzz
import com.lopa.app.training.Buzzer
import com.lopa.app.training.Workout
import com.lopa.app.training.cues
import com.lopa.app.training.toJson
import com.lopa.app.training.workoutOf
import com.lopa.app.voice.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the recorder running while the screen is off or another app is open. */
class RecordingService : Service() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val session by lazy { (application as LopaApp).session }
  private val notification by lazy { RecordingNotification(this) }
  private val recorder by lazy {
    val app = application as LopaApp
    Recorder(
      store = app.store,
      session = app.session,
      points = app.location.points(),
      elapsedMs = SystemClock::elapsedRealtime,
      wallMs = System::currentTimeMillis,
      scope = scope,
      steps = app.steps.steps(),
      motion = app.motion.motion(),
      autoPause = { app.settings.autoPause.on.value },
    )
  }
  private val speaker = lazy { Speaker(this) }
  private val buzzer by lazy { Buzzer(this) }
  private val wakeLock by lazy {
    getSystemService(PowerManager::class.java)
      .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lopa:recording")
      .apply { setReferenceCounted(false) }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    scope.launch {
      session.state
        .map { it.status == RunStatus.RECORDING || it.status == RunStatus.AUTO_PAUSED }
        .distinctUntilChanged()
        .collect { sensing -> keepCpuAwake(sensing) }
    }
    scope.launch {
      session.state
        .filter { it.status != RunStatus.IDLE }
        .distinctUntilChanged { shown, next ->
          shown.status == next.status &&
            shown.laps.size == next.laps.size &&
            next.movingMs - shown.movingMs < NOTIFY_EVERY_MS
        }
        .collect { notification.show(it) }
    }
    scope.launch {
      val voice = (application as LopaApp).settings.voice
      session.state.cues().collect { cue ->
        cue.buzz?.let(buzzer::buzz)
        if (voice.on.value) speaker.value.say(cue.sentence)
      }
    }
    scope.launch { watchRoute() }
  }

  /** Tells the runner when they leave the route they wanted to follow, and when they are back. */
  private suspend fun watchRoute() {
    val settings = (application as LopaApp).settings
    settings.guide.collectLatest { followed ->
      session.leaveRoute(false)
      val guide = Guide(followed?.route ?: return@collectLatest)
      var wasOff = false
      session.position.filterNotNull().collect {
        val isOff = guide.see(RoutePoint(0, it.lat, it.lon))
        if (isOff == wasOff) return@collect
        wasOff = isOff
        session.leaveRoute(isOff)
        buzzer.buzz(if (isOff) Buzz.REST else Buzz.GO)
        if (settings.voice.on.value) {
          speaker.value.say(if (isOff) "Kamu di luar rute." else "Kamu kembali di rute.")
        }
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START -> begin(intent, startId)
      ACTION_PAUSE -> perform(startId) { recorder.pause() }
      ACTION_RESUME -> perform(startId) { recorder.resume() }
      ACTION_FINISH ->
        perform(startId) {
          recorder.finish()
          (application as LopaApp).settings.follow(null)
        }
      ACTION_LAP -> perform(startId) { recorder.markLap() }
      else -> stopSelf(startId)
    }
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    scope.cancel()
    keepCpuAwake(false)
    if (speaker.isInitialized()) speaker.value.close()
    session.reset()
    super.onDestroy()
  }

  private fun begin(intent: Intent, startId: Int) {
    val activity = ActivityType.valueOf(intent.getStringExtra(EXTRA_ACTIVITY)!!)
    val shown = session.state.value.takeIf { it.status != RunStatus.IDLE } ?: RunState(activity = activity)
    try {
      ServiceCompat.startForeground(
        this,
        RecordingNotification.ID,
        notification.build(shown),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
      )
    } catch (e: SecurityException) {
      Log.w("RecordingService", "Location is not allowed", e)
      stopSelf(startId)
      return
    }
    val workout = workoutOf(intent.getStringExtra(EXTRA_WORKOUT))
    perform(startId) { recorder.start(activity, intent.getStringExtra(EXTRA_RESUME_ID), workout) }
  }

  private fun perform(startId: Int, command: suspend () -> Unit) {
    scope.launch {
      command()
      if (session.state.value.status == RunStatus.IDLE && stopSelfResult(startId)) {
        ServiceCompat.stopForeground(this@RecordingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
      }
    }
  }

  private fun keepCpuAwake(awake: Boolean) {
    if (awake) wakeLock.acquire() else if (wakeLock.isHeld) wakeLock.release()
  }

  companion object {
    const val ACTION_PAUSE = "com.lopa.app.PAUSE"
    const val ACTION_RESUME = "com.lopa.app.RESUME"
    const val ACTION_LAP = "com.lopa.app.LAP"
    private const val ACTION_START = "com.lopa.app.START"
    private const val ACTION_FINISH = "com.lopa.app.FINISH"
    private const val EXTRA_ACTIVITY = "activity"
    private const val EXTRA_RESUME_ID = "resumeId"
    private const val EXTRA_WORKOUT = "workout"
    private const val NOTIFY_EVERY_MS = 5_000

    /** Call only while the app is on screen: Android refuses location services from the background. */
    fun start(
      context: Context,
      activity: ActivityType,
      resumeId: String? = null,
      workout: Workout? = null,
    ) {
      val intent =
        intent(context, ACTION_START)
          .putExtra(EXTRA_ACTIVITY, activity.name)
          .putExtra(EXTRA_RESUME_ID, resumeId)
          .putExtra(EXTRA_WORKOUT, workout?.toJson())
      ContextCompat.startForegroundService(context, intent)
    }

    fun pause(context: Context) = send(context, ACTION_PAUSE)

    fun resume(context: Context) = send(context, ACTION_RESUME)

    /** Ends the lap, or the part of the intervals that goes on. */
    fun markLap(context: Context) = send(context, ACTION_LAP)

    fun finish(context: Context) = send(context, ACTION_FINISH)

    private fun send(context: Context, action: String) {
      context.startService(intent(context, action))
    }

    private fun intent(context: Context, action: String) =
      Intent(context, RecordingService::class.java).setAction(action)
  }
}
