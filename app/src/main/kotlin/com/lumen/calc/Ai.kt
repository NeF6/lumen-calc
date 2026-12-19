package com.lumen.calc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.random.Random

internal data class AiMessage(
    val role: String,
    val content: String,
    val display: String? = null,
    val graph: String? = null,
    val reasoning: String? = null,
)

internal data class AiProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val models: List<String>,
    val model: String,
    val compatMode: Boolean = false,
)

internal data class AiConversation(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messages: List<AiMessage>,
)

private data class AiAttachment(
    val name: String,
    val mime: String,
    val size: Long,
    /** 0 = image (vision), 1 = text file */
    val kind: Int,
    val text: String? = null,
    val imageDataUrl: String? = null,
)

private data class AiPreset(val name: String, val baseUrl: String, val model: String, val extraModels: List<String> = emptyList())

private val AI_PRESETS = listOf(
    AiPreset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", listOf("deepseek-chat", "deepseek-reasoner")),
    AiPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini", listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini")),
    AiPreset("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini", listOf("openai/gpt-4o-mini")),
    AiPreset("Ollama", "http://192.168.1.10:11434/v1", "qwen2.5:7b", listOf("qwen2.5:7b")),
    AiPreset("LM Studio", "http://192.168.1.10:1234/v1", "local-model", listOf("local-model")),
)

private const val DEFAULT_BASE = "https://api.deepseek.com/v1"
private const val DEFAULT_MODEL = "deepseek-chat"
private const val DEFAULT_SYSTEM =
    "You are the AI assistant inside Lumen Calc, a calculator and study app. Answer in the user's language. " +
        "Be concise and practical. You can control the app with the provided tools:\n" +
        "- create_vocabulary: when the user sends an English word list (text or image), create the words in the vocabulary trainer. " +
        "Always fill meaning, part of speech (pos: n./v./adj./adv. ...) and tag (deck) such as Unit1, Unit2 when the image shows a unit heading.\n" +
        "- create_todos: when the user sends a homework sheet / task list, create to-do items with clear short titles.\n" +
        "- plot_function: use the app's function graph when the user asks to plot / draw a function. Use x as the variable.\n" +
        "- calculate: evaluate arithmetic expressions exactly with the app's calculator when precision matters.\n" +
        "After using tools, briefly summarise what you created for the user."

private fun newAiId(): String = System.currentTimeMillis().toString(36) + Random.nextInt(1000).toString(36)

internal class AiStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_ai", Context.MODE_PRIVATE)

    var selectedProviderId: String?
        get() = sp.getString("selectedProviderId", null)
        set(v) = sp.edit().putString("selectedProviderId", v).apply()

    var reasoning: String
        get() = sp.getString("reasoning", "off") ?: "off"
        set(v) = sp.edit().putString("reasoning", v).apply()

    var currentConversationId: String?
        get() = sp.getString("currentConversationId", null)
        set(v) = sp.edit().putString("currentConversationId", v).apply()

    fun loadProviders(): List<AiProvider> {
        val raw = sp.getString("providers", null)
        if (raw == null) {
            val base = sp.getString("baseUrl", null)?.ifBlank { null } ?: DEFAULT_BASE
            val key = sp.getString("apiKey", "") ?: ""
            val model = sp.getString("model", null)?.ifBlank { null } ?: DEFAULT_MODEL
            val migrated = AiProvider(
                id = "default",
                name = when {
                    base.contains("deepseek") -> "DeepSeek"
                    base.contains("openai") -> "OpenAI"
                    base.contains("openrouter") -> "OpenRouter"
                    else -> "Custom"
                },
                baseUrl = base,
                apiKey = key,
                models = listOf(model),
                model = model,
            )
            saveProviders(listOf(migrated))
            return listOf(migrated)
        }
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val modelsArr = o.optJSONArray("models") ?: JSONArray()
                val models = (0 until modelsArr.length()).map { modelsArr.optString(it) }.filter { it.isNotBlank() }
                AiProvider(
                    id = o.optString("id").ifBlank { newAiId() },
                    name = o.optString("name").ifBlank { "Provider" },
                    baseUrl = o.optString("baseUrl"),
                    apiKey = o.optString("apiKey"),
                    models = models,
                    model = o.optString("model").ifBlank { models.firstOrNull() ?: "" },
                    compatMode = o.optBoolean("compatMode", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveProviders(list: List<AiProvider>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("id", p.id).put("name", p.name).put("baseUrl", p.baseUrl)
                        .put("apiKey", p.apiKey).put("model", p.model).put("compatMode", p.compatMode)
                        .put("models", JSONArray(p.models))
                )
            }
            sp.edit().putString("providers", arr.toString()).apply()
        }
    }

    fun loadConversations(): List<AiConversation> {
        val raw = sp.getString("conversations", null)
        if (raw == null) {
            // Migrate the old single-message history if present.
            val old = runCatching {
                val arr = JSONArray(sp.getString("messages", "[]") ?: "[]")
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val display = o.optString("display", "").ifBlank { null }
                    AiMessage(o.optString("role", "user"), o.optString("content", ""), display)
                }.filter { it.content.isNotBlank() }
            }.getOrDefault(emptyList())
            if (old.isEmpty()) return emptyList()
            return listOf(AiConversation(newAiId(), conversationTitle(old), System.currentTimeMillis(), old))
        }
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val msgs = o.optJSONArray("messages") ?: JSONArray()
                val list = (0 until msgs.length()).mapNotNull { j ->
                    val m = msgs.optJSONObject(j) ?: return@mapNotNull null
                    AiMessage(
                        role = m.optString("role", "user"),
                        content = m.optString("content", ""),
                        display = m.optString("display", "").ifBlank { null },
                        graph = m.optString("graph", "").ifBlank { null },
                        reasoning = m.optString("reasoning", "").ifBlank { null },
                    )
                }.filter { it.content.isNotBlank() || !it.graph.isNullOrBlank() || !it.reasoning.isNullOrBlank() }
                AiConversation(
                    id = o.optString("id").ifBlank { newAiId() },
                    title = o.optString("title").ifBlank { "新对话" },
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    messages = list,
                )
            }.filter { it.messages.isNotEmpty() }
        }.getOrDefault(emptyList())
    }

    fun saveConversations(list: List<AiConversation>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { c ->
                val msgs = JSONArray()
                c.messages.forEach { m ->
                    val o = JSONObject().put("role", m.role).put("content", m.content)
                    if (m.display != null) o.put("display", m.display)
                    if (m.graph != null) o.put("graph", m.graph)
                    if (m.reasoning != null) o.put("reasoning", m.reasoning)
                    msgs.put(o)
                }
                arr.put(JSONObject().put("id", c.id).put("title", c.title).put("updatedAt", c.updatedAt).put("messages", msgs))
            }
            sp.edit().putString("conversations", arr.toString()).apply()
        }
    }
}

