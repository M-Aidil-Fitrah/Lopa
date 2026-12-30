package com.lopa.app.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class VoiceState {
  LOADING,
  READY,
  MISSING,
}

/** Says sentences in Indonesian. Music gets quieter meanwhile instead of stopping. */
class Speaker(context: Context) {
  private val audio = context.getSystemService(AudioManager::class.java)
  private val attributes =
    AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
      .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
      .build()
  private val focus =
    AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
      .setAudioAttributes(attributes)
      .build()
  private val current = MutableStateFlow(VoiceState.LOADING)
  private var waiting: String? = null
  @Volatile private var latest = 0
  private val engine = TextToSpeech(context.applicationContext, ::onStarted)

  val state: StateFlow<VoiceState> = current.asStateFlow()

  /** Before the engine is ready, the sentence waits for it. */
  fun say(sentence: String) {
    when (current.value) {
      VoiceState.LOADING -> waiting = sentence
      VoiceState.READY -> speak(sentence)
      VoiceState.MISSING -> Unit
    }
  }

  fun close() {
    engine.shutdown()
    audio.abandonAudioFocusRequest(focus)
  }

  private fun onStarted(status: Int) {
    // A failed start is reported before the engine exists, so do not touch it then.
    if (
      status != TextToSpeech.SUCCESS || engine.setLanguage(INDONESIAN) < TextToSpeech.LANG_AVAILABLE
    ) {
      current.value = VoiceState.MISSING
      return
    }
    engine.setAudioAttributes(attributes)
    engine.setOnUtteranceProgressListener(QuietMusicUntilDone())
    current.value = VoiceState.READY
    waiting?.let(::speak)
    waiting = null
  }

  private fun speak(sentence: String) {
    // Refused during a phone call, for example.
    if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
    val id = (++latest).toString()
    if (engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
      audio.abandonAudioFocusRequest(focus)
    }
  }

  private inner class QuietMusicUntilDone : UtteranceProgressListener() {
    override fun onStart(id: String) = Unit

    override fun onDone(id: String) = release(id)

    override fun onStop(id: String, interrupted: Boolean) = release(id)

    override fun onError(id: String, code: Int) = release(id)

    @Deprecated("Still abstract in the base class")
    override fun onError(id: String) = release(id)

    private fun release(id: String) {
      if (id == latest.toString()) audio.abandonAudioFocusRequest(focus)
    }
  }

  private companion object {
    val INDONESIAN: Locale = Locale.forLanguageTag("id-ID")
  }
}
