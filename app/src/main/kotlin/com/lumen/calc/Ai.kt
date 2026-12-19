package com.lumen.calc

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

internal data class AiMessage(val role: String, val content: String)

private const val DEFAULT_AI_BASE = "https://api.deepseek.com/v1"
private const val DEFAULT_AI_MODEL = "deepseek-chat"
private const val DEFAULT_AI_SYSTEM =
    "You are the assistant inside Lumen Calc, a calculator and study app. Answer in the user's language. " +
        "Be concise and practical; for math, show brief steps. You can help with calculations, formulas, " +
        "unit conversion, study planning, to-do lists and English vocabulary."

private data class AiPreset(val name: String, val baseUrl: String, val model: String)

private val AI_PRESETS = listOf(
    AiPreset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
    AiPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    AiPreset("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
    AiPreset("Ollama", "http://192.168.1.10:11434/v1", "qwen2.5:7b"),
    AiPreset("LM Studio", "http://192.168.1.10:1234/v1", "local-model"),
)

internal class AiStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_ai", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = sp.getString("baseUrl", DEFAULT_AI_BASE) ?: DEFAULT_AI_BASE
        set(v) = sp.edit().putString("baseUrl", v.trim()).apply()

    var apiKey: String
        get() = sp.getString("apiKey", "") ?: ""
        set(v) = sp.edit().putString("apiKey", v.trim()).apply()

    var model: String
        get() = sp.getString("model", DEFAULT_AI_MODEL) ?: DEFAULT_AI_MODEL
        set(v) = sp.edit().putString("model", v.trim()).apply()

    var systemPrompt: String
        get() = sp.getString("systemPrompt", DEFAULT_AI_SYSTEM) ?: DEFAULT_AI_SYSTEM
        set(v) = sp.edit().putString("systemPrompt", v).apply()

    fun loadMessages(): List<AiMessage> = runCatching {
        val arr = JSONArray(sp.getString("messages", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            AiMessage(o.optString("role", "user"), o.optString("content", ""))
        }.filter { it.content.isNotBlank() }
    }.getOrDefault(emptyList())

    fun saveMessages(list: List<AiMessage>) {
        runCatching {
            val arr = JSONArray()
            list.filter { it.content.isNotBlank() }.forEach { m ->
                arr.put(JSONObject().put("role", m.role).put("content", m.content))
            }
            sp.edit().putString("messages", arr.toString()).apply()
        }
    }
}

@Composable
internal fun AiChatScreen(lang: Lang) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val store = remember { AiStore(context) }
    val messages = remember { mutableStateListOf<AiMessage>().apply { addAll(store.loadMessages()) } }
    var input by remember { mutableStateOf("") }
    var streaming by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var configVersion by remember { mutableIntStateOf(0) }
    var currentJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val cfg = remember(configVersion) { Triple(store.baseUrl, store.apiKey, store.model) }
    val hasKey = cfg.second.isNotBlank()
    val hostLabel = runCatching {
        cfg.first.substringAfter("://").substringBefore("/")
    }.getOrDefault(cfg.first)

    DisposableEffect(Unit) {
        onDispose { currentJob?.cancel() }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || streaming) return
        val base = store.baseUrl.trim()
        val key = store.apiKey.trim()
        val model = store.model.trim()
        val sys = store.systemPrompt
        if (key.isBlank()) {
            error = tr(lang, "Add a Base URL and API key first.", "请先在设置里填写接口地址和 API Key。")
            showSettings = true
            return
        }
        if (base.isBlank() || model.isBlank()) {
            error = tr(lang, "Base URL and model are required.", "接口地址和模型名不能为空。")
            showSettings = true
            return
        }
        input = ""
        error = null
        messages.add(AiMessage("user", trimmed))
        val assistantIndex = messages.size
        messages.add(AiMessage("assistant", ""))
        store.saveMessages(messages)
        val payload = buildAiPayload(model, sys, messages.subList(0, assistantIndex).toList())
        streaming = true
        currentJob = scope.launch {
            val channel = Channel<String>(Channel.UNLIMITED)
            val producer = launch(Dispatchers.IO) {
                try {
                    streamAiChat(base, key, payload) { delta -> channel.trySend(delta) }
                    channel.close()
                } catch (e: CancellationException) {
                    channel.close(e)
                    throw e
                } catch (e: Exception) {
                    channel.close(e)
                }
            }
            try {
                for (delta in channel) {
                    if (assistantIndex < messages.size) {
                        val cur = messages[assistantIndex].content
                        messages[assistantIndex] = AiMessage("assistant", cur + delta)
                    }
                }
                producer.join()
                if (assistantIndex < messages.size && messages[assistantIndex].content.isBlank()) {
                    messages[assistantIndex] = AiMessage("assistant", tr(lang, "(empty reply)", "（没有收到回复）"))
                }
            } catch (e: CancellationException) {
                producer.cancel()
                throw e
            } catch (e: Exception) {
                producer.cancel()
                if (assistantIndex < messages.size && messages[assistantIndex].content.isBlank()) {
                    messages.removeAt(assistantIndex)
                }
                error = friendlyAiError(e, lang)
            } finally {
                streaming = false
                currentJob = null
                store.saveMessages(messages)
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr(lang, "AI assistant", "AI 助手"), style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (hasKey) "${cfg.third} · $hostLabel"
                    else tr(lang, "Bring your own key · OpenAI-compatible", "自带 Key · 兼容 OpenAI 接口"),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { showSettings = true }) { Text(tr(lang, "Settings", "设置")) }
            TextButton(onClick = {
                if (streaming) {
                    currentJob?.cancel()
                    streaming = false
                }
                messages.clear()
                store.saveMessages(emptyList())
                error = null
            }) { Text(tr(lang, "New", "新对话")) }
        }

        if (!hasKey) {
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(tokens.card))
                    .background(cs.secondaryContainer.copy(alpha = 0.6f))
                    .padding(16.dp),
            ) {
                Text(
                    tr(lang, "Connect any OpenAI-compatible endpoint to start. Your key stays on this device.", "填写兼容 OpenAI 的接口地址和 API Key 即可开始；Key 只保存在本机。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSecondaryContainer,
                )
                Spacer(Modifier.height(10.dp))
                Button(onClick = { showSettings = true }, shape = RoundedCornerShape(tokens.button)) {
                    Text(tr(lang, "Configure", "去配置"))
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (messages.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(tr(lang, "Ask anything", "问点什么"), style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
                Spacer(Modifier.height(6.dp))
                Text(
                    tr(lang, "Calculations, formulas, study plans or word examples — the assistant can help.", "计算、公式、学习计划或单词例句，都可以问它。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                val suggestions = listOf(
                    tr(lang, "Explain the Pythagorean theorem with an example", "用例子解释勾股定理"),
                    tr(lang, "How do I calculate 20% off 80?", "20% off 80 怎么算？"),
                    tr(lang, "Give me 5 English words with example sentences", "给我 5 个英语单词和例句"),
                    tr(lang, "Convert 12.5 cm to inches", "把 12.5 cm 换算成英寸"),
                )
                suggestions.forEach { s ->
                    SmallChip(s, modifier = Modifier.padding(vertical = 3.dp)) { send(s) }
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(messages) { msg ->
                    AiBubble(msg, showCursor = streaming && msg == messages.lastOrNull())
                }
            }
        }

        error?.let { msg ->
            Text(
                msg,
                style = MaterialTheme.typography.bodySmall,
                color = cs.error,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(tr(lang, "Message the assistant…", "给 AI 发消息…")) },
                maxLines = 4,
                shape = RoundedCornerShape(tokens.field),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            if (streaming) {
                TextButton(onClick = {
                    currentJob?.cancel()
                    streaming = false
                }) { Text(tr(lang, "Stop", "停止")) }
            } else {
                Button(
                    onClick = { send(input) },
                    enabled = input.isNotBlank(),
                    shape = RoundedCornerShape(tokens.button),
                ) { Text(tr(lang, "Send", "发送")) }
            }
        }
    }

    if (showSettings) {
        AiSettingsDialog(
            lang = lang,
            store = store,
            onDismiss = { showSettings = false },
            onSaved = {
                configVersion += 1
                showSettings = false
            },
        )
    }
}

@Composable
private fun AiBubble(msg: AiMessage, showCursor: Boolean) {
    val cs = MaterialTheme.colorScheme
    val isUser = msg.role == "user"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (isUser) cs.primaryContainer else cs.surfaceVariant.copy(alpha = 0.7f))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                if (msg.content.isEmpty() && showCursor) "…" else msg.content,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isUser) cs.onPrimaryContainer else cs.onSurface,
            )
        }
    }
}