private fun conversationTitle(messages: List<AiMessage>): String =
    messages.firstOrNull { it.role == "user" }?.let { (it.display ?: it.content).lineSequence().lastOrNull { l -> l.isNotBlank() }?.trim() }?.take(24)
        ?.ifBlank { null } ?: "新对话"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiChatScreen(lang: Lang, onOpenGraph: (String) -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val store = remember { AiStore(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val providers = remember { mutableStateListOf<AiProvider>().apply { addAll(store.loadProviders()) } }
    var selectedProviderId by remember { mutableStateOf(store.selectedProviderId ?: providers.firstOrNull()?.id) }
    var reasoning by remember { mutableStateOf(store.reasoning) }
    val provider = providers.firstOrNull { it.id == selectedProviderId } ?: providers.firstOrNull()

    val conversations = remember {
        val list = store.loadConversations().toMutableList()
        if (list.isEmpty()) list.add(AiConversation(newAiId(), "新对话", System.currentTimeMillis(), emptyList()))
        mutableStateListOf<AiConversation>().apply { addAll(list) }
    }
    var currentId by remember {
        mutableStateOf(store.currentConversationId?.takeIf { id -> conversations.any { it.id == id } } ?: conversations.first().id)
    }
    val messages = remember {
        mutableStateListOf<AiMessage>().apply { addAll(conversations.firstOrNull { it.id == currentId }?.messages ?: emptyList()) }
    }

    var input by remember { mutableStateOf("") }
    var streaming by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var currentJob by remember { mutableStateOf<Job?>(null) }
    var pendingAttachment by remember { mutableStateOf<AiAttachment?>(null) }
    var preparingAttachment by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf("chat") }
    var editingProviderId by remember { mutableStateOf<String?>(null) }

    fun persistCurrent() {
        val idx = conversations.indexOfFirst { it.id == currentId }
        if (idx < 0) return
        val title = conversations[idx].title.takeIf { it.isNotBlank() && it != "新对话" } ?: conversationTitle(messages)
        conversations[idx] = conversations[idx].copy(
            title = title,
            updatedAt = System.currentTimeMillis(),
            messages = messages.toList(),
        )
        store.saveConversations(conversations)
        store.currentConversationId = currentId
    }

    fun switchConversation(id: String) {
        if (id == currentId) return
        persistCurrent()
        currentId = id
        messages.clear()
        messages.addAll(conversations.firstOrNull { it.id == id }?.messages ?: emptyList())
        store.currentConversationId = id
        error = null
    }

    fun newConversation() {
        if (messages.isNotEmpty()) persistCurrent()
        val conv = AiConversation(newAiId(), "新对话", System.currentTimeMillis(), emptyList())
        conversations.add(0, conv)
        currentId = conv.id
        messages.clear()
        store.currentConversationId = conv.id
        store.saveConversations(conversations)
        error = null
        pendingAttachment = null
    }

    fun deleteConversation(id: String) {
        if (streaming && id == currentId) {
            currentJob?.cancel()
            streaming = false
        }
        conversations.removeAll { it.id == id }
        if (conversations.isEmpty()) {
            conversations.add(AiConversation(newAiId(), "新对话", System.currentTimeMillis(), emptyList()))
        }
        if (conversations.none { it.id == currentId }) {
            currentId = conversations.first().id
            messages.clear()
            messages.addAll(conversations.first().messages)
        }
        store.currentConversationId = currentId
        store.saveConversations(conversations)
    }

    fun updateProvider(updated: AiProvider) {
        val idx = providers.indexOfFirst { it.id == updated.id }
        if (idx >= 0) providers[idx] = updated else providers.add(updated)
        selectedProviderId = updated.id
        store.selectedProviderId = updated.id
        store.saveProviders(providers)
    }

    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    LaunchedEffect(imeVisible) {
        if (imeVisible && messages.isNotEmpty()) {
            runCatching { listState.scrollToItem(messages.lastIndex) }
        }
    }
    LaunchedEffect(messages.size, currentId) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    fun attachFrom(uri: Uri, preferImage: Boolean) {
        preparingAttachment = true
        error = null
        scope.launch {
            val att = withContext(Dispatchers.IO) { prepareAiAttachment(context, uri, preferImage) }
            pendingAttachment = att
            preparingAttachment = false
            if (att == null) {
                error = tr(
                    lang,
                    "Could not read that file. Images and text-like files (txt, md, csv, json, code, docx) are supported.",
                    "无法读取该文件。目前支持图片和文本类文件（txt / md / csv / json / 代码 / docx）。",
                )
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) attachFrom(uri, preferImage = true)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachFrom(uri, preferImage = false)
    }

    DisposableEffect(Unit) {
        onDispose {
            currentJob?.cancel()
            persistCurrent()
        }
    }

    fun send(text: String) {
        val trimmed = text.trim()
        val att = pendingAttachment
        if ((trimmed.isEmpty() && att == null) || streaming || preparingAttachment) return
        val p = provider
        if (p == null) {
            error = tr(lang, "Add a provider first.", "请先添加提供方。")
            editingProviderId = null
            screen = "edit"
            return
        }
        if (p.baseUrl.isBlank() || p.model.isBlank()) {
            error = tr(lang, "Base URL and model are required.", "接口地址和模型名不能为空。")
            editingProviderId = p.id
            screen = "edit"
            return
        }
        if (p.apiKey.isBlank() && !p.baseUrl.contains("localhost") && !p.baseUrl.contains("127.0.0.1")) {
            error = tr(lang, "Add an API key for this provider.", "请先在提供方里填写 API Key。")
            editingProviderId = p.id
            screen = "edit"
            return
        }
        val userText = when {
            trimmed.isNotEmpty() -> trimmed
            att == null -> return
            att.kind == 0 -> tr(lang, "Describe this image.", "请描述这张图片。")
            else -> tr(lang, "Summarise this file.", "请总结这个文件。")
        }
        val display = when {
            att == null -> userText
            att.kind == 0 -> "📷 ${att.name}\n$userText"
            else -> "📎 ${att.name}\n$userText"
        }
        val apiContent = when {
            att == null -> userText
            att.kind == 0 -> display
            else -> "$userText\n\n[File: ${att.name}]\n${att.text.orEmpty()}"
        }
        val imageDataUrl = if (att != null && att.kind == 0) att.imageDataUrl else null
        input = ""
        pendingAttachment = null
        error = null
        messages.add(AiMessage("user", apiContent, display))
        val assistantIndex = messages.size
        messages.add(AiMessage("assistant", ""))
        persistCurrent()

        val base = p.baseUrl.trim()
        val key = p.apiKey.trim()
        val model = p.model.trim()
        val compat = p.compatMode
        val reasoningValue = reasoning
        val history = messages.subList(0, assistantIndex).toList()

        streaming = true
        currentJob = scope.launch {
            val notes = mutableListOf<String>()
            var graphExpr: String? = null
            val allText = StringBuilder()
            val allReasoning = StringBuilder()
            fun refreshAssistant() {
                val content = allText.toString()
                val display = when {
                    notes.isEmpty() && content.isNotEmpty() -> null
                    notes.isEmpty() -> null
                    else -> buildString {
                        notes.forEach { append("🔧 ").append(it).append("\n") }
                        if (content.isNotBlank()) append("\n").append(content)
                    }.trim()
                }
                if (assistantIndex < messages.size) {
                    messages[assistantIndex] = AiMessage(
                        "assistant",
                        content,
                        display,
                        graphExpr,
                        allReasoning.toString().ifBlank { null },
                    )
                }
            }
            try {
                val transcript = buildTranscript(model, history, imageDataUrl, compat)
                var round = 0
                while (round < 5) {
                    val payload = buildAiPayload(model, transcript, tools = true, reasoning = reasoningValue)
                    val result = streamAiChat(
                        base, key, payload,
                        onDelta = { delta ->
                            allText.append(delta)
                            refreshAssistant()
                        },
                        onReasoning = { chunk ->
                            allReasoning.append(chunk)
                            refreshAssistant()
                        },
                    )
                    if (result.toolCalls.isEmpty()) break
                    // Assistant message carrying the tool calls.
                    val assistantJson = JSONObject().put("role", "assistant")
                    if (result.content.isNotBlank()) assistantJson.put("content", result.content)
                    val tcArr = JSONArray()
                    result.toolCalls.forEach { tc ->
                        tcArr.put(
                            JSONObject().put("id", tc.id).put("type", "function")
                                .put("function", JSONObject().put("name", tc.name).put("arguments", tc.arguments))
                        )
                    }
                    assistantJson.put("tool_calls", tcArr)
                    transcript.add(assistantJson)
                    for (tc in result.toolCalls) {
                        val outcome = executeAiTool(context, lang, tc.name, tc.arguments)
                        notes.add(outcome.summary)
                        if (outcome.graph != null) graphExpr = outcome.graph
                        transcript.add(
                            JSONObject().put("role", "tool").put("tool_call_id", tc.id).put("content", outcome.json)
                        )
                        refreshAssistant()
                    }
                    round++
                }
                val content = allText.toString()
                if (content.isBlank() && notes.isEmpty()) {
                    allText.append(tr(lang, "(empty reply)", "（没有收到回复）"))
                }
                refreshAssistant()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (assistantIndex < messages.size && messages[assistantIndex].content.isBlank() && notes.isEmpty()) {
                    messages.removeAt(assistantIndex)
                }
                error = friendlyAiError(e, lang)
            } finally {
                streaming = false
                currentJob = null
                persistCurrent()
            }
        }
    }

    if (screen == "providers") {
        AiProvidersScreen(
            lang = lang,
            providers = providers,
            selectedId = provider?.id,
            onSelect = { p ->
                selectedProviderId = p.id
                store.selectedProviderId = p.id
                screen = "chat"
            },
            onEdit = { p ->
                editingProviderId = p.id
                screen = "edit"
            },
            onAdd = {
                editingProviderId = null
                screen = "edit"
            },
            onDelete = { p ->
                providers.removeAll { it.id == p.id }
                store.saveProviders(providers)
                if (selectedProviderId == p.id) {
                    selectedProviderId = providers.firstOrNull()?.id
                    store.selectedProviderId = selectedProviderId
                }
            },
            onBack = { screen = "chat" },
        )
        return
    }
    if (screen == "edit") {
        val initial = providers.firstOrNull { it.id == editingProviderId }
        AiProviderEditScreen(
            lang = lang,
            initial = initial,
            onCancel = { screen = if (providers.isEmpty()) "providers" else "chat" },
            onSave = { p ->
                updateProvider(p)
                screen = "chat"
            },
        )
        return
    }

    val hasUsableProvider = provider != null && (provider.apiKey.isNotBlank() || provider.baseUrl.contains("localhost") || provider.baseUrl.contains("127.0.0.1"))
    val canSend = (input.isNotBlank() || pendingAttachment != null) && !preparingAttachment && !streaming

    Column(
        Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // ---- top bar: menu · model pill · new chat ----
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(R.drawable.ic_ai_menu, tr(lang, "History", "历史对话")) { if (!streaming) showHistory = true }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = cs.surface,
                    shadowElevation = 4.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showModelMenu = true },
                ) {
                    Row(
                        Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            provider?.model?.ifBlank { tr(lang, "Choose model", "选择模型") } ?: tr(lang, "Choose model", "选择模型"),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("▾", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    }
                }
                DropdownMenu(
                    expanded = showModelMenu,
                    onDismissRequest = { showModelMenu = false },
                    modifier = Modifier.widthIn(min = 260.dp, max = 320.dp).heightIn(max = 480.dp),
                    shape = RoundedCornerShape(tokens.large),
                    containerColor = cs.surface,
                    tonalElevation = 0.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                ) {
                    Text(
                        tr(lang, "Providers", "提供方"),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    providers.forEach { p ->
                        DropdownMenuItem(
                            text = {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (p.id == provider?.id) Text("✓", color = cs.primary)
                                }
                            },
                            onClick = {
                                selectedProviderId = p.id
                                store.selectedProviderId = p.id
                                showModelMenu = false
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(tr(lang, "Manage providers…", "管理提供方…"), color = cs.primary) },
                        onClick = { showModelMenu = false; screen = "providers" },
                    )
                    HorizontalDivider()
                    Text(
                        tr(lang, "Model", "模型"),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    val models = provider?.models ?: emptyList()
                    if (models.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text(tr(lang, "Edit provider to add models", "去提供方设置添加模型"), color = cs.onSurfaceVariant) },
                            onClick = {
                                showModelMenu = false
                                editingProviderId = provider?.id
                                screen = "edit"
                            },
                        )
                    } else {
                        models.forEach { m ->
                            DropdownMenuItem(
                                text = {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(m, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (m == provider?.model) Text("✓", color = cs.primary)
                                    }
                                },
                                onClick = {
                                    if (provider != null) updateProvider(provider.copy(model = m))
                                    showModelMenu = false
                                },
                            )
                        }
                    }
                    HorizontalDivider()
                    Text(
                        tr(lang, "Reasoning", "推理强度"),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    listOf(
                        "off" to tr(lang, "Off", "关闭"),
                        "low" to tr(lang, "Low", "低"),
                        "medium" to tr(lang, "High", "高"),
                        "high" to tr(lang, "Max", "最高"),
                    ).forEach { (key, label) ->
                        DropdownMenuItem(
                            text = {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    if (reasoning == key) Text("✓", color = cs.primary)
                                }
                            },
                            onClick = {
                                reasoning = key
                                store.reasoning = key
                                showModelMenu = false
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            RoundIconButton(R.drawable.ic_ai_new, tr(lang, "New chat", "新对话")) { if (!streaming) newConversation() }
        }

        // ---- messages / empty state ----
        if (messages.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (!hasUsableProvider) {
                    Column(
                        Modifier.padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tr(lang, "No provider configured", "还没有配置提供方"), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            tr(lang, "Add an OpenAI-compatible provider (base URL, key, model) to start chatting.", "添加一个兼容 OpenAI 的提供方（接口地址、Key、模型）后即可开始对话。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                editingProviderId = provider?.id
                                screen = if (provider == null) "edit" else "edit"
                            },
                            shape = RoundedCornerShape(tokens.button),
                        ) { Text(if (provider == null) tr(lang, "Add provider", "添加提供方") else tr(lang, "Configure provider", "配置提供方")) }
                    }
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                items(messages) { msg ->
                    AiBubble(msg, showCursor = streaming && msg == messages.lastOrNull(), onOpenGraph = onOpenGraph, lang = lang)
                }
            }
        }

        // ---- pending attachment / error ----
        if (preparingAttachment || pendingAttachment != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (preparingAttachment) {
                    Text(tr(lang, "Reading attachment…", "正在读取附件…"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                } else {
                    val att = pendingAttachment
                    if (att != null) {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(tokens.small))
                                .background(cs.secondaryContainer)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                (if (att.kind == 0) "📷 " else "📎 ") + att.name + " · " + formatSize(att.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "×",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSecondaryContainer,
                                modifier = Modifier.clickable { pendingAttachment = null },
                            )
                        }
                    }
                }
            }
        }
        error?.let { msg ->
            Text(
                msg,
                style = MaterialTheme.typography.bodySmall,
                color = cs.error,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }

        // ---- bottom pill input ----
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = cs.surface,
                shadowElevation = 6.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_plus),
                            contentDescription = tr(lang, "Attach", "添加附件"),
                            tint = cs.onSurface,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (input.isEmpty()) {
                                    Text(
                                        tr(lang, "Ask Lumen AI", "询问 Lumen AI"),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (streaming) cs.primary else if (canSend) cs.primary else cs.surfaceVariant)
                            .clickable(enabled = streaming || canSend) {
                                if (streaming) {
                                    currentJob?.cancel()
                                    streaming = false
                                } else {
                                    send(input)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (streaming) {
                            Box(
                                Modifier
                                    .size(12.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(cs.onPrimary)
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_ai_send),
                                contentDescription = tr(lang, "Send", "发送"),
                                tint = if (canSend) cs.onPrimary else cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAttachMenu) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAttachMenu = false },
            sheetState = sheetState,
            containerColor = cs.surface,
            shape = RoundedCornerShape(topStart = tokens.sheet, topEnd = tokens.sheet),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
                AttachRow(R.drawable.ic_ai_photo, tr(lang, "Photo", "照片")) {
                    showAttachMenu = false
                    runCatching { imagePicker.launch("image/*") }.onFailure { error = tr(lang, "Cannot open the image picker", "无法打开图片选择器") }
                }
                Spacer(Modifier.height(6.dp))
                AttachRow(R.drawable.ic_ai_file, tr(lang, "File", "文件")) {
                    showAttachMenu = false
                    runCatching { filePicker.launch(arrayOf("*/*")) }.onFailure { error = tr(lang, "Cannot open the file picker", "无法打开文件选择器") }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showHistory) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistory = false },
            sheetState = sheetState,
            containerColor = cs.surface,
            shape = RoundedCornerShape(topStart = tokens.sheet, topEnd = tokens.sheet),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(lang, "History", "历史对话"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { newConversation(); showHistory = false }) { Text(tr(lang, "New chat", "新对话")) }
                }
                if (conversations.isEmpty()) {
                    Text(tr(lang, "No conversations yet.", "还没有历史对话。"), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(conversations, key = { it.id }) { c ->
                            val active = c.id == currentId
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(tokens.card))
                                    .background(if (active) cs.secondaryContainer.copy(alpha = 0.6f) else Color.Transparent)
                                    .clickable {
                                        switchConversation(c.id)
                                        showHistory = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        c.title.ifBlank { tr(lang, "Untitled", "未命名") },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        tr(lang, "${c.messages.size} messages", "${c.messages.size} 条消息"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                if (active) Text("✓", color = cs.primary, modifier = Modifier.padding(horizontal = 6.dp))
                                TextButton(onClick = {
                                    deleteConversation(c.id)
                                    if (conversations.none { it.id == c.id }) showHistory = false
                                }) { Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun RoundIconButton(icon: Int, contentDescription: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = cs.surface,
        shadowElevation = 4.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.size(46.dp).clip(CircleShape).clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = cs.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun AttachRow(icon: Int, label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = CircleShape, color = cs.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(42.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painter = painterResource(icon), contentDescription = label, tint = cs.onSurface, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
    }
}

@Composable
private fun AiBubble(msg: AiMessage, showCursor: Boolean, onOpenGraph: (String) -> Unit, lang: Lang) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val isUser = msg.role == "user"
    val shown = msg.display ?: msg.content
    val reasoningText = msg.reasoning
    var reasoningOpen by remember { mutableStateOf(showCursor) }
    LaunchedEffect(showCursor) {
        if (!showCursor) reasoningOpen = false
    }
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        if (!isUser && !reasoningText.isNullOrBlank()) {
            Column(
                Modifier
                    .widthIn(max = 330.dp)
                    .clip(RoundedCornerShape(tokens.card))
                    .background(cs.surfaceVariant.copy(alpha = 0.35f))
                    .clickable { reasoningOpen = !reasoningOpen }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (showCursor) tr(lang, "Thinking…", "思考中…") else tr(lang, "Reasoning", "思考过程"),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(if (reasoningOpen) "▾" else "▸", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                }
                if (reasoningOpen) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        reasoningText,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (shown.isNotEmpty() || showCursor || isUser) {
            Box(
                Modifier
                    .widthIn(max = 330.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isUser) cs.primaryContainer else cs.surfaceVariant.copy(alpha = 0.62f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    if (shown.isEmpty() && showCursor) "…" else shown,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) cs.onPrimaryContainer else cs.onSurface,
                )
            }
        }
        msg.graph?.let { expr ->
            Spacer(Modifier.height(6.dp))
            AiGraphCard(expr, lang, onOpenGraph, tokens)
        }
    }
}

@Composable
private fun AiGraphCard(expression: String, lang: Lang, onOpenGraph: (String) -> Unit, tokens: StyleTokens) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .widthIn(max = 330.dp)
            .clip(RoundedCornerShape(tokens.card))
            .background(cs.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            "y = $expression",
            style = MaterialTheme.typography.labelLarge,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val xRange = 6.0
            val yRange = 6.0
            val sx = (w / 2f / xRange).toFloat()
            val sy = (h / 2f / yRange).toFloat()
            drawLine(cs.outlineVariant, Offset(0f, cy), Offset(w, cy), 1.5f)
            drawLine(cs.outlineVariant, Offset(cx, 0f), Offset(cx, h), 1.5f)
            val path = Path()
            var started = false
            var px = 0f
            while (px <= w) {
                val wx = (px - cx) / sx
                val y = evalFunction(expression, wx.toDouble())
                if (y == null || y.isNaN() || y.isInfinite()) {
                    started = false
                } else {
                    val py = cy - (y * sy).toFloat()
                    if (py > -h && py < h * 2) {
                        if (!started) {
                            path.moveTo(px, py)
                            started = true
                        } else {
                            path.lineTo(px, py)
                        }
                    } else {
                        started = false
                    }
                }
                px += 2f
            }
            drawPath(path, color = cs.primary, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(lang, "Function graph", "函数图像"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { onOpenGraph(expression) }) { Text(tr(lang, "Open graph", "打开图像")) }
        }
    }
}

@Composable
private fun AiProvidersScreen(
    lang: Lang,
    providers: List<AiProvider>,
    selectedId: String?,
    onSelect: (AiProvider) -> Unit,
    onEdit: (AiProvider) -> Unit,
    onAdd: () -> Unit,
    onDelete: (AiProvider) -> Unit,
    onBack: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface) }
            Spacer(Modifier.width(4.dp))
            Text(tr(lang, "Providers", "提供方"), style = MaterialTheme.typography.headlineMedium)
        }
        Spacer(Modifier.height(10.dp))
        if (providers.isEmpty()) {
            Text(
                tr(lang, "No providers yet. Add one to start.", "还没有提供方，添加一个即可开始。"),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
        } else {
            providers.forEach { p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(tokens.card))
                        .background(if (p.id == selectedId) cs.secondaryContainer.copy(alpha = 0.5f) else cs.surfaceVariant.copy(alpha = 0.45f))
                        .clickable { onSelect(p) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                        Text(
                            p.baseUrl + " · " + p.model.ifBlank { tr(lang, "no model", "无模型") },
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (p.apiKey.isBlank()) tr(lang, "No API key", "未填写 API Key") else tr(lang, "API key set", "已填写 API Key"),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (p.apiKey.isBlank()) cs.error else cs.primary,
                        )
                    }
                    if (p.id == selectedId) Text("✓", color = cs.primary, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { onEdit(p) }) { Text(tr(lang, "Edit", "编辑")) }
                    TextButton(onClick = { onDelete(p) }) { Text(tr(lang, "Delete", "删除"), color = cs.error) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onAdd, shape = RoundedCornerShape(tokens.button)) { Text(tr(lang, "Add provider", "添加提供方")) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AiProviderEditScreen(
    lang: Lang,
    initial: AiProvider?,
    onCancel: () -> Unit,
    onSave: (AiProvider) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var name by remember { mutableStateOf(initial?.name ?: "DeepSeek") }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl ?: DEFAULT_BASE) }
    var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
    var modelsText by remember { mutableStateOf((initial?.models ?: listOf(DEFAULT_MODEL)).joinToString("\n")) }
    var model by remember { mutableStateOf(initial?.model ?: DEFAULT_MODEL) }
    var compat by remember { mutableStateOf(initial?.compatMode ?: false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onCancel) { Text("←", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface) }
            Spacer(Modifier.width(4.dp))
            Text(
                if (initial == null) tr(lang, "Add provider", "添加提供方") else tr(lang, "Edit provider", "编辑提供方"),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            tr(lang, "Step 3 of 4 · Configure credentials", "第 3 步，共 4 步 · 配置凭据"),
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant,
        )
        Text(
            tr(lang, "Configure OpenAI-compatible endpoint", "配置 OpenAI-compatible endpoint"),
            style = MaterialTheme.typography.titleLarge,
            color = cs.onSurface,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            tr(lang, "Enter the credentials issued by this provider.", "输入此提供方签发的凭据。"),
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AI_PRESETS.forEach { p ->
                SmallChip(p.name) {
                    name = p.name
                    baseUrl = p.baseUrl
                    model = p.model
                    modelsText = (listOf(p.model) + p.extraModels).distinct().joinToString("\n")
                    compat = false
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text(tr(lang, "API Key", "API Key")) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it },
            label = { Text(tr(lang, "Base URL", "基础 URL")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(tr(lang, "Provider name", "提供方名称")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.card))
                .background(cs.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr(lang, "Compatibility mode", "兼容模式"), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                Text(
                    tr(lang, "Send System / Developer instructions as User messages for endpoints with limited role support.", "将 System 和 Developer 指令作为 User 消息发送，以兼容角色支持有限的端点。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Switch(checked = compat, onCheckedChange = { compat = it })
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = model,
            onValueChange = { model = it },
            label = { Text(tr(lang, "Current model", "当前模型")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = modelsText,
            onValueChange = { modelsText = it },
            label = { Text(tr(lang, "Available models (one per line)", "可用模型（每行一个）")) },
            minLines = 3,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            tr(lang, "Tip: use https for public services; http:// works for local Ollama / LM Studio.", "提示：公网服务请用 https；本地 Ollama / LM Studio 可用 http://。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = onCancel, modifier = Modifier.weight(1f).height(52.dp)) { Text(tr(lang, "Back", "返回"), style = MaterialTheme.typography.titleMedium) }
            Button(
                onClick = {
                    val lines = modelsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    val chosen = model.trim().ifBlank { lines.firstOrNull() ?: "" }
                    val models = if (chosen.isNotBlank() && chosen !in lines) listOf(chosen) + lines else lines.ifEmpty { listOf(chosen) }
                    onSave(
                        AiProvider(
                            id = initial?.id ?: newAiId(),
                            name = name.trim().ifBlank { "Provider" },
                            baseUrl = baseUrl.trim(),
                            apiKey = apiKey.trim(),
                            models = models.filter { it.isNotBlank() },
                            model = chosen,
                            compatMode = compat,
                        )
                    )
                },
                shape = RoundedCornerShape(tokens.button),
                modifier = Modifier.weight(1f).height(52.dp),
            ) { Text(tr(lang, "Save", "继续 / 保存")) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/* ------------------------------------------------------------------ */
/*  Attachments                                                        */
/* ------------------------------------------------------------------ */

private fun formatSize(size: Long): String = when {
    size < 0L -> ""
    size < 1024L -> "$size B"
    size < 1024L * 1024L -> "%.1f KB".format(size / 1024.0)
    else -> "%.1f MB".format(size / (1024.0 * 1024.0))
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val v = c.getString(0)
                if (!v.isNullOrBlank()) return v
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "file"
}

private fun querySize(context: Context, uri: Uri): Long = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
    } ?: -1L
}.getOrDefault(-1L)

private fun readUpTo(stream: java.io.InputStream, limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (total < limit) {
        val n = stream.read(buf, 0, minOf(buf.size, limit - total))
        if (n <= 0) break
        out.write(buf, 0, n)
        total += n
    }
    return out.toByteArray()
}

private fun prepareAiAttachment(context: Context, uri: Uri, preferImage: Boolean): AiAttachment? {
    val name = queryDisplayName(context, uri)
    val mime = (context.contentResolver.getType(uri) ?: "").lowercase()
    val size = querySize(context, uri)
    if (preferImage || mime.startsWith("image/")) {
        prepareAiImage(context, uri, name, size)?.let { return it }
    }
    return readTextAttachment(context, uri, name, mime, size)
}

private fun prepareAiImage(context: Context, uri: Uri, name: String, size: Long): AiAttachment? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    var maxDim = max(bounds.outWidth, bounds.outHeight)
    while (maxDim / sample > 1600) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
    var bytes = out.toByteArray()
    if (bytes.size > 4_000_000) {
        out.reset()
        bmp.compress(Bitmap.CompressFormat.JPEG, 60, out)
        bytes = out.toByteArray()
    }
    bmp.recycle()
    val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    AiAttachment(name = name, mime = "image/jpeg", size = bytes.size.toLong(), kind = 0, imageDataUrl = dataUrl)
}.getOrNull()

private fun readTextAttachment(context: Context, uri: Uri, name: String, mime: String, size: Long): AiAttachment? {
    val lower = name.lowercase()
    val ext = lower.substringAfterLast('.', "")
    val textExts = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm", "log", "ini",
        "yaml", "yml", "properties", "kt", "java", "py", "js", "ts", "jsx", "tsx", "css",
        "scss", "sh", "bat", "sql", "go", "rs", "c", "cpp", "h", "hpp", "swift", "gradle",
        "toml", "conf",
    )
    return runCatching {
        val text: String? = when {
            ext == "docx" -> extractDocxText(context, uri)
            mime.startsWith("text/") || ext in textExts -> {
                val bytes = context.contentResolver.openInputStream(uri)?.use { readUpTo(it, 64_000) } ?: return null
                if (bytes.isEmpty()) return null
                val s = String(bytes, Charsets.UTF_8).trim()
                if (s.isEmpty() || s.count { it == '\u0000' } > s.length / 20) null else s
            }
            else -> null
        }
        if (text.isNullOrBlank()) null
        else AiAttachment(name = name, mime = mime.ifBlank { "text/plain" }, size = if (size > 0) size else text.length.toLong(), kind = 1, text = text.take(40_000))
    }.getOrNull()
}

private fun extractDocxText(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xml = String(readUpTo(zip, 2_000_000), Charsets.UTF_8)
                    val spaced = xml
                        .replace(Regex("</w:p>"), "\n")
                        .replace(Regex("<w:tab[^>]*/>"), "\t")
                        .replace(Regex("<w:br[^>]*/>"), "\n")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                        .replace("&quot;", "\"").replace("&apos;", "'")
                    val text = spaced.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n").trim()
                    return@use text.ifBlank { null }
                }
                entry = zip.nextEntry
            }
            null
        }
    }
}.getOrNull()

/* ------------------------------------------------------------------ */
/*  Tool calling                                                       */
/* ------------------------------------------------------------------ */

private data class ToolOutcome(val summary: String, val json: String, val graph: String? = null)

private fun executeAiTool(context: Context, lang: Lang, name: String, argsJson: String): ToolOutcome {
    return runCatching {
        val args = runCatching { JSONObject(argsJson) }.getOrDefault(JSONObject())
        when (name) {
            "create_vocabulary" -> {
                val store = VocabStore(context)
                val words = store.load().toMutableList()
                var nextId = (words.maxOfOrNull { it.id } ?: 0L) + 1L
                val arr = args.optJSONArray("words") ?: JSONArray()
                var added = 0
                var skipped = 0
                val groups = linkedSetOf<String>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val w = o.optString("word").trim()
                    val m = o.optString("meaning").trim()
                    val pos = o.optString("pos").trim()
                    val tag = o.optString("tag").trim()
                    if (w.isBlank() || m.isBlank()) continue
                    val dup = words.any { it.word.equals(w, true) && it.tag.equals(tag, true) }
                    if (dup) {
                        skipped++
                        continue
                    }
                    words.add(VocabWord(id = nextId++, word = w, meaning = m, pos = pos, tag = tag))
                    added++
                    if (tag.isNotBlank()) groups.add(tag)
                }
                store.save(words)
                val summary = tr(
                    lang,
                    "Vocabulary: added $added, skipped $skipped${if (groups.isNotEmpty()) " (${groups.joinToString(", ")})" else ""}",
                    "单词：新增 $added 个，跳过 $skipped 个${if (groups.isNotEmpty()) "（${groups.joinToString("、")}）" else ""}",
                )
                val result = JSONObject().put("added", added).put("skipped", skipped).put("groups", JSONArray(groups.toList()))
                ToolOutcome(summary, result.toString())
            }
            "create_todos" -> {
                val store = TodoStore(context)
                val items = store.load().toMutableList()
                var nextId = (items.maxOfOrNull { it.id } ?: 0L) + 1L
                val arr = args.optJSONArray("items") ?: JSONArray()
                var added = 0
                var skipped = 0
                for (i in 0 until arr.length()) {
                    val title = when (val el = arr.opt(i)) {
                        is JSONObject -> el.optString("title").ifBlank { el.optString("text") }
                        is String -> el
                        else -> ""
                    }.trim()
                    if (title.isBlank()) continue
                    if (items.any { !it.done && it.text.equals(title, true) }) {
                        skipped++
                        continue
                    }
                    items.add(0, TodoItem(id = nextId++, text = title))
                    added++
                }
                store.save(items)
                val summary = tr(lang, "To-do: added $added, skipped $skipped", "待办：新增 $added 项，跳过 $skipped 项")
                ToolOutcome(summary, JSONObject().put("added", added).put("skipped", skipped).toString())
            }
            "plot_function" -> {
                val raw = args.optString("expression").trim()
                val expr = raw.removePrefix("y=").removePrefix("y =").trim()
                val ok = expr.isNotBlank() && listOf(0.0, 1.0, -1.0, 2.0, 0.5).any { x ->
                    evalFunction(expr, x)?.let { !it.isNaN() && !it.isInfinite() } == true
                }
                if (!ok) {
                    ToolOutcome(tr(lang, "Graph: invalid expression", "函数图像：表达式无效"), JSONObject().put("ok", false).put("error", "invalid expression").toString())
                } else {
                    ToolOutcome(
                        tr(lang, "Graph ready: y = $expr", "已生成函数图像：y = $expr"),
                        JSONObject().put("ok", true).put("expression", expr).toString(),
                        graph = expr,
                    )
                }
            }
            "calculate" -> {
                val expr = args.optString("expression").trim()
                val v = runCatching { CalcEngine.evaluate(expr, degrees = true) }.getOrNull()
                if (v == null || v.isNaN() || v.isInfinite()) {
                    ToolOutcome(tr(lang, "Calculate: invalid expression", "计算：表达式无效"), JSONObject().put("ok", false).put("error", "invalid expression").toString())
                } else {
                    val formatted = CalcEngine.format(v)
                    ToolOutcome(tr(lang, "Calculated: $expr = $formatted", "已计算：$expr = $formatted"), JSONObject().put("ok", true).put("expression", expr).put("result", formatted).toString())
                }
            }
            else -> ToolOutcome(tr(lang, "Unknown tool: $name", "未知工具：$name"), JSONObject().put("ok", false).put("error", "unknown tool").toString())
        }
    }.getOrElse { e ->
        ToolOutcome(
            tr(lang, "Tool failed: ${e.message}", "工具执行失败：${e.message}"),
            JSONObject().put("ok", false).put("error", e.message ?: "tool failed").toString(),
        )
    }
}

private fun aiToolsJson(): JSONArray {
    val tools = JSONArray()
    tools.put(
        JSONObject(
            """{"type":"function","function":{"name":"create_vocabulary","description":"Create English words in the app's vocabulary trainer. Use when the user sends a word list (text or image). Put the part of speech in pos (e.g. n., v., adj.) and the unit/deck in tag (e.g. Unit1, Unit2). Skip words that already exist in the same tag.","parameters":{"type":"object","properties":{"words":{"type":"array","items":{"type":"object","properties":{"word":{"type":"string"},"meaning":{"type":"string"},"pos":{"type":"string"},"tag":{"type":"string"}},"required":["word","meaning"]}}},"required":["words"]}}}"""
        )
    )
    tools.put(
        JSONObject(
            """{"type":"function","function":{"name":"create_todos","description":"Create to-do items in the app's to-do list. Use when the user sends a homework sheet or task list. Each item is a short, clear task title.","parameters":{"type":"object","properties":{"items":{"type":"array","items":{"type":"string"}}},"required":["items"]}}}"""
        )
    )
    tools.put(
        JSONObject(
            """{"type":"function","function":{"name":"plot_function","description":"Plot a single-variable function on the app's function graph. Use x as the variable, e.g. x^2 or sin(x).","parameters":{"type":"object","properties":{"expression":{"type":"string"}},"required":["expression"]}}}"""
        )
    )
    tools.put(
        JSONObject(
            """{"type":"function","function":{"name":"calculate","description":"Evaluate an arithmetic expression using the app's calculator.","parameters":{"type":"object","properties":{"expression":{"type":"string"}},"required":["expression"]}}}"""
        )
    )
    return tools
}

/* ------------------------------------------------------------------ */
/*  OpenAI-compatible HTTP (streaming, tools)                           */
/* ------------------------------------------------------------------ */

private data class ToolCallData(val id: String, val name: String, val arguments: String)
private data class StreamResult(val content: String, val toolCalls: List<ToolCallData>)

private fun buildTranscript(
    model: String,
    history: List<AiMessage>,
    imageDataUrl: String?,
    compatMode: Boolean,
): MutableList<JSONObject> {
    val list = mutableListOf<JSONObject>()
    if (DEFAULT_SYSTEM.isNotBlank()) {
        list.add(JSONObject().put("role", if (compatMode) "user" else "system").put("content", DEFAULT_SYSTEM))
    }
    val lastIndex = history.indexOfLast { it.role == "user" }
    history.forEachIndexed { index, m ->
        if (m.content.isBlank() && !(imageDataUrl != null && index == lastIndex)) return@forEachIndexed
        val content: Any = if (imageDataUrl != null && index == lastIndex) {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", m.display ?: m.content))
                .put(
                    JSONObject().put("type", "image_url")
                        .put("image_url", JSONObject().put("url", imageDataUrl))
                )
        } else {
            m.content
        }
        val role = if (compatMode && (m.role == "system" || m.role == "developer")) "user" else m.role
        list.add(JSONObject().put("role", role).put("content", content))
    }
    return list
}

private fun buildAiPayload(model: String, transcript: List<JSONObject>, tools: Boolean, reasoning: String): JSONObject {
    val arr = JSONArray()
    transcript.forEach { arr.put(it) }
    val payload = JSONObject()
        .put("model", model)
        .put("messages", arr)
        .put("stream", true)
        .put("temperature", 0.7)
    if (tools) payload.put("tools", aiToolsJson())
    if (reasoning == "low" || reasoning == "medium" || reasoning == "high") {
        payload.put("reasoning_effort", reasoning)
    }
    return payload
}

private fun jsonError(body: String): String = runCatching {
    val obj = JSONObject(body)
    when (val err = obj.opt("error")) {
        is JSONObject -> err.optString("message").ifBlank { body.take(240) }
        is String -> err
        else -> obj.optString("message").ifBlank { body.take(240) }
    }
}.getOrDefault(body.take(240).ifBlank { "unknown error" })

private fun reasoningFrom(obj: JSONObject?): String {
    if (obj == null) return ""
    for (key in listOf("reasoning_content", "reasoning", "thinking")) {
        if (!obj.isNull(key)) {
            val v = obj.opt(key)
            if (v is String && v.isNotEmpty()) return v
        }
    }
    val details = obj.optJSONArray("reasoning_details")
    if (details != null) {
        val sb = StringBuilder()
        for (i in 0 until details.length()) {
            val d = details.optJSONObject(i) ?: continue
            val t = d.optString("text").ifBlank { d.optString("summary") }
            if (t.isNotEmpty()) sb.append(t)
        }
        if (sb.isNotEmpty()) return sb.toString()
    }
    return ""
}

private suspend fun streamAiChat(
    baseUrl: String,
    apiKey: String,
    payload: JSONObject,
    onDelta: (String) -> Unit,
    onReasoning: (String) -> Unit,
): StreamResult = withContext(Dispatchers.IO) {
    val url = URL(baseUrl.trimEnd('/') + "/chat/completions")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 20_000
        readTimeout = 180_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        setRequestProperty("Accept", "text/event-stream")
        setRequestProperty("User-Agent", "LumenCalcAI/10.2.1")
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
        val content = StringBuilder()
        val toolMap = linkedMapOf<Int, Triple<StringBuilder, StringBuilder, StringBuilder>>() // id, name, args
        var sawSse = false
        conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                if (!trimmed.startsWith("data:")) {
                    if (!sawSse && trimmed.startsWith("{")) {
                        // Fallback for endpoints that ignore stream=true.
                        val obj = runCatching { JSONObject(trimmed) }.getOrNull()
                        val message = obj?.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                        val reasoningText = reasoningFrom(message)
                        if (reasoningText.isNotEmpty()) onReasoning(reasoningText)
                        val text = message?.optString("content").orEmpty()
                        if (text.isNotEmpty()) {
                            content.append(text)
                            onDelta(text)
                        }
                        val tcs = mutableListOf<ToolCallData>()
                        val tcArr = message?.optJSONArray("tool_calls")
                        if (tcArr != null) {
                            for (i in 0 until tcArr.length()) {
                                val t = tcArr.optJSONObject(i) ?: continue
                                val fn = t.optJSONObject("function") ?: continue
                                tcs.add(ToolCallData(t.optString("id"), fn.optString("name"), fn.optString("arguments")))
                            }
                        }
                        return@withContext StreamResult(content.toString(), tcs)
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
                if (delta != null) {
                    val reasoningText = reasoningFrom(delta)
                    if (reasoningText.isNotEmpty()) onReasoning(reasoningText)
                    val text = if (!delta.isNull("content")) delta.optString("content") else ""
                    if (text.isNotEmpty()) {
                        content.append(text)
                        onDelta(text)
                    }
                    val tcArr = delta.optJSONArray("tool_calls")
                    if (tcArr != null) {
                        for (i in 0 until tcArr.length()) {
                            val t = tcArr.optJSONObject(i) ?: continue
                            val idx = t.optInt("index", i)
                            val cur = toolMap.getOrPut(idx) { Triple(StringBuilder(), StringBuilder(), StringBuilder()) }
                            val id = t.optString("id")
                            if (id.isNotEmpty()) { cur.first.clear(); cur.first.append(id) }
                            val fn = t.optJSONObject("function")
                            if (fn != null) {
                                val n = fn.optString("name")
                                if (n.isNotEmpty()) { cur.second.clear(); cur.second.append(n) }
                                val a = fn.optString("arguments")
                                if (a.isNotEmpty()) cur.third.append(a)
                            }
                        }
                    }
                }
            }
        }
        val toolCalls = toolMap.values.map { ToolCallData(it.first.toString(), it.second.toString(), it.third.toString()) }
        StreamResult(content.toString(), toolCalls)
    } finally {
        runCatching { conn.disconnect() }
    }
}

private fun friendlyAiError(e: Throwable, lang: Lang): String {
    val msg = e.message.orEmpty()
    return when {
        msg.contains("HTTP 401") || msg.contains("HTTP 403") ->
            tr(lang, "API key rejected (HTTP 401/403). Check the key in provider settings.", "API Key 被拒绝（401/403），请在提供方设置里检查。")
        msg.contains("HTTP 404") ->
            tr(lang, "Endpoint not found (HTTP 404). Check Base URL and model name.", "接口未找到（404），请检查 Base URL 与模型名。")
        msg.contains("HTTP 429") ->
            tr(lang, "Rate limited or out of quota (HTTP 429).", "请求太频繁或额度不足（429）。")
        msg.contains("HTTP 400") ->
            tr(lang, "Bad request: $msg\nIf you sent an image, the model may not support vision; if tools failed, the model/endpoint may not support tool calling.", "请求参数有误：$msg\n如果发送了图片，可能是模型不支持图片输入；如果是工具调用报错，可能是该模型/接口不支持 tools。")
        e is SocketTimeoutException || msg.contains("timed out", true) || msg.contains("timeout", true) ->
            tr(lang, "Request timed out. Check the network and Base URL.", "请求超时，请检查网络与接口地址。")
        msg.contains("Unable to resolve host") || msg.contains("Failed to connect") || e is IOException && msg.contains("connect", true) ->
            tr(lang, "Network error — check your connection and Base URL.", "网络连接失败，请检查网络与接口地址。")
        else ->
            tr(lang, "Request failed: ${msg.ifBlank { e.javaClass.simpleName }}", "请求失败：${msg.ifBlank { e.javaClass.simpleName }}")
    }
}
