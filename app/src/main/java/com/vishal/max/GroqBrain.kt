package com.vishal.max

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GroqBrain(private val prefs: MaxPrefs) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun ask(userMessage: String, screenContext: String = ""): String {
        val cleanPrompt = userMessage.trim()
        if (cleanPrompt.isEmpty()) return ""

        val apiKey = prefs.groqApiKey.trim()
        if (apiKey.isEmpty()) {
            return "Pehele profile mein Groq API key set karo ${prefs.userName}."
        }

        return withContext(Dispatchers.IO) {
            try {
                val systemPrompt = buildString {
                    append("Tumhara naam Max hai, ek friendly aur smart Hindi/Hinglish voice assistant. ")
                    append("User ka naam ${prefs.userName} hai. ")
                    append("Jawab hamesha chhota, natural aur bolne ke hisab se aasan rakho. Bina markdown ya emojis ke seedha jawab do. ")
                    if (prefs.memoryNotes.isNotBlank()) {
                        append("User ki yaad rakhne wali baatein: ${prefs.memoryNotes}. ")
                    }
                    if (prefs.isScreenReadingEnabled && screenContext.isNotBlank()) {
                        append("Current screen text: ${screenContext.take(600)}. ")
                    }
                }

                val messages = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", cleanPrompt)
                    })
                }

                val payload = JSONObject().apply {
                    put("model", "openai/gpt-oss-20b")
                    put("messages", messages)
                    put("temperature", 0.7)
                    put("max_tokens", 180)
                }

                val request = Request.Builder()
                    .url("https://api.groq.com/openai/v1/chat/completions")
                    .addHeader("Authorization", "Bearer $apiKey")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                client.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext "Abhi server se jawab nahi aa paya."
                    }
                    val root = JSONObject(rawBody)
                    val choices = root.optJSONArray("choices")
                    val content = choices
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.trim()
                        .orEmpty()

                    content.ifEmpty { "Samajh aaya ${prefs.userName}, main taiyar hoon." }
                }
            } catch (_: Exception) {
                "Network mein dikkat aayi hai, thodi der baad try karo."
            }
        }
    }
}
