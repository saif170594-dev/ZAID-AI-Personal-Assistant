package com.zaid.ai

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val CardDark = Color(0xFF252525)
private val CodeBg = Color(0xFF0B0B0D)
private val Gold = Color(0xFFD6AE55)
private val White = Color(0xFFF5F5F5)

private const val PREFS_NAME = "zaid_ai_prefs"
private const val KEY_PROVIDER = "provider"
private const val KEY_API_KEY = "api_key"
private const val KEY_MODEL = "model"
private const val KEY_ENDPOINT = "endpoint"
private const val KEY_SYSTEM_PROMPT = "system_prompt"
private const val KEY_FONT_SCALE = "font_scale"
private const val KEY_SESSIONS = "chat_sessions_json"

private const val PROVIDER_GEMINI = "gemini"
private const val PROVIDER_OPENAI = "openai"

private const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"
private const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
private const val DEFAULT_OPENAI_ENDPOINT = "https://api.openai.com/v1/chat/completions"

private const val DEFAULT_SYSTEM_PROMPT =
    "أنت زايد (ZAID AI)، مساعد ذكي شخصي متكامل. أجب بوضوح واحترافية وباللغة العربية ما لم يطلب المستخدم لغة أخرى."

private const val WELCOME_MESSAGE = "مرحباً! أنا زايد، مساعدك الذكي المتكامل. يمكنك كتابة سؤالك، التحدث بالصوت، أو إرفاق صورة لتحليلها!"

data class AiMode(val id: String, val label: String, val instruction: String)

private val AI_MODES = listOf(
    AiMode("general", "عام ✨", ""),
    AiMode("coder", "مبرمج 💻", "أنت خبير برمجة وهندسة برمجيات. قدم أكواداً نظيفة ومشروحة بوضوح مع أمثلة عملية."),
    AiMode("translator", "مترجم 🌐", "أنت مترجم محترف. ترجم النصوص بدقة وسلاسة مع الحفاظ على المعنى والأسلوب."),
    AiMode("writer", "كاتب ✍️", "أنت كاتب ومحرر محتوى محترف. اكتب بأسلوب بليغ وجذاب ومنظم."),
    AiMode("teacher", "معلم 📚", "أنت معلم صبور ومبدع. اشرح المفاهيم المعقدة بأسلوب مبسط مع أمثلة واضحة.")
)

data class ChatLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val fromUser: Boolean,
    val imageBase64: String? = null
)

