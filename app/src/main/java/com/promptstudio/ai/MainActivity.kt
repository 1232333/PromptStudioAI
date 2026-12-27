package com.promptstudio.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val bg = Color(0xFF101116)
private val panel = Color(0xFF1B1D25)
private val accent = Color(0xFF9B8CFF)

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { Studio() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Studio() {
 val ctx = LocalContext.current
 var goal by remember { mutableStateOf("") }
 var output by remember { mutableStateOf("") }
 var mode by remember { mutableStateOf("生成") }
 var provider by remember { mutableStateOf("本地 AI") }
 var base by remember { mutableStateOf("https://api.openai.com/v1") }
 var model by remember { mutableStateOf("gpt-4o-mini") }
 var key by remember { mutableStateOf("") }
 var settings by remember { mutableStateOf(false) }
 var loading by remember { mutableStateOf(false) }
 var downloading by remember { mutableStateOf(false) }
 var progress by remember { mutableStateOf(0f) }
 var status by remember { mutableStateOf("") }
 var error by remember { mutableStateOf("") }
 val scope = rememberCoroutineScope()
 var localReady by remember { mutableStateOf(LocalModelManager.isInstalled(ctx)) }

 MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = bg, surface = panel)) {
  Scaffold(containerColor = bg, topBar = {
   TopAppBar(title = { Column {
    Text("PromptStudio AI", fontWeight = FontWeight.Bold)
    Text("本地模型 + 云端模型", fontSize = 11.sp, color = Color.LightGray)
   } }, actions = { IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "设置") } },
    colors = TopAppBarDefaults.topAppBarColors(containerColor = bg, titleContentColor = Color.White))
  }) { p ->
   LazyColumn(Modifier.fillMaxSize().padding(p).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("选择 AI 引擎", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("本地 AI","云端 AI").forEach { FilterChip(provider == it, { provider = it }, label = { Text(it) }) }
       }
       if (provider == "本地 AI") {
        Text(if (localReady) "Qwen3-0.6B 已安装 · 离线可用" else "本地模型尚未下载 · 首次下载约 328 MiB", color = if (localReady) Color(0xFF91D7A7) else Color.LightGray, fontSize = 13.sp)
        if (!localReady) {
         Button(onClick = {
          downloading = true; error = ""; status = "正在连接模型仓库…"; progress = 0f
          scope.launch {
           try {
            LocalModelManager.download(ctx) { received, total ->
             progress = if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else 0f
             status = if (total > 0) {
              "下载中：" + (received / 1024 / 1024) + " / " + (total / 1024 / 1024) + " MiB"
             } else {
              "已接收：" + (received / 1024 / 1024) + " MiB（正在获取文件大小）"
             }
            }
            status = "模型下载完成，可以离线使用。"
            localReady = true
           } catch (e: Exception) { error = e.message ?: "模型下载失败" }
           downloading = false
          }
         }, enabled = !downloading, modifier = Modifier.fillMaxWidth()) {
          Text(if (downloading) "正在下载…" else "下载本地 AI 模型")
         }
         if (downloading) { if (progress > 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth()) else LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
         if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = Color.LightGray)
        }
       } else {
        Text("使用你配置的在线模型服务。联网和 API Key 由服务商提供。", fontSize = 12.sp, color = Color.LightGray)
       }
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("描述你想完成的任务", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       OutlinedTextField(goal, { goal = it }, Modifier.fillMaxWidth(), minLines = 4,
        placeholder = { Text("例如：帮我设计一个游戏经济系统分析 AI") })
       Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("生成","优化","分析").forEach { FilterChip(mode == it, { mode = it }, label = { Text(it) }) }
       }
       Button(onClick = {
        if (goal.isBlank()) { error = "请先描述目标"; return@Button }
        if (provider == "本地 AI" && !LocalModelManager.isInstalled(ctx)) { error = "请先下载本地模型"; return@Button }
        if (provider == "云端 AI" && key.isBlank()) { error = "请先设置云端 API Key"; return@Button }
        loading = true; error = ""; output = ""
        scope.launch {
         try {
          val prompt = instruction(mode, goal)
          output = if (provider == "本地 AI") LocalModelManager.generate(ctx, prompt) else CloudModel.request(base, model, key, prompt)
         } catch (e: Exception) { error = e.message ?: "生成失败" }
         loading = false
        }
       }, enabled = !loading && !downloading, modifier = Modifier.fillMaxWidth().height(50.dp)) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp)) else {
         Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("AI 开始" + mode + "提示词")
        }
       }
       if (loading) Text(if (provider == "本地 AI") "本机正在推理，请稍候…" else "正在请求云端模型…", color = Color.LightGray, fontSize = 12.sp)
       if (error.isNotBlank()) Text(error, color = Color(0xFFFF8888))
      }
     }
    }
    if (output.isNotBlank()) item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("AI 生成结果", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       Text(output, lineHeight = 22.sp)
       OutlinedButton(onClick = {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("prompt", output))
       }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("复制提示词")
       }
      }
     }
    }
   }
  }
  if (settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("云端模型连接") },
   text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("仅在选择“云端 AI”时使用。支持 OpenAI 兼容接口。")
    OutlinedTextField(base, { base = it }, label = { Text("API Base URL") }, singleLine = true)
    OutlinedTextField(model, { model = it }, label = { Text("模型名称") }, singleLine = true)
    OutlinedTextField(key, { key = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
   } },
   confirmButton = { TextButton(onClick = { settings = false }) { Text("完成") } })
 }
}