@Composable
private fun AiSettingsDialog(
    lang: Lang,
    store: AiStore,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var baseUrl by remember { mutableStateOf(store.baseUrl) }
    var apiKey by remember { mutableStateOf(store.apiKey) }
    var model by remember { mutableStateOf(store.model) }
    var systemPrompt by remember { mutableStateOf(store.systemPrompt) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(lang, "AI settings", "AI 设置")) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(tr(lang, "Presets", "快捷预设"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AI_PRESETS.forEach { p ->
                        SmallChip(p.name) {
                            baseUrl = p.baseUrl
                            model = p.model
                        }
                    }
                }
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text(tr(lang, "Base URL", "接口地址 Base URL")) },
                    placeholder = { Text("https://api.deepseek.com/v1") },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text(tr(lang, "Model", "模型")) },
                    placeholder = { Text("deepseek-chat") },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = { systemPrompt = it },
                    label = { Text(tr(lang, "System prompt", "系统提示词")) },
                    minLines = 2,
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    tr(lang, "The key is stored only in this app's private storage. Use https for public services; http:// is allowed for local LAN endpoints (Ollama / LM Studio).", "Key 只保存在本应用私有存储；公网服务请用 https，局域网本地服务（Ollama / LM Studio）可用 http。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                store.baseUrl = baseUrl
                store.apiKey = apiKey
                store.model = model
                store.systemPrompt = systemPrompt
                onSaved()
            }) { Text(tr(lang, "Save", "保存")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr(lang, "Cancel", "取消")) }
        },
    )
}

