package com.lopa.app.data

import android.content.ContextWrapper
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers

/** A real SQLite database in memory, running on the computer instead of a phone. */
fun inMemoryDatabase(context: CoroutineContext = Dispatchers.IO): LopaDatabase =
  Room.inMemoryDatabaseBuilder(ContextWrapper(null), LopaDatabase::class.java)
    .setDriver(BundledSQLiteDriver())
    .setQueryCoroutineContext(context)
    .build()
