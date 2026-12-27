package com.promptstudio.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object LocalModelManager {
    private const val MODEL_NAME = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
    private const val MODEL_URL = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/$MODEL_NAME"
    private const val MIN_MODEL_BYTES = 250L * 1024L * 1024L

    fun isInstalled(context: Context): Boolean {
        val file = File(context.filesDir, MODEL_NAME)
        return file.exists() && file.length() >= MIN_MODEL_BYTES
    }

    suspend fun download(context: Context, onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        val target = File(context.filesDir, MODEL_NAME)
        if (isInstalled(context)) return@withContext
        val partial = File(context.filesDir, "$MODEL_NAME.part")
        val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 60000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PromptStudioAI-Android")
        }
        try {
            connection.connect()
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("模型服务器返回 HTTP $code")
            val total = connection.contentLengthLong
            var received = 0L
            connection.inputStream.use { input ->
                partial.outputStream().buffered().use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        received += count
                        onProgress(received, total)
                    }
                }
            }
            if (received < MIN_MODEL_BYTES || (total > 0 && received != total)) {
                partial.delete()
                throw IllegalStateException("模型文件不完整：收到 ${'$'}received 字节，服务器声明 ${'$'}total 字节")
            }
            if (target.exists()) target.delete()
            if (!partial.renameTo(target)) throw IllegalStateException("无法保存模型文件")
        } finally {
            connection.disconnect()
        }
    }

    suspend fun generate(context: Context, prompt: String): String = withContext(Dispatchers.IO) {
        val modelFile = File(context.filesDir, MODEL_NAME)
        check(isInstalled(context)) { "本地模型尚未安装" }
        val engine = Engine(EngineConfig(
            modelPath = modelFile.absolutePath,
            backend = Backend.CPU(),
            cacheDir = context.cacheDir.absolutePath
        ))
        engine.use { loaded ->
            loaded.initialize()
            loaded.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(
                        "你是 PromptStudio AI，一名专业提示词工程师。你要把用户的自然语言目标转化为完整、清晰、可执行的高质量提示词。"
                    )
                )
            ).use { conversation ->
                conversation.sendMessage(prompt).toString()
            }
        }
    }
}
