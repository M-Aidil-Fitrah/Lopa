package com.lopa.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.backup.BackupProblem
import com.lopa.app.backup.BackupStatus
import com.lopa.app.backup.BackupWork
import com.lopa.app.backup.BackupWork.Doing
import com.lopa.app.backup.TreeFolder
import com.lopa.app.backup.writeAllGpx
import com.lopa.app.data.ActivityType
import com.lopa.app.format.formatCount
import com.lopa.app.format.formatRowDate
import com.lopa.app.format.formatSize
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.recording.nameOf
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun BackupRoute(onServer: () -> Unit, onBack: () -> Unit) {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val backup = app.backup
  val status by backup.status.collectAsStateWithLifecycle()
  val work by backup.work.collectAsStateWithLifecycle()
  val waiting by backup.waiting.collectAsStateWithLifecycle(0)
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(emptyList())
  val server by app.sync.status.collectAsStateWithLifecycle()
  val unsent by app.sync.waiting.collectAsStateWithLifecycle(0)
  DisposableEffect(Unit) { onDispose { backup.forgetResult() } }
  // All of it goes on when this screen closes.
  val pickFolder =
    rememberLauncherForActivityResult(OpenDocumentTree()) { picked ->
      if (picked == null) return@rememberLauncherForActivityResult
      val before = status.folder
      context.holdFolder(picked)
      backup.use("$picked")
      if (before != null && before != "$picked") context.letGoOfFolder(Uri.parse(before))
    }
  val pickBackup =
    rememberLauncherForActivityResult(OpenDocumentTree()) { picked ->
      if (picked == null) return@rememberLauncherForActivityResult
      context.holdFolder(picked)
      app.scope.launch {
        backup.restore("$picked")
        if (backup.status.value.folder != "$picked") context.letGoOfFolder(picked)
      }
    }
  BackupScreen(
    status,
    status.folder?.let { remember(it) { TreeFolder.labelOf(it) } },
    work,
    waiting,
    runs = recordings.count { it.activity == ActivityType.RUN },
    walks = recordings.count { it.activity == ActivityType.WALK },
    serverDetail =
      if (server.address == null) stringResource(R.string.not_connected) else syncTitle(unsent),
    onSave = { app.scope.launch { backup.save() } },
    onFolder = { pickFolder.launch(DOCUMENTS) },
    onServer = onServer,
    onRestore = {
      val folder = status.folder
      if (folder != null && status.canRestore > 0) app.scope.launch { backup.restore(folder) }
      else pickBackup.launch(DOCUMENTS)
    },
    onExport = rememberExportAll().takeIf { recordings.any { it.pointCount > 0 } },
    onBack = onBack,
  )
}

/** Where the folder chooser opens: Android does not let apps have the top of the storage. */
private val DOCUMENTS =
  DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

private const val READ_AND_WRITE =
  Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/** Keeps the right to use a folder after the app closes. */
private fun Context.holdFolder(tree: Uri) =
  contentResolver.takePersistableUriPermission(tree, READ_AND_WRITE)

private fun Context.letGoOfFolder(tree: Uri) {
  try {
    contentResolver.releasePersistableUriPermission(tree, READ_AND_WRITE)
  } catch (_: SecurityException) {
    // It was gone already.
  }
}

/** Asks for a place, and writes all recordings there. */
@Composable
internal fun rememberExportAll(): () -> Unit {
  val app = LocalContext.current.applicationContext as LopaApp
  val pickPlace =
    rememberLauncherForActivityResult(CreateDocument("application/zip")) { place ->
      if (place != null) app.scope.launch { app.exportAll(place) }
    }
  return { pickPlace.launch("lopa-${LocalDate.now()}.zip") }
}

private suspend fun LopaApp.exportAll(place: Uri) =
  backup.export { onProgress ->
    val recordings = store.finished().first().filter { it.pointCount > 0 }
    // "wt" empties a file that is written over.
    val file = contentResolver.openOutputStream(place, "wt") ?: throw IOException("Cannot write $place")
    file.buffered().use {
      writeAllGpx(it, recordings, store::points, resources::nameOf, ZoneId.systemDefault(), onProgress)
    }
    recordings.size
  }

