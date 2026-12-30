package com.lopa.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lopa.app.LopaApp
import com.lopa.app.R
import com.lopa.app.data.Split
import com.lopa.app.ui.theme.LopaTheme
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

  SettingsScreen(
    autoPause = autoPause,
    voice = voice,
    voiceState = voiceState,
    onAutoPause = settings.autoPause::set,
    onVoice = settings.voice::set,
    onTryVoice = { speaker?.say(splitSentence(EXAMPLE)) },
    onInstallVoice = context::installVoice,
    onBack = onBack,
  )
}

@Composable
private fun SettingsScreen(
  autoPause: Boolean,
  voice: Boolean,
  voiceState: VoiceState,
  onAutoPause: (Boolean) -> Unit = {},
  onVoice: (Boolean) -> Unit = {},
  onTryVoice: () -> Unit = {},
  onInstallVoice: () -> Unit = {},
  onBack: () -> Unit = {},
) {
  Column(
    Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
      Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium)
      TextButton(onBack) { Text(stringResource(R.string.back)) }
    }
    Choice(R.string.auto_pause, R.string.auto_pause_detail, autoPause, onAutoPause)
    Choice(R.string.voice, R.string.voice_detail, voice, onVoice)
    if (voiceState == VoiceState.MISSING) {
      Text(stringResource(R.string.voice_missing))
      OutlinedButton(onInstallVoice) { Text(stringResource(R.string.install_voice)) }
    } else {
      OutlinedButton(onTryVoice) { Text(stringResource(R.string.try_voice)) }
    }
  }
}

@Composable
private fun Choice(
  @StringRes title: Int,
  @StringRes detail: Int,
  on: Boolean,
  onChange: (Boolean) -> Unit,
) {
  Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange),
    Arrangement.spacedBy(16.dp),
    Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f)) {
      Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
      Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
    }
    Switch(checked = on, onCheckedChange = null)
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

@Preview(name = "pengaturan", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun SettingsPreview() = LopaTheme {
  Surface { SettingsScreen(autoPause = true, voice = true, voiceState = VoiceState.READY) }
}

@Preview(name = "tanpasuara", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun MissingVoicePreview() = LopaTheme {
  Surface { SettingsScreen(autoPause = false, voice = true, voiceState = VoiceState.MISSING) }
}
