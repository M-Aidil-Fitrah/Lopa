package com.lopa.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.format.formatRowDate
import com.lopa.app.sync.SyncProblem
import com.lopa.app.sync.SyncStatus
import com.lopa.app.sync.SyncWork
import com.lopa.app.sync.SyncWork.Doing
import com.lopa.app.ui.Confirm
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.Labelled
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.TextBox
import com.lopa.app.ui.parts.TextLink
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
fun SyncRoute(onBack: () -> Unit) {
  val app = LocalContext.current.applicationContext as LopaApp
  val sync = app.sync
  val status by sync.status.collectAsStateWithLifecycle()
  val work by sync.work.collectAsStateWithLifecycle()
  val waiting by sync.waiting.collectAsStateWithLifecycle(0)
  // Goes on when this screen closes, so a long restore does not have to be watched.
  SyncScreen(
    status,
    work,
    waiting,
    onConnect = { address, token -> app.scope.launch { sync.connect(address, token) } },
    onSend = { app.scope.launch { sync.sendNow() } },
    onRestore = { app.scope.launch { sync.restore() } },
    onDisconnect = sync::disconnect,
    onBack = onBack,
  )
}

@Composable
private fun SyncScreen(
  status: SyncStatus,
  work: SyncWork,
  waiting: Int,
  onConnect: (address: String, token: String) -> Unit = { _, _ -> },
  onSend: () -> Unit = {},
  onRestore: () -> Unit = {},
  onDisconnect: () -> Unit = {},
  onBack: () -> Unit = {},
) {
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding().imePadding()) {
    ScreenTitle(
      R.drawable.ic_back,
      stringResource(R.string.back),
      stringResource(R.string.sync),
      onBack,
    )
    Column(
      Modifier.verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
      Arrangement.spacedBy(28.dp),
    ) {
      if (status.address == null) NotConnected(work, onConnect)
      else Connected(status, status.address, work, waiting, onSend, onRestore, onDisconnect)
    }
  }
}

@Composable
private fun NotConnected(work: SyncWork, onConnect: (String, String) -> Unit) {
  var address by rememberSaveable { mutableStateOf("") }
  // Not saveable, because that would write it down in the open.
  var token by remember { mutableStateOf("") }
  val connecting = work.doing == Doing.CONNECTING

  Lane(
    stringResource(R.string.sync_detail),
    stringResource(R.string.sync_intro),
    KiloPose.READY,
    filled = 0f,
  )
  Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Labelled(stringResource(R.string.server_address)) {
      TextBox(
        address,
        { address = it },
        stringResource(R.string.server_address_hint),
        stringResource(R.string.server_address),
        keyboard = plainKeyboard(KeyboardType.Uri, ImeAction.Next),
      )
    }
    Labelled(stringResource(R.string.server_token)) {
      TextBox(
        token,
        { token = it },
        stringResource(R.string.server_token_hint),
        stringResource(R.string.server_token),
        keyboard = plainKeyboard(KeyboardType.Password, ImeAction.Done),
        secret = true,
      )
    }
    work.problem?.let { Problem(stringResource(it.whileConnecting)) }
  }
  BigButton(
    stringResource(if (connecting) R.string.connecting else R.string.connect),
    { onConnect(address, token) },
    enabled = !connecting && address.isNotBlank() && token.isNotBlank(),
  )
}

@Composable
private fun Connected(
  status: SyncStatus,
  address: String,
  work: SyncWork,
  waiting: Int,
  onSend: () -> Unit,
  onRestore: () -> Unit,
  onDisconnect: () -> Unit,
) {
  var asking by remember { mutableStateOf(false) }
  val server = address.removePrefix("https://")
  val today = LocalDate.now()
  val lastSent =
    status.lastSentAtMs?.let {
      val word = stringResource(R.string.today).lowercase()
      stringResource(R.string.last_sent, formatRowDate(it, today, ZoneId.systemDefault(), word))
    }
  // An old problem no longer matters once everything arrived.
  val problem = work.problem ?: status.problem?.takeIf { waiting > 0 }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Lane(
      syncTitle(waiting),
      listOfNotNull(server, lastSent).joinToString("\n"),
      if (waiting == 0) KiloPose.CHEERING else KiloPose.RUNNING,
      filled = if (waiting == 0) 1f else .5f,
      back = if (waiting == 0) Palette.walk else Palette.amber,
    )
    if (problem != null) Problem(stringResource(problem.later))
    if (status.refused > 0) Problem(stringResource(R.string.refused_by_server, status.refused))
  }
  Group(stringResource(R.string.copy_of_recordings)) {
    Open(
      R.drawable.ic_upload,
      stringResource(R.string.send_now),
      stringResource(
        if (work.doing == Doing.SENDING) R.string.sending else R.string.send_now_detail
      ),
      onSend,
    )
    Open(R.drawable.ic_download, stringResource(R.string.restore), restoreDetail(work), onRestore)
  }
  Box(Modifier.fillMaxWidth(), Alignment.Center) {
    TextLink(stringResource(R.string.disconnect_server), { asking = true })
  }
  if (asking) {
    Confirm(
      stringResource(R.string.disconnect_question, server),
      R.string.disconnect_warning,
      R.string.disconnect,
      { asking = false },
      onDisconnect,
    )
  }
}

