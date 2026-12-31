package com.lopa.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.backup.BackupStatus
import com.lopa.app.data.Split
import com.lopa.app.settings.Look
import com.lopa.app.settings.Purpose
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.purpose.label
import com.lopa.app.ui.record.isXiaomi
import com.lopa.app.ui.record.openXiaomiAutostart
import com.lopa.app.ui.record.openXiaomiBattery
import com.lopa.app.ui.shoes.ShoeRow
import com.lopa.app.ui.shoes.WornShoe
import com.lopa.app.ui.shoes.previewShoes
import com.lopa.app.ui.shoes.rememberShoes
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.ui.training.StepperRow
import com.lopa.app.voice.Speaker
import com.lopa.app.voice.VoiceState
import com.lopa.app.voice.splitSentence
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@Composable
fun SettingsRoute(
  onPurpose: () -> Unit,
  onShoe: (String?) -> Unit,
  onImport: () -> Unit,
  onBackup: () -> Unit,
  onWidgets: () -> Unit,
  onTour: () -> Unit,
  onBack: () -> Unit,
) {
  val context = LocalContext.current
  val app = context.applicationContext as LopaApp
  val settings = app.settings
  var speaker by remember { mutableStateOf<Speaker?>(null) }
  // Starts again on every visit, so a voice that was just installed is found.
  LifecycleResumeEffect(Unit) {
    speaker = Speaker(context)
    onPauseOrDispose {
      speaker?.close()
      speaker = null
    }
  }
  val autoPause by settings.autoPause.on.collectAsStateWithLifecycle()
  val voice by settings.voice.on.collectAsStateWithLifecycle()
  val voiceState = speaker?.state?.collectAsStateWithLifecycle()?.value ?: VoiceState.LOADING
  val keepScreenOn by settings.keepScreenOn.on.collectAsStateWithLifecycle()
  val weather by settings.weather.on.collectAsStateWithLifecycle()
  val look by settings.look.collectAsStateWithLifecycle()
  val purpose by settings.purpose.collectAsStateWithLifecycle()
  val weightKg by settings.weightKg.collectAsStateWithLifecycle()
  val sync by app.sync.status.collectAsStateWithLifecycle()
  val backup by app.backup.status.collectAsStateWithLifecycle()
  val exporting by app.backup.work.collectAsStateWithLifecycle()
  val recordings by remember { app.store.finished() }.collectAsStateWithLifecycle(emptyList())
  SettingsScreen(
    autoPause = autoPause,
    voice = voice,
    keepScreenOn = keepScreenOn,
    voiceState = voiceState,
    xiaomi = isXiaomi(),
    purpose = purpose,
    weightKg = weightKg,
    onWeight = settings::weigh,
    backupDetail = backupDetail(backup),
    onlyHere = backup.folder == null && sync.address == null && !weather,
    exportDetail = exportDetail(exporting),
    onAutoPause = settings.autoPause::set,
    onVoice = settings.voice::set,
    onKeepScreenOn = settings.keepScreenOn::set,
    onTryVoice = { speaker?.say(splitSentence(EXAMPLE)) },
    onInstallVoice = context::installVoice,
    onAutostart = context::openXiaomiAutostart,
    onBattery = context::openXiaomiBattery,
    onPurpose = onPurpose,
    weather = weather,
    onWeather = {
      settings.weather.set(it)
      app.scope.launch { app.refreshWeather() }
    },
    look = look,
    onLook = settings::show,
    shoes = rememberShoes().orEmpty(),
    onShoe = onShoe,
    onImport = onImport,
    onBackup = onBackup,
    onWidgets = onWidgets,
    onTour = {
      settings.tourSeen.set(false)
      onTour()
    },
    onExport = rememberExportAll().takeIf { recordings.any { it.pointCount > 0 } },
    onBack = onBack,
  )
}

