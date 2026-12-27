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
import java.io.FileOutputStream

object LocalModelManager {
    private const val MODEL_NAME = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
    private const val MIN_MODEL_BYTES = 250L * 1024L * 1024L

    fun isInstalled(context: Context): Boolean {
        val file = File(context.filesDir, MODEL_NAME)
        return file.exists() && file.length() >= MIN_MODEL_BYTES
    }

    /**
     * The model is bundled inside the APK by the CI workflow.
     * First launch copies it into app-private storage; no model download or API key is needed.
     */
    suspend fun installBundledModel(
        context: Context,
        onProgress: (Long, Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (isInstalled(context)) return@withContext

        val target = File(context.filesDir, MODEL_NAME)
        val partial = File(context.filesDir, "$MODEL_NAME.part")
        val assetSize = context.assets.open(MODEL_NAME).use { it.available().toLong() }
        require(assetSize >= MIN_MODEL_BYTES) {
            "安装包内没有完整的本地模型（模型资源大小异常：$assetSize 字节）。请下载包含模型的完整 APK。"
        }

        var copied = 0L
        try {
            context.assets.open(MODEL_NAME).buffered().use { input ->
                FileOutputStream(partial).buffered().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        copied += count
                        onProgress(copied, assetSize)
                    }
                    output.flush()
                }
            }
            require(copied >= MIN_MODEL_BYTES) { "内置模型复制不完整：仅复制了 ${copied / 1024 / 1024} MiB" }
            if (target.exists()) target.delete()
            check(partial.renameTo(target)) { "无法将内置模型保存到应用目录" }
            onProgress(target.length(), assetSize)
        } catch (e: Exception) {
            // Keep the partial file for diagnosis, but never treat it as an installed model.
            throw IllegalStateException("内置模型准备失败：${e.message}", e)
        }
    }

    suspend fun generate(context: Context, prompt: String): String = withContext(Dispatchers.IO) {
        val modelFile = File(context.filesDir, MODEL_NAME)
        check(isInstalled(context)) { "本地模型尚未准备好" }
        val engine = Engine(
            EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                cacheDir = context.cacheDir.absolutePath
            )
        )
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
