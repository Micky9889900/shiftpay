package com.frostcoregames.shiftpay.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Maps app language tags to speech locales. */
object VoiceLocales {
    fun forLanguage(tag: String): Locale = when (tag.lowercase(Locale.ROOT).substringBefore('-')) {
        "pt" -> Locale("pt", "PT")
        "fr" -> Locale.FRENCH
        "es" -> Locale("es", "ES")
        "ar" -> Locale("ar")
        "de" -> Locale.GERMAN
        "pl" -> Locale("pl", "PL")
        "ro" -> Locale("ro", "RO")
        else -> Locale.US
    }
}

/**
 * Thin wrapper around Android SpeechRecognizer. Must be created and used on the main thread.
 */
class VoiceListener(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onResults: (List<String>) -> Unit,
    private val onError: (Int) -> Unit
) {
    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(locale: Locale) {
        destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { onReady() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { onError(error) }
            override fun onResults(results: Bundle?) {
                onResults(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: emptyList())
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        r.startListening(intent)
    }

    fun destroy() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }
}

/** Spoken confirmations and answers. */
class VoiceSpeaker(context: Context) {
    private var ready = false
    private var pending: Pair<String, Locale>? = null
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) pending?.let { speak(it.first, it.second) }
        pending = null
    }

    fun speak(text: String, locale: Locale) {
        if (!ready) {
            pending = text to locale
            return
        }
        try {
            val res = tts.setLanguage(locale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.US)
            }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "shiftpay_voice")
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        try {
            tts.stop()
            tts.shutdown()
        } catch (_: Exception) {
        }
    }
}
