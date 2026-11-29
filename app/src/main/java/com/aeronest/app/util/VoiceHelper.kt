package com.aeronest.app.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** TextToSpeech briefings and SpeechRecognizer Q&A. Recognizer calls must come from the main thread. */
@Singleton
class VoiceHelper @Inject constructor(@ApplicationContext private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: String? = null
    private var recognizer: SpeechRecognizer? = null

    fun speak(text: String, onDone: () -> Unit = {}) {
        if (tts == null) {
            tts = TextToSpeech(context) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    tts?.language = Locale.getDefault()
                    pending?.let { doSpeak(it, onDone) }
                }
                pending = null
            }
            pending = text
        } else if (ttsReady) doSpeak(text, onDone) else pending = text
    }

    private fun doSpeak(text: String, onDone: () -> Unit) {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = onDone()
            @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) = onDone()
        })
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "aeronest_brief")
    }

    fun stopSpeaking() { tts?.stop() }

    val isRecognitionAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(onResult: (String) -> Unit, onError: (String) -> Unit, onListening: () -> Unit = {}) {
        if (!isRecognitionAvailable) { onError("Speech recognition isn't available on this device."); return }
        stopListening()
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onListening()
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (text.isNullOrBlank()) onError("I didn't catch that.") else onResult(text)
            }
            override fun onError(error: Int) = onError(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't catch that."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed."
                    else -> "Voice input failed. Try typing instead."
                },
            )
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            ),
        )
    }

    fun stopListening() {
        recognizer?.destroy()
        recognizer = null
    }

    fun shutdown() {
        stopListening()
        tts?.stop(); tts?.shutdown(); tts = null; ttsReady = false
    }
}