@Composable
private fun SettingsScreen(
  autoPause: Boolean,
  voice: Boolean,
  keepScreenOn: Boolean,
  voiceState: VoiceState,
  xiaomi: Boolean,
  backupDetail: String,
  onlyHere: Boolean = false,
  exportDetail: String = "",
  purpose: Purpose? = null,
  weather: Boolean = false,
  onWeather: (Boolean) -> Unit = {},
  look: Look = Look.DARK,
  onLook: (Look) -> Unit = {},
  shoes: List<WornShoe> = emptyList(),
  onShoe: (String?) -> Unit = {},
  weightKg: Int? = null,
  onWeight: (Int?) -> Unit = {},
  onAutoPause: (Boolean) -> Unit = {},
  onVoice: (Boolean) -> Unit = {},
  onKeepScreenOn: (Boolean) -> Unit = {},
  onTryVoice: () -> Unit = {},
  onInstallVoice: () -> Unit = {},
  onAutostart: () -> Unit = {},
  onBattery: () -> Unit = {},
  onPurpose: () -> Unit = {},
  onImport: () -> Unit = {},
  onBackup: () -> Unit = {},
  onWidgets: () -> Unit = {},
  onTour: () -> Unit = {},
  onExport: (() -> Unit)? = null,
  onBack: () -> Unit = {},
) {
  Column(Modifier.fillMaxSize().background(Palette.ground)) {
    ScreenTitle(
      R.drawable.ic_back,
      stringResource(R.string.back),
      stringResource(R.string.settings),
      onBack,
    )
    Column(
      Modifier.verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
      Arrangement.spacedBy(28.dp),
    ) {
      if (voiceState == VoiceState.MISSING) MissingVoice(onInstallVoice) else KiloVoice(onTryVoice)
      Group(stringResource(R.string.while_recording)) {
        Choice(
          R.drawable.ic_sound,
          stringResource(R.string.voice),
          stringResource(R.string.voice_detail),
          voice,
          onVoice,
        )
        Choice(
          R.drawable.ic_pause,
          stringResource(R.string.auto_pause),
          stringResource(R.string.auto_pause_detail),
          autoPause,
          onAutoPause,
        )
        Choice(
          R.drawable.ic_screen,
          stringResource(R.string.keep_screen_on),
          stringResource(R.string.keep_screen_on_detail),
          keepScreenOn,
          onKeepScreenOn,
        )
      }
      Group(stringResource(R.string.shoes)) {
        shoes.forEach { ShoeRow(it) { onShoe(it.shoe.id) } }
        Open(
          R.drawable.ic_add,
          stringResource(R.string.add_shoe),
          stringResource(R.string.add_shoe_detail),
          { onShoe(null) },
        )
      }
      LookPicker(look, onLook)
      Group(stringResource(R.string.about_you)) {
        // The first tap starts in the middle, from there it is one kilogram at a time.
        StepperRow(
          stringResource(R.string.weight),
          stringResource(R.string.weight_detail),
          weightKg?.let { stringResource(R.string.weight_kg, it) } ?: "–",
          onLess = weightKg?.let { { onWeight((it - 1).takeIf { kg -> kg >= LIGHTEST_KG }) } },
          onMore = { onWeight(((weightKg ?: (FIRST_KG - 1)) + 1).coerceAtMost(HEAVIEST_KG)) },
        )
      }
      Group(stringResource(R.string.data)) {
        Open(
          R.drawable.ic_watch,
          stringResource(R.string.watch),
          stringResource(R.string.watch_detail),
          onImport,
        )
        Open(
          R.drawable.ic_download,
          stringResource(R.string.strava_archive),
          stringResource(R.string.strava_archive_detail),
          onImport,
        )
        if (onExport != null) {
          Open(R.drawable.ic_share, stringResource(R.string.export_gpx), exportDetail, onExport)
        }
        Choice(
          R.drawable.ic_weather,
          stringResource(R.string.weather),
          stringResource(R.string.weather_detail),
          weather,
          onWeather,
        )
        if (onlyHere) {
          Text(
            stringResource(R.string.all_on_phone),
            Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            color = Palette.textSecond,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
      Group {
        Open(R.drawable.ic_upload, stringResource(R.string.backup), backupDetail, onBackup)
        Open(
          R.drawable.ic_home,
          stringResource(R.string.widgets_and_lock_screen),
          stringResource(R.string.widgets_and_lock_screen_detail),
          onWidgets,
        )
        Open(
          R.drawable.ic_flag,
          stringResource(R.string.purpose),
          stringResource(purpose?.label ?: R.string.purpose_none),
          onPurpose,
        )
        Open(
          R.drawable.ic_undo,
          stringResource(R.string.tour_again),
          stringResource(R.string.tour_again_detail),
          onTour,
        )
      }
      if (xiaomi) {
        Group(stringResource(R.string.keep_recording_alive)) {
          Open(
            R.drawable.ic_recording,
            stringResource(R.string.xiaomi_autostart),
            stringResource(R.string.xiaomi_autostart_detail),
            onAutostart,
          )
          Open(
            R.drawable.ic_battery,
            stringResource(R.string.xiaomi_battery),
            stringResource(R.string.xiaomi_battery_detail),
            onBattery,
          )
        }
      }
    }
  }
}

@Composable
private fun backupDetail(status: BackupStatus): String =
  when {
    status.folder == null -> stringResource(R.string.backup_detail)
    status.problem != null -> stringResource(R.string.backup_failed)
    status.lastSavedAtMs != null -> lastBackup(status.lastSavedAtMs)
    else -> stringResource(R.string.first_backup_soon)
  }

/** Kilo says how a kilometre sounds. */
@Composable
private fun KiloVoice(onTry: () -> Unit) {
  val example = splitSentence(EXAMPLE)
  Box(
    Modifier.fillMaxWidth()
      .height(188.dp)
      .clip(RoundedCornerShape(28.dp))
      .background(Palette.run)
      .drawBehind {
        val middle = Offset(size.width - 96.dp.toPx(), size.height + 40.dp.toPx())
        val color = lerp(Palette.run, Palette.onBright, .16f)
        listOf(148, 104, 60).forEach {
          drawCircle(color, it.dp.toPx(), middle, style = Stroke(20.dp.toPx()))
        }
      }
  ) {
    Kilo(
      KiloPose.STANDING,
      Modifier.align(Alignment.BottomEnd).offset(x = 28.dp, y = 14.dp).size(196.dp),
    )
    Column(
      Modifier.fillMaxHeight().padding(20.dp).fillMaxWidth(.62f),
      Arrangement.SpaceBetween,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          stringResource(R.string.kilo_voice),
          color = Palette.onBright,
          style = MaterialTheme.typography.titleLarge,
        )
        Text("“$example”", color = Palette.onBright, style = MaterialTheme.typography.bodyLarge)
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          Modifier.size(48.dp)
            .background(Palette.deep, CircleShape)
            .pressable(onClick = onTry, shape = CircleShape),
          Alignment.Center,
        ) {
          Icon(
            painterResource(R.drawable.ic_play),
            stringResource(R.string.try_voice),
            Modifier.size(20.dp),
            Palette.amber,
          )
        }
        Spacer(
          Modifier.size(132.dp, 40.dp).drawBehind {
            val step = size.width / WAVE.size
            WAVE.forEachIndexed { i, tall ->
              val half = size.height / 2 * tall
              drawLine(
                Palette.onBright,
                Offset(step * (i + .5f), size.height / 2 - half),
                Offset(step * (i + .5f), size.height / 2 + half),
                3.dp.toPx(),
                StrokeCap.Round,
              )
            }
          }
        )
      }
    }
  }
}

