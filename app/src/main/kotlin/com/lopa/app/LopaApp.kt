package com.lopa.app

import android.app.Application
import android.content.res.Configuration
import android.net.Uri
import androidx.room.Room
import com.lopa.app.backup.Backup
import com.lopa.app.backup.BackupCenter
import com.lopa.app.backup.BackupWorker
import com.lopa.app.backup.TreeFolder
import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.RecordingStore
import com.lopa.app.imports.ImportCenter
import com.lopa.app.imports.ImportWorker
import com.lopa.app.imports.Importer
import com.lopa.app.imports.holdPicked
import com.lopa.app.imports.openPicked
import com.lopa.app.net.askWeb
import com.lopa.app.photo.PhotoFolder
import com.lopa.app.photo.Photos
import com.lopa.app.progress.Efforts
import com.lopa.app.progress.GoalStore
import com.lopa.app.record.LocationSource
import com.lopa.app.record.MotionSource
import com.lopa.app.record.RecordingSession
import com.lopa.app.record.RunStatus
import com.lopa.app.record.StepSource
import com.lopa.app.route.Roads
import com.lopa.app.route.RouteStore
import com.lopa.app.route.TileFiles
import com.lopa.app.route.Tracks
import com.lopa.app.settings.Settings
import com.lopa.app.shoes.ShoeStore
import com.lopa.app.steps.DailySteps
import com.lopa.app.steps.DayStepSource
import com.lopa.app.steps.StepDays
import com.lopa.app.steps.StepWorker
import com.lopa.app.steps.showMoveReminder
import com.lopa.app.sync.SyncAccount
import com.lopa.app.sync.SyncCenter
import com.lopa.app.sync.SyncWorker
import com.lopa.app.training.PlanStore
import com.lopa.app.weather.Weather
import com.lopa.app.widget.refreshWidgets
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LopaApp : Application() {
  /** For work that goes on when its screen closes. */
  val scope = MainScope()

  private val database by lazy {
    Room.databaseBuilder(this, LopaDatabase::class.java, "lopa.db").build()
  }
  val store by lazy { RecordingStore(database.recordings(), onChange = ::changed) }
  val efforts by lazy { Efforts(database.efforts(), database.recordings()) }
  val tracks by lazy { Tracks(database.tracks(), database.recordings()) }
  val routes by lazy { RouteStore(database.items(), onChange = ::changed) }
  val roads by lazy { Roads(TileFiles(File(cacheDir, "roads"))) }
  val goals by lazy { GoalStore(database.items(), onChange = ::changed) }
  val plans by lazy { PlanStore(database.items(), onChange = ::changed) }
  val shoes by lazy { ShoeStore(database.items(), onChange = ::changed) }
  val photoFolder by lazy { PhotoFolder(File(filesDir, "photos")) }
  val photos: Photos by lazy { Photos(database.photos(), photoFolder, onChange = ::changed) }
  val sync: SyncCenter by lazy {
    SyncCenter(
      database.recordings(),
      database.items(),
      photos,
      SyncAccount(getSharedPreferences("sync", MODE_PRIVATE)),
      schedule = { SyncWorker.schedule(this) },
    )
  }
  val backup: BackupCenter by lazy {
    BackupCenter(
      Backup(database.recordings(), database.items(), photos),
      database.recordings(),
      getSharedPreferences("backup", MODE_PRIVATE),
      open = { TreeFolder(contentResolver, Uri.parse(it)) },
      schedule = { BackupWorker.schedule(this) },
      onRestored = { sync.changed() },
    )
  }
  val imports: ImportCenter by lazy {
    ImportCenter(
      Importer(database.recordings()),
      getSharedPreferences("import", MODE_PRIVATE),
      open = ::openPicked,
      schedule = { ImportWorker.schedule(this) },
      cancel = { ImportWorker.cancel(this) },
      hold = { holdPicked(it, true) },
      release = { holdPicked(it, false) },
      onChange = ::changed,
    )
  }
  val weather by lazy {
    Weather(getSharedPreferences("weather", MODE_PRIVATE)) { address ->
      withContext(Dispatchers.IO) { askWeb(address)?.decodeToString() }
    }
  }

  /** What a widget asked for, until the screen is there. */
  val ask = MutableStateFlow<Ask?>(null)
  val session = RecordingSession()
  val location by lazy { LocationSource(this) }
  val steps by lazy { StepSource(this) }
  val motion by lazy { MotionSource(this) }
  val settings by lazy { Settings(this) }
  val dailySteps by lazy {
    DailySteps(
      DayStepSource(this, settings.phone),
      StepDays(database.items(), onChange = ::changed),
      settings,
      isRecording = { session.state.value.status != RunStatus.IDLE },
      remind = { showMoveReminder(this, it) },
    )
  }

  /** Goes on with what some phones forget when the app is closed. */
  fun catchUp() {
    imports.resume()
    scope.launch {
      sync.sendWaiting()
      backup.saveWaiting()
    }
  }

  /** Asks for the weather when that is wanted, and forgets it when not. */
  suspend fun refreshWeather() {
    if (!settings.weather.on.value) weather.forget()
    else location.lastKnown()?.let { weather.refresh(it.lat, it.lon) }
  }

  /** Something is new, changed or deleted, so the copies elsewhere are not complete any more. */
  private fun changed() {
    sync.changed()
    backup.changed()
  }

  /** The widgets do not notice themselves that the phone went dark. */
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    scope.launch { refreshWidgets() }
  }

  override fun onCreate() {
    super.onCreate()
    scope.launch { efforts.keepUp() }
    scope.launch { tracks.keepUp() }
    scope.launch { photos.keepTidy() }
    scope.launch(Dispatchers.Default) {
      if (dailySteps.source.isAvailable) StepWorker.schedule(this@LopaApp)
    }
  }
}