private fun buildAiPayload(model: String, systemPrompt: String, history: List<AiMessage>): JSONObject {
    val arr = JSONArray()
    if (systemPrompt.isNotBlank()) {
        arr.put(JSONObject().put("role", "system").put("content", systemPrompt))
    }
    history.forEach { m ->
        if (m.content.isNotBlank()) {
            arr.put(JSONObject().put("role", m.role).put("content", m.content))
        }
    }
    return JSONObject()
        .put("model", model)
        .put("messages", arr)
        .put("stream", true)
        .put("temperature", 0.7)
}

private fun jsonError(body: String): String = runCatching {
    val obj = JSONObject(body)
    when (val err = obj.opt("error")) {
        is JSONObject -> err.optString("message").ifBlank { body.take(240) }
        is String -> err
        else -> obj.optString("message").ifBlank { body.take(240) }
    }
}.getOrDefault(body.take(240).ifBlank { "unknown error" })

private suspend fun streamAiChat(
    baseUrl: String,
    apiKey: String,
    payload: JSONObject,
    onDelta: (String) -> Unit,
) = withContext(Dispatchers.IO) {
    val url = URL(baseUrl.trimEnd('/') + "/chat/completions")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 120_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        setRequestProperty("Accept", "text/event-stream")
        setRequestProperty("User-Agent", "LumenCalcAI/10.1.1")
    }
    try {
        conn.outputStream.use { out -> out.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val errBody = runCatching {
                conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull().orEmpty()
            throw IOException("HTTP $code: ${jsonError(errBody)}")
        }
        conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            var sawSse = false
            while (true) {
                val line = reader.readLine() ?: break
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                if (!trimmed.startsWith("data:")) {
                    // Some gateways ignore stream=true and return a plain JSON body.
                    if (!sawSse && trimmed.startsWith("{")) {
                        val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                        val content = obj?.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
                        if (content.isNotEmpty()) onDelta(content)
                        return@withContext
                    }
                    continue
                }
                sawSse = true
                val data = trimmed.removePrefix("data:").trim()
                if (data == "[DONE]") break
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                if (obj.has("error")) throw IOException(jsonError(data))
                val choices = obj.optJSONArray("choices") ?: continue
                val choice = choices.optJSONObject(0) ?: continue
                val delta = choice.optJSONObject("delta")
                val content = if (delta != null && !delta.isNull("content")) delta.optString("content") else ""
                if (content.isNotEmpty()) onDelta(content)
            }
        }
    } finally {
        runCatching { conn.disconnect() }
    }
}

private fun friendlyAiError(e: Throwable, lang: Lang): String {
    val msg = e.message.orEmpty()
    return when {
        msg.contains("HTTP 401") || msg.contains("HTTP 403") ->
            tr(lang, "API key rejected (HTTP 401/403). Check the key in Settings.", "API Key 被拒绝（401/403），请在设置里检查。")
        msg.contains("HTTP 404") ->
            tr(lang, "Endpoint not found (HTTP 404). Check Base URL and model name.", "接口未找到（404），请检查 Base URL 与模型名。")
        msg.contains("HTTP 429") ->
            tr(lang, "Rate limited or out of quota (HTTP 429).", "请求太频繁或额度不足（429）。")
        msg.contains("HTTP 400") ->
            tr(lang, "Bad request: $msg", "请求参数有误：$msg")
        e is SocketTimeoutException || msg.contains("timed out", true) || msg.contains("timeout", true) ->
            tr(lang, "Request timed out. Check the network and Base URL.", "请求超时，请检查网络与接口地址。")
        msg.contains("Unable to resolve host") || msg.contains("Failed to connect") || e is IOException && msg.contains("connect", true) ->
            tr(lang, "Network error — check your connection and Base URL.", "网络连接失败，请检查网络与接口地址。")
        else ->
            tr(lang, "Request failed: ${msg.ifBlank { e.javaClass.simpleName }}", "请求失败：${msg.ifBlank { e.javaClass.simpleName }}")
    }
}