data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "محادثة جديدة",
    val messages: List<ChatLine> = listOf(ChatLine(text = WELCOME_MESSAGE, fromUser = false)),
    val isPinned: Boolean = false,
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
    var fontSizeSp by remember { mutableStateOf(prefs.getInt(KEY_FONT_SCALE, 15)) }
    var selectedMode by remember { mutableStateOf(AI_MODES.first()) }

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
    var pendingImageBase64 by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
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

    // Voice Input launcher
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

    // Image Picker launcher
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val encoded = encodeImageUriToBase64(context, uri)
                if (encoded != null) {
                    pendingImageBase64 = encoded
                } else {
                    Toast.makeText(context, "تعذر قراءة الصورة", Toast.LENGTH_SHORT).show()
                }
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
        activeJob?.cancel()
        isLoading = false
        tts.stop()
        speakingMessageId = null
        val created = ChatSession()
        sessions.add(0, created)
        currentSessionId = created.id
        persistSessions()
    }

    fun effectiveSystemPrompt(): String {
        val base = systemPrompt.trim().ifEmpty { DEFAULT_SYSTEM_PROMPT }
        return if (selectedMode.instruction.isNotEmpty()) "$base\n${selectedMode.instruction}" else base
    }

    fun streamIntoAiMessage(historyWithUser: List<ChatLine>, titleForSession: String) {
        val aiMsgId = UUID.randomUUID().toString()
        val withPlaceholder = historyWithUser + ChatLine(id = aiMsgId, text = "", fromUser = false)
        updateCurrentMessages(withPlaceholder, titleForSession)
        isLoading = true

        activeJob = scope.launch {
            val buffer = StringBuilder()
            try {
                streamAiReply(
                    provider = provider,
                    apiKey = apiKey.trim(),
                    model = model.trim(),
                    endpoint = endpoint.trim(),
                    systemPrompt = effectiveSystemPrompt(),
                    history = historyWithUser,
                    onDelta = { chunk ->
                        buffer.append(chunk)
                        val updated = historyWithUser + ChatLine(id = aiMsgId, text = buffer.toString(), fromUser = false)
                        updateCurrentMessages(updated, titleForSession)
                    }
                )
                if (buffer.isEmpty()) {
                    val updated = historyWithUser + ChatLine(id = aiMsgId, text = "لم يتم استلام رد من الخادم.", fromUser = false)
                    updateCurrentMessages(updated, titleForSession)
                }
            } catch (_: CancellationException) {
                if (buffer.isEmpty()) {
                    val updated = historyWithUser + ChatLine(id = aiMsgId, text = "تم إيقاف التوليد.", fromUser = false)
                    updateCurrentMessages(updated, titleForSession)
                }
            } catch (e: Exception) {
                val errText = if (buffer.isEmpty()) {
                    "حدث خطأ في الاتصال: ${e.localizedMessage ?: "يرجى التحقق من الإنترنت والإعدادات"}"
                } else {
                    "${buffer}\n\n[توقف الاتصال: ${e.localizedMessage ?: "خطأ"}]"
                }
                val updated = historyWithUser + ChatLine(id = aiMsgId, text = errText, fromUser = false)
                updateCurrentMessages(updated, titleForSession)
            } finally {
                isLoading = false
                activeJob = null
            }
        }
    }

    fun sendQuestion(questionText: String) {
        val question = questionText.trim()
        val attachedImage = pendingImageBase64
        if ((question.isEmpty() && attachedImage == null) || isLoading) return

        val finalQuestion = question.ifEmpty { "صف لي هذه الصورة بالتفصيل." }

        if (apiKey.isBlank() && provider == PROVIDER_GEMINI) {
            val updated = currentSession.messages +
                ChatLine(text = finalQuestion, fromUser = true, imageBase64 = attachedImage) +
                ChatLine(
                    text = "يرجى إضافة مفتاح API أولاً من زر الإعدادات (⚙) في الأعلى لتفعيل الذكاء الاصطناعي.",
                    fromUser = false
                )
            updateCurrentMessages(updated)
            input = ""
            pendingImageBase64 = null
            showSettings = true
            return
        }

        val isFirstUserMsg = currentSession.messages.none { it.fromUser }
        val updatedTitle = if (isFirstUserMsg) finalQuestion.take(32) else currentSession.title
        val withUser = currentSession.messages + ChatLine(
            text = finalQuestion,
            fromUser = true,
            imageBase64 = attachedImage
        )
        input = ""
        pendingImageBase64 = null
        streamIntoAiMessage(withUser, updatedTitle)
    }

    fun regenerateLast() {
        if (isLoading) return
        val lastUserIdx = currentSession.messages.indexOfLast { it.fromUser }
        if (lastUserIdx < 0) return
        val trimmedHistory = currentSession.messages.subList(0, lastUserIdx + 1)
        streamIntoAiMessage(trimmedHistory, currentSession.title)
    }

    LaunchedEffect(currentSession.messages.size, currentSession.messages.lastOrNull()?.text?.length) {
        if (currentSession.messages.isNotEmpty()) {
            listState.scrollToItem(currentSession.messages.size - 1)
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
                        onClick = {
                            val transcript = currentSession.messages.joinToString("\n\n") { m ->
                                (if (m.fromUser) "أنت: " else "زايد: ") + m.text
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, transcript)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "مشاركة المحادثة"))
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .background(Panel, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "مشاركة المحادثة", tint = White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { showHistory = true },
                        modifier = Modifier
                            .size(36.dp)
                            .background(Panel, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.History, contentDescription = "السجل", tint = White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { startNewSession() },
                        modifier = Modifier
                            .size(36.dp)
                            .background(Panel, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "محادثة جديدة", tint = Gold, modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier
                            .size(36.dp)
                            .background(Panel, RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = Gold, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // AI Mode Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AI_MODES.forEach { mode ->
                    val isSelected = selectedMode.id == mode.id
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedMode = mode },
                        label = { Text(mode.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Gold.copy(alpha = 0.22f),
                            selectedLabelColor = Gold,
                            containerColor = Panel,
                            labelColor = White.copy(alpha = 0.8f)
                        )
                    )
                }
            }

            // Quick Prompt Chips on fresh chat
            if (currentSession.messages.size <= 1) {
                val quickPrompts = listOf(
                    "لخّص لي هذا النص",
                    "اكتب لي رسالة احترافية",
                    "أفكار لمشروع ناجح",
                    "اكتب كود Python بسيط"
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
                            onClick = { input = prompt },
                            label = { Text(prompt, fontSize = 12.sp, color = White) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = CardDark)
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
                    val isLastAi = !line.fromUser &&
                        line.id == currentSession.messages.lastOrNull()?.id &&
                        currentSession.messages.any { it.fromUser }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (line.fromUser) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            color = if (line.fromUser) Gold.copy(alpha = .18f) else Panel,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.widthIn(max = 330.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (!line.imageBase64.isNullOrBlank()) {
                                    val bmp = remember(line.imageBase64) { decodeBase64Bitmap(line.imageBase64) }
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "صورة مرفقة",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 180.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }

                                if (line.text.isEmpty() && isLoading && isLastAi) {
                                    Row(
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
                                } else if (line.fromUser) {
                                    Text(
                                        line.text,
                                        color = White,
                                        fontSize = fontSizeSp.sp,
                                        lineHeight = (fontSizeSp + 7).sp
                                    )
                                } else {
                                    RichMessageContent(
                                        text = line.text,
                                        fontSizeSp = fontSizeSp,
                                        onCopyCode = { codeText ->
                                            clipboard.setText(AnnotatedString(codeText))
                                            Toast.makeText(context, "تم نسخ الكود", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                        }

                        // Action Bar under messages
                        if (line.fromUser && !isLoading) {
                            IconButton(
                                onClick = {
                                    input = line.text
                                    pendingImageBase64 = line.imageBase64
                                },
                                modifier = Modifier.size(26.dp)
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "تعديل وإعادة إرسال",
                                    tint = White.copy(alpha = .45f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else if (!line.fromUser && line.text.isNotBlank()) {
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
                                        if (isSpeakingThis) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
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
            }

            // Attached Image Preview before sending
            if (pendingImageBase64 != null) {
                val previewBmp = remember(pendingImageBase64) { decodeBase64Bitmap(pendingImageBase64!!) }
                if (previewBmp != null) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(72.dp)
                    ) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = "صورة مختارة",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                        )
                        IconButton(
                            onClick = { pendingImageBase64 = null },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(22.dp)
                                .background(Black.copy(alpha = 0.75f), RoundedCornerShape(11.dp))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "إزالة", tint = White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Input Bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Panel, RoundedCornerShape(18.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        imagePickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Image, contentDescription = "إرفاق صورة", tint = Gold)
                }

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
                    modifier = Modifier.size(36.dp)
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
                        if (input.isEmpty()) Text("اكتب، تحدث، أو أرفق صورة...", color = White.copy(alpha = .45f), fontSize = 14.sp)
                        inner()
                    }
                )

                if (isLoading) {
                    Button(
                        onClick = { activeJob?.cancel() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB33A3A), contentColor = White),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "إيقاف", modifier = Modifier.size(18.dp))
                    }
                } else {
                    Button(
                        enabled = input.isNotBlank() || pendingImageBase64 != null,
                        onClick = { sendQuestion(input) },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", modifier = Modifier.size(18.dp))
                    }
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
                initialFontSizeSp = fontSizeSp,
                onDismiss = { showSettings = false },
                onSave = { newProvider, newKey, newModel, newEndpoint, newPrompt, newFontSize ->
                    provider = newProvider
                    apiKey = newKey
                    model = newModel
                    endpoint = newEndpoint
                    systemPrompt = newPrompt
                    fontSizeSp = newFontSize
                    prefs.edit()
                        .putString(KEY_PROVIDER, newProvider)
                        .putString(KEY_API_KEY, newKey)
                        .putString(KEY_MODEL, newModel)
                        .putString(KEY_ENDPOINT, newEndpoint)
                        .putString(KEY_SYSTEM_PROMPT, newPrompt)
                        .putInt(KEY_FONT_SCALE, newFontSize)
                        .apply()
                    showSettings = false
                    Toast.makeText(context, "تم حفظ الإعدادات", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // History Dialog with Search & Pin
        if (showHistory) {
            HistoryDialog(
                sessions = sessions,
                currentSessionId = currentSession.id,
                onSelect = { selected ->
                    activeJob?.cancel()
                    isLoading = false
                    tts.stop()
                    speakingMessageId = null
                    currentSessionId = selected.id
                    showHistory = false
                },
                onNewChat = {
                    startNewSession()
                    showHistory = false
                },
                onTogglePin = { target ->
                    val idx = sessions.indexOfFirst { it.id == target.id }
                    if (idx >= 0) {
                        sessions[idx] = sessions[idx].copy(isPinned = !sessions[idx].isPinned)
                        persistSessions()
                    }
                },
                onDelete = { target ->
                    sessions.removeAll { it.id == target.id }
                    if (sessions.isEmpty()) sessions.add(ChatSession())
                    if (currentSessionId == target.id) currentSessionId = sessions.first().id
                    persistSessions()
                },
                onDismiss = { showHistory = false }
            )
        }
    }
}

@Composable
private fun RichMessageContent(
    text: String,
    fontSizeSp: Int,
    onCopyCode: (String) -> Unit
) {
    val segments = remember(text) { splitMarkdownSegments(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        segments.forEach { seg ->
            if (seg.isCode) {
                Surface(
                    color = CodeBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                seg.language.ifEmpty { "code" },
                                color = Gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "نسخ الكود",
                                color = Gold,
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .clickable { onCopyCode(seg.content) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = seg.content,
                            color = Color(0xFFE6EDF3),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        )
                    }
                }
            } else {
                Text(
                    text = formatInlineMarkdown(seg.content, fontSizeSp),
                    color = White,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp + 7).sp
                )
            }
        }
    }
}

private data class MessageSegment(val content: String, val isCode: Boolean, val language: String = "")

private fun splitMarkdownSegments(text: String): List<MessageSegment> {
    val result = mutableListOf<MessageSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n([\\s\\S]*?)```")
    var lastIndex = 0
    for (match in regex.findAll(text)) {
        if (match.range.first > lastIndex) {
            val plain = text.substring(lastIndex, match.range.first).trim()
            if (plain.isNotEmpty()) result.add(MessageSegment(plain, isCode = false))
        }
        val lang = match.groupValues[1].trim()
        val code = match.groupValues[2].trimEnd()
        result.add(MessageSegment(code, isCode = true, language = lang))
        lastIndex = match.range.last + 1
    }
    if (lastIndex < text.length) {
        val tail = text.substring(lastIndex).trim()
        if (tail.isNotEmpty()) result.add(MessageSegment(tail, isCode = false))
    }
    if (result.isEmpty()) result.add(MessageSegment(text, isCode = false))
    return result
}

private fun formatInlineMarkdown(input: String, baseSize: Int): AnnotatedString {
    return buildAnnotatedString {
        val lines = input.lines()
        lines.forEachIndexed { idx, rawLine ->
            var line = rawLine
            val isHeading = line.startsWith("### ") || line.startsWith("## ") || line.startsWith("# ")
            if (isHeading) {
                line = line.replaceFirst(Regex("^#{1,3}\\s+"), "")
            } else if (line.startsWith("- ") || line.startsWith("* ")) {
                line = "• " + line.substring(2)
            }

            val boldRegex = Regex("\\*\\*(.+?)\\*\\*")
            var cursor = 0
            for (m in boldRegex.findAll(line)) {
                if (m.range.first > cursor) {
                    val part = line.substring(cursor, m.range.first)
                    if (isHeading) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Gold, fontSize = (baseSize + 2).sp)) {
                            append(part)
                        }
                    } else {
                        append(part)
                    }
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = if (isHeading) Gold else White)) {
                    append(m.groupValues[1])
                }
                cursor = m.range.last + 1
            }
            if (cursor < line.length) {
                val tail = line.substring(cursor)
                if (isHeading) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Gold, fontSize = (baseSize + 2).sp)) {
                        append(tail)
                    }
                } else {
                    append(tail)
                }
            }
            if (idx < lines.lastIndex) append("\n")
        }
    }
}

@Composable
private fun HistoryDialog(
    sessions: List<ChatSession>,
    currentSessionId: String,
    onSelect: (ChatSession) -> Unit,
    onNewChat: () -> Unit,
    onTogglePin: (ChatSession) -> Unit,
    onDelete: (ChatSession) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(sessions.toList(), searchQuery) {
        val q = searchQuery.trim()
        sessions
            .filter { s ->
                q.isEmpty() ||
                    s.title.contains(q, ignoreCase = true) ||
                    s.messages.any { it.text.contains(q, ignoreCase = true) }
            }
            .sortedWith(compareByDescending<ChatSession> { it.isPinned }.thenByDescending { it.updatedAt })
    }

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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث في المحادثات...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Gold) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { session ->
                        val isSelected = session.id == currentSessionId
                        Surface(
                            color = if (isSelected) Gold.copy(alpha = .18f) else CardDark,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(session) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                                    onClick = { onTogglePin(session) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = "تثبيت",
                                        tint = if (session.isPinned) Gold else White.copy(alpha = .35f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDelete(session) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "حذف",
                                        tint = White.copy(alpha = .6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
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
    initialFontSizeSp: Int,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Int) -> Unit
) {
    var selectedProvider by remember { mutableStateOf(initialProvider) }
    var keyInput by remember { mutableStateOf(initialApiKey) }
    var modelInput by remember { mutableStateOf(initialModel) }
    var endpointInput by remember { mutableStateOf(initialEndpoint) }
    var promptInput by remember { mutableStateOf(initialSystemPrompt) }
    var fontSize by remember { mutableStateOf(initialFontSizeSp) }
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

                Text("حجم خط المحادثة:", fontSize = 13.sp, color = White.copy(alpha = .8f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(13 to "صغير", 15 to "متوسط", 18 to "كبير").forEach { (sz, label) ->
                        FilterChip(
                            selected = fontSize == sz,
                            onClick = { fontSize = sz },
                            label = { Text(label) }
                        )
                    }
                }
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
                    onSave(selectedProvider, keyInput.trim(), cleanModel, cleanEndpoint, cleanPrompt, fontSize)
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

private suspend fun encodeImageUriToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val original = BitmapFactory.decodeStream(stream) ?: return@withContext null
            val maxDim = 1024
            val ratio = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
            val scaled = if (ratio < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else original
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }.getOrNull()
}

private fun decodeBase64Bitmap(base64: String): Bitmap? {
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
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
                        val img = m.optString("imageBase64", "").ifBlank { null }
                        add(
                            ChatLine(
                                id = m.optString("id", UUID.randomUUID().toString()),
                                text = m.optString("text", ""),
                                fromUser = m.optBoolean("fromUser", false),
                                imageBase64 = img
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
                            isPinned = obj.optBoolean("isPinned", false),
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
            val obj = JSONObject()
                .put("id", msg.id)
                .put("text", msg.text)
                .put("fromUser", msg.fromUser)
            if (!msg.imageBase64.isNullOrBlank()) {
                obj.put("imageBase64", msg.imageBase64)
            }
            msgArr.put(obj)
        }
        arr.put(
            JSONObject()
                .put("id", session.id)
                .put("title", session.title)
                .put("isPinned", session.isPinned)
                .put("updatedAt", session.updatedAt)
                .put("messages", msgArr)
        )
    }
    return arr.toString()
}

private suspend fun streamAiReply(
    provider: String,
    apiKey: String,
    model: String,
    endpoint: String,
    systemPrompt: String,
    history: List<ChatLine>,
    onDelta: suspend (String) -> Unit
) {
    if (provider == PROVIDER_GEMINI) {
        streamGemini(apiKey, model.ifEmpty { DEFAULT_GEMINI_MODEL }, systemPrompt, history, onDelta)
    } else {
        streamOpenAiCompatible(
            apiKey = apiKey,
            model = model.ifEmpty { DEFAULT_OPENAI_MODEL },
            endpoint = endpoint.ifEmpty { DEFAULT_OPENAI_ENDPOINT },
            systemPrompt = systemPrompt,
            history = history,
            onDelta = onDelta
        )
    }
}

private suspend fun streamGemini(
    apiKey: String,
    model: String,
    systemPrompt: String,
    history: List<ChatLine>,
    onDelta: suspend (String) -> Unit
) {
    val conn = withContext(Dispatchers.IO) {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse&key=$apiKey")
        (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 20000
            readTimeout = 60000
            doOutput = true
        }
    }

    val contents = JSONArray()
    history.takeLast(16).forEach { line ->
        val role = if (line.fromUser) "user" else "model"
        val parts = JSONArray()
        if (!line.imageBase64.isNullOrBlank()) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", line.imageBase64)
                )
            )
        }
        parts.put(JSONObject().put("text", line.text))
        contents.put(JSONObject().put("role", role).put("parts", parts))
    }

    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
        .put("contents", contents)

    try {
        val code = withContext(Dispatchers.IO) {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            conn.responseCode
        }

        if (code !in 200..299) {
            val errText = withContext(Dispatchers.IO) {
                conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            }
            val errMsg = runCatching {
                JSONObject(errText).optJSONObject("error")?.optString("message")
            }.getOrNull()
            onDelta("تعذر الحصول على رد (HTTP $code): ${errMsg ?: errText.take(180)}")
            return
        }

        val reader = withContext(Dispatchers.IO) {
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8))
        }
        while (true) {
            val line = withContext(Dispatchers.IO) { reader.readLine() } ?: break
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") continue
            val chunk = runCatching {
                val json = JSONObject(payload)
                val parts = json.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                buildString {
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            append(parts.optJSONObject(i)?.optString("text").orEmpty())
                        }
                    }
                }
            }.getOrNull()
            if (!chunk.isNullOrEmpty()) {
                onDelta(chunk)
            }
        }
    } finally {
        withContext(Dispatchers.IO) { conn.disconnect() }
    }
}

private suspend fun streamOpenAiCompatible(
    apiKey: String,
    model: String,
    endpoint: String,
    systemPrompt: String,
    history: List<ChatLine>,
    onDelta: suspend (String) -> Unit
) {
    val conn = withContext(Dispatchers.IO) {
        val url = URL(endpoint)
        (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            if (apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            connectTimeout = 20000
            readTimeout = 60000
            doOutput = true
        }
    }

    val messagesArray = JSONArray()
        .put(JSONObject().put("role", "system").put("content", systemPrompt))
    history.takeLast(16).forEach { line ->
        val role = if (line.fromUser) "user" else "assistant"
        if (!line.imageBase64.isNullOrBlank() && line.fromUser) {
            val contentArr = JSONArray()
                .put(JSONObject().put("type", "text").put("text", line.text))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,${line.imageBase64}"))
                )
            messagesArray.put(JSONObject().put("role", role).put("content", contentArr))
        } else {
            messagesArray.put(JSONObject().put("role", role).put("content", line.text))
        }
    }

    val body = JSONObject()
        .put("model", model)
        .put("stream", true)
        .put("messages", messagesArray)

    try {
        val code = withContext(Dispatchers.IO) {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
            conn.responseCode
        }

        if (code !in 200..299) {
            val errText = withContext(Dispatchers.IO) {
                conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            }
            val errMsg = runCatching {
                JSONObject(errText).optJSONObject("error")?.optString("message")
            }.getOrNull()
            onDelta("تعذر الحصول على رد (HTTP $code): ${errMsg ?: errText.take(180)}")
            return
        }

        val reader = withContext(Dispatchers.IO) {
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8))
        }
        while (true) {
            val line = withContext(Dispatchers.IO) { reader.readLine() } ?: break
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") continue
            val chunk = runCatching {
                val json = JSONObject(payload)
                json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("delta")
                    ?.optString("content")
            }.getOrNull()
            if (!chunk.isNullOrEmpty()) {
                onDelta(chunk)
            }
        }
    } finally {
        withContext(Dispatchers.IO) { conn.disconnect() }
    }
}
