package com.vishal.max

import android.content.Context
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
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
        if (apiKey.isEmpty()) {
            withContext(Dispatchers.Main) {
                onSpeakingChanged(false)
                onDone()
            }
            return
        }

        try {
            val audioBytes = withContext(Dispatchers.IO) {
                fetchCartesiaAudio(apiKey, prefs.cartesiaVoiceId, cleanText)
            }

            if (audioBytes == null || audioBytes.isEmpty()) {
                withContext(Dispatchers.Main) {
                    onSpeakingChanged(false)
                    onDone()
                }
                return
            }

            withContext(Dispatchers.Main) {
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
                        onDone()
                        true
                    }
                    prepareAsync()
                }
            }
        } catch (_: Exception) {
            withContext(Dispatchers.Main) {
                onSpeakingChanged(false)
                releasePlayer()
                onDone()
            }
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
