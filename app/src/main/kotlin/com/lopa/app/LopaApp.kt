package com.lopa.app

import android.app.Application
import androidx.room.Room
import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.RecordingStore
import com.lopa.app.progress.Efforts
import com.lopa.app.progress.GoalStore
import com.lopa.app.record.LocationSource
import com.lopa.app.record.MotionSource
import com.lopa.app.record.RecordingSession
import com.lopa.app.record.StepSource
import com.lopa.app.settings.Settings
import com.lopa.app.sync.SyncAccount
import com.lopa.app.sync.SyncCenter
import com.lopa.app.sync.SyncWorker
import com.lopa.app.training.PlanStore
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
  val goals by lazy { GoalStore(database.items(), onChange = { sync.changed() }) }
  val plans by lazy { PlanStore(database.items(), onChange = { sync.changed() }) }
  val sync by lazy {
    SyncCenter(
      database.recordings(),
      database.items(),
      SyncAccount(getSharedPreferences("sync", MODE_PRIVATE)),
      schedule = { SyncWorker.schedule(this) },
    )
  }
  val session = RecordingSession()
  val location by lazy { LocationSource(this) }
  val steps by lazy { StepSource(this) }
  val motion by lazy { MotionSource(this) }
  val settings by lazy { Settings(this) }

  override fun onCreate() {
    super.onCreate()
    scope.launch { efforts.keepUp() }
  }
}