private fun instruction(mode: String, goal: String) = """
你是资深提示词工程师。用户不需要自己编写提示词，你要根据目标自动设计。
模式：$mode
请生成可直接使用的高质量提示词，尽可能包含角色、目标、背景、输入、约束、执行步骤、输出格式和自检标准。不要捏造信息，缺少信息时标注合理假设。
用户目标：$goal
""".trimIndent()
}{received / 1024 / 1024} / ${'
            }
            status = "模型下载完成，可以离线使用。"
            localReady = true
           } catch (e: Exception) { error = e.message ?: "模型下载失败" }
           downloading = false
          }
         }, enabled = !downloading, modifier = Modifier.fillMaxWidth()) {
          Text(if (downloading) "正在下载…" else "下载本地 AI 模型")
         }
         if (downloading) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
         if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = Color.LightGray)
        }
       } else {
        Text("使用你配置的在线模型服务。联网和 API Key 由服务商提供。", fontSize = 12.sp, color = Color.LightGray)
       }
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("描述你想完成的任务", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       OutlinedTextField(goal, { goal = it }, Modifier.fillMaxWidth(), minLines = 4,
        placeholder = { Text("例如：帮我设计一个游戏经济系统分析 AI") })
       Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("生成","优化","分析").forEach { FilterChip(mode == it, { mode = it }, label = { Text(it) }) }
       }
       Button(onClick = {
        if (goal.isBlank()) { error = "请先描述目标"; return@Button }
        if (provider == "本地 AI" && !LocalModelManager.isInstalled(ctx)) { error = "请先下载本地模型"; return@Button }
        if (provider == "云端 AI" && key.isBlank()) { error = "请先设置云端 API Key"; return@Button }
        loading = true; error = ""; output = ""
        scope.launch {
         try {
          val prompt = instruction(mode, goal)
          output = if (provider == "本地 AI") LocalModelManager.generate(ctx, prompt) else CloudModel.request(base, model, key, prompt)
         } catch (e: Exception) { error = e.message ?: "生成失败" }
         loading = false
        }
       }, enabled = !loading && !downloading, modifier = Modifier.fillMaxWidth().height(50.dp)) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp)) else {
         Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("AI 开始${'$'}mode提示词")
        }
       }
       if (loading) Text(if (provider == "本地 AI") "本机正在推理，请稍候…" else "正在请求云端模型…", color = Color.LightGray, fontSize = 12.sp)
       if (error.isNotBlank()) Text(error, color = Color(0xFFFF8888))
      }
     }
    }
    if (output.isNotBlank()) item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("AI 生成结果", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       Text(output, lineHeight = 22.sp)
       OutlinedButton(onClick = {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("prompt", output))
       }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("复制提示词")
       }
      }
     }
    }
   }
  }
  if (settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("云端模型连接") },
   text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("仅在选择“云端 AI”时使用。支持 OpenAI 兼容接口。")
    OutlinedTextField(base, { base = it }, label = { Text("API Base URL") }, singleLine = true)
    OutlinedTextField(model, { model = it }, label = { Text("模型名称") }, singleLine = true)
    OutlinedTextField(key, { key = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
   } },
   confirmButton = { TextButton(onClick = { settings = false }) { Text("完成") } })
 }
}

