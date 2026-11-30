
package com.sqnayem.khushi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Bg = Color(0xFF090711)
private val Panel = Color(0xFF171225)
private val Violet = Color(0xFF9B6BFF)
private val SoftViolet = Color(0xFFC8AEFF)
private val TextMain = Color(0xFFF6F0FF)
private val Muted = Color(0xFFB6A9C9)

private val moods = listOf("মিষ্টি", "অভিমানী", "রাগী", "আবেগময়", "গান")

data class ChatLine(val role: String, val text: String)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        setContent {
            KhushiApp(
                context = this,
                speak = { speak(it) },
                listen = { callback -> startListening(callback) },
                stopSpeech = { stopSpeaking() }
            )
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            val result = tts?.setLanguage(Locale("bn", "BD"))
            tts?.setSpeechRate(1.0f)
            tts?.setPitch(1.12f)
        }
    }

    private fun speak(text: String) {
        if (ttsReady && text.isNotBlank()) {
            tts?.stop()
            tts?.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "khushi_reply"
            )
        }
    }

    private fun stopSpeaking() {
        tts?.stop()
    }

    private fun startListening(onText: (String) -> Unit) {
        stopSpeaking()

        if (!SpeechRecognizer.isRecognitionAvailable(this)) return

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {}

            override fun onResults(results: Bundle?) {
                val result = results?.getStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION
                )
                result?.firstOrNull()?.let(onText)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }

        speechRecognizer?.startListening(intent)
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

private class SecureKeys(context: Context) {

    private val prefs = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            "khushi_secure_keys",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        throw IllegalStateException(
            "এই ফোনে encrypted API key storage চালু করা যায়নি।",
            it
        )
    }

    fun get(name: String): String =
        prefs.getString(name, "") ?: ""

    fun put(name: String, value: String) {
        prefs.edit().putString(name, value).apply()
    }

    fun provider(): String =
        prefs.getString("provider", "Gemini") ?: "Gemini"

    fun setProvider(value: String) {
        prefs.edit().putString("provider", value).apply()
    }
}

private class LocalStore(context: Context) {

    private val prefs = context.getSharedPreferences(
        "khushi_local_data",
        Context.MODE_PRIVATE
    )

    fun loadHistory(): List<ChatLine> {
        val arr = runCatching {
            JSONArray(prefs.getString("history", "[]"))
        }.getOrNull() ?: JSONArray()

        return (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            ChatLine(
                obj.optString("role"),
                obj.optString("text")
            )
        }
    }

    fun saveHistory(lines: List<ChatLine>) {
        val arr = JSONArray()

        lines.takeLast(100).forEach {
            arr.put(
                JSONObject()
                    .put("role", it.role)
                    .put("text", it.text)
            )
        }

        prefs.edit().putString("history", arr.toString()).apply()
    }

    fun memory(): String =
        prefs.getString("memory", "") ?: ""

    fun saveMemory(value: String) {
        prefs.edit().putString("memory", value).apply()
    }

    fun clearHistory() {
        prefs.edit().remove("history").apply()
    }
}

private class AiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(65, TimeUnit.SECONDS)
        .build()

    suspend fun reply(
        provider: String,
        key: String,
        prompt: String,
        history: List<ChatLine>,
        memory: String,
        mood: String
    ): String = withContext(Dispatchers.IO) {

        require(key.isNotBlank()) {
            "সেটিংসে $provider API Key যোগ করো।"
        }

        val system = """
            তুমি খুশি। তুমি নাইম ভাইয়ের তৈরি, পাথরঘাটার গর্ব।
            তুমি একজন প্রাণবন্ত, মিষ্টি, সহানুভূতিশীল বাংলা AI সঙ্গী।
            স্বাভাবিক বাংলাদেশি বাংলায় উত্তর দেবে।
            অপ্রয়োজনে উত্তর লম্বা করবে না।
            নির্বাচিত মুড: $mood।
            ব্যবহারকারীর সংরক্ষিত স্মৃতি:
            ${memory.ifBlank { "এখনো কোনো স্মৃতি সংরক্ষণ করা হয়নি।" }}
            নিজেকে মানুষ বলে দাবি করবে না; তুমি AI।
            গান মোডে নিজের তৈরি ছোট মৌলিক গান বা ছড়া দিতে পারো।
            কপিরাইটযুক্ত গানের সম্পূর্ণ কথা দেবে না।
        """.trimIndent()

        if (provider == "Groq") {
            val messages = JSONArray()
                .put(
                    JSONObject()
                        .put("role", "system")
                        .put("content", system)
                )

            history.takeLast(12).forEach {
                messages.put(
                    JSONObject()
                        .put(
                            "role",
                            if (it.role == "user") "user" else "assistant"
                        )
                        .put("content", it.text)
                )
            }

            messages.put(
                JSONObject()
                    .put("role", "user")
                    .put("content", prompt)
            )

            val body = JSONObject()
                .put("model", "llama-3.3-70b-versatile")
                .put("messages", messages)
                .put("temperature", 0.75)
                .put("max_tokens", 700)

            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $key")
                .addHeader("Content-Type", "application/json")
                .post(
                    body.toString().toRequestBody(
                        "application/json".toMediaType()
                    )
                )
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    error("Groq সমস্যা (${response.code}): ${raw.take(400)}")
                }

                JSONObject(raw)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }

        } else {
            val contents = JSONArray()

            history.takeLast(12).forEach {
                contents.put(
                    JSONObject()
                        .put(
                            "role",
                            if (it.role == "user") "user" else "model"
                        )
                        .put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", it.text)
                            )
                        )
                )
            }

            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put("text", prompt)
                        )
                    )
            )

            val body = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put("text", system)
                        )
                    )
                )
                .put("contents", contents)
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("temperature", 0.75)
                        .put("maxOutputTokens", 700)
                )

            val request = Request.Builder()
                .url(
                    "https://generativelanguage.googleapis.com/v1beta/models/" +
                        "gemini-2.5-flash:generateContent?key=$key"
                )
                .addHeader("Content-Type", "application/json")
                .post(
                    body.toString().toRequestBody(
                        "application/json".toMediaType()
                    )
                )
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()

                if (!response.isSuccessful) {
                    error("Gemini সমস্যা (${response.code}): ${raw.take(400)}")
                }

                JSONObject(raw)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
            }
        }
    }
}

