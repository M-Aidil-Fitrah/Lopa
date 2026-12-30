package com.lopa.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.Split
import com.lopa.app.ui.kilo.Kilo
import com.lopa.app.ui.kilo.KiloPose
import com.lopa.app.ui.parts.BigButton
import com.lopa.app.ui.parts.LopaIcon
import com.lopa.app.ui.parts.ScreenTitle
import com.lopa.app.ui.parts.Toggle
import com.lopa.app.ui.parts.pressable
import com.lopa.app.ui.record.isXiaomi
import com.lopa.app.ui.record.openXiaomiAutostart
import com.lopa.app.ui.record.openXiaomiBattery
import com.lopa.app.ui.theme.LopaTheme
import com.lopa.app.ui.theme.Palette
import com.lopa.app.voice.Speaker
import com.lopa.app.voice.VoiceState
import com.lopa.app.voice.splitSentence

@Composable
fun SettingsRoute(onBack: () -> Unit) {
  val context = LocalContext.current
  val settings = (context.applicationContext as LopaApp).settings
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
  SettingsScreen(
    autoPause = autoPause,
    voice = voice,
    keepScreenOn = keepScreenOn,
    voiceState = voiceState,
    xiaomi = isXiaomi(),
    onAutoPause = settings.autoPause::set,
    onVoice = settings.voice::set,
    onKeepScreenOn = settings.keepScreenOn::set,
    onTryVoice = { speaker?.say(splitSentence(EXAMPLE)) },
    onInstallVoice = context::installVoice,
    onAutostart = context::openXiaomiAutostart,
    onBattery = context::openXiaomiBattery,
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
  onAutoPause: (Boolean) -> Unit = {},
  onVoice: (Boolean) -> Unit = {},
  onKeepScreenOn: (Boolean) -> Unit = {},
  onTryVoice: () -> Unit = {},
  onInstallVoice: () -> Unit = {},
  onAutostart: () -> Unit = {},
  onBattery: () -> Unit = {},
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
        Choice(R.drawable.ic_sound, R.string.voice, R.string.voice_detail, voice, onVoice)
        Choice(
          R.drawable.ic_pause,
          R.string.auto_pause,
          R.string.auto_pause_detail,
          autoPause,
          onAutoPause,
        )
        Choice(
          R.drawable.ic_screen,
          R.string.keep_screen_on,
          R.string.keep_screen_on_detail,
          keepScreenOn,
          onKeepScreenOn,
        )
      }
      if (xiaomi) {
        Group(stringResource(R.string.keep_recording_alive)) {
          Open(
            R.drawable.ic_recording,
            R.string.xiaomi_autostart,
            R.string.xiaomi_autostart_detail,
            onAutostart,
          )
          Open(
            R.drawable.ic_battery,
            R.string.xiaomi_battery,
            R.string.xiaomi_battery_detail,
            onBattery,
          )
        }
      }
    }
  }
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

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      title,
      Modifier.semantics { heading() },
      color = Palette.text,
      style = MaterialTheme.typography.titleLarge,
    )
    Column(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Palette.surface)
    ) {
      content()
    }
  }
}

@Composable
private fun Choice(
  @DrawableRes icon: Int,
  @StringRes title: Int,
  @StringRes detail: Int,
  on: Boolean,
  onChange: (Boolean) -> Unit,
) {
  Line(icon, title, detail, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) {
    Toggle(on)
  }
}

@Composable
private fun Open(
  @DrawableRes icon: Int,
  @StringRes title: Int,
  @StringRes detail: Int,
  onOpen: () -> Unit,
) {
  Line(icon, title, detail, Modifier.clickable(role = Role.Button, onClick = onOpen)) {
    LopaIcon(R.drawable.ic_chevron, 20.dp, Palette.textSecond)
  }
}

@Composable
private fun Line(
  @DrawableRes icon: Int,
  @StringRes title: Int,
  @StringRes detail: Int,
  modifier: Modifier,
  end: @Composable () -> Unit,
) {
  Row(
    modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
  ) {
    LopaIcon(icon, 22.dp, Palette.amber)
    Column(Modifier.weight(1f)) {
      Text(
        stringResource(title),
        color = Palette.text,
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        stringResource(detail),
        color = Palette.textSecond,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    end()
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

private val EXAMPLE = Split(km = 4, movingMs = 318_000)

@Preview(name = "pengaturan", widthDp = 412, heightDp = 915)
@Composable
private fun SettingsPreview() = LopaTheme {
  SettingsScreen(true, voice = true, keepScreenOn = false, VoiceState.READY, xiaomi = true)
}

@Preview(name = "tanpasuara", widthDp = 412, heightDp = 640)
@Composable
private fun MissingVoicePreview() = LopaTheme {
  SettingsScreen(false, voice = true, keepScreenOn = true, VoiceState.MISSING, xiaomi = false)
}
