package com.lopa.app.sync

import com.lopa.app.data.ItemDao
import com.lopa.app.data.RecordingDao
import com.lopa.app.photo.Photos
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the runner asked for by hand, and what came of it. */
data class SyncWork(
  val doing: Doing? = null,
  val done: Int = 0,
  val of: Int = 0,
  /** How many recordings are on the server but not here. */
  val canRestore: Int = 0,
  val restored: Int? = null,
  val problem: SyncProblem? = null,
) {
  enum class Doing {
    CONNECTING,
    SENDING,
    RESTORING,
  }
}

/** Everything about the copy on the server. Without a server, nothing here does anything. */
class SyncCenter(
  recordings: RecordingDao,
  items: ItemDao,
  photos: Photos,
  private val account: SyncAccount,
  /** Asks the phone to call [send] once there is internet, also when the app is closed. */
  private val schedule: () -> Unit,
  private val serverAt: (address: String, token: String) -> SyncServer = { address, token ->
    HttpSyncServer(address, token)
  },
  private val now: () -> Long = System::currentTimeMillis,
) {
  private val sync = Sync(recordings, items, photos)
  private val oneAtATime = Mutex()

  val status: StateFlow<SyncStatus> = account.status

  /** How many recordings, goals, photos and other things still have to be sent. */
  val waiting: Flow<Int> =
    combine(recordings.unsentCount(), items.unsentCount(), photos.unsentCount) { a, b, c -> a + b + c }

  private val current = MutableStateFlow(SyncWork())
  val work: StateFlow<SyncWork> = current.asStateFlow()

  /** Call when something is new, changed or deleted. */
  fun changed() {
    if (status.value.address != null) schedule()
  }

  /** Call when the app opens, because some phones forget what was scheduled. */
  suspend fun sendWaiting() {
    if (status.value.address != null && waiting.first() > 0) schedule()
  }

  /** Keeps the server only when it answers and takes the token. */
  suspend fun connect(typedAddress: String, typedToken: String) =
    byHand(SyncWork.Doing.CONNECTING) {
      val address = serverAddress(typedAddress) ?: throw SyncException(SyncProblem.BAD_ADDRESS)
      val token = typedToken.trim()
      if (token.isEmpty() || token.any { it !in '!'..'~' }) {
        throw SyncException(SyncProblem.WRONG_TOKEN)
      }
      val canRestore = sync.compare(serverAt(address, token))
      account.keep(address, token)
      schedule()
      SyncWork(canRestore = canRestore)
    }

  fun disconnect() {
    account.forget()
    current.value = SyncWork()
  }

  /** Sends what is waiting. Returns why that did not work. */
  suspend fun send(): SyncProblem? =
    oneAtATime.withLock {
      if (status.value.address == null) return null
      try {
        account.sent(now(), refused = sync.sendAll(server()))
        null
      } catch (failure: SyncException) {
        account.failed(failure.problem)
        failure.problem
      }
    }

  /** Also sends again what the server lost. */
  suspend fun sendNow() =
    byHand(SyncWork.Doing.SENDING) {
      val canRestore = sync.compare(server())
      send()?.let { throw SyncException(it) }
      SyncWork(canRestore = canRestore)
    }

  suspend fun restore() =
    byHand(SyncWork.Doing.RESTORING) {
      val came =
        sync.restore(server()) { done, of ->
          current.value = SyncWork(SyncWork.Doing.RESTORING, done, of)
        }
      SyncWork(restored = came)
    }

  private fun server(): SyncServer {
    val address = status.value.address
    val token = account.token()
    if (address == null || token == null) throw SyncException(SyncProblem.WRONG_TOKEN)
    return serverAt(address, token)
  }

  private suspend fun byHand(doing: SyncWork.Doing, block: suspend () -> SyncWork) {
    if (current.value.doing != null) return
    current.value = SyncWork(doing)
    current.value =
      try {
        block()
      } catch (failure: SyncException) {
        SyncWork(problem = failure.problem)
      }
  }
}
