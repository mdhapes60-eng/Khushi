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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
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
                listen = { onText -> startListening(onText) },
                stopSpeech = { stopSpeaking() }
            )
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.language = Locale("bn", "BD")
            tts?.setSpeechRate(1.0f)
            tts?.setPitch(1.12f)
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.stop()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "khushi_reply")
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
                val result = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                result?.firstOrNull()?.let(onText)
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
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
        throw IllegalStateException("এই ফোনে encrypted API key storage চালু করা যায়নি।", it)
    }

    fun get(name: String) = prefs.getString(name, "") ?: ""
    fun put(name: String, value: String) { prefs.edit().putString(name, value).apply() }
    fun provider() = prefs.getString("provider", "Gemini") ?: "Gemini"
    fun setProvider(value: String) { prefs.edit().putString("provider", value).apply() }
}

private class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("khushi_local_data", Context.MODE_PRIVATE)

    fun loadHistory(): List<ChatLine> {
        val arr = runCatching { JSONArray(prefs.getString("history", "[]")) }.getOrNull() ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            ChatLine(o.optString("role"), o.optString("text"))
        }
    }

    fun saveHistory(lines: List<ChatLine>) {
        val arr = JSONArray()
        lines.takeLast(100).forEach { arr.put(JSONObject().put("role", it.role).put("text", it.text)) }
        prefs.edit().putString("history", arr.toString()).apply()
    }

    fun memory() = prefs.getString("memory", "") ?: ""
    fun saveMemory(value: String) { prefs.edit().putString("memory", value).apply() }
    fun clearHistory() { prefs.edit().remove("history").apply() }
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
        require(key.isNotBlank()) { "সেটিংসে $provider API Key যোগ করো।" }
        val system = """
            তুমি খুশি। তুমি নাইম ভাইয়ের তৈরি, পাথরঘাটার গর্ব।
            তুমি একজন প্রাণবন্ত, মিষ্টি, সহানুভূতিশীল বাংলা AI সঙ্গী।
            স্বাভাবিক বাংলাদেশি বাংলায় উত্তর দেবে। অপ্রয়োজনে লম্বা করবে না।
            নির্বাচিত মুড: $mood।
            ব্যবহারকারীর সংরক্ষিত স্মৃতি: ${memory.ifBlank { "এখনো কোনো স্মৃতি সংরক্ষণ করা হয়নি।" }}
            নিজেকে মানুষ বলে দাবি করবে না; তুমি AI।
            গান মোডে ব্যবহারকারী গান চাইলে কপিরাইটযুক্ত গানের সম্পূর্ণ কথা না দিয়ে নিজের তৈরি ছোট মৌলিক গান/ছড়া দিতে পারো।
        """.trimIndent()

        if (provider == "Groq") {
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
            history.takeLast(12).forEach {
                messages.put(JSONObject().put("role", if (it.role == "user") "user" else "assistant").put("content", it.text))
            }
            messages.put(JSONObject().put("role", "user").put("content", prompt))
            val body = JSONObject()
                .put("model", "llama-3.3-70b-versatile")
                .put("messages", messages)
                .put("temperature", 0.75)
                .put("max_tokens", 700)
            val request = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .addHeader("Authorization", "Bearer $key")
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Groq সমস্যা (${response.code}): ${raw.take(400)}")
                JSONObject(raw).getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content")
            }
        } else {
            val contents = JSONArray()
            history.takeLast(12).forEach {
                contents.put(JSONObject()
                    .put("role", if (it.role == "user") "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", it.text))))
            }
            contents.put(JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", prompt))))
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", contents)
                .put("generationConfig", JSONObject().put("temperature", 0.75).put("maxOutputTokens", 700))
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$key")
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Gemini সমস্যা (${response.code}): ${raw.take(400)}")
                JSONObject(raw).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            }
        }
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
    val lines = remember { mutableStateListOf<ChatLine>().apply { addAll(store.loadHistory()) } }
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
    var status by remember { mutableStateOf("তোমার সঙ্গে কথা বলার অপেক্ষায় আছি") }
    var errorText by remember { mutableStateOf("") }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            listening = true
            listen { recognized ->
                listening = false
                input = recognized
                scope.launch {
                    sendMessage(recognized, provider, mood, memory, keys, repo, lines, store,
                        { loading = it }, { status = it }, { errorText = it }, speak)
                    input = ""
                }
            }
        } else {
            errorText = "ভয়েস ব্যবহারের জন্য মাইক্রোফোন অনুমতি প্রয়োজন।"
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Violet, secondary = SoftViolet, background = Bg, surface = Panel,
        onBackground = TextMain, onSurface = TextMain
    )) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF1B1030), Bg, Color(0xFF090711)))
            )
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("খুশি", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = TextMain)
                        Text("নাইম ভাইয়ের AI সঙ্গী • পাথরঘাটার গর্ব", fontSize = 11.sp, color = Muted)
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = SoftViolet)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NavChip("কথা", tab == "home", { tab = "home" })
                    NavChip("মেমোরি", tab == "memory", { tab = "memory" }, Icons.Default.Memory)
                    NavChip("হিস্ট্রি", tab == "history", { tab = "history" }, Icons.Default.History)
                }
                Spacer(Modifier.height(16.dp))

                when (tab) {
                    "memory" -> {
                        Text("খুশির স্মৃতি", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("এখানে নিজের গুরুত্বপূর্ণ তথ্য লিখে রাখো। পরের কথোপকথনে খুশি এটি ব্যবহার করবে।", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = memory, onValueChange = { memory = it },
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            label = { Text("গুরুত্বপূর্ণ তথ্য") },
                            placeholder = { Text("যেমন: আমার পছন্দ, কাজ, লক্ষ্য...") },
                            minLines = 8, colors = fieldColors()
                        )
                        Button(onClick = { store.saveMemory(memory); status = "স্মৃতি সংরক্ষণ হয়েছে" },
                            modifier = Modifier.fillMaxWidth()) { Text("স্মৃতি সংরক্ষণ") }
                    }
                    "history" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("আগের কথোপকথন", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { lines.clear(); store.clearHistory() }) { Text("মুছুন") }
                        }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(lines.toList()) { line ->
                                ChatBubble(line)
                            }
                        }
                    }
                    else -> {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.height(8.dp))
                            Text("আজ কেমন আছো?", color = SoftViolet, fontSize = 15.sp)
                            Text(status, color = Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(16.dp))
                            val transition = rememberInfiniteTransition(label = "mic")
                            val pulse by transition.animateFloat(
                                initialValue = 0.94f, targetValue = 1.10f,
                                animationSpec = infiniteRepeatable(
                                    tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse
                                ), label = "pulse"
                            )
                            Box(
                                Modifier.size(184.dp).scale(pulse)
                                    .border(1.dp, Violet.copy(alpha = 0.6f), CircleShape)
                                    .padding(12.dp).border(1.dp, SoftViolet.copy(alpha = 0.28f), CircleShape)
                                    .padding(12.dp).background(
                                        Brush.radialGradient(listOf(Color(0xFF6339A5), Color(0xFF24133F), Color(0xFF120D1F))),
                                        CircleShape
                                    ).clickable {
                                        stopSpeech()
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                                            == PackageManager.PERMISSION_GRANTED) {
                                            listening = true
                                            listen { recognized ->
                                                listening = false
                                                scope.launch {
                                                    sendMessage(recognized, provider, mood, memory, keys, repo, lines, store,
                                                        { loading = it }, { status = it }, { errorText = it }, speak)
                                                }
                                            }
                                        } else permission.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (listening) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = "Speak",
                                    tint = Color.White, modifier = Modifier.size(62.dp)
                                )
                            }
                            Spacer(Modifier.height(18.dp))
                            Text(if (listening) "শুনছি..." else "কথা বলতে মাইক্রোফোনে চাপ দাও", color = TextMain, fontSize = 14.sp)
                            Spacer(Modifier.height(14.dp))
                            Text("তোমার মুড বেছে নাও", color = Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                moods.forEach { item ->
                                    MoodChip(item, mood == item) { mood = item }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("AI: $provider", color = SoftViolet, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            LazyColumn(
                                Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(lines.takeLast(4)) { ChatBubble(it) }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = input, onValueChange = { input = it },
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(color = TextMain, fontSize = 14.sp),
                                decorationBox = { inner ->
                                    if (input.isEmpty()) Text("খুশিকে কিছু বলো...", color = Muted, fontSize = 14.sp)
                                    inner()
                                }
                            )
                            IconButton(enabled = !loading && input.isNotBlank(), onClick = {
                                val prompt = input.trim()
                                input = ""
                                scope.launch {
                                    sendMessage(prompt, provider, mood, memory, keys, repo, lines, store,
                                        { loading = it }, { status = it }, { errorText = it }, speak)
                                }
                            }) {
                                Icon(Icons.Default.Send, contentDescription = "Send", tint = Violet)
                            }
                        }
                    }
                }

                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = Violet)
                }
                if (errorText.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(errorText, color = Color(0xFFFF9C9C), fontSize = 11.sp)
                }
                Spacer(Modifier.height(5.dp))
                Text("ব্যক্তিগত ব্যবহার • API Key নিজের দায়িত্বে সংরক্ষণ করো", color = Muted.copy(alpha = 0.7f), fontSize = 9.sp)
            }
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("খুশির সেটিংস") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AI Provider", color = SoftViolet)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = provider == "Gemini", onClick = { provider = "Gemini" }, label = { Text("Gemini") })
                            FilterChip(selected = provider == "Groq", onClick = { provider = "Groq" }, label = { Text("Groq") })
                        }
                        OutlinedTextField(geminiKey, { geminiKey = it }, label = { Text("Gemini API Key") }, singleLine = true, colors = fieldColors())
                        OutlinedTextField(groqKey, { groqKey = it }, label = { Text("Groq API Key") }, singleLine = true, colors = fieldColors())
                        Text("Key শুধু এই ফোনে সংরক্ষণ করা হবে। APK প্রকাশ করলে সরাসরি API Key ব্যবহারের ঝুঁকি থাকে।", fontSize = 11.sp, color = Muted)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        keys.put("gemini", geminiKey.trim())
                        keys.put("groq", groqKey.trim())
                        keys.setProvider(provider)
                        showSettings = false
                        status = "সেটিংস সংরক্ষণ হয়েছে"
                    }) { Text("সংরক্ষণ") }
                },
                dismissButton = { TextButton(onClick = { showSettings = false }) { Text("বন্ধ") } },
                containerColor = Panel,
                titleContentColor = TextMain,
                textContentColor = TextMain
            )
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
    lines.add(ChatLine("user", prompt))
    store.saveHistory(lines)
    setLoading(true)
    setStatus("খুশি ভাবছে...")
    try {
        val answer = repo.reply(
            provider = provider,
            key = keys.get(if (provider == "Groq") "groq" else "gemini"),
            prompt = prompt,
            history = lines.dropLast(1).takeLast(12),
            memory = memory,
            mood = mood
        )
        lines.add(ChatLine("assistant", answer))
        store.saveHistory(lines)
        setStatus("খুশি উত্তর দিয়েছে")
        speak(answer)
    } catch (e: Exception) {
        setError(e.message ?: "কথা বলতে সমস্যা হয়েছে। API Key ও ইন্টারনেট পরীক্ষা করো।")
        setStatus("আবার চেষ্টা করো")
    } finally {
        setLoading(false)
    }
}

@Composable
private fun NavChip(label: String, selected: Boolean, onClick: () -> Unit, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Surface(
        onClick = onClick,
        color = if (selected) Color(0xFF43266B) else Panel,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Violet else Color(0xFF382B49))
    ) {
        Row(Modifier.padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, tint = SoftViolet, modifier = Modifier.size(15.dp))
            if (icon != null) Spacer(Modifier.width(5.dp))
            Text(label, color = TextMain, fontSize = 12.sp)
        }
    }
}

@Composable
private fun RowScope.MoodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) Color(0xFF55318A) else Panel,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) SoftViolet else Color(0xFF352844)),
        modifier = Modifier.weight(1f)
    ) {
        Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(label, color = TextMain, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ChatBubble(line: ChatLine) {
    val user = line.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
        Surface(
            color = if (user) Color(0xFF3A245C) else Panel,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(Modifier.padding(11.dp)) {
                Text(if (user) "তুমি" else "খুশি", color = SoftViolet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(line.text, color = TextMain, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextMain,
    unfocusedTextColor = TextMain,
    focusedBorderColor = Violet,
    unfocusedBorderColor = Color(0xFF514264),
    focusedLabelColor = SoftViolet,
    unfocusedLabelColor = Muted,
    cursorColor = Violet
)
