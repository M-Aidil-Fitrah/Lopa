package com.lopa.app

import android.app.Application
import androidx.compose.foundation.lazy.items
import androidx.room.Room
import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.RecordingStore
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
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class LopaApp : Application() {
  /** For work that goes on when its screen closes. */
  val scope = MainScope()

  private val database by lazy {
    Room.databaseBuilder(this, LopaDatabase::class.java, "lopa.db").build()
  }
  val store by lazy { RecordingStore(database.recordings(), onChange = { sync.changed() }) }
  val efforts by lazy { Efforts(database.efforts(), database.recordings()) }
  val tracks by lazy { Tracks(database.tracks(), database.recordings()) }
  val routes by lazy { RouteStore(database.items(), onChange = { sync.changed() }) }
  val roads by lazy { Roads(TileFiles(File(cacheDir, "roads"))) }
  val goals by lazy { GoalStore(database.items(), onChange = { sync.changed() }) }
  val plans by lazy { PlanStore(database.items(), onChange = { sync.changed() }) }
  val shoes by lazy { ShoeStore(database.items(), onChange = { sync.changed() }) }
  val photoFolder by lazy { PhotoFolder(File(filesDir, "photos")) }
  val photos: Photos by lazy { Photos(database.photos(), photoFolder, onChange = { sync.changed() }) }
  val sync: SyncCenter by lazy {
    SyncCenter(
      database.recordings(),
      database.items(),
      photos,
      SyncAccount(getSharedPreferences("sync", MODE_PRIVATE)),
      schedule = { SyncWorker.schedule(this) },
    )
  }
  val session = RecordingSession()
  val location by lazy { LocationSource(this) }
  val steps by lazy { StepSource(this) }
  val motion by lazy { MotionSource(this) }
  val settings by lazy { Settings(this) }
  val dailySteps by lazy {
    DailySteps(
      DayStepSource(this, settings.phone),
      StepDays(database.items(), onChange = { sync.changed() }),
      settings,
      isRecording = { session.state.value.status != RunStatus.IDLE },
      remind = { showMoveReminder(this, it) },
    )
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