@Composable
internal fun syncTitle(waiting: Int): String =
  if (waiting == 0) stringResource(R.string.all_sent)
  else stringResource(R.string.waiting_to_be_sent, waiting)

@Composable
private fun restoreDetail(work: SyncWork): String =
  when {
    work.doing == Doing.RESTORING && work.of > 0 ->
      stringResource(R.string.restoring, work.done, work.of)
    work.restored == 0 -> stringResource(R.string.nothing_to_restore)
    work.restored != null -> stringResource(R.string.restored, work.restored)
    work.canRestore > 0 -> stringResource(R.string.can_restore, work.canRestore)
    else -> stringResource(R.string.restore_detail)
  }

/** The way to the server is a lane, and Kilo brings the recordings there. */
@Composable
private fun Lane(
  title: String,
  text: String,
  pose: KiloPose,
  filled: Float,
  back: Color = Palette.walk,
) {
  val color by animateColorAsState(back)
  Box(
    Modifier.fillMaxWidth()
      .height(236.dp)
      .clip(RoundedCornerShape(28.dp))
      .background(color)
      .drawBehind {
        val y = size.height - 28.dp.toPx()
        val from = Offset(28.dp.toPx(), y)
        val to = Offset(size.width - 28.dp.toPx(), y)
        val wide = 16.dp.toPx()
        drawLine(lerp(color, Palette.onBright, .16f), from, to, wide, StrokeCap.Round)
        if (filled > 0) {
          drawLine(Palette.onBright, from, lerp(from, to, filled), wide, StrokeCap.Round)
        }
      }
  ) {
    val side =
      when (filled) {
        0f -> Alignment.BottomStart
        1f -> Alignment.BottomEnd
        else -> Alignment.BottomCenter
      }
    // The hooves of a cheering Kilo are lower in its square.
    val up = if (pose == KiloPose.CHEERING) 41.dp else 32.dp
    Kilo(pose, Modifier.align(side).padding(horizontal = 16.dp).offset(y = -up).size(104.dp))
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(4.dp)) {
      Text(title, color = Palette.onBright, style = MaterialTheme.typography.titleLarge)
      Text(text, color = Palette.onBright, style = MaterialTheme.typography.bodyMedium)
    }
  }
}

@Composable
private fun Problem(text: String) {
  Row(
    Modifier.fillMaxWidth()
      .background(Palette.redDark, RoundedCornerShape(20.dp))
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .semantics { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(12.dp),
  ) {
    LopaIcon(R.drawable.ic_cloud, 20.dp, Palette.red)
    Text(text, color = Palette.text, style = MaterialTheme.typography.bodyMedium)
  }
}

@get:StringRes
private val SyncProblem.whileConnecting
  get() =
    when (this) {
      SyncProblem.BAD_ADDRESS -> R.string.problem_address
      SyncProblem.UNREACHABLE -> R.string.problem_unreachable
      SyncProblem.WRONG_TOKEN -> R.string.problem_token
      SyncProblem.NOT_LOPA -> R.string.problem_not_lopa
      SyncProblem.SERVER_TROUBLE -> R.string.problem_server
    }

@get:StringRes
private val SyncProblem.later
  get() =
    when (this) {
      SyncProblem.UNREACHABLE -> R.string.problem_unreachable_later
      SyncProblem.WRONG_TOKEN -> R.string.problem_token_later
      else -> whileConnecting
    }

private fun plainKeyboard(type: KeyboardType, action: ImeAction) =
  KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, type, action)

@Preview(name = "belum", widthDp = 412, heightDp = 915)
@Composable
private fun NotConnectedPreview() = LopaTheme { SyncScreen(SyncStatus(), SyncWork(), 0) }

@Preview(name = "gagal", widthDp = 412, heightDp = 915)
@Composable
private fun FailedPreview() = LopaTheme {
  SyncScreen(SyncStatus(), SyncWork(problem = SyncProblem.WRONG_TOKEN), 0)
}

@Preview(name = "terkirim", widthDp = 412, heightDp = 915)
@Composable
private fun SentPreview() = LopaTheme {
  SyncScreen(SyncStatus("https://lopa.contoh.com", 1_767_120_000_000), SyncWork(canRestore = 12), 0)
}

@Preview(name = "menunggu", widthDp = 412, heightDp = 915)
@Composable
private fun WaitingPreview() = LopaTheme {
  SyncScreen(
    SyncStatus("https://lopa.contoh.com", 1_767_120_000_000, SyncProblem.UNREACHABLE),
    SyncWork(Doing.RESTORING, 7, 12),
    3,
  )
}
