package com.zaid.ai

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val Gold = Color(0xFFD6AE55)
private val White = Color(0xFFF5F5F5)

private const val PREFS_NAME = "zaid_ai_prefs"
private const val KEY_PROVIDER = "provider"
private const val KEY_API_KEY = "api_key"
private const val KEY_MODEL = "model"
private const val KEY_ENDPOINT = "endpoint"

private const val PROVIDER_GEMINI = "gemini"
private const val PROVIDER_OPENAI = "openai"

private const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
private const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
private const val DEFAULT_OPENAI_ENDPOINT = "https://api.openai.com/v1/chat/completions"

private const val SYSTEM_PROMPT =
    "أنت زايد (ZAID AI)، مساعد ذكي شخصي. أجب بوضوح واحترافية وباللغة العربية ما لم يطلب المستخدم لغة أخرى."

data class ChatLine(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ZaidAiApp() }
    }
}

@Composable
fun ZaidAiApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    var provider by remember { mutableStateOf(prefs.getString(KEY_PROVIDER, PROVIDER_GEMINI) ?: PROVIDER_GEMINI) }
    var apiKey by remember { mutableStateOf(prefs.getString(KEY_API_KEY, "") ?: "") }
    var model by remember {
        mutableStateOf(
            prefs.getString(KEY_MODEL, DEFAULT_GEMINI_MODEL) ?: DEFAULT_GEMINI_MODEL
        )
    }
    var endpoint by remember {
        mutableStateOf(
            prefs.getString(KEY_ENDPOINT, DEFAULT_OPENAI_ENDPOINT) ?: DEFAULT_OPENAI_ENDPOINT
        )
    }

    var showSettings by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val messages = remember {
        mutableStateListOf(
            ChatLine("مرحباً! أنا زايد، مساعدك الذكي. كيف أستطيع مساعدتك؟", false)
        )
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(messages.size, isLoading) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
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
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .background(Gold, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Z", color = Black, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("ZAID AI", color = Gold, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (apiKey.isNotBlank()) "متصل (${if (provider == PROVIDER_GEMINI) "Gemini" else "OpenAI"})"
                            else "مساعدك الذكي الشخصي",
                            color = White.copy(alpha = .7f),
                            fontSize = 12.sp
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            messages.clear()
                            messages.add(ChatLine("مرحباً! أنا زايد، مساعدك الذكي. كيف أستطيع مساعدتك؟", false))
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("مسح", color = White.copy(alpha = .8f), fontSize = 12.sp)
                    }
                    Button(
                        onClick = { showSettings = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Gold),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("الإعدادات ⚙", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("أهلاً بك 👋", color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("تحدث مع زايد أو اكتب سؤالك", color = White.copy(alpha = .65f), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { line ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (line.fromUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (line.fromUser) Gold.copy(alpha = .18f) else Panel,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            Text(
                                line.text,
                                color = White,
                                modifier = Modifier.padding(13.dp),
                                fontSize = 15.sp
                            )
                        }
                    }
                }
                if (isLoading) {
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Surface(
                                color = Panel,
                                shape = RoundedCornerShape(16.dp)
                            ) {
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Panel, RoundedCornerShape(18.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(8.dp),
                    textStyle = TextStyle(color = White, fontSize = 15.sp),
                    cursorBrush = SolidColor(Gold),
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text("اكتب رسالتك هنا...", color = White.copy(alpha = .45f))
                        inner()
                    }
                )
                Button(
                    enabled = !isLoading && input.isNotBlank(),
                    onClick = {
                        val question = input.trim()
                        if (question.isEmpty() || isLoading) return@Button

                        if (apiKey.isBlank() && provider == PROVIDER_GEMINI) {
                            messages.add(ChatLine(question, true))
                            messages.add(
                                ChatLine(
                                    "يرجى إضافة مفتاح API أولاً من زر (الإعدادات ⚙) في الأعلى لتفعيل الذكاء الاصطناعي.",
                                    false
                                )
                            )
                            input = ""
                            showSettings = true
                            return@Button
                        }

                        messages.add(ChatLine(question, true))
                        input = ""
                        isLoading = true

                        val historySnapshot = messages.toList()
                        scope.launch {
                            val reply = requestAiReply(
                                provider = provider,
                                apiKey = apiKey.trim(),
                                model = model.trim(),
                                endpoint = endpoint.trim(),
                                history = historySnapshot
                            )
                            messages.add(ChatLine(reply, false))
                            isLoading = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("إرسال", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "يتم حفظ مفتاح API محلياً على جهازك فقط.",
                color = White.copy(alpha = .4f),
                fontSize = 10.sp
            )
        }

        if (showSettings) {
            SettingsDialog(
                initialProvider = provider,
                initialApiKey = apiKey,
                initialModel = model,
                initialEndpoint = endpoint,
                onDismiss = { showSettings = false },
                onSave = { newProvider, newKey, newModel, newEndpoint ->
                    provider = newProvider
                    apiKey = newKey
                    model = newModel
                    endpoint = newEndpoint
                    prefs.edit()
                        .putString(KEY_PROVIDER, newProvider)
                        .putString(KEY_API_KEY, newKey)
                        .putString(KEY_MODEL, newModel)
                        .putString(KEY_ENDPOINT, newEndpoint)
                        .apply()
                    showSettings = false
                }
            )
        }
    }
}

@Composable
private fun SettingsDialog(
    initialProvider: String,
    initialApiKey: String,
    initialModel: String,
    initialEndpoint: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var selectedProvider by remember { mutableStateOf(initialProvider) }
    var keyInput by remember { mutableStateOf(initialApiKey) }
    var modelInput by remember { mutableStateOf(initialModel) }
    var endpointInput by remember { mutableStateOf(initialEndpoint) }
    var showKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        titleContentColor = Gold,
        textContentColor = White,
        title = { Text("إعدادات الذكاء الاصطناعي", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                } else {
                    Text(
                        "يمكنك الحصول على مفتاح Gemini مجاني من Google AI Studio: aistudio.google.com",
                        fontSize = 11.sp,
                        color = White.copy(alpha = .6f)
                    )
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
                    onSave(selectedProvider, keyInput.trim(), cleanModel, cleanEndpoint)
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

private suspend fun requestAiReply(
    provider: String,
    apiKey: String,
    model: String,
    endpoint: String,
    history: List<ChatLine>
): String = withContext(Dispatchers.IO) {
    try {
        if (provider == PROVIDER_GEMINI) {
            callGemini(apiKey, model.ifEmpty { DEFAULT_GEMINI_MODEL }, history)
        } else {
            callOpenAiCompatible(
                apiKey = apiKey,
                model = model.ifEmpty { DEFAULT_OPENAI_MODEL },
                endpoint = endpoint.ifEmpty { DEFAULT_OPENAI_ENDPOINT },
                history = history
            )
        }
    } catch (e: Exception) {
        "حدث خطأ في الاتصال: ${e.localizedMessage ?: "يرجى التحقق من الإنترنت والإعدادات"}"
    }
}

private fun callGemini(apiKey: String, model: String, history: List<ChatLine>): String {
    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        connectTimeout = 20000
        readTimeout = 45000
        doOutput = true
    }

    val contents = JSONArray()
    // Keep last 12 messages for context
    history.takeLast(12).forEach { line ->
        val role = if (line.fromUser) "user" else "model"
        val parts = JSONArray().put(JSONObject().put("text", line.text))
        contents.put(JSONObject().put("role", role).put("parts", parts))
    }

    val body = JSONObject()
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT))))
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
        .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
    history.takeLast(12).forEach { line ->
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