private fun instruction(mode: String, goal: String) = """
你是资深提示词工程师。用户不需要自己编写提示词，你要根据目标自动设计。
模式：$mode
请生成可直接使用的高质量提示词，尽可能包含角色、目标、背景、输入、约束、执行步骤、输出格式和自检标准。不要捏造信息，缺少信息时标注合理假设。
用户目标：$goal
""".trimIndent()
}{total / 1024 / 1024} MiB" else "已接收：${'
            }
            status = "模型下载完成，可以离线使用。"
            localReady = true
           } catch (e: Exception) { error = e.message ?: "模型下载失败" }
           downloading = false
          }
         }, enabled = !downloading, modifier = Modifier.fillMaxWidth()) {
          Text(if (downloading) "正在下载…" else "下载本地 AI 模型")
         }
         if (downloading) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
         if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = Color.LightGray)
        }
       } else {
        Text("使用你配置的在线模型服务。联网和 API Key 由服务商提供。", fontSize = 12.sp, color = Color.LightGray)
       }
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("描述你想完成的任务", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       OutlinedTextField(goal, { goal = it }, Modifier.fillMaxWidth(), minLines = 4,
        placeholder = { Text("例如：帮我设计一个游戏经济系统分析 AI") })
       Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("生成","优化","分析").forEach { FilterChip(mode == it, { mode = it }, label = { Text(it) }) }
       }
       Button(onClick = {
        if (goal.isBlank()) { error = "请先描述目标"; return@Button }
        if (provider == "本地 AI" && !LocalModelManager.isInstalled(ctx)) { error = "请先下载本地模型"; return@Button }
        if (provider == "云端 AI" && key.isBlank()) { error = "请先设置云端 API Key"; return@Button }
        loading = true; error = ""; output = ""
        scope.launch {
         try {
          val prompt = instruction(mode, goal)
          output = if (provider == "本地 AI") LocalModelManager.generate(ctx, prompt) else CloudModel.request(base, model, key, prompt)
         } catch (e: Exception) { error = e.message ?: "生成失败" }
         loading = false
        }
       }, enabled = !loading && !downloading, modifier = Modifier.fillMaxWidth().height(50.dp)) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp)) else {
         Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("AI 开始${'$'}mode提示词")
        }
       }
       if (loading) Text(if (provider == "本地 AI") "本机正在推理，请稍候…" else "正在请求云端模型…", color = Color.LightGray, fontSize = 12.sp)
       if (error.isNotBlank()) Text(error, color = Color(0xFFFF8888))
      }
     }
    }
    if (output.isNotBlank()) item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("AI 生成结果", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       Text(output, lineHeight = 22.sp)
       OutlinedButton(onClick = {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("prompt", output))
       }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("复制提示词")
       }
      }
     }
    }
   }
  }
  if (settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("云端模型连接") },
   text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("仅在选择“云端 AI”时使用。支持 OpenAI 兼容接口。")
    OutlinedTextField(base, { base = it }, label = { Text("API Base URL") }, singleLine = true)
    OutlinedTextField(model, { model = it }, label = { Text("模型名称") }, singleLine = true)
    OutlinedTextField(key, { key = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
   } },
   confirmButton = { TextButton(onClick = { settings = false }) { Text("完成") } })
 }
}

