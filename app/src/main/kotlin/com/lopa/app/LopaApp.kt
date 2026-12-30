package com.lopa.app

import android.app.Application
import androidx.room.Room
import com.lopa.app.data.LopaDatabase
import com.lopa.app.data.RecordingStore
import com.lopa.app.record.LocationSource
import com.lopa.app.record.RecordingSession

class LopaApp : Application() {
  val store by lazy {
    RecordingStore(
      Room.databaseBuilder(this, LopaDatabase::class.java, "lopa.db").build().recordings()
    )
  }
  val session = RecordingSession()
  val location by lazy { LocationSource(this) }
}
