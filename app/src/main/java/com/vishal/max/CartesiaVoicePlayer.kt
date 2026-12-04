package com.vishal.max

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class CartesiaVoicePlayer(
    private val context: Context,
    private val prefs: MaxPrefs,
    private val onSpeakingChanged: (Boolean) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var ttsReady = false
    private val tts: TextToSpeech by lazy {
        TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale("hi", "IN")
                ttsReady = true
            }
        }
    }

    init {
        try {
            val langResult = tts.setLanguage(Locale("hi", "IN"))
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.language = Locale.US
            }
            ttsReady = true
        } catch (_: Exception) {
            ttsReady = false
        }
    }

    suspend fun speak(text: String, onDone: () -> Unit = {}) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() || prefs.isMuted) {
            withContext(Dispatchers.Main) {
                onSpeakingChanged(false)
                onDone()
            }
            return
        }

        val apiKey = prefs.cartesiaApiKey.trim()
        if (apiKey.isNotEmpty()) {
            try {
                val audioBytes = withContext(Dispatchers.IO) {
                    fetchCartesiaAudio(apiKey, prefs.cartesiaVoiceId, cleanText)
                }

                if (audioBytes != null && audioBytes.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        playMp3Bytes(audioBytes, onDone)
                    }
                    return
                }
            } catch (_: Exception) {
            }
        }

        withContext(Dispatchers.Main) {
            speakWithFallbackTts(cleanText, onDone)
        }
    }

    private fun playMp3Bytes(audioBytes: ByteArray, onDone: () -> Unit) {
        stopPlayback()
        val tempFile = File(context.cacheDir, "max_cartesia_reply.mp3")
        FileOutputStream(tempFile).use { it.write(audioBytes) }

        mediaPlayer = MediaPlayer().apply {
            setDataSource(tempFile.absolutePath)
            setOnPreparedListener { mp ->
                onSpeakingChanged(true)
                mp.start()
            }
            setOnCompletionListener {
                onSpeakingChanged(false)
                releasePlayer()
                onDone()
            }
            setOnErrorListener { _, _, _ ->
                onSpeakingChanged(false)
                releasePlayer()
                speakWithFallbackTts(tempFile.name, onDone)
                true
            }
            prepareAsync()
        }
    }

    private fun speakWithFallbackTts(text: String, onDone: () -> Unit) {
        if (!ttsReady) {
            onSpeakingChanged(false)
            onDone()
            return
        }

        val utteranceId = UUID.randomUUID().toString()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                if (id == utteranceId) {
                    android.os.Handler(context.mainLooper).post { onSpeakingChanged(true) }
                }
            }

            override fun onDone(id: String?) {
                if (id == utteranceId) {
                    android.os.Handler(context.mainLooper).post {
                        onSpeakingChanged(false)
                        onDone()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == utteranceId) {
                    android.os.Handler(context.mainLooper).post {
                        onSpeakingChanged(false)
                        onDone()
                    }
                }
            }
        })

        onSpeakingChanged(true)
        val status = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (status == TextToSpeech.ERROR) {
            onSpeakingChanged(false)
            onDone()
        }
    }

    private fun fetchCartesiaAudio(apiKey: String, voiceId: String, text: String): ByteArray? {
        val bodyJson = JSONObject().apply {
            put("model_id", "sonic-2")
            put("transcript", text)
            put("voice", JSONObject().apply {
                put("mode", "id")
                put("id", voiceId)
            })
            put("output_format", JSONObject().apply {
                put("container", "mp3")
                put("sample_rate", 44100)
                put("bit_rate", 128000)
            })
        }

        val request = Request.Builder()
            .url("https://api.cartesia.ai/tts/bytes")
            .addHeader("X-API-Key", apiKey)
            .addHeader("Cartesia-Version", "2024-06-10")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.bytes()
        }
    }

    fun stopPlayback() {
        onSpeakingChanged(false)
        releasePlayer()
        try {
            tts.stop()
        } catch (_: Exception) {
        }
    }

    private fun releasePlayer() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }
}