private fun instruction(mode: String, goal: String) = """
你是资深提示词工程师。用户不需要自己编写提示词，你要根据目标自动设计。
模式：$mode
请生成可直接使用的高质量提示词，尽可能包含角色、目标、背景、输入、约束、执行步骤、输出格式和自检标准。不要捏造信息，缺少信息时标注合理假设。
用户目标：$goal
""".trimIndent()
}{received / 1024 / 1024} MiB（正在获取文件大小）"
            }
            status = "模型下载完成，可以离线使用。"
            localReady = true
           } catch (e: Exception) { error = e.message ?: "模型下载失败" }
           downloading = false
          }
         }, enabled = !downloading, modifier = Modifier.fillMaxWidth()) {
          Text(if (downloading) "正在下载…" else "下载本地 AI 模型")
         }
         if (downloading) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
         if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = Color.LightGray)
        }
       } else {
        Text("使用你配置的在线模型服务。联网和 API Key 由服务商提供。", fontSize = 12.sp, color = Color.LightGray)
       }
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("描述你想完成的任务", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       OutlinedTextField(goal, { goal = it }, Modifier.fillMaxWidth(), minLines = 4,
        placeholder = { Text("例如：帮我设计一个游戏经济系统分析 AI") })
       Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("生成","优化","分析").forEach { FilterChip(mode == it, { mode = it }, label = { Text(it) }) }
       }
       Button(onClick = {
        if (goal.isBlank()) { error = "请先描述目标"; return@Button }
        if (provider == "本地 AI" && !LocalModelManager.isInstalled(ctx)) { error = "请先下载本地模型"; return@Button }
        if (provider == "云端 AI" && key.isBlank()) { error = "请先设置云端 API Key"; return@Button }
        loading = true; error = ""; output = ""
        scope.launch {
         try {
          val prompt = instruction(mode, goal)
          output = if (provider == "本地 AI") LocalModelManager.generate(ctx, prompt) else CloudModel.request(base, model, key, prompt)
         } catch (e: Exception) { error = e.message ?: "生成失败" }
         loading = false
        }
       }, enabled = !loading && !downloading, modifier = Modifier.fillMaxWidth().height(50.dp)) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp)) else {
         Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("AI 开始${'$'}mode提示词")
        }
       }
       if (loading) Text(if (provider == "本地 AI") "本机正在推理，请稍候…" else "正在请求云端模型…", color = Color.LightGray, fontSize = 12.sp)
       if (error.isNotBlank()) Text(error, color = Color(0xFFFF8888))
      }
     }
    }
    if (output.isNotBlank()) item {
     Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
       Text("AI 生成结果", fontSize = 18.sp, fontWeight = FontWeight.Bold)
       Text(output, lineHeight = 22.sp)
       OutlinedButton(onClick = {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("prompt", output))
       }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("复制提示词")
       }
      }
     }
    }
   }
  }
  if (settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("云端模型连接") },
   text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("仅在选择“云端 AI”时使用。支持 OpenAI 兼容接口。")
    OutlinedTextField(base, { base = it }, label = { Text("API Base URL") }, singleLine = true)
    OutlinedTextField(model, { model = it }, label = { Text("模型名称") }, singleLine = true)
    OutlinedTextField(key, { key = it }, label = { Text("API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
   } },
   confirmButton = { TextButton(onClick = { settings = false }) { Text("完成") } })
 }
}

private fun instruction(mode: String, goal: String) = """
你是资深提示词工程师。用户不需要自己编写提示词，你要根据目标自动设计。
模式：$mode
请生成可直接使用的高质量提示词，尽可能包含角色、目标、背景、输入、约束、执行步骤、输出格式和自检标准。不要捏造信息，缺少信息时标注合理假设。
用户目标：$goal
""".trimIndent()
