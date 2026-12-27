package com.promptstudio.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Bg = Color(0xFF101116)
private val Panel = Color(0xFF1B1D25)
private val Accent = Color(0xFF9B8CFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PromptStudioApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptStudioApp() {
    val context = LocalContext.current
    var goal by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("生成") }
    var baseUrl by remember { mutableStateOf("https://api.openai.com/v1") }
    var model by remember { mutableStateOf("gpt-4o-mini") }
    var apiKey by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(listOf<String>()) }
    val scope = rememberCoroutineScope()

    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Panel)) {
        Scaffold(containerColor = Bg, topBar = {
            TopAppBar(title = { Column {
                Text("PromptStudio AI", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("让 AI 替你设计更好的提示词", color = Color.LightGray, fontSize = 11.sp)
            } }, actions = { IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "设置") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg, titleContentColor = Color.White))
        }) { pad ->
            LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("你想让 AI 帮你完成什么？", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(value = goal, onValueChange = { goal = it }, modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("例如：设计一个能分析游戏数值并提出优化方案的 AI 助手") },
                                minLines = 4, shape = RoundedCornerShape(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("生成", "优化", "分析").forEach { v ->
                                    FilterChip(selected = mode == v, onClick = { mode = v }, label = { Text(v) })
                                }
                            }
                            Button(onClick = {
                                if (goal.isBlank()) { error = "先描述你的目标"; return@Button }
                                if (apiKey.isBlank()) { error = "请先在右上角设置模型 API Key"; return@Button }
                                busy = true; error = ""
                                scope.launch {
                                    try { result = callModel(baseUrl, model, apiKey, makeInstruction(mode, goal)) }
                                    catch (e: Exception) { error = e.message ?: "请求失败" }
                                    busy = false
                                }
                            }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
                                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("AI 开始${mode}提示词") }
                            }
                            if (error.isNotBlank()) Text(error, color = Color(0xFFFF8D8D), fontSize = 13.sp)
                        }
                    }
                }
                if (result.isNotBlank()) item {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("生成结果", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { favorites = (favorites + result).distinct() }) { Text("☆ 收藏") }
                            }
                            Text(result, fontSize = 14.sp, lineHeight = 22.sp, color = Color(0xFFE4E3EC))
                            OutlinedButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("prompt", result))
                            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("复制提示词") }
                        }
                    }
                }
                if (favorites.isNotEmpty()) item { Text("收藏的提示词 · ${favorites.size}", fontWeight = FontWeight.Bold) }
                items(favorites) { fav ->
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Column(Modifier.padding(14.dp)) { Text(fav, maxLines = 5); TextButton(onClick = { result = fav; favorites = favorites - fav }) { Text("载入 / 取消收藏") } }
                    }
                }
            }
        }
        if (showSettings) AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("模型连接设置") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("支持 OpenAI 兼容 API，可填写自定义服务商地址。", fontSize = 12.sp, color = Color.LightGray)
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("API Base URL") }, singleLine = true)
                OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("模型名称") }, singleLine = true)
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            } },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("关闭") } }
        )
    }
}

private fun makeInstruction(mode: String, goal: String): String {
    val task = when (mode) {
        "优化" -> "将用户的目标转化为高质量提示词，并检查和增强已有提示词。"
        "分析" -> "分析用户的提示词需求，指出关键要素、缺失信息、风险和改进方向，最后给出完整提示词。"
        else -> "根据用户目标设计一份专业、完整、可执行的提示词。"
    }
    return """你是 PromptStudio AI，一名资深提示词工程师。$task
优先输出可直接复制使用的最终提示词，并包含角色、目标、背景、输入、约束、步骤、输出格式和质量检查。不要编造事实；必要时给出合理默认值并标注。
用户目标：
$goal"""
}

private suspend fun callModel(base: String, model: String, key: String, prompt: String): String = withContext(Dispatchers.IO) {
    val conn = (URL(base.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 20000; readTimeout = 90000; doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer $key")
    }
    val body = JSONObject().put("model", model).put("messages", JSONArray().put(
        JSONObject().put("role", "user").put("content", prompt)
    )).put("temperature", 0.7)
    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
    val code = conn.responseCode
    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
    val response = stream.bufferedReader().use { it.readText() }
    if (code !in 200..299) throw IllegalStateException("API 错误 $code: $response")
    JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
}