private val WAVE =
  listOf(.2f, .5f, .3f, .8f, 1f, .6f, .9f, .4f, .2f, .6f, .9f, .5f, .7f, .3f, .5f, .8f, .4f, .2f)

@Composable
private fun MissingVoice(onInstall: () -> Unit) {
  Column(
    Modifier.fillMaxWidth()
      .background(Palette.surface, RoundedCornerShape(28.dp))
      .padding(20.dp),
    Arrangement.spacedBy(16.dp),
  ) {
    Text(
      stringResource(R.string.voice_missing),
      color = Palette.text,
      style = MaterialTheme.typography.titleMedium,
    )
    BigButton(stringResource(R.string.install_voice), onInstall, height = 56.dp)
  }
}

/** Opens the voice download, or the speech settings on phones without that page. */
private fun Context.installVoice() {
  try {
    startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
  } catch (_: ActivityNotFoundException) {
    try {
      startActivity(Intent("com.android.settings.TTS_SETTINGS"))
    } catch (_: ActivityNotFoundException) {
      startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
    }
  }
}

private const val FIRST_KG = 60
private const val LIGHTEST_KG = 30
private const val HEAVIEST_KG = 200
private val EXAMPLE = Split(km = 4, movingMs = 318_000)

@Preview(name = "pengaturan", widthDp = 412, heightDp = 2000)
@Composable
private fun SettingsPreview() = LopaTheme {
  SettingsScreen(true, voice = true, keepScreenOn = false, VoiceState.READY, xiaomi = true, "Simpan salinan di folder pilihanmu", onlyHere = true, exportDetail = "Semua lari dalam satu file", onExport = {}, shoes = previewShoes)
}

@Preview(name = "tanpasuara", widthDp = 412, heightDp = 640)
@Composable
private fun MissingVoicePreview() = LopaTheme {
  SettingsScreen(false, voice = true, keepScreenOn = true, VoiceState.MISSING, xiaomi = false, "Terakhir hari ini, 06.15")
}