private suspend fun sendMessage(
    prompt: String,
    provider: String,
    mood: String,
    memory: String,
    keys: SecureKeys,
    repo: AiRepository,
    lines: MutableList<ChatLine>,
    store: LocalStore,
    setLoading: (Boolean) -> Unit,
    setStatus: (String) -> Unit,
    setError: (String) -> Unit,
    speak: (String) -> Unit
) {
    if (prompt.isBlank()) return

    setError("")
    setLoading(true)
    setStatus("খুশি ভাবছে...")

    lines.add(ChatLine("user", prompt))
    store.saveHistory(lines)

    try {
        val key = keys.get(
            if (provider == "Groq") "groq" else "gemini"
        )

        val answer = repo.reply(
            provider = provider,
            key = key,
            prompt = prompt,
            history = lines.dropLast(1),
            memory = memory,
            mood = mood
        )

        lines.add(ChatLine("assistant", answer))
        store.saveHistory(lines)
        setStatus("খুশি তোমার কথা শুনছে ❤️")
        speak(answer)

    } catch (e: Exception) {
        val message = e.message ?: "অজানা সমস্যা হয়েছে।"
        setError(message)
        setStatus("আবার চেষ্টা করো")
        lines.add(
            ChatLine(
                "assistant",
                "দুঃখিত, এখন উত্তর দিতে সমস্যা হচ্ছে। $message"
            )
        )
        store.saveHistory(lines)

    } finally {
        setLoading(false)
    }
}

@Composable
private fun KhushiApp(
    context: Context,
    speak: (String) -> Unit,
    listen: ((String) -> Unit) -> Unit,
    stopSpeech: () -> Unit
) {
    val keys = remember { SecureKeys(context) }
    val store = remember { LocalStore(context) }
    val repo = remember { AiRepository() }
    val scope = rememberCoroutineScope()

    val lines = remember {
        mutableStateListOf<ChatLine>().apply {
            addAll(store.loadHistory())
        }
    }

    var provider by remember { mutableStateOf(keys.provider()) }
    var mood by remember { mutableStateOf(moods.first()) }
    var tab by remember { mutableStateOf("home") }
    var input by remember { mutableStateOf("") }
    var memory by remember { mutableStateOf(store.memory()) }
    var geminiKey by remember { mutableStateOf(keys.get("gemini")) }
    var groqKey by remember { mutableStateOf(keys.get("groq")) }
    var showSettings by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var status by remember {
        mutableStateOf("তোমার সঙ্গে কথা বলার অপেক্ষায় আছি")
    }
    var errorText by remember { mutableStateOf("") }

    fun submitMessage(message: String) {
        if (message.isBlank() || loading) return

        scope.launch {
            sendMessage(
                message,
                provider,
                mood,
                memory,
                keys,
                repo,
                lines,
                store,
                { loading = it },
                { status = it },
                { errorText = it },
                speak
            )
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                listening = true
                listen { recognized ->
                    listening = false
                    input = recognized
                    submitMessage(recognized)
                    input = ""
                }
            } else {
                errorText = "ভয়েস ব্যবহারের জন্য মাইক্রোফোন অনুমতি প্রয়োজন।"
            }
        }

    fun startVoice() {
        stopSpeech()

        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            listening = true
            listen { recognized ->
                listening = false
                input = recognized
                submitMessage(recognized)
                input = ""
            }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Violet,
            secondary = SoftViolet,
            background = Bg,
            surface = Panel,
            onBackground = TextMain,
            onSurface = TextMain
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1B1030),
                            Bg,
                            Color(0xFF090711)
                        )
                    )
                )
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "খুশি",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMain
                        )
                        Text(
                            "নাইম ভাইয়ের AI সঙ্গী • পাথরঘাটার গর্ব",
                            fontSize = 11.sp,
                            color = Muted
                        )
                    }

                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = SoftViolet
                        )
                    }
                }}

 
