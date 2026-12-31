package com.zaid.ai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val CardDark = Color(0xFF252525)
private val Gold = Color(0xFFD6AE55)
private val White = Color(0xFFF5F5F5)

private const val PREFS_NAME = "zaid_ai_prefs"
private const val KEY_PROVIDER = "provider"
private const val KEY_API_KEY = "api_key"
private const val KEY_MODEL = "model"
private const val KEY_ENDPOINT = "endpoint"
private const val KEY_SYSTEM_PROMPT = "system_prompt"
private const val KEY_SESSIONS = "chat_sessions_json"

private const val PROVIDER_GEMINI = "gemini"
private const val PROVIDER_OPENAI = "openai"

private const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
private const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
private const val DEFAULT_OPENAI_ENDPOINT = "https://api.openai.com/v1/chat/completions"

private const val DEFAULT_SYSTEM_PROMPT =
    "أنت زايد (ZAID AI)، مساعد ذكي شخصي. أجب بوضوح واحترافية وباللغة العربية ما لم يطلب المستخدم لغة أخرى."

private const val WELCOME_MESSAGE = "مرحباً! أنا زايد، مساعدك الذكي. كيف أستطيع مساعدتك اليوم؟"

data class ChatLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val fromUser: Boolean
)

data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "محادثة جديدة",
    val messages: List<ChatLine> = listOf(ChatLine(text = WELCOME_MESSAGE, fromUser = false)),
    val updatedAt: Long = System.currentTimeMillis()
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ZaidAiApp() }
    }
}

