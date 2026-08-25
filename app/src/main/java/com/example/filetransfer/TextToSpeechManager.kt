package com.example.filetransfer

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class TextToSpeechManager(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var isInitialized = false

    var onSpeakingStateChanged: ((Boolean) -> Unit)? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.getDefault())
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TTS", "Language not supported")
            } else {
                isInitialized = true
                setupUtteranceListener()
            }
        } else {
            Log.e("TTS", "Initialization failed")
        }
    }

    private fun setupUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                onSpeakingStateChanged?.invoke(true)
            }

            override fun onDone(utteranceId: String?) {
                onSpeakingStateChanged?.invoke(false)
            }

            override fun onError(utteranceId: String?) {
                onSpeakingStateChanged?.invoke(false)
            }
        })
    }

    fun setLanguage(locale: Locale) {
        if (isInitialized) {
            val result = tts?.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TTS", "Language not supported: ${locale.displayName}")
            }
        }
    }

    fun speak(text: String) {
        if (isInitialized && !text.isNullOrBlank()) {
            try {
                val params = Bundle()
                params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "message_id")
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "message_id")
            } catch (e: Exception) {
                Log.e("TTS", "Error during speak: ${e.message}")
            }
        } else {
            Log.e("TTS", "TTS not initialized or text empty")
        }
    }

    fun stop() {
        try {
            tts?.stop()
            onSpeakingStateChanged?.invoke(false)
        } catch (e: Exception) {
            Log.e("TTS", "Error stopping: ${e.message}")
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
            isInitialized = false
        } catch (e: Exception) {
            Log.e("TTS", "Error during shutdown: ${e.message}")
        }
    }
}