@Composable
private fun BackupScreen(
  status: BackupStatus,
  folder: String?,
  work: BackupWork,
  waiting: Int,
  runs: Int,
  walks: Int,
  serverDetail: String,
  onSave: () -> Unit = {},
  onFolder: () -> Unit = {},
  onServer: () -> Unit = {},
  onRestore: () -> Unit = {},
  onExport: (() -> Unit)? = null,
  onBack: () -> Unit = {},
) {
  Column(Modifier.fillMaxSize().background(Palette.ground).navigationBarsPadding()) {
    ScreenTitle(
      R.drawable.ic_back,
      stringResource(R.string.back),
      stringResource(R.string.backup),
      onBack,
    )
    Column(
      Modifier.verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
      Arrangement.spacedBy(16.dp),
    ) {
      HowItIs(status, work, waiting, runs, walks, onSave, onFolder)
      (work.problem ?: status.problem)?.let { Problem(stringResource(it.text)) }
      Group {
        Open(
          R.drawable.ic_upload,
          stringResource(R.string.folder_on_phone),
          if (folder == null) stringResource(R.string.no_folder)
          else stringResource(R.string.folder_detail, folder),
          onFolder,
        )
        Open(R.drawable.ic_cloud, stringResource(R.string.own_server), serverDetail, onServer)
        Open(
          R.drawable.ic_download,
          stringResource(R.string.restore_backup),
          restoreDetail(status, work),
          onRestore,
        )
        if (onExport != null) {
          Open(R.drawable.ic_share, stringResource(R.string.export_all), exportDetail(work), onExport)
        }
      }
      Text(
        stringResource(R.string.backup_places),
        Modifier.padding(horizontal = 20.dp),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
  }
}

@Composable
private fun HowItIs(
  status: BackupStatus,
  work: BackupWork,
  waiting: Int,
  runs: Int,
  walks: Int,
  onSave: () -> Unit,
  onFolder: () -> Unit,
) {
  val saving = work.doing == Doing.SAVING
  val count = stringResource(R.string.runs_and_walks, formatCount(runs), formatCount(walks))
  val last = status.lastSavedAtMs?.let { lastBackup(it) }
  // On a narrow phone Kilo would stand in front of the button.
  val narrow = LocalConfiguration.current.screenWidthDp < 400
  Box(
    Modifier.fillMaxWidth()
      .heightIn(min = 176.dp)
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.surface)
  ) {
    Kilo(
      when {
        saving -> KiloPose.RUNNING
        status.folder == null || waiting > 0 -> KiloPose.STANDING
        else -> KiloPose.RESTING
      },
      Modifier.align(Alignment.BottomEnd)
        .offset(x = 14.dp, y = if (narrow) 16.dp else 20.dp)
        .size(if (narrow) 116.dp else 144.dp),
    )
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
      Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(
          when {
            saving -> stringResource(R.string.backing_up)
            status.folder == null -> stringResource(R.string.no_backup_yet)
            waiting > 0 || last == null -> stringResource(R.string.waiting_for_backup, waiting)
            else -> stringResource(R.string.all_safe)
          },
          color = Palette.text,
          style = MaterialTheme.typography.titleLarge,
        )
        Column(Modifier.padding(top = 4.dp).fillMaxWidth(.68f)) {
          val lines =
            when {
              saving && work.of > 0 -> listOf(stringResource(R.string.restoring, work.done, work.of))
              status.folder == null -> listOf(count, stringResource(R.string.only_on_this_phone))
              last == null -> listOf(count)
              else -> listOf("$count, ${formatSize(status.bytes)}", last)
            }
          for (line in lines) {
            Text(line, color = Palette.textSecond, style = MaterialTheme.typography.bodyLarge)
          }
        }
      }
      if (status.folder == null) {
        BigButton(stringResource(R.string.pick_folder), onFolder, BUTTON, height = 48.dp)
      } else {
        BigButton(
          stringResource(R.string.back_up_now),
          onSave,
          BUTTON,
          enabled = work.doing == null,
          height = 48.dp,
        )
      }
    }
  }
}

private val BUTTON = Modifier.widthIn(max = 226.dp)

@Composable
internal fun lastBackup(atMs: Long): String {
  val word = stringResource(R.string.today).lowercase()
  val at = formatRowDate(atMs, LocalDate.now(), ZoneId.systemDefault(), word)
  return stringResource(R.string.last_backup, at)
}

@Composable
private fun restoreDetail(status: BackupStatus, work: BackupWork): String =
  when {
    work.doing == Doing.RESTORING -> stringResource(R.string.restoring, work.done, work.of)
    work.restored == 0 -> stringResource(R.string.nothing_to_restore)
    work.restored != null -> stringResource(R.string.restored, work.restored)
    status.canRestore > 0 -> stringResource(R.string.can_restore_from_folder, status.canRestore)
    else -> stringResource(R.string.restore_backup_detail)
  }

@Composable
internal fun exportDetail(work: BackupWork): String =
  when {
    work.doing == Doing.EXPORTING -> stringResource(R.string.restoring, work.done, work.of)
    work.exported != null -> stringResource(R.string.exported, work.exported)
    else -> stringResource(R.string.export_all_detail)
  }

@get:StringRes
private val BackupProblem.text
  get() =
    when (this) {
      BackupProblem.NO_FOLDER -> R.string.folder_gone
      BackupProblem.NOT_WRITTEN -> R.string.backup_not_written
      BackupProblem.NO_BACKUP -> R.string.folder_without_backup
    }

@Preview(name = "aman", widthDp = 412, heightDp = 915)
@Composable
private fun SafePreview() = LopaTheme {
  BackupScreen(
    BackupStatus("a", System.currentTimeMillis(), 38_000_000),
    "Documents/Lopa",
    BackupWork(),
    0,
    runs = 214,
    walks = 61,
    "Belum tersambung",
    onExport = {},
  )
}

@Preview(name = "belumada", widthDp = 375, heightDp = 834)
@Composable
private fun NoBackupPreview() = LopaTheme {
  BackupScreen(BackupStatus(), null, BackupWork(), 0, runs = 0, walks = 0, "Belum tersambung")
}

@Preview(name = "berjalan", widthDp = 412, heightDp = 915)
@Composable
private fun SavingPreview() = LopaTheme {
  BackupScreen(
    BackupStatus("a", 1_767_120_000_000, 38_000_000, canRestore = 12),
    "Documents/Lopa",
    BackupWork(Doing.SAVING, 7, 12),
    12,
    runs = 1_214,
    walks = 61,
    "Semua tersimpan di server",
    onExport = {},
  )
}

@Preview(name = "gagal", widthDp = 412, heightDp = 915)
@Composable
private fun NotSavedPreview() = LopaTheme {
  BackupScreen(
    BackupStatus("a", 1_767_120_000_000, 38_000_000, problem = BackupProblem.NO_FOLDER),
    "Documents/Lopa",
    BackupWork(exported = 275),
    3,
    runs = 214,
    walks = 61,
    "Belum tersambung",
    onExport = {},
  )
}