@Composable
fun ZaidAiApp() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    var provider by remember { mutableStateOf(prefs.getString(KEY_PROVIDER, PROVIDER_GEMINI) ?: PROVIDER_GEMINI) }
    var apiKey by remember { mutableStateOf(prefs.getString(KEY_API_KEY, "") ?: "") }
    var model by remember {
        mutableStateOf(
            prefs.getString(KEY_MODEL, DEFAULT_GEMINI_MODEL)?.let {
                if (it == "gemini-2.5-flash") DEFAULT_GEMINI_MODEL else it
            } ?: DEFAULT_GEMINI_MODEL
        )
    }
    var endpoint by remember {
        mutableStateOf(prefs.getString(KEY_ENDPOINT, DEFAULT_OPENAI_ENDPOINT) ?: DEFAULT_OPENAI_ENDPOINT)
    }
    var systemPrompt by remember {
        mutableStateOf(prefs.getString(KEY_SYSTEM_PROMPT, DEFAULT_SYSTEM_PROMPT) ?: DEFAULT_SYSTEM_PROMPT)
    }

    val sessions = remember {
        mutableStateListOf<ChatSession>().apply {
            val loaded = loadSessions(prefs.getString(KEY_SESSIONS, null))
            if (loaded.isEmpty()) add(ChatSession()) else addAll(loaded)
        }
    }
    var currentSessionId by remember { mutableStateOf(sessions.first().id) }
    val currentSession = sessions.find { it.id == currentSessionId } ?: sessions.first()

    var showSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var speakingMessageId by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Text-to-Speech setup
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = engine?.setLanguage(Locale("ar"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsReady) {
                    engine?.setLanguage(Locale.getDefault())
                    ttsReady = true
                }
            }
        }
        engine
    }
    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    // Voice Input launcher (system speech recognizer, no extra permission needed)
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.firstOrNull()?.trim()
            if (!spokenText.isNullOrEmpty()) {
                input = if (input.isBlank()) spokenText else "$input $spokenText"
            }
        }
    }

    fun persistSessions() {
        prefs.edit().putString(KEY_SESSIONS, saveSessionsJson(sessions)).apply()
    }

    fun updateCurrentMessages(newMessages: List<ChatLine>, newTitle: String? = null) {
        val idx = sessions.indexOfFirst { it.id == currentSession.id }
        if (idx >= 0) {
            val old = sessions[idx]
            sessions[idx] = old.copy(
                title = newTitle ?: old.title,
                messages = newMessages,
                updatedAt = System.currentTimeMillis()
            )
            persistSessions()
        }
    }

    fun startNewSession() {
        tts.stop()
        speakingMessageId = null
        val created = ChatSession()
        sessions.add(0, created)
        currentSessionId = created.id
        persistSessions()
    }

    fun sendQuestion(questionText: String) {
        val question = questionText.trim()
        if (question.isEmpty() || isLoading) return

        if (apiKey.isBlank() && provider == PROVIDER_GEMINI) {
            val updated = currentSession.messages +
                ChatLine(text = question, fromUser = true) +
                ChatLine(
                    text = "يرجى إضافة مفتاح API أولاً من زر الإعدادات (⚙) في الأعلى لتفعيل الذكاء الاصطناعي.",
                    fromUser = false
                )
            updateCurrentMessages(updated)
            input = ""
            showSettings = true
            return
        }

        val isFirstUserMsg = currentSession.messages.none { it.fromUser }
        val updatedTitle = if (isFirstUserMsg) question.take(32) else currentSession.title
        val withUser = currentSession.messages + ChatLine(text = question, fromUser = true)
        updateCurrentMessages(withUser, updatedTitle)
        input = ""
        isLoading = true

        scope.launch {
            val reply = requestAiReply(
                provider = provider,
                apiKey = apiKey.trim(),
                model = model.trim(),
                endpoint = endpoint.trim(),
                systemPrompt = systemPrompt.trim().ifEmpty { DEFAULT_SYSTEM_PROMPT },
                history = withUser
            )
            updateCurrentMessages(withUser + ChatLine(text = reply, fromUser = false), updatedTitle)
            isLoading = false
        }
    }

    fun regenerateLast() {
        if (isLoading) return
        val lastUserIdx = currentSession.messages.indexOfLast { it.fromUser }
        if (lastUserIdx < 0) return
        val trimmedHistory = currentSession.messages.subList(0, lastUserIdx + 1)
        updateCurrentMessages(trimmedHistory)
        isLoading = true

        scope.launch {
            val reply = requestAiReply(
                provider = provider,
                apiKey = apiKey.trim(),
                model = model.trim(),
                endpoint = endpoint.trim(),
                systemPrompt = systemPrompt.trim().ifEmpty { DEFAULT_SYSTEM_PROMPT },
                history = trimmedHistory
            )
            updateCurrentMessages(trimmedHistory + ChatLine(text = reply, fromUser = false))
            isLoading = false
        }
    }

    LaunchedEffect(currentSession.messages.size, isLoading) {
        if (currentSession.messages.isNotEmpty()) {
            listState.animateScrollToItem(currentSession.messages.size - 1)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Black,
            surface = Panel,
            primary = Gold,
            onBackground = White,
            onSurface = White
        )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Black)
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .background(Gold, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Z", color = Black, fontSize = 25.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("ZAID AI", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (apiKey.isNotBlank()) "متصل • ${if (provider == PROVIDER_GEMINI) "Gemini" else "OpenAI"}"
                            else "اضغط ⚙ لإدخال المفتاح",
                            color = White.copy(alpha = .7f),
                            fontSize = 11.sp
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { showHistory = true },
                        modifier = Modifier
                            .size(38.dp)
                            .background(Panel, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.History, contentDescription = "السجل", tint = White)
                    }
                    IconButton(
                        onClick = { startNewSession() },
                        modifier = Modifier
                            .size(38.dp)
                            .background(Panel, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "محادثة جديدة", tint = Gold)
                    }
                    IconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier
                            .size(38.dp)
                            .background(Panel, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = Gold)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick Prompt Chips when starting a fresh chat
            if (currentSession.messages.size <= 1) {
                val quickPrompts = listOf(
                    "لخّص لي هذا النص",
                    "اكتب لي رسالة احترافية",
                    "أفكار لمشروع ناجح",
                    "اشرح لي مفهوماً ببساطة"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEach { prompt ->
                        AssistChip(
                            onClick = {
                                input = prompt
                            },
                            label = { Text(prompt, fontSize = 12.sp, color = White) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = Panel)
                        )
                    }
                }
            }

            // Messages List
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(currentSession.messages, key = { it.id }) { line ->
                    val isLastAi = !line.fromUser && line.id == currentSession.messages.lastOrNull()?.id && currentSession.messages.any { it.fromUser }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (line.fromUser) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            color = if (line.fromUser) Gold.copy(alpha = .18f) else Panel,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.widthIn(max = 320.dp)
                        ) {
                            Text(
                                line.text,
                                color = White,
                                modifier = Modifier.padding(13.dp),
                                fontSize = 15.sp,
                                lineHeight = 22.sp
                            )
                        }

                        if (!line.fromUser) {
                            Row(
                                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(line.text))
                                        Toast.makeText(context, "تم نسخ الرد", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = "نسخ",
                                        tint = White.copy(alpha = .6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                val isSpeakingThis = speakingMessageId == line.id
                                IconButton(
                                    onClick = {
                                        if (isSpeakingThis) {
                                            tts.stop()
                                            speakingMessageId = null
                                        } else if (ttsReady) {
                                            speakingMessageId = line.id
                                            tts.speak(line.text, TextToSpeech.QUEUE_FLUSH, null, line.id)
                                        } else {
                                            Toast.makeText(context, "محرك الصوت غير جاهز", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        if (isSpeakingThis) Icons.Default.Stop else Icons.Default.VolumeUp,
                                        contentDescription = "استماع",
                                        tint = if (isSpeakingThis) Gold else White.copy(alpha = .6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, line.text)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "مشاركة رد ZAID AI"))
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = "مشاركة",
                                        tint = White.copy(alpha = .6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                if (isLastAi && !isLoading) {
                                    IconButton(
                                        onClick = { regenerateLast() },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = "إعادة التوليد",
                                            tint = Gold.copy(alpha = .85f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLoading) {
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(color = Panel, shape = RoundedCornerShape(16.dp)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = Gold,
                                        strokeWidth = 2.dp
                                    )
                                    Text("زايد يفكر...", color = White.copy(alpha = .75f), fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Input Bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Panel, RoundedCornerShape(18.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث الآن...")
                        }
                        runCatching { voiceLauncher.launch(speechIntent) }.onFailure {
                            Toast.makeText(context, "الإدخال الصوتي غير مدعوم على هذا الجهاز", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "إدخال صوتي", tint = Gold)
                }

                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    textStyle = TextStyle(color = White, fontSize = 15.sp),
                    cursorBrush = SolidColor(Gold),
                    maxLines = 4,
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text("اكتب رسالتك أو تحدث...", color = White.copy(alpha = .45f), fontSize = 14.sp)
                        inner()
                    }
                )

                Button(
                    enabled = !isLoading && input.isNotBlank(),
                    onClick = { sendQuestion(input) },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Settings Dialog
        if (showSettings) {
            SettingsDialog(
                initialProvider = provider,
                initialApiKey = apiKey,
                initialModel = model,
                initialEndpoint = endpoint,
                initialSystemPrompt = systemPrompt,
                onDismiss = { showSettings = false },
                onSave = { newProvider, newKey, newModel, newEndpoint, newPrompt ->
                    provider = newProvider
                    apiKey = newKey
                    model = newModel
                    endpoint = newEndpoint
                    systemPrompt = newPrompt
                    prefs.edit()
                        .putString(KEY_PROVIDER, newProvider)
                        .putString(KEY_API_KEY, newKey)
                        .putString(KEY_MODEL, newModel)
                        .putString(KEY_ENDPOINT, newEndpoint)
                        .putString(KEY_SYSTEM_PROMPT, newPrompt)
                        .apply()
                    showSettings = false
                    Toast.makeText(context, "تم حفظ الإعدادات", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // History Dialog
        if (showHistory) {
            HistoryDialog(
                sessions = sessions,
                currentSessionId = currentSession.id,
                onSelect = { selected ->
                    tts.stop()
                    speakingMessageId = null
                    currentSessionId = selected.id
                    showHistory = false
                },
                onNewChat = {
                    startNewSession()
                    showHistory = false
                },
                onDelete = { target ->
                    sessions.removeAll { it.id == target.id }
                    if (sessions.isEmpty()) {
                        sessions.add(ChatSession())
                    }
                    if (currentSessionId == target.id) {
                        currentSessionId = sessions.first().id
                    }
                    persistSessions()
                },
                onDismiss = { showHistory = false }
            )
        }
    }
}

@Composable
private fun HistoryDialog(
    sessions: List<ChatSession>,
    currentSessionId: String,
    onSelect: (ChatSession) -> Unit,
    onNewChat: () -> Unit,
    onDelete: (ChatSession) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = Gold,
        textContentColor = White,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("سجل المحادثات", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                TextButton(onClick = onNewChat) {
                    Text("+ محادثة جديدة", color = Gold, fontWeight = FontWeight.Bold)
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sessions, key = { it.id }) { session ->
                    val isSelected = session.id == currentSessionId
                    Surface(
                        color = if (isSelected) Gold.copy(alpha = .18f) else CardDark,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(session) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    session.title,
                                    color = if (isSelected) Gold else White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${session.messages.size} رسائل",
                                    color = White.copy(alpha = .55f),
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(
                                onClick = { onDelete(session) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "حذف",
                                    tint = White.copy(alpha = .6f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق", color = Gold)
            }
        }
    )
}

@Composable
private fun SettingsDialog(
    initialProvider: String,
    initialApiKey: String,
    initialModel: String,
    initialEndpoint: String,
    initialSystemPrompt: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    var selectedProvider by remember { mutableStateOf(initialProvider) }
    var keyInput by remember { mutableStateOf(initialApiKey) }
    var modelInput by remember { mutableStateOf(initialModel) }
    var endpointInput by remember { mutableStateOf(initialEndpoint) }
    var promptInput by remember { mutableStateOf(initialSystemPrompt) }
    var showKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = Gold,
        textContentColor = White,
        title = { Text("إعدادات ZAID AI", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("اختر المزود:", fontSize = 13.sp, color = White.copy(alpha = .8f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedProvider == PROVIDER_GEMINI,
                        onClick = {
                            selectedProvider = PROVIDER_GEMINI
                            if (modelInput.isBlank() || modelInput == DEFAULT_OPENAI_MODEL) {
                                modelInput = DEFAULT_GEMINI_MODEL
                            }
                        },
                        label = { Text("Gemini") }
                    )
                    FilterChip(
                        selected = selectedProvider == PROVIDER_OPENAI,
                        onClick = {
                            selectedProvider = PROVIDER_OPENAI
                            if (modelInput.isBlank() || modelInput == DEFAULT_GEMINI_MODEL) {
                                modelInput = DEFAULT_OPENAI_MODEL
                            }
                        },
                        label = { Text("OpenAI / خادم خاص") }
                    )
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("مفتاح API (API Key)") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showKey = !showKey }) {
                            Text(if (showKey) "إخفاء" else "إظهار", color = Gold, fontSize = 11.sp)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    label = { Text("اسم النموذج (Model)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedProvider == PROVIDER_OPENAI) {
                    OutlinedTextField(
                        value = endpointInput,
                        onValueChange = { endpointInput = it },
                        label = { Text("رابط الخادم (Endpoint URL)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    label = { Text("تعليمات شخصية زايد (System Prompt)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanModel = modelInput.trim().ifEmpty {
                        if (selectedProvider == PROVIDER_GEMINI) DEFAULT_GEMINI_MODEL else DEFAULT_OPENAI_MODEL
                    }
                    val cleanEndpoint = endpointInput.trim().ifEmpty { DEFAULT_OPENAI_ENDPOINT }
                    val cleanPrompt = promptInput.trim().ifEmpty { DEFAULT_SYSTEM_PROMPT }
                    onSave(selectedProvider, keyInput.trim(), cleanModel, cleanEndpoint, cleanPrompt)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black)
            ) {
                Text("حفظ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = White.copy(alpha = .8f))
            }
        }
    )
}

private fun loadSessions(rawJson: String?): List<ChatSession> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(rawJson)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val msgArr = obj.optJSONArray("messages") ?: JSONArray()
                val msgs = buildList {
                    for (j in 0 until msgArr.length()) {
                        val m = msgArr.getJSONObject(j)
                        add(
                            ChatLine(
                                id = m.optString("id", UUID.randomUUID().toString()),
                                text = m.optString("text", ""),
                                fromUser = m.optBoolean("fromUser", false)
                            )
                        )
                    }
                }
                if (msgs.isNotEmpty()) {
                    add(
                        ChatSession(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            title = obj.optString("title", "محادثة"),
                            messages = msgs,
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())
}

private fun saveSessionsJson(sessions: List<ChatSession>): String {
    val arr = JSONArray()
    sessions.take(30).forEach { session ->
        val msgArr = JSONArray()
        session.messages.takeLast(60).forEach { msg ->
            msgArr.put(
                JSONObject()
                    .put("id", msg.id)
                    .put("text", msg.text)
                    .put("fromUser", msg.fromUser)
            )
        }
        arr.put(
            JSONObject()
                .put("id", session.id)
                .put("title", session.title)
                .put("updatedAt", session.updatedAt)
                .put("messages", msgArr)
        )
    }
    return arr.toString()
}

private suspend fun requestAiReply(
    provider: String,
    apiKey: String,
    model: String,
    endpoint: String,
    systemPrompt: String,
    history: List<ChatLine>
): String = withContext(Dispatchers.IO) {
    try {
        if (provider == PROVIDER_GEMINI) {
            callGemini(apiKey, model.ifEmpty { DEFAULT_GEMINI_MODEL }, systemPrompt, history)
        } else {
            callOpenAiCompatible(
                apiKey = apiKey,
                model = model.ifEmpty { DEFAULT_OPENAI_MODEL },
                endpoint = endpoint.ifEmpty { DEFAULT_OPENAI_ENDPOINT },
                systemPrompt = systemPrompt,
                history = history
            )
        }
    } catch (e: Exception) {
        "حدث خطأ في الاتصال: ${e.localizedMessage ?: "يرجى التحقق من الإنترنت والإعدادات"}"
    }
}

private fun callGemini(
    apiKey: String,
    model: String,
    systemPrompt: String,
    history: List<ChatLine>
): String {
    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        connectTimeout = 20000
        readTimeout = 45000
        doOutput = true
    }

    val contents = JSONArray()
    history.takeLast(16).forEach { line ->
        val role = if (line.fromUser) "user" else "model"
        val parts = JSONArray().put(JSONObject().put("text", line.text))
        contents.put(JSONObject().put("role", role).put("parts", parts))
    }

    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
        .put("contents", contents)

    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }

    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()

    if (code !in 200..299) {
        val errMsg = runCatching {
            JSONObject(responseText).optJSONObject("error")?.optString("message")
        }.getOrNull()
        return "تعذر الحصول على رد (HTTP $code): ${errMsg ?: responseText.take(180)}"
    }

    val json = JSONObject(responseText)
    val text = json.optJSONArray("candidates")
        ?.optJSONObject(0)
        ?.optJSONObject("content")
        ?.optJSONArray("parts")
        ?.optJSONObject(0)
        ?.optString("text")
    return text?.takeIf { it.isNotBlank() } ?: "لم يتم استلام نص من Gemini."
}

private fun callOpenAiCompatible(
    apiKey: String,
    model: String,
    endpoint: String,
    systemPrompt: String,
    history: List<ChatLine>
): String {
    val url = URL(endpoint)
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        if (apiKey.isNotBlank()) {
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        connectTimeout = 20000
        readTimeout = 45000
        doOutput = true
    }

    val messagesArray = JSONArray()
        .put(JSONObject().put("role", "system").put("content", systemPrompt))
    history.takeLast(16).forEach { line ->
        messagesArray.put(
            JSONObject()
                .put("role", if (line.fromUser) "user" else "assistant")
                .put("content", line.text)
        )
    }

    val body = JSONObject()
        .put("model", model)
        .put("messages", messagesArray)

    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }

    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()

    if (code !in 200..299) {
        val errMsg = runCatching {
            JSONObject(responseText).optJSONObject("error")?.optString("message")
        }.getOrNull()
        return "تعذر الحصول على رد (HTTP $code): ${errMsg ?: responseText.take(180)}"
    }

    val json = JSONObject(responseText)
    val text = json.optJSONArray("choices")
        ?.optJSONObject(0)
        ?.optJSONObject("message")
        ?.optString("content")
    return text?.takeIf { it.isNotBlank() } ?: "لم يتم استلام نص من الخادم."
}
