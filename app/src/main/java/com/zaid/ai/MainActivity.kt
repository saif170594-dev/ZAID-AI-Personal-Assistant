package com.zaid.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Black = Color(0xFF101010)
private val Panel = Color(0xFF1D1D1D)
private val Gold = Color(0xFFD6AE55)
private val White = Color(0xFFF5F5F5)

data class ChatLine(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ZaidAiApp() }
    }
}

@Composable
fun ZaidAiApp() {
    var input by remember { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf(
            ChatLine("مرحباً! أنا زايد، مساعدك الذكي. كيف أستطيع مساعدتك؟", false)
        )
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Black, surface = Panel, primary = Gold,
        onBackground = White, onSurface = White
    )) {
        Column(
            Modifier.fillMaxSize().background(Black).padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).background(Gold, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Z", color = Black, fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("ZAID AI", color = Gold, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("مساعدك الذكي الشخصي", color = White.copy(alpha = .7f), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("أهلاً بك 👋", color = White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text("تحدث مع زايد أو اكتب سؤالك", color = White.copy(alpha = .65f))
            Spacer(Modifier.height(16.dp))
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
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
            }
            Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f).padding(8.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(color = White, fontSize = 15.sp),
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text("اكتب رسالتك هنا...", color = White.copy(alpha = .45f))
                        inner()
                    }
                )
                Button(
                    onClick = {
                        val question = input.trim()
                        if (question.isNotEmpty()) {
                            messages.add(ChatLine(question, true))
                            messages.add(ChatLine(
                                "وصلتني رسالتك. هذه نسخة أولية من ZAID AI؛ سيتم ربط محرك الذكاء الاصطناعي الحقيقي في المرحلة التالية.",
                                false
                            ))
                            input = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Black),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("إرسال", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "نسخة تجريبية أولية — لا ترسل كلمات مرور أو معلومات سرية.",
                color = White.copy(alpha = .4f), fontSize = 10.sp
            )
        }
    }
}
