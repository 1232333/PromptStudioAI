package com.promptstudio.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object LocalModelManager {
    private const val MODEL_NAME = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
    private const val MODEL_URL = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/$MODEL_NAME"
    private const val MIN_MODEL_BYTES = 250L * 1024L * 1024L
    private const val MAX_RETRIES = 5

    fun isInstalled(context: Context): Boolean {
        val file = File(context.filesDir, MODEL_NAME)
        return file.exists() && file.length() >= MIN_MODEL_BYTES
    }

    suspend fun download(context: Context, onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        val target = File(context.filesDir, MODEL_NAME)
        if (isInstalled(context)) return@withContext
        val partial = File(context.filesDir, "$MODEL_NAME.part")
        var lastError: Exception? = null

        for (attempt in 1..MAX_RETRIES) {
            var connection: HttpURLConnection? = null
            try {
                val offset = partial.takeIf { it.exists() }?.length() ?: 0L
                connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 30000
                    readTimeout = 45000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "PromptStudioAI-Android/0.2")
                    setRequestProperty("Accept-Encoding", "identity")
                    if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
                }

                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_PARTIAL) {
                    // Server honored Range; continue from the existing partial file.
                } else if (code == HttpURLConnection.HTTP_OK) {
                    // Server ignored Range (or this is a fresh download); restart safely.
                    if (offset > 0L) partial.delete()
                } else {
                    throw IllegalStateException("模型服务器返回 HTTP $code")
                }

                val append = code == HttpURLConnection.HTTP_PARTIAL && offset > 0L
                val responseLength = connection.contentLengthLong
                val contentRange = connection.getHeaderField("Content-Range")
                val rangeTotal = Regex("/(\\d+)$").find(contentRange.orEmpty())?.groupValues?.get(1)?.toLongOrNull()
                val total = rangeTotal ?: if (responseLength > 0L) responseLength + if (append) offset else 0L else -1L

                val contentType = connection.contentType.orEmpty()
                if (contentType.contains("text/html", ignoreCase = true)) {
                    throw IllegalStateException("模型服务器返回了网页而不是模型文件，请检查网络或稍后重试")
                }

                var received = if (append) offset else 0L
                onProgress(received, total)
                connection.inputStream.use { input ->
                    FileOutputStream(partial, append).buffered().use { output ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            received += count
                            onProgress(received, total)
                        }
                        output.flush()
                    }
                }

                if (received < MIN_MODEL_BYTES || (total > 0L && received != total)) {
                    throw IllegalStateException("模型尚未完整：已收到 ${received / 1024 / 1024} MiB，目标 ${if (total > 0) total / 1024 / 1024 else -1} MiB")
                }
                if (target.exists()) target.delete()
                if (!partial.renameTo(target)) throw IllegalStateException("无法保存模型文件")
                onProgress(target.length(), target.length())
                return@withContext
            } catch (e: Exception) {
                lastError = e
                if (attempt == MAX_RETRIES) break
                // Keep the .part file so the next attempt can resume with HTTP Range.
                delay((attempt * 1500L).coerceAtMost(6000L))
            } finally {
                connection?.disconnect()
            }
        }
        throw IllegalStateException(
            "模型下载失败，已保留已下载部分；再次点击可继续下载。原因：${lastError?.message ?: "未知网络错误"}",
            lastError
        )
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
