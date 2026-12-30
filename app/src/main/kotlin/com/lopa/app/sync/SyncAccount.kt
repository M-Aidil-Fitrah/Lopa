package com.lopa.app.sync

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the copy goes, null when nowhere, and how sending went the last time. */
data class SyncStatus(
  val address: String? = null,
  val lastSentAtMs: Long? = null,
  val problem: SyncProblem? = null,
  /** Recordings that the server does not take. */
  val refused: Int = 0,
)

/** Remembers the server. The token is locked before it is written down. */
class SyncAccount(private val prefs: SharedPreferences, private val box: SecretBox = SecretBox()) {
  private val current = MutableStateFlow(read())
  val status: StateFlow<SyncStatus> = current.asStateFlow()

  /** Null when there is none, or when the phone lost the key to it. */
  fun token(): String? = prefs.getString(TOKEN, null)?.let(box::open)

  fun keep(address: String, token: String) {
    prefs.edit { putString(TOKEN, box.lock(token)) }
    write(SyncStatus(address))
  }

  fun sent(atMs: Long, refused: Int) =
    write(status.value.copy(lastSentAtMs = atMs, problem = null, refused = refused))

  fun failed(problem: SyncProblem) = write(status.value.copy(problem = problem))

  fun forget() {
    prefs.edit { clear() }
    current.value = SyncStatus()
  }

  private fun read() =
    SyncStatus(
      address = prefs.getString(ADDRESS, null),
      lastSentAtMs = prefs.getLong(LAST_SENT, 0).takeIf { it > 0 },
      problem = prefs.getString(PROBLEM, null)?.let { name -> SyncProblem.entries.find { it.name == name } },
      refused = prefs.getInt(REFUSED, 0),
    )

  private fun write(status: SyncStatus) {
    prefs.edit {
      putString(ADDRESS, status.address)
      putLong(LAST_SENT, status.lastSentAtMs ?: 0)
      putString(PROBLEM, status.problem?.name)
      putInt(REFUSED, status.refused)
    }
    current.value = status
  }

  private companion object {
    const val ADDRESS = "address"
    const val TOKEN = "token"
    const val LAST_SENT = "lastSentAtMs"
    const val PROBLEM = "problem"
    const val REFUSED = "refused"
  }
}
