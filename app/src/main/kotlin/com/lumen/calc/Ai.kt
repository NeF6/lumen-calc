package com.lumen.calc

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.BitmapFactory
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.widget.MediaController
import android.widget.VideoView
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.KeyStore
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.random.Random

internal data class AiMedia(val url: String, val type: String)

internal data class AiMessage(
    val role: String,
    val content: String,
    val display: String? = null,
    val graphs: List<String> = emptyList(),
    val reasoning: String? = null,
    val usage: String? = null,
    val media: List<AiMedia> = emptyList(),
    val animated: Boolean = false,
)

internal data class AiProvider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiKey: String,
    val models: List<String>,
    val model: String,
    val compatMode: Boolean = false,
    val visionModel: String = "",
    val imageModel: String = "",
    val videoModel: String = "",
)

internal data class AiConversation(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messages: List<AiMessage>,
    val pinned: Boolean = false,
)

private data class AiAttachment(
    val name: String,
    val mime: String,
    val size: Long,
    /** 0 = image (vision), 1 = text file */
    val kind: Int,
    val text: String? = null,
    val imageDataUrl: String? = null,
    val ocrText: String? = null,
)

internal object AiSecretBox {
    private const val ALIAS = "lumen_ai_api_key"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun key(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(ALIAS, null) as? SecretKey
        if (existing != null) existing else {
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            kg.init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            kg.generateKey()
        }
    }.getOrNull()

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORM)
            val k = key() ?: return plain
            cipher.init(Cipher.ENCRYPT_MODE, k)
            val iv = cipher.iv
            val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            "enc:" + Base64.encodeToString(iv + ct, Base64.NO_WRAP)
        }.getOrDefault(plain)
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty() || !stored.startsWith("enc:")) return stored
        return runCatching {
            val bytes = Base64.decode(stored.removePrefix("enc:"), Base64.NO_WRAP)
            if (bytes.size < 13) return ""
            val iv = bytes.copyOfRange(0, 12)
            val ct = bytes.copyOfRange(12, bytes.size)
            val k = key() ?: return stored
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }
}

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
        "- geometry_calc / statistics_calc / convert_unit: use for geometry, statistics and unit word problems, then explain.\n" +
        "- add_math_problem: save wrong math problems (question, answer, mistake, topic) when the user asks or when solving a problem they got wrong; get_math_problems reads the error book so you can make variant questions.\n" +
        "For math problems: transcribe the problem, show numbered steps, state the final answer clearly, and verify numeric work with calculate/geometry_calc/statistics_calc. " +
        "Use LaTeX notation for formulas when helpful (the app renders common LaTeX to readable math).\n" +
        "For oral arithmetic drills: ask exactly one question at a time, wait for the user's answer, check with calculate, then continue.\n" +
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

    var confirmWrites: Boolean
        get() = sp.getBoolean("confirmWrites", true)
        set(v) = sp.edit().putBoolean("confirmWrites", v).apply()

    var privacyMode: Boolean
        get() = sp.getBoolean("privacyMode", false)
        set(v) = sp.edit().putBoolean("privacyMode", v).apply()

    fun toolEnabled(name: String): Boolean = sp.getBoolean("tool_on_$name", true)
    fun setToolEnabled(name: String, on: Boolean) = sp.edit().putBoolean("tool_on_$name", on).apply()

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
            sp.edit().remove("apiKey").apply()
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
                    apiKey = AiSecretBox.decrypt(o.optString("apiKey")),
                    models = models,
                    model = o.optString("model").ifBlank { models.firstOrNull() ?: "" },
                    compatMode = o.optBoolean("compatMode", false),
                    visionModel = o.optString("visionModel"),
                    imageModel = o.optString("imageModel"),
                    videoModel = o.optString("videoModel"),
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
                        .put("apiKey", AiSecretBox.encrypt(p.apiKey)).put("model", p.model).put("compatMode", p.compatMode)
                        .put("visionModel", p.visionModel).put("imageModel", p.imageModel).put("videoModel", p.videoModel)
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
                    val gArr = m.optJSONArray("graphs")
                    val gl = if (gArr != null) (0 until gArr.length()).map { gArr.optString(it) }.filter { it.isNotBlank() }
                    else m.optString("graph", "").ifBlank { null }?.let { listOf(it) } ?: emptyList()
                    AiMessage(
                        role = m.optString("role", "user"),
                        content = m.optString("content", ""),
                        display = m.optString("display", "").ifBlank { null },
                        graphs = gl,
                        reasoning = m.optString("reasoning", "").ifBlank { null },
                        usage = m.optString("usage", "").ifBlank { null },
                        media = runCatching {
                            val ma = m.optJSONArray("media") ?: JSONArray()
                            (0 until ma.length()).mapNotNull { k ->
                                val mo = ma.optJSONObject(k) ?: return@mapNotNull null
                                val u = mo.optString("url")
                                if (u.isBlank()) null else AiMedia(u, mo.optString("type", "image"))
                            }
                        }.getOrDefault(emptyList()),
                        animated = m.optBoolean("animated", false),
                    )
                }.filter { it.content.isNotBlank() || it.graphs.isNotEmpty() || !it.reasoning.isNullOrBlank() }
                AiConversation(
                    id = o.optString("id").ifBlank { newAiId() },
                    title = o.optString("title").ifBlank { "新对话" },
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    messages = list,
                    pinned = o.optBoolean("pinned", false),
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
                    if (m.graphs.isNotEmpty()) o.put("graphs", JSONArray(m.graphs))
                    if (m.reasoning != null) o.put("reasoning", m.reasoning)
                    if (m.usage != null) o.put("usage", m.usage)
                    if (m.media.isNotEmpty()) {
                        val ma = JSONArray()
                        m.media.forEach { media -> ma.put(JSONObject().put("url", media.url).put("type", media.type)) }
                        o.put("media", ma)
                    }
                    if (m.animated) o.put("animated", true)
                    msgs.put(o)
                }
                arr.put(
                    JSONObject().put("id", c.id).put("title", c.title).put("updatedAt", c.updatedAt)
                        .put("messages", msgs).put("pinned", c.pinned)
                )
            }
            sp.edit().putString("conversations", arr.toString()).apply()
        }
    }
}

private fun conversationTitle(messages: List<AiMessage>): String =
    messages.firstOrNull { it.role == "user" }?.let { (it.display ?: it.content).lineSequence().lastOrNull { l -> l.isNotBlank() }?.trim() }?.take(24)
        ?.ifBlank { null } ?: "新对话"

private data class PendingApproval(
    val toolName: String,
    val preview: List<String>,
    val deferred: CompletableDeferred<Boolean>,
)

private sealed class AiUndo {
    data class Vocab(val previous: List<VocabWord>) : AiUndo()
    data class Todos(val previous: List<TodoItem>) : AiUndo()
    data class Events(val previous: List<CountdownEvent>) : AiUndo()
}

internal val ALL_AI_TOOLS = listOf(
    "create_vocabulary", "create_todos", "update_vocabulary_word", "get_vocabulary",
    "get_todos", "get_stats", "plot_function", "calculate", "create_event",
    "convert_unit", "date_calc", "create_sticky_note",
    "show_image", "show_video", "generate_image", "generate_video", "export_function_image", "animate_function",
    "add_math_problem", "get_math_problems", "geometry_calc", "statistics_calc",
)

private fun toolLabel(lang: Lang, name: String): String = when (name) {
    "create_vocabulary" -> tr(lang, "Create vocabulary words", "创建单词")
    "create_todos" -> tr(lang, "Create to-do items", "创建待办")
    "update_vocabulary_word" -> tr(lang, "Update vocabulary words", "更新单词")
    "get_vocabulary" -> tr(lang, "Read vocabulary", "读取单词")
    "get_todos" -> tr(lang, "Read to-do list", "读取待办")
    "get_stats" -> tr(lang, "Read app statistics", "读取应用统计")
    "plot_function" -> tr(lang, "Plot function graph", "画函数图像")
    "calculate" -> tr(lang, "Calculate expression", "计算表达式")
    "create_event" -> tr(lang, "Create event countdown", "创建纪念日")
    "convert_unit" -> tr(lang, "Convert units", "单位换算")
    "date_calc" -> tr(lang, "Date calculation", "日期计算")
    "create_sticky_note" -> tr(lang, "Create sticky note", "创建草稿便利贴")
    "show_image" -> tr(lang, "Show image in chat", "在对话中显示图片")
    "show_video" -> tr(lang, "Show video in chat", "在对话中显示视频")
    "generate_image" -> tr(lang, "Generate image", "生成图片")
    "generate_video" -> tr(lang, "Generate video", "生成视频")
    "export_function_image" -> tr(lang, "Export function graph as image", "导出函数图像为图片")
    "animate_function" -> tr(lang, "Animate function graph", "函数图像动画")
    "add_math_problem" -> tr(lang, "Save math error", "保存数学错题")
    "get_math_problems" -> tr(lang, "Read math error book", "读取数学错题本")
    "geometry_calc" -> tr(lang, "Geometry calculation", "几何计算")
    "statistics_calc" -> tr(lang, "Statistics calculation", "统计计算")
    else -> name
}

private fun toolDescription(lang: Lang, name: String): String = when (name) {
    "create_vocabulary" -> tr(lang, "Let AI add English words with meanings, part of speech and unit tags to the vocabulary trainer.", "允许 AI 向单词本新增单词（含释义、词性、单元分组）。")
    "create_todos" -> tr(lang, "Let AI create to-do items (supports sub-task lines).", "允许 AI 创建待办事项（支持子任务拆解）。")
    "update_vocabulary_word" -> tr(lang, "Let AI add example sentences / memory tips or fix words.", "允许 AI 修改单词的例句、记忆法、释义等。")
    "get_vocabulary" -> tr(lang, "Let AI read your vocabulary (all / due / wrong / flagged / by unit).", "允许 AI 读取你的单词本（全部/待复习/错词/收藏/分组）。")
    "get_todos" -> tr(lang, "Let AI read your to-do list.", "允许 AI 读取待办清单。")
    "get_stats" -> tr(lang, "Let AI read today's study, focus and to-do statistics.", "允许 AI 读取今日复习、专注、待办统计。")
    "plot_function" -> tr(lang, "Let AI draw functions in the graph page and chat cards.", "允许 AI 在图像页和对话里画函数。")
    "calculate" -> tr(lang, "Let AI use the calculator engine for exact arithmetic.", "允许 AI 用计算器引擎精确计算。")
    "create_event" -> tr(lang, "Let AI create anniversary / event countdowns.", "允许 AI 创建纪念日倒计时。")
    "convert_unit" -> tr(lang, "Let AI convert length / area / volume / mass / temperature / data units.", "允许 AI 做单位换算。")
    "date_calc" -> tr(lang, "Let AI do date calculations (today + N days, days until a date).", "允许 AI 做日期计算。")
    "create_sticky_note" -> tr(lang, "Let AI add a sticky note to the scratchpad.", "允许 AI 在草稿纸添加便利贴。")
    "show_image" -> tr(lang, "Let AI display an image URL/data in the chat.", "允许 AI 在对话中显示图片链接。")
    "show_video" -> tr(lang, "Let AI display a video URL in the chat.", "允许 AI 在对话中显示视频链接。")
    "generate_image" -> tr(lang, "Let AI generate images using the provider's /images/generations endpoint.", "允许 AI 用当前提供方的图片生成接口生成图片。")
    "generate_video" -> tr(lang, "Let AI generate videos using the provider's /videos/generations endpoint.", "允许 AI 用当前提供方的视频生成接口生成视频。")
    "export_function_image" -> tr(lang, "Let AI render local function graphs as PNG images.", "允许 AI 把函数图像本地生成为 PNG 图片。")
    "animate_function" -> tr(lang, "Let AI animate function graphs locally in chat.", "允许 AI 在聊天中本地播放函数图像动画。")
    "add_math_problem" -> tr(lang, "Let AI save wrong math problems to the local error book.", "允许 AI 把数学错题保存到本地错题本。")
    "get_math_problems" -> tr(lang, "Let AI read the math error book to create variant questions.", "允许 AI 读取数学错题本并生成变式题。")
    "geometry_calc" -> tr(lang, "Let AI compute areas, perimeters, surfaces and volumes locally.", "允许 AI 本地计算面积、周长、表面积与体积。")
    "statistics_calc" -> tr(lang, "Let AI compute mean, median, variance and standard deviation locally.", "允许 AI 本地计算平均数、中位数、方差与标准差。")
    else -> name
}

private fun previewAiTool(lang: Lang, name: String, argsJson: String): List<String> {
    val args = runCatching { JSONObject(argsJson) }.getOrDefault(JSONObject())
    val lines = mutableListOf<String>()
    when (name) {
        "create_vocabulary" -> {
            val arr = args.optJSONArray("words") ?: JSONArray()
            for (i in 0 until minOf(arr.length(), 12)) {
                val o = arr.optJSONObject(i) ?: continue
                val w = o.optString("word").trim()
                val m = o.optString("meaning").trim()
                val pos = o.optString("pos").trim()
                val tag = o.optString("tag").trim()
                if (w.isNotEmpty()) lines.add("$w — $m" + (if (pos.isNotBlank()) " ($pos)" else "") + (if (tag.isNotBlank()) " · $tag" else ""))
            }
            if (arr.length() > 12) lines.add("… +${arr.length() - 12}")
        }
        "create_todos" -> {
            val arr = args.optJSONArray("items") ?: JSONArray()
            for (i in 0 until minOf(arr.length(), 12)) {
                val title = when (val el = arr.opt(i)) {
                    is JSONObject -> el.optString("title").ifBlank { el.optString("text") }
                    is String -> el
                    else -> ""
                }.trim()
                if (title.isNotEmpty()) lines.add("• $title")
            }
            if (arr.length() > 12) lines.add("… +${arr.length() - 12}")
        }
        "update_vocabulary_word" -> {
            lines.add(args.optString("word") + " ← " + listOfNotNull(
                args.optString("meaning").takeIf { it.isNotBlank() }?.let { tr(lang, "meaning: ", "释义：") + it },
                args.optString("pos").takeIf { it.isNotBlank() }?.let { tr(lang, "pos: ", "词性：") + it },
                args.optString("example").takeIf { it.isNotBlank() }?.let { tr(lang, "example/tip", "例句/记忆法") },
            ).joinToString(" · "))
        }
        "create_event" -> lines.add("${args.optString("title")} · ${args.optString("date")}")
        "create_sticky_note" -> lines.add(args.optString("text").take(80))
        else -> lines.add(toolLabel(lang, name))
    }
    if (lines.isEmpty()) lines.add(toolLabel(lang, name))
    return lines
}

private fun conversationMarkdown(c: AiConversation): String = buildString {
    append("# ").append(c.title).append("\n\n")
    c.messages.forEach { m ->
        append(if (m.role == "user") "## You\n\n" else "## Assistant\n\n")
        append(m.display ?: m.content).append("\n\n")
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun AiChatScreen(
    lang: Lang,
    onOpenGraph: (List<String>) -> Unit = {},
    initialInput: String? = null,
    onInitialInputConsumed: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current
    val store = remember { AiStore(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val tts = rememberTtsHolder()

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
    LaunchedEffect(initialInput) {
        if (!initialInput.isNullOrBlank()) {
            input = initialInput
            onInitialInputConsumed()
        }
    }
    var streaming by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var currentJob by remember { mutableStateOf<Job?>(null) }
    val pendingAttachments = remember { mutableStateListOf<AiAttachment>() }
    var preparingAttachment by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }
    var historyQuery by remember { mutableStateOf("") }
    var conversationMenuTarget by remember { mutableStateOf<AiConversation?>(null) }
    var screen by remember { mutableStateOf("chat") }
    var editingProviderId by remember { mutableStateOf<String?>(null) }
    var captureUri by remember { mutableStateOf<Uri?>(null) }
    var confirmWrites by remember { mutableStateOf(store.confirmWrites) }
    var privacyMode by remember { mutableStateOf(store.privacyMode) }
    var toolVersion by remember { mutableIntStateOf(0) }
    var pendingApproval by remember { mutableStateOf<PendingApproval?>(null) }
    val undoStack = remember { mutableStateListOf<AiUndo>() }
    var pendingConversationDelete by remember { mutableStateOf<AiConversation?>(null) }
    var undoConv by remember { mutableStateOf<AiConversation?>(null) }
    var undoConvWasCurrent by remember { mutableStateOf(false) }
    var undoConvMsg by remember { mutableStateOf<String?>(null) }
    var pendingProviderDelete by remember { mutableStateOf<AiProvider?>(null) }
    var undoProvider by remember { mutableStateOf<AiProvider?>(null) }
    var undoProviderWasSelected by remember { mutableStateOf(false) }
    var undoProviderMsg by remember { mutableStateOf<String?>(null) }
    var voiceCallActive by remember { mutableStateOf(false) }
    var voiceCallStatus by remember { mutableStateOf("idle") }
    var voiceHeard by remember { mutableStateOf<String?>(null) }
    var callListenNonce by remember { mutableIntStateOf(0) }
    var voiceCallLastText by remember { mutableStateOf("") }
    LaunchedEffect(undoConvMsg) {
        if (undoConvMsg != null) {
            delay(10_000)
            undoConvMsg = null
            undoConv = null
        }
    }
    LaunchedEffect(undoProviderMsg) {
        if (undoProviderMsg != null) {
            delay(10_000)
            undoProviderMsg = null
            undoProvider = null
        }
    }

    fun saveStoreConversations() {
        if (privacyMode) {
            store.saveConversations(emptyList())
            store.currentConversationId = null
        } else {
            store.saveConversations(conversations)
            store.currentConversationId = currentId
        }
    }

    fun persistCurrent() {
        val idx = conversations.indexOfFirst { it.id == currentId }
        if (idx < 0) return
        val title = conversations[idx].title.takeIf { it.isNotBlank() && it != "新对话" } ?: conversationTitle(messages)
        conversations[idx] = conversations[idx].copy(
            title = title,
            updatedAt = System.currentTimeMillis(),
            messages = messages.toList(),
        )
        saveStoreConversations()
    }

    fun switchConversation(id: String) {
        if (id == currentId || streaming) return
        persistCurrent()
        currentId = id
        messages.clear()
        messages.addAll(conversations.firstOrNull { it.id == id }?.messages ?: emptyList())
        store.currentConversationId = if (privacyMode) null else id
        error = null
        info = null
    }

    fun newConversation() {
        if (streaming) return
        if (messages.isNotEmpty()) persistCurrent()
        val conv = AiConversation(newAiId(), "新对话", System.currentTimeMillis(), emptyList())
        conversations.add(0, conv)
        currentId = conv.id
        messages.clear()
        undoStack.clear()
        error = null
        info = null
        pendingAttachments.clear()
        saveStoreConversations()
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
        saveStoreConversations()
    }

    fun undoConversationDelete() {
        val c = undoConv ?: return
        if (conversations.none { it.id == c.id }) {
            conversations.add(0, c)
            if (undoConvWasCurrent) {
                currentId = c.id
                messages.clear()
                messages.addAll(c.messages)
                store.currentConversationId = if (privacyMode) null else c.id
            }
            saveStoreConversations()
        }
        undoConv = null
        undoConvMsg = null
    }

    fun undoProviderDelete() {
        val deleted = undoProvider ?: return
        if (providers.none { it.id == deleted.id }) {
            providers.add(deleted)
            if (undoProviderWasSelected) {
                selectedProviderId = deleted.id
                store.selectedProviderId = deleted.id
            }
            store.saveProviders(providers)
        }
        undoProvider = null
        undoProviderMsg = null
    }

    fun updateProvider(updated: AiProvider) {
        val idx = providers.indexOfFirst { it.id == updated.id }
        if (idx >= 0) providers[idx] = updated else providers.add(updated)
        selectedProviderId = updated.id
        store.selectedProviderId = updated.id
        store.saveProviders(providers)
    }

    fun undoLast() {
        val undo = undoStack.removeLastOrNull() ?: return
        when (undo) {
            is AiUndo.Vocab -> VocabStore(context).save(undo.previous)
            is AiUndo.Todos -> TodoStore(context).save(undo.previous)
            is AiUndo.Events -> {
                EventStore(context).save(undo.previous)
                EventWidgetProvider.refresh(context)
            }
        }
        info = tr(lang, "Undid the last AI change.", "已撤销上一次 AI 修改。")
        error = null
    }

    fun applyAttachments(uris: List<Uri>, preferImage: Boolean) {
        if (uris.isEmpty()) return
        preparingAttachment = true
        error = null
        scope.launch {
            val results = withContext(Dispatchers.IO) {
                uris.map { uri -> prepareAiAttachment(context, uri, preferImage) }
            }
            var skipped = 0
            results.forEach { att ->
                if (att != null) {
                    val imageCount = pendingAttachments.count { it.kind == 0 }
                    if (att.kind == 0 && imageCount >= 6) {
                        skipped++
                    } else if (pendingAttachments.size >= 8) {
                        skipped++
                    } else {
                        pendingAttachments.add(att)
                    }
                }
            }
            preparingAttachment = false
            if (results.any { it == null } || skipped > 0) {
                error = tr(
                    lang,
                    "Some files could not be read/added. Supported: images and text-like files (txt, md, csv, json, code, docx). Limit: 6 images / 8 attachments per message.",
                    "部分文件无法读取或添加。支持图片和文本类文件（txt / md / csv / json / 代码 / docx）；每条消息最多 6 张图片 / 8 个附件。",
                )
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        applyAttachments(uris, preferImage = true)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        applyAttachments(uris, preferImage = false)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = captureUri
        if (ok && uri != null) applyAttachments(listOf(uri), preferImage = true)
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (heard.isNotBlank()) {
            error = null
            voiceHeard = heard
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val composerDockInset = if (imeVisible) 0.dp else LocalDockSpace.current
    LaunchedEffect(imeVisible) {
        if (imeVisible && messages.isNotEmpty()) {
            runCatching {
                listState.scrollToItem(messages.lastIndex)
                listState.scrollBy(100_000f)
            }
        }
    }
    LaunchedEffect(messages.size, currentId) {
        if (messages.isNotEmpty()) {
            runCatching {
                listState.animateScrollToItem(messages.lastIndex)
                listState.animateScrollBy(100_000f)
            }
        }
    }
    val lastMessageSig = messages.lastOrNull()?.let { it.content.length + (it.display?.length ?: 0) + it.graphs.size * 997 } ?: 0
    LaunchedEffect(lastMessageSig) {
        if (messages.isNotEmpty() && !listState.isScrollInProgress) {
            runCatching { listState.scrollBy(100_000f) }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            currentJob?.cancel()
            persistCurrent()
        }
    }

    fun send(text: String): Boolean {
        val trimmed = text.trim()
        val atts = pendingAttachments.toList()
        if ((trimmed.isEmpty() && atts.isEmpty()) || streaming || preparingAttachment) return false
        val p = provider
        if (p == null) {
            error = tr(lang, "Add a provider first.", "请先添加提供方。")
            editingProviderId = null
            screen = "edit"
            return false
        }
        if (p.baseUrl.isBlank() || p.model.isBlank()) {
            error = tr(lang, "Base URL and model are required.", "接口地址和模型名不能为空。")
            editingProviderId = p.id
            screen = "edit"
            return false
        }
        val local = p.baseUrl.contains("localhost") || p.baseUrl.contains("127.0.0.1")
        if (p.apiKey.isBlank() && !local) {
            error = tr(lang, "Add an API key for this provider.", "请先在提供方里填写 API Key。")
            editingProviderId = p.id
            screen = "edit"
            return false
        }
        val userText = when {
            trimmed.isNotEmpty() -> trimmed
            atts.isEmpty() -> return false
            atts.all { it.kind == 0 } -> tr(lang, "Describe these images.", "请描述这些图片。")
            else -> tr(lang, "Summarise these files.", "请总结这些文件。")
        }
        val display = buildString {
            atts.forEach { att ->
                append(if (att.kind == 0) "📷 " else "📎 ").append(att.name).append('\n')
            }
            append(userText)
        }
        val apiContent = buildString {
            append(userText)
            atts.filter { it.kind != 0 }.forEach { file ->
                append("\n\n[File: ").append(file.name).append("]\n").append(file.text.orEmpty())
            }
        }
        val imageDataUrls = atts.filter { it.kind == 0 }.mapNotNull { it.imageDataUrl }
        val imageOcr = atts.filter { it.kind == 0 }.mapNotNull { it.ocrText }.joinToString("\n\n").ifBlank { null }
        input = ""
        pendingAttachments.clear()
        error = null
        info = null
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
        val confirmNow = confirmWrites
        val enabledTools = ALL_AI_TOOLS.filter { store.toolEnabled(it) }.toSet()
        val toolsVersionUsed = toolVersion

        streaming = true
        currentJob = scope.launch {
            val notes = mutableListOf<String>()
            val graphExprs = mutableListOf<String>()
            val mediaList = mutableListOf<AiMedia>()
            var graphAnimated = false
            val allText = StringBuilder()
            val allReasoning = StringBuilder()
            var activeTools = enabledTools
            var includeStreamOptions = true
            var usagePrompt = 0
            var usageCompletion = 0
            var usageTotal = 0
            var hasUsage = false
            var networkRetries = 0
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
                val autoMedia = extractMediaFromText(content)
                if (assistantIndex < messages.size) {
                    val usageLabel = when {
                        !hasUsage -> null
                        usagePrompt > 0 || usageCompletion > 0 -> tr(lang, "Tokens: input $usagePrompt · output $usageCompletion", "Token：输入 $usagePrompt · 输出 $usageCompletion")
                        usageTotal > 0 -> tr(lang, "Tokens: $usageTotal", "Token：$usageTotal")
                        else -> null
                    }
                    messages[assistantIndex] = AiMessage(
                        "assistant",
                        content,
                        display,
                        graphExprs.toList(),
                        allReasoning.toString().ifBlank { null },
                        usageLabel,
                        (mediaList + autoMedia).distinctBy { it.url },
                        graphAnimated,
                    )
                }
            }
            try {
                var activeModel = if (imageDataUrls.isNotEmpty() && p.visionModel.isNotBlank()) p.visionModel.trim() else model
                var requestImageUrls = imageDataUrls.toList()
                var imageRequestActive = imageDataUrls.isNotEmpty()
                var transcript = buildTranscript(activeModel, history, requestImageUrls, compat)
                var usedOcrFallback = false
                var usedImageNoTools = false
                var usedImageNoStream = false
                var usedSingleImage = false
                var round = 0
                while (round < 5) {
                    val payload = buildAiPayload(activeModel, transcript, activeTools, reasoningValue, includeStreamOptions)
                    val result: StreamResult
                    try {
                        result = streamAiChat(
                            base, key, payload,
                            onDelta = { delta ->
                                allText.append(delta)
                                refreshAssistant()
                            },
                            onReasoning = { chunk ->
                                allReasoning.append(chunk)
                                refreshAssistant()
                            },
                            onUsage = { p, c, t ->
                                hasUsage = true
                                usagePrompt += p
                                usageCompletion += c
                                usageTotal += t
                                refreshAssistant()
                            },
                        )
                    } catch (e: Exception) {
                        val errMsg = e.message.orEmpty()
                        val status = (e as? AiHttpException)?.status
                        if (status == 401 || errMsg.contains("HTTP 401")) throw e
                        val transient = e is SocketTimeoutException || (status ?: 0) in 500..599 ||
                            errMsg.contains("timed out", true) || errMsg.contains("Connection reset", true) ||
                            errMsg.contains("Failed to connect", true)
                        if (networkRetries < 1 && transient) {
                            networkRetries++
                            delay(800)
                            continue
                        }
                        if (imageRequestActive) {
                            if (activeTools.isNotEmpty() && !usedImageNoTools) {
                                usedImageNoTools = true
                                activeTools = emptySet()
                                notes.add(tr(lang, "Vision request failed — retrying images without tool calling.", "视觉请求失败，已关闭工具调用重试图片。"))
                                refreshAssistant()
                                continue
                            }
                            if (includeStreamOptions && !usedImageNoStream) {
                                usedImageNoStream = true
                                includeStreamOptions = false
                                notes.add(tr(lang, "Vision request failed — retrying without stream usage options.", "视觉请求失败，已关闭流式用量选项重试图片。"))
                                refreshAssistant()
                                continue
                            }
                            if (requestImageUrls.size > 1 && !usedSingleImage) {
                                usedSingleImage = true
                                requestImageUrls = listOf(requestImageUrls.first())
                                notes.add(tr(lang, "Multiple images were rejected — retrying with the first image only.", "多图请求被拒绝，已改为仅发送第一张图片重试。"))
                                refreshAssistant()
                                continue
                            }
                            if (!usedOcrFallback && !imageOcr.isNullOrBlank()) {
                                usedOcrFallback = true
                                imageRequestActive = false
                                activeModel = model
                                requestImageUrls = emptyList()
                                val fallbackHistory = history.toMutableList()
                                val li = fallbackHistory.indexOfLast { it.role == "user" }
                                if (li >= 0) {
                                    val m = fallbackHistory[li]
                                    fallbackHistory[li] = m.copy(content = m.content + "\n\n[Image OCR text]\n" + imageOcr, display = m.display)
                                }
                                notes.add(tr(lang, "Image input rejected — retried with built-in OCR text.", "图片输入被拒绝，已改用内置 OCR 文字重试。"))
                                transcript = buildTranscript(model, fallbackHistory, emptyList(), compat)
                                round = 0
                                refreshAssistant()
                                continue
                            }
                        }
                        if (includeStreamOptions && errMsg.contains("HTTP 400") &&
                            (errMsg.contains("stream_options", true) || errMsg.contains("stream option", true) || errMsg.contains("usage", true))) {
                            includeStreamOptions = false
                            continue
                        }
                        if (activeTools.isNotEmpty() && errMsg.contains("HTTP 400") &&
                            (errMsg.contains("tool", true) || errMsg.contains("function", true))) {
                            activeTools = emptySet()
                            notes.add(tr(lang, "This model/endpoint rejected tool calling; retried as a normal chat.", "当前模型/接口不支持工具调用，已自动切换为普通对话重试。"))
                            refreshAssistant()
                            continue
                        }
                        throw e
                    }
                    if (result.toolCalls.isEmpty()) break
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
                        val enabled = tc.name in enabledTools
                        if (!enabled) {
                            val errJson = JSONObject().put("ok", false).put("error", "tool disabled by user").toString()
                            notes.add(tr(lang, "Tool disabled: ${toolLabel(lang, tc.name)}", "工具已关闭：${toolLabel(lang, tc.name)}"))
                            transcript.add(JSONObject().put("role", "tool").put("tool_call_id", tc.id).put("content", errJson))
                            refreshAssistant()
                            continue
                        }
                        val writeTool = tc.name in setOf("create_vocabulary", "create_todos", "update_vocabulary_word", "create_event", "create_sticky_note")
                        if (writeTool && confirmNow) {
                            val deferred = CompletableDeferred<Boolean>()
                            pendingApproval = PendingApproval(tc.name, previewAiTool(lang, tc.name, tc.arguments), deferred)
                            val approved: Boolean
                            try {
                                approved = deferred.await()
                            } finally {
                                pendingApproval = null
                            }
                            if (!approved) {
                                val cancelJson = JSONObject().put("ok", false).put("cancelled", true).toString()
                                notes.add(tr(lang, "Cancelled: ${toolLabel(lang, tc.name)}", "已取消：${toolLabel(lang, tc.name)}"))
                                transcript.add(JSONObject().put("role", "tool").put("tool_call_id", tc.id).put("content", cancelJson))
                                refreshAssistant()
                                continue
                            }
                        }
                        val outcome = executeAiTool(
                            context, lang, tc.name, tc.arguments,
                            baseUrl = base,
                            apiKey = key,
                            imageModel = p.imageModel,
                            videoModel = p.videoModel,
                        ) { undo ->
                            undoStack.add(undo)
                        }
                        notes.add(outcome.summary)
                        if (outcome.graph != null) graphExprs.add(outcome.graph)
                        if (outcome.extraGraphs.isNotEmpty()) graphExprs.addAll(outcome.extraGraphs)
                        if (outcome.media.isNotEmpty()) mediaList.addAll(outcome.media)
                        if (outcome.animated) graphAnimated = true
                        transcript.add(JSONObject().put("role", "tool").put("tool_call_id", tc.id).put("content", outcome.json))
                        refreshAssistant()
                    }
                    round++
                }
                if (allText.isBlank() && notes.isEmpty() && graphExprs.isEmpty()) {
                    allText.append(tr(lang, "(empty reply)", "（没有收到回复）"))
                }
                refreshAssistant()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (assistantIndex < messages.size && messages[assistantIndex].content.isBlank() && notes.isEmpty() && graphExprs.isEmpty()) {
                    messages.removeAt(assistantIndex)
                }
                error = friendlyAiError(e, lang)
            } finally {
                streaming = false
                currentJob = null
                persistCurrent()
                if (voiceCallActive) {
                    if (error != null) {
                        voiceCallStatus = "listening"
                    } else {
                        val reply = allText.toString().trim()
                        if (reply.isNotBlank()) {
                            voiceCallLastText = reply
                            voiceCallStatus = "speaking"
                            val spoken = tts.speakWithCallback(reply) {
                                scope.launch {
                                    if (voiceCallActive) {
                                        voiceCallStatus = "listening"
                                        callListenNonce++
                                    }
                                }
                            }
                            if (!spoken) {
                                voiceCallStatus = "listening"
                                callListenNonce++
                            }
                        } else {
                            voiceCallStatus = "listening"
                            callListenNonce++
                        }
                    }
                }
            }
        }
        return true
    }

    fun extractUserText(msg: AiMessage): String {
        val d = msg.display
        return if (d != null && (d.startsWith("📷 ") || d.startsWith("📎 "))) {
            d.substringAfter('\n', "").ifBlank { msg.content }
        } else {
            msg.content
        }
    }

    fun retryLast() {
        if (streaming) return
        val lastUserIdx = messages.indexOfLast { it.role == "user" }
        if (lastUserIdx < 0) return
        val snapshot = messages.toList()
        val text = extractUserText(messages[lastUserIdx])
        while (messages.size > lastUserIdx) messages.removeAt(messages.lastIndex)
        val ok = send(text)
        if (!ok) {
            messages.clear()
            messages.addAll(snapshot)
            persistCurrent()
        }
    }

    fun editUserMessage(index: Int) {
        if (streaming || index !in messages.indices) return
        val msg = messages[index]
        if (msg.role != "user") return
        val text = extractUserText(msg)
        while (messages.size > index) messages.removeAt(messages.lastIndex)
        input = text
        error = null
        pendingAttachments.clear()
        persistCurrent()
    }

    fun exportCurrentPdf() {
        val title = conversations.firstOrNull { it.id == currentId }?.title?.ifBlank { null }
            ?: tr(lang, "Lumen AI", "Lumen AI")
        val file = exportConversationPdf(context, title, messages.toList())
        if (file == null) {
            error = tr(lang, "PDF export failed", "PDF 导出失败")
            return
        }
        runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, tr(lang, "Export solution report", "导出解题报告")))
        }.onFailure { error = tr(lang, "No app available to share PDF", "没有可用的分享应用") }
    }

    fun startVoiceCall() {
        if (streaming) {
            error = tr(lang, "Wait for the current reply to finish before starting a call.", "请等当前回复完成后再开始语音通话。")
            return
        }
        tts.setLanguage(if (lang == Lang.ZH) "zh-CN" else "en-US")
        voiceCallActive = true
        voiceCallStatus = "listening"
        voiceCallLastText = ""
        callListenNonce++
    }

    fun stopVoiceCall() {
        voiceCallActive = false
        voiceCallStatus = "idle"
        tts.stop()
        voiceCallLastText = ""
        error = null
    }

    LaunchedEffect(voiceHeard) {
        val heard = voiceHeard ?: return@LaunchedEffect
        voiceHeard = null
        if (voiceCallActive) {
            if (heard.isNotBlank()) {
                voiceCallStatus = "thinking"
                voiceCallLastText = heard
                if (!send(heard)) {
                    voiceCallStatus = "listening"
                    callListenNonce++
                }
            } else {
                voiceCallStatus = "listening"
            }
        } else {
            input = if (input.isBlank()) heard else "$input $heard"
        }
    }

    LaunchedEffect(callListenNonce) {
        if (voiceCallActive && callListenNonce > 0) {
            runCatching {
                voiceLauncher.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang == Lang.ZH) "zh-CN" else "en-US")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, tr(lang, "Speak now", "请说话"))
                    }
                )
            }.onFailure {
                error = tr(lang, "Speech recognition is unavailable on this device", "此设备没有可用的语音识别服务")
                voiceCallStatus = "listening"
            }
        }
    }

    if (screen == "mathprobs") {
        AiMathProblemsScreen(lang, onBack = { screen = "chat" })
        return
    }

    if (screen == "providers") {
        Box(Modifier.fillMaxSize()) {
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
                onDelete = { p -> pendingProviderDelete = p },
                onBack = { screen = "chat" },
            )
            if (undoProviderMsg != null && undoProvider != null) {
                UndoToast(
                    message = undoProviderMsg!!,
                    lang = lang,
                    onUndo = { undoProviderDelete() },
                    onDismiss = { undoProvider = null; undoProviderMsg = null },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 24.dp),
                )
            }
        }
        pendingProviderDelete?.let { p ->
            DeleteConfirmDialog(
                lang = lang,
                title = tr(lang, "Delete this provider?", "删除这个提供方？"),
                message = tr(lang, "“${p.name}” and its saved API key/model list will be removed. You can undo within 10 seconds.", "“${p.name}” 及其保存的 API Key/模型列表将被删除，10 秒内可撤回。"),
                onConfirm = {
                    undoProvider = p
                    undoProviderWasSelected = p.id == selectedProviderId
                    providers.removeAll { it.id == p.id }
                    store.saveProviders(providers)
                    if (selectedProviderId == p.id) {
                        selectedProviderId = providers.firstOrNull()?.id
                        store.selectedProviderId = selectedProviderId
                    }
                    pendingProviderDelete = null
                    undoProviderMsg = tr(lang, "Provider deleted", "已删除提供方")
                },
                onDismiss = { pendingProviderDelete = null },
            )
        }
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
    if (screen == "tools") {
        AiToolsScreen(
            lang = lang,
            store = store,
            confirmWrites = confirmWrites,
            onConfirmWritesChange = { confirmWrites = it; store.confirmWrites = it },
            privacyMode = privacyMode,
            onPrivacyChange = { on ->
                privacyMode = on
                store.privacyMode = on
                if (on) {
                    store.saveConversations(emptyList())
                    store.currentConversationId = null
                } else {
                    saveStoreConversations()
                }
            },
            toolVersion = toolVersion,
            onToolChanged = { toolVersion++ },
            onBack = { screen = "chat" },
        )
        return
    }

    val hasUsableProvider = provider != null && (provider.apiKey.isNotBlank() || provider.baseUrl.contains("localhost") || provider.baseUrl.contains("127.0.0.1"))
    val canSend = (input.isNotBlank() || pendingAttachments.isNotEmpty()) && !preparingAttachment && !streaming
    val approxTokens = messages.sumOf { it.content.length + it.reasoning.orEmpty().length + it.display.orEmpty().length } / 4
    val showPromptTemplates = !streaming && (input.isEmpty() || messages.isEmpty())
    var composerHeightPx by remember { mutableIntStateOf(0) }
    val chatBottomPadding = with(density) { composerHeightPx.toDp() } + 18.dp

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
                    HorizontalDivider(color = cs.outlineVariant)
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
                    HorizontalDivider(color = cs.outlineVariant)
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
                    HorizontalDivider(color = cs.outlineVariant)
                    DropdownMenuItem(
                        text = { Text(tr(lang, "Tools & permissions…", "工具与权限…"), color = cs.primary) },
                        onClick = {
                            showModelMenu = false
                            screen = "tools"
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr(lang, "Math error book…", "数学错题本…"), color = cs.primary) },
                        onClick = {
                            showModelMenu = false
                            screen = "mathprobs"
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(tr(lang, "Export chat as PDF", "导出当前对话 PDF"), color = cs.primary) },
                        onClick = {
                            showModelMenu = false
                            exportCurrentPdf()
                        },
                    )
                    Text(
                        tr(lang, "This chat ≈ $approxTokens tokens", "当前对话约 $approxTokens tokens"),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            RoundIconButton(R.drawable.ic_ai_call, tr(lang, "Voice call", "语音通话")) { startVoiceCall() }
            Spacer(Modifier.width(6.dp))
            RoundIconButton(R.drawable.ic_ai_new, tr(lang, "New chat", "新对话")) { if (!streaming) newConversation() }
        }

        // messages + floating transparent bottom composer
        Box(Modifier.fillMaxWidth().weight(1f)) {
        // ---- messages / empty state ----
        if (messages.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                                screen = "edit"
                            },
                            shape = RoundedCornerShape(tokens.button),
                        ) { Text(if (provider == null) tr(lang, "Add provider", "添加提供方") else tr(lang, "Configure provider", "配置提供方")) }
                    }
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = chatBottomPadding),
            ) {
                itemsIndexed(messages) { index, msg ->
                    val isLast = index == messages.lastIndex
                    AiBubble(
                        msg = msg,
                        showCursor = streaming && isLast,
                        onOpenGraph = onOpenGraph,
                        onSpeak = { text ->
                            if (!tts.speak(text)) error = tr(lang, "Speech engine unavailable — install/update a TTS engine.", "语音引擎不可用，请安装或更新系统语音引擎。")
                        },
                        onCopy = {
                            clipboard.setText(AnnotatedString(msg.display ?: msg.content))
                            info = tr(lang, "Copied to clipboard", "已复制到剪贴板")
                        },
                        onEdit = if (!streaming && msg.role == "user") {
                            { editUserMessage(index) }
                        } else null,
                        onRetry = if (!streaming && isLast && msg.role == "assistant") {
                            { retryLast() }
                        } else null,
                        lang = lang,
                    )
                }
            }
        }

        // ---- floating bottom overlay: surroundings stay transparent so chat text shows through ----
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { composerHeightPx = it.height }
                .padding(bottom = composerDockInset)
        ) {
        // ---- undo / info / attachment / error ----
        if (undoStack.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tr(lang, "AI changed your data", "AI 刚刚修改了应用数据"),
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { undoLast() }) { Text(tr(lang, "Undo", "撤销")) }
            }
        }
        if (undoConvMsg != null && undoConv != null) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                UndoToast(
                    message = undoConvMsg!!,
                    lang = lang,
                    onUndo = { undoConversationDelete() },
                    onDismiss = { undoConv = null; undoConvMsg = null },
                )
            }
        }
        if (undoProviderMsg != null && undoProvider != null) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                UndoToast(
                    message = undoProviderMsg!!,
                    lang = lang,
                    onUndo = { undoProviderDelete() },
                    onDismiss = { undoProvider = null; undoProviderMsg = null },
                )
            }
        }
        info?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = cs.primary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
        }
        if (preparingAttachment || pendingAttachments.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (preparingAttachment) {
                    Text(tr(lang, "Reading attachments…", "正在读取附件…"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                pendingAttachments.forEach { att ->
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
                            modifier = Modifier.widthIn(max = 220.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "×",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSecondaryContainer,
                            modifier = Modifier.clickable { pendingAttachments.remove(att) },
                        )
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

        // ---- quick prompt templates: each chip is an independent floating element ----
        if (showPromptTemplates) {
            val photoSolveLabel = tr(lang, "Solve from photo", "拍照解题")
            val templates = listOf(
                photoSolveLabel,
                tr(lang, "Explain this problem: ", "解释这道题："),
                tr(lang, "Create 5 practice questions about ", "出 5 道练习题，主题是："),
                tr(lang, "Organise my wrong words: add example sentences and memory tips, then write them back to the vocabulary list.", "整理我的错词本：给错词补充例句和记忆法并写回单词本。"),
                tr(lang, "Show my study stats and suggest what to do next.", "查看我的学习统计并给出下一步建议。"),
                tr(lang, "Plot the function y = ", "画函数 y = "),
                tr(lang, "Geometry / statistics word problem: use geometry_calc / statistics_calc / convert_unit for exact values, then explain.", "几何/统计应用题：先用 geometry_calc / statistics_calc / convert_unit 精确计算，再逐步讲解。"),
                tr(lang, "Create 3 variant questions from my math error book and save new mistakes.", "根据我的数学错题本出 3 道变式题，并把新错题也存进去。"),
                tr(lang, "Turn this solution into a step-by-step solution report (steps, answer, verification).", "把这道题整理成解题报告（步骤、答案、验算）。"),
                tr(lang, "Oral arithmetic drill: ask me one question at a time, check answers with calculate, and keep going. I may use voice call.", "口算练习：一次只出一题，用 calculate 核对我的答案，再继续下一题。我可能会用语音通话。"),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                templates.forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = cs.surface,
                        contentColor = cs.onSurface,
                        shadowElevation = 3.dp,
                        tonalElevation = 0.dp,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.clickable {
                            if (t == photoSolveLabel) {
                                input = tr(
                                    lang,
                                    "Read this math problem from the photo, transcribe it, explain step by step, and verify numeric work with calculate.",
                                    "请识别图片中的数学题，逐步讲解，并用 calculate 工具验算每一步。",
                                )
                                runCatching { imagePicker.launch("image/*") }
                            } else {
                                input = t
                            }
                        },
                    ) {
                        Text(
                            t.take(22) + if (t.length > 22) "…" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }
            }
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
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang == Lang.ZH) "zh-CN" else "en-US")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, tr(lang, "Speak your message", "说出你的问题"))
                            }
                            runCatching { voiceLauncher.launch(intent) }.onFailure {
                                error = tr(lang, "Speech recognition is unavailable on this device", "此设备没有可用的语音识别服务")
                            }
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_mic),
                            contentDescription = tr(lang, "Voice input", "语音输入"),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (streaming || canSend) cs.primary else cs.surfaceVariant)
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
    }
    }

    if (voiceCallActive) {
        Dialog(
            onDismissRequest = { stopVoiceCall() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(cs.background)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr(lang, "Voice call", "语音通话"), style = MaterialTheme.typography.headlineMedium, color = cs.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(provider?.model.orEmpty(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(44.dp))
                    Box(
                        Modifier
                            .size(168.dp)
                            .clip(CircleShape)
                            .background(if (voiceCallStatus == "speaking") cs.tertiaryContainer else cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ai_mic),
                            contentDescription = tr(lang, "Voice call", "语音通话"),
                            tint = if (voiceCallStatus == "speaking") cs.onTertiaryContainer else cs.onPrimaryContainer,
                            modifier = Modifier.size(72.dp),
                        )
                    }
                    Spacer(Modifier.height(26.dp))
                    Text(
                        when (voiceCallStatus) {
                            "thinking" -> tr(lang, "Thinking…", "正在思考…")
                            "speaking" -> tr(lang, "Speaking…", "正在朗读…")
                            else -> tr(lang, "Listening — speak now", "正在聆听，请说话")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    if (voiceCallLastText.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            voiceCallLastText.take(220),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(34.dp))
                    Button(
                        onClick = {
                            if (voiceCallStatus != "thinking") {
                                tts.stop()
                                voiceCallStatus = "listening"
                                callListenNonce++
                            }
                        },
                        shape = RoundedCornerShape(tokens.button),
                    ) { Text(tr(lang, "Tap to talk", "点我说话")) }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { stopVoiceCall() }) {
                        Text(tr(lang, "End call", "挂断"), color = cs.error)
                    }
                }
            }
        }
    }

    if (pendingApproval != null) {
        val approval = pendingApproval!!
        AlertDialog(
            onDismissRequest = {
                pendingApproval = null
                approval.deferred.complete(false)
            },
            title = { Text(tr(lang, "Confirm AI action", "确认 AI 操作")) },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        tr(lang, "The AI wants to: ${toolLabel(lang, approval.toolName)}", "AI 想要执行：${toolLabel(lang, approval.toolName)}"),
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    approval.preview.forEach { line ->
                        Text("· $line", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 1.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingApproval = null
                    approval.deferred.complete(true)
                }) { Text(tr(lang, "Allow", "允许")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingApproval = null
                    approval.deferred.complete(false)
                }) { Text(tr(lang, "Cancel", "取消")) }
            },
        )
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
                AttachRow(R.drawable.ic_ai_camera, tr(lang, "Camera", "拍照")) {
                    showAttachMenu = false
                    runCatching {
                        val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
                        val file = java.io.File(dir, "ai_capture.jpg").apply { createNewFile() }
                        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        captureUri = uri
                        cameraLauncher.launch(uri)
                    }.onFailure { error = tr(lang, "Camera is not available", "无法打开相机") }
                }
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
        val filteredConversations = conversations
            .filter { c ->
                historyQuery.isBlank() || c.title.contains(historyQuery, true) || c.messages.any {
                    (it.display ?: it.content).contains(historyQuery, true)
                }
            }
            .sortedWith(compareByDescending<AiConversation> { it.pinned }.thenByDescending { it.updatedAt })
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
                OutlinedTextField(
                    value = historyQuery,
                    onValueChange = { historyQuery = it },
                    placeholder = { Text(tr(lang, "Search conversations", "搜索历史对话")) },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                if (filteredConversations.isEmpty()) {
                    Text(tr(lang, "No conversations found.", "没有找到相关对话。"), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(filteredConversations, key = { it.id }) { c ->
                            val active = c.id == currentId
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(tokens.card))
                                    .background(if (active) cs.secondaryContainer.copy(alpha = 0.6f) else Color.Transparent)
                                    .combinedClickable(
                                        onClick = {
                                            switchConversation(c.id)
                                            showHistory = false
                                        },
                                        onLongClick = { conversationMenuTarget = c },
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        (if (c.pinned) "📌 " else "") + c.title.ifBlank { tr(lang, "Untitled", "未命名") },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        tr(lang, "${c.messages.size} messages · long-press for more", "${c.messages.size} 条消息 · 长按更多操作"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                if (active) Text("✓", color = cs.primary, modifier = Modifier.padding(horizontal = 6.dp))
                                TextButton(onClick = { pendingConversationDelete = c }) {
                                    Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    pendingConversationDelete?.let { c ->
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Delete this conversation?", "删除这个对话？"),
            message = tr(lang, "“${c.title}” and its messages will be removed. You can undo within 10 seconds.", "“${c.title}” 及其消息将被删除，10 秒内可撤回。"),
            onConfirm = {
                undoConv = c
                undoConvWasCurrent = c.id == currentId
                undoConvMsg = tr(lang, "Conversation deleted", "已删除对话")
                deleteConversation(c.id)
                pendingConversationDelete = null
            },
            onDismiss = { pendingConversationDelete = null },
        )
    }

    conversationMenuTarget?.let { target ->
        var renameText by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { conversationMenuTarget = null },
            title = { Text(tr(lang, "Conversation", "对话操作")) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text(tr(lang, "Title", "标题")) },
                        singleLine = true,
                        shape = RoundedCornerShape(tokens.field),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = {
                        val newTitle = renameText.trim().ifBlank { target.title }
                        val idx = conversations.indexOfFirst { it.id == target.id }
                        if (idx >= 0) conversations[idx] = conversations[idx].copy(title = newTitle)
                        saveStoreConversations()
                        conversationMenuTarget = null
                    }) { Text(tr(lang, "Rename", "重命名")) }
                    TextButton(onClick = {
                        val idx = conversations.indexOfFirst { it.id == target.id }
                        if (idx >= 0) conversations[idx] = conversations[idx].copy(pinned = !conversations[idx].pinned)
                        saveStoreConversations()
                        conversationMenuTarget = null
                    }) { Text(if (target.pinned) tr(lang, "Unpin", "取消置顶") else tr(lang, "Pin to top", "置顶")) }
                    TextButton(onClick = {
                        val md = conversationMarkdown(target)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, target.title)
                            putExtra(Intent.EXTRA_TEXT, md)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, tr(lang, "Share conversation", "导出 / 分享对话"))) }
                            .onFailure { error = tr(lang, "No app available to share", "没有可用的分享应用") }
                        conversationMenuTarget = null
                    }) { Text(tr(lang, "Export / share", "导出 / 分享")) }
                    TextButton(onClick = {
                        pendingConversationDelete = target
                        conversationMenuTarget = null
                    }) { Text(tr(lang, "Delete", "删除"), color = cs.error) }
                }
            },
            confirmButton = { TextButton(onClick = { conversationMenuTarget = null }) { Text(tr(lang, "Close", "关闭")) } },
        )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AiBubble(
    msg: AiMessage,
    showCursor: Boolean,
    onOpenGraph: (List<String>) -> Unit,
    onSpeak: (String) -> Unit,
    onCopy: () -> Unit,
    onEdit: (() -> Unit)?,
    onRetry: (() -> Unit)?,
    lang: Lang,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val isUser = msg.role == "user"
    val rawShown = msg.display ?: msg.content
    val shown = if (isUser) rawShown else prettyMath(rawShown)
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
                    Text(reasoningText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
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
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { if (shown.isNotBlank()) onCopy() },
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(
                    if (shown.isEmpty() && showCursor) "…" else shown,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) cs.onPrimaryContainer else cs.onSurface,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isUser && shown.isNotBlank()) {
                    TextButton(
                        onClick = { onSpeak(shown) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) { Text(tr(lang, "Read aloud", "朗读"), style = MaterialTheme.typography.labelMedium) }
                }
                if (shown.isNotBlank()) {
                    TextButton(
                        onClick = onCopy,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) { Text(tr(lang, "Copy", "复制"), style = MaterialTheme.typography.labelMedium) }
                }
                onEdit?.let { action ->
                    TextButton(
                        onClick = action,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) { Text(tr(lang, "Edit", "编辑"), style = MaterialTheme.typography.labelMedium) }
                }
                onRetry?.let { action ->
                    TextButton(
                        onClick = action,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) { Text(tr(lang, "Retry", "重试"), style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
        msg.usage?.let { label ->
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
            )
        }
        if (msg.graphs.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            AiGraphCard(msg.graphs, lang, onOpenGraph, tokens, animated = msg.animated)
        }
        msg.media.forEach { media ->
            Spacer(Modifier.height(6.dp))
            if (media.type == "video") AiVideoMedia(media.url, lang) else AiImageMedia(media.url, lang)
        }
    }
}

@Composable
private fun AiImageMedia(url: String, lang: Lang) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                when {
                    url.startsWith("data:image") -> {
                        val b64 = url.substringAfter(',', "")
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                    url.startsWith("http://") || url.startsWith("https://") ->
                        URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                    url.startsWith("file://") -> BitmapFactory.decodeFile(Uri.parse(url).path)
                    else -> BitmapFactory.decodeFile(url)
                }
            }.getOrNull()
        }
        bitmap = bmp
        failed = bmp == null
    }
    when {
        bitmap != null -> Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = tr(lang, "AI image", "AI 图片"),
            contentScale = ContentScale.Fit,
            modifier = Modifier.widthIn(max = 330.dp).clip(RoundedCornerShape(tokens.card)),
        )
        failed -> Text(tr(lang, "Could not load image", "无法加载图片"), style = MaterialTheme.typography.bodySmall, color = cs.error)
        else -> Text(tr(lang, "Loading image…", "正在加载图片…"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun AiVideoMedia(url: String, lang: Lang) {
    val tokens = LocalStyleTokens.current
    val uri = remember(url) {
        Uri.parse(if (url.startsWith("http") || url.startsWith("file") || url.startsWith("content")) url else "file://$url")
    }
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                setMediaController(MediaController(ctx))
                setVideoURI(uri)
                setOnPreparedListener { mp ->
                    mp.isLooping = false
                    start()
                }
            }
        },
        update = { view ->
            if (view.tag != url) {
                view.tag = url
                view.setVideoURI(uri)
            }
        },
        modifier = Modifier
            .widthIn(max = 330.dp)
            .height(200.dp)
            .clip(RoundedCornerShape(tokens.card)),
    )
}

@Composable
private fun AiGraphCard(
    graphs: List<String>,
    lang: Lang,
    onOpenGraph: (List<String>) -> Unit,
    tokens: StyleTokens,
    animated: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "aiGraphAnim")
    val infiniteProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400)),
        label = "aiGraphProgress",
    )
    val drawProgress = if (animated) infiniteProgress else 1f
    val colors = listOf(
        cs.primary, cs.secondary, cs.tertiary, cs.error,
        Color(0xFF6A1B9A), Color(0xFF00838F), Color(0xFF8D6E63), Color(0xFF2E7D32),
    )
    Column(
        Modifier
            .widthIn(max = 330.dp)
            .clip(RoundedCornerShape(tokens.card))
            .background(cs.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        graphs.forEachIndexed { i, expr ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(colors[i % colors.size]))
                Spacer(Modifier.width(6.dp))
                Text(
                    "y = $expr",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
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
            graphs.forEachIndexed { gi, expression ->
                val color = colors[gi % colors.size]
                val segments = curveSegments(
                    expression,
                    ((0f - cx) / sx).toDouble(),
                    ((w - cx) / sx).toDouble(),
                    (1f / sx).toDouble(),
                )
                val maxWorldX = -6.0 + 12.0 * drawProgress
                segments.forEach { seg ->
                    val visible = if (animated) seg.takeWhile { it.first <= maxWorldX } else seg
                    if (visible.size == 1) {
                        drawCircle(color, 1.4.dp.toPx(), Offset((cx + visible[0].first * sx).toFloat(), (cy - visible[0].second * sy).toFloat()))
                    } else if (visible.size > 1) {
                        val path = Path()
                        visible.forEachIndexed { i, p ->
                            val px = (cx + p.first * sx).toFloat()
                            val py = (cy - p.second * sy).toFloat()
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(path, color = color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(lang, "Function graph", "函数图像"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { onOpenGraph(graphs) }) { Text(tr(lang, "Open graph", "打开图像")) }
        }
    }
}

private suspend fun fetchModelIds(baseUrl: String, apiKey: String): List<String> = withContext(Dispatchers.IO) {
    val url = URL(baseUrl.trim().trimEnd('/') + "/models")
    val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("Accept", "application/json")
        if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        setRequestProperty("User-Agent", "LumenCalcAI/10.3.0")
    }
    try {
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("HTTP $code")
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val obj = JSONObject(body)
        val arr = obj.optJSONArray("data") ?: obj.optJSONArray("models") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            o.optString("id").ifBlank { o.optString("name") }.takeIf { it.isNotBlank() }
        }.distinct()
    } finally {
        runCatching { conn.disconnect() }
    }
}

@Composable
private fun AiMathProblemsScreen(lang: Lang, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val store = remember { MathStore(context) }
    val problems = remember { mutableStateListOf<MathProblem>().apply { addAll(store.load()) } }
    var pendingDelete by remember { mutableStateOf<MathProblem?>(null) }
    var undoItem by remember { mutableStateOf<Pair<Int, MathProblem>?>(null) }
    var undoMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(undoMsg) {
        if (undoMsg != null) {
            delay(10_000)
            undoMsg = null
            undoItem = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = LocalDockSpace.current + 16.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("←", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface) }
                Spacer(Modifier.width(4.dp))
                Text(tr(lang, "Math error book", "数学错题本"), style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                tr(lang, "AI can save wrong problems with add_math_problem and read this book with get_math_problems to make variant questions.", "可以让 AI 用 add_math_problem 保存错题，用 get_math_problems 读取并生成变式题。"),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            if (problems.isEmpty()) {
                Text(tr(lang, "No saved math errors yet.", "还没有数学错题。"), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
            problems.forEach { problem ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(tokens.card))
                        .background(cs.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (problem.topic.isNotBlank()) {
                        Text(problem.topic, style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    }
                    Text(problem.question, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    if (problem.answer.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(tr(lang, "Answer: ", "答案：") + problem.answer, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    if (problem.mistake.isNotBlank()) {
                        Text(tr(lang, "Mistake: ", "错因：") + problem.mistake, style = MaterialTheme.typography.bodySmall, color = cs.error)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { pendingDelete = problem }) {
                            Text(tr(lang, "Delete", "删除"), color = cs.error)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        if (undoMsg != null && undoItem != null) {
            UndoToast(
                message = undoMsg!!,
                lang = lang,
                onUndo = {
                    undoItem?.let { (idx, item) -> problems.add(idx.coerceIn(0, problems.size), item); store.save(problems) }
                    undoItem = null
                    undoMsg = null
                },
                onDismiss = { undoItem = null; undoMsg = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 20.dp),
            )
        }
    }
    pendingDelete?.let { problem ->
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Delete this math error?", "删除这道错题？"),
            message = tr(lang, "This entry will be removed. You can undo within 10 seconds.", "这道错题将被删除，10 秒内可撤回。"),
            onConfirm = {
                val idx = problems.indexOf(problem)
                if (idx >= 0) {
                    undoItem = idx to problems.removeAt(idx)
                    store.save(problems)
                    undoMsg = tr(lang, "Math error deleted", "已删除错题")
                }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun AiToolsScreen(
    lang: Lang,
    store: AiStore,
    confirmWrites: Boolean,
    onConfirmWritesChange: (Boolean) -> Unit,
    privacyMode: Boolean,
    onPrivacyChange: (Boolean) -> Unit,
    toolVersion: Int,
    onToolChanged: () -> Unit,
    onBack: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val _v = toolVersion
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = LocalDockSpace.current + 16.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("←", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface) }
            Spacer(Modifier.width(4.dp))
            Text(tr(lang, "Tools & permissions", "工具与权限"), style = MaterialTheme.typography.headlineMedium)
        }
        Spacer(Modifier.height(10.dp))
        val cardShape = RoundedCornerShape(tokens.card)
        Row(
            Modifier.fillMaxWidth().clip(cardShape).background(cs.surfaceVariant.copy(alpha = 0.45f)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr(lang, "Confirm before AI writes", "写操作前确认"), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                Text(tr(lang, "Ask before creating or editing words, to-dos, events or notes.", "AI 创建或修改单词、待办、纪念日、便利贴前先弹窗确认。"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Switch(checked = confirmWrites, onCheckedChange = onConfirmWritesChange)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(cardShape).background(cs.surfaceVariant.copy(alpha = 0.45f)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr(lang, "Privacy mode", "隐私模式"), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                Text(tr(lang, "Do not save conversations to storage (clears saved history now).", "不保存对话到本机（开启后立即清空已保存的历史对话）。"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Switch(checked = privacyMode, onCheckedChange = onPrivacyChange)
        }
        Spacer(Modifier.height(14.dp))
        Text(tr(lang, "Allowed tools", "允许 AI 使用的工具"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        ALL_AI_TOOLS.forEach { name ->
            val enabled = store.toolEnabled(name)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(cardShape).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(toolLabel(lang, name), style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    Text(toolDescription(lang, name), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { on ->
                        store.setToolEnabled(name, on)
                        onToolChanged()
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            tr(lang, "API keys are encrypted with Android Keystore. Conversation text and attachments are sent only to the provider you choose.", "API Key 使用 Android Keystore 加密保存；对话与附件只会发送到你选择的提供方。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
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
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = LocalDockSpace.current + 16.dp)
    ) {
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
    var visionModel by remember { mutableStateOf(initial?.visionModel ?: "") }
    var imageModel by remember { mutableStateOf(initial?.imageModel ?: "") }
    var videoModel by remember { mutableStateOf(initial?.videoModel ?: "") }
    val scope = rememberCoroutineScope()
    var fetching by remember { mutableStateOf(false) }
    var fetchStatus by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = LocalDockSpace.current + 16.dp)
    ) {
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
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = visionModel,
            onValueChange = { visionModel = it },
            label = { Text(tr(lang, "Vision model (optional, used for images)", "视觉模型（可选，发送图片时自动使用）")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = imageModel,
            onValueChange = { imageModel = it },
            label = { Text(tr(lang, "Image generation model (optional)", "图像生成模型（可选）")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = videoModel,
            onValueChange = { videoModel = it },
            label = { Text(tr(lang, "Video generation model (optional)", "视频生成模型（可选）")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (!fetching) {
                        fetching = true
                        fetchStatus = null
                        scope.launch {
                            runCatching { fetchModelIds(baseUrl.trim(), apiKey.trim()) }
                                .onSuccess { ids ->
                                    if (ids.isNotEmpty()) {
                                        modelsText = ids.joinToString("\n")
                                        if (model.isBlank() || model !in ids) model = ids.first()
                                        fetchStatus = tr(lang, "Fetched ${ids.size} models", "已获取 ${ids.size} 个模型")
                                    } else {
                                        fetchStatus = tr(lang, "No models returned by this endpoint", "该接口没有返回模型列表")
                                    }
                                }
                                .onFailure { e ->
                                    fetchStatus = tr(lang, "Failed: ${e.message ?: "network error"}", "获取失败：${e.message ?: "网络错误"}")
                                }
                            fetching = false
                        }
                    }
                },
                enabled = !fetching,
            ) { Text(if (fetching) tr(lang, "Checking…", "检测中…") else tr(lang, "Test & fetch models", "测试连接并获取模型列表")) }
            fetchStatus?.let { status ->
                Text(status, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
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
                            visionModel = visionModel.trim(),
                            imageModel = imageModel.trim(),
                            videoModel = videoModel.trim(),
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

private suspend fun prepareAiAttachment(context: Context, uri: Uri, preferImage: Boolean): AiAttachment? {
    val name = queryDisplayName(context, uri)
    val mime = (context.contentResolver.getType(uri) ?: "").lowercase()
    val size = querySize(context, uri)
    if (preferImage || mime.startsWith("image/")) {
        prepareAiImage(context, uri, name, size)?.let { return it }
    }
    return readTextAttachment(context, uri, name, mime, size)
}

private suspend fun ocrBitmapText(bitmap: Bitmap): String? = suspendCancellableCoroutine { cont ->
    Ocr.recognizeBitmap(
        bitmap,
        onText = { text -> if (cont.isActive) cont.resume(text) },
        onError = { if (cont.isActive) cont.resume(null) },
    )
}

private suspend fun prepareAiImage(context: Context, uri: Uri, name: String, size: Long): AiAttachment? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    var maxDim = max(bounds.outWidth, bounds.outHeight)
    while (maxDim / sample > 1280) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
    val ocr = runCatching { ocrBitmapText(bmp) }.getOrNull()?.trim()?.ifBlank { null }
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
    var bytes = out.toByteArray()
    if (bytes.size > 2_000_000) {
        out.reset()
        bmp.compress(Bitmap.CompressFormat.JPEG, 55, out)
        bytes = out.toByteArray()
    }
    if (bytes.size > 2_500_000) {
        out.reset()
        bmp.compress(Bitmap.CompressFormat.JPEG, 45, out)
        bytes = out.toByteArray()
    }
    bmp.recycle()
    val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    AiAttachment(name = name, mime = "image/jpeg", size = bytes.size.toLong(), kind = 0, imageDataUrl = dataUrl, ocrText = ocr)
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

private data class ToolOutcome(
    val summary: String,
    val json: String,
    val graph: String? = null,
    val media: List<AiMedia> = emptyList(),
    val animated: Boolean = false,
    val extraGraphs: List<String> = emptyList(),
)

private fun sameDayAi(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

private suspend fun executeAiTool(
    context: Context,
    lang: Lang,
    name: String,
    argsJson: String,
    baseUrl: String = "",
    apiKey: String = "",
    imageModel: String = "",
    videoModel: String = "",
    onUndo: (AiUndo) -> Unit = {},
): ToolOutcome {
    return runCatching {
        val args = runCatching { JSONObject(argsJson) }.getOrDefault(JSONObject())
        when (name) {
            "create_vocabulary" -> {
                val store = VocabStore(context)
                val before = store.load()
                val words = before.toMutableList()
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
                    val example = o.optString("example").trim()
                    if (w.isBlank() || m.isBlank()) continue
                    val dup = words.any { it.word.equals(w, true) && it.tag.equals(tag, true) }
                    if (dup) {
                        skipped++
                        continue
                    }
                    words.add(VocabWord(id = nextId++, word = w, meaning = m, pos = pos, example = example, tag = tag))
                    added++
                    if (tag.isNotBlank()) groups.add(tag)
                }
                if (added > 0) {
                    store.save(words)
                    onUndo(AiUndo.Vocab(before))
                }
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
                val before = store.load()
                val items = before.toMutableList()
                var nextId = (items.maxOfOrNull { it.id } ?: 0L) + 1L
                val arr = args.optJSONArray("items") ?: JSONArray()
                var added = 0
                var skipped = 0
                for (i in 0 until arr.length()) {
                    val dueFromAi: Long
                    val text = when (val el = arr.opt(i)) {
                        is JSONObject -> {
                            val title = el.optString("title").ifBlank { el.optString("text") }.trim()
                            val subs = el.optJSONArray("subtasks")
                            val subLines = if (subs != null) (0 until subs.length()).map { subs.optString(it).trim() }.filter { it.isNotEmpty() } else emptyList()
                            dueFromAi = parseEventDate(el.optString("due").trim())?.timeInMillis ?: 0L
                            if (title.isBlank()) "" else (listOf(title) + subLines.map { "  · $it" }).joinToString("\n")
                        }
                        is String -> {
                            dueFromAi = 0L
                            el.trim()
                        }
                        else -> {
                            dueFromAi = 0L
                            ""
                        }
                    }
                    if (text.isBlank()) continue
                    if (items.any { !it.done && it.text.equals(text, true) }) {
                        skipped++
                        continue
                    }
                    items.add(0, TodoItem(id = nextId++, text = text, dueAt = dueFromAi))
                    added++
                }
                if (added > 0) {
                    store.save(items)
                    onUndo(AiUndo.Todos(before))
                }
                val summary = tr(lang, "To-do: added $added, skipped $skipped", "待办：新增 $added 项，跳过 $skipped 项")
                ToolOutcome(summary, JSONObject().put("added", added).put("skipped", skipped).toString())
            }
            "update_vocabulary_word" -> {
                val store = VocabStore(context)
                val before = store.load()
                val word = args.optString("word").trim()
                val tag = args.optString("tag").trim()
                val meaning = args.optString("meaning").trim()
                val pos = args.optString("pos").trim()
                val example = args.optString("example").trim()
                var updated = 0
                if (word.isNotBlank() && (meaning.isNotBlank() || pos.isNotBlank() || example.isNotBlank())) {
                    val list = before.map { w ->
                        if (w.word.equals(word, true) && (tag.isBlank() || w.tag.equals(tag, true))) {
                            updated++
                            w.copy(
                                meaning = meaning.ifBlank { w.meaning },
                                pos = pos.ifBlank { w.pos },
                                example = example.ifBlank { w.example },
                            )
                        } else w
                    }
                    if (updated > 0) {
                        store.save(list)
                        onUndo(AiUndo.Vocab(before))
                    }
                }
                val summary = tr(lang, "Updated $updated word(s): $word", "已更新 $updated 个单词：$word")
                ToolOutcome(summary, JSONObject().put("updated", updated).toString())
            }
            "get_vocabulary" -> {
                val all = VocabStore(context).load()
                val filter = args.optString("filter", "all").trim().lowercase()
                val tag = args.optString("tag").trim()
                val limit = args.optInt("limit", 60).coerceIn(1, 200)
                val now = System.currentTimeMillis()
                val filtered = all.filter { w ->
                    (tag.isBlank() || w.tag.equals(tag, true)) && when (filter) {
                        "due" -> w.dueAt <= now
                        "wrong" -> w.lapses > 0
                        "flagged", "favorite", "favourite" -> w.flagged
                        "new" -> w.reps == 0
                        else -> true
                    }
                }
                val arr = JSONArray()
                filtered.take(limit).forEach { w ->
                    arr.put(
                        JSONObject().put("word", w.word).put("meaning", w.meaning).put("pos", w.pos)
                            .put("tag", w.tag).put("example", w.example).put("reps", w.reps)
                            .put("lapses", w.lapses).put("intervalDays", w.intervalDays)
                            .put("due", w.dueAt <= now).put("flagged", w.flagged)
                    )
                }
                val summary = tr(lang, "Read ${filtered.size} words (showing ${arr.length()})", "读取了 ${filtered.size} 个单词（返回 ${arr.length()} 个）")
                ToolOutcome(summary, JSONObject().put("total", filtered.size).put("words", arr).toString())
            }
            "get_todos" -> {
                val all = TodoStore(context).load()
                val arr = JSONArray()
                all.forEach { t ->
                    arr.put(
                        JSONObject().put("text", t.text).put("done", t.done)
                            .put("focusMinutes", t.focusMinutes)
                            .put("completedToday", t.done && t.completedAt > 0L && sameDayAi(t.completedAt, System.currentTimeMillis()))
                    )
                }
                ToolOutcome(tr(lang, "Read ${all.size} to-do items", "读取了 ${all.size} 项待办"), JSONObject().put("items", arr).toString())
            }
            "get_stats" -> {
                val focusSp = context.getSharedPreferences("lumen_focus", Context.MODE_PRIVATE)
                val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
                val pomos = if (focusSp.getString("todayDate", "") == today) focusSp.getInt("todayCount", 0) else 0
                val focusMin = if (focusSp.getString("focusDate", "") == today) focusSp.getInt("todayFocusMinutes", 0) else 0
                val vocab = VocabStore(context)
                val words = vocab.load()
                val todos = TodoStore(context).load()
                val doneToday = todos.count { it.done && it.completedAt > 0L && sameDayAi(it.completedAt, System.currentTimeMillis()) }
                val stats = JSONObject()
                    .put("pomodorosToday", pomos)
                    .put("focusMinutesToday", focusMin)
                    .put("wordsReviewedToday", vocab.todayCount())
                    .put("totalWords", words.size)
                    .put("dueWords", words.count { it.dueAt <= System.currentTimeMillis() })
                    .put("wrongWords", words.count { it.lapses > 0 })
                    .put("todosActive", todos.count { !it.done })
                    .put("todosDoneToday", doneToday)
                ToolOutcome(
                    tr(lang, "Stats: $pomos pomodoros, ${focusMin}m focus, today reviewed ${vocab.todayCount()} words, $doneToday tasks done", "统计：番茄 $pomos 个、专注 $focusMin 分钟、今日复习 ${vocab.todayCount()} 词、完成待办 $doneToday 项"),
                    stats.toString(),
                )
            }
            "create_event" -> {
                val title = args.optString("title").trim()
                val date = args.optString("date").trim()
                val valid = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date) && runCatching {
                    java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(date)
                }.getOrNull() != null
                if (title.isBlank() || !valid) {
                    ToolOutcome(tr(lang, "Event: invalid title or date (use YYYY-MM-DD)", "纪念日：标题或日期无效（请用 YYYY-MM-DD）"), JSONObject().put("ok", false).put("error", "invalid title or date").toString())
                } else {
                    val store = EventStore(context)
                    val before = store.load()
                    if (before.any { it.title.equals(title, true) && it.date == date }) {
                        ToolOutcome(tr(lang, "Event already exists: $title", "纪念日已存在：$title"), JSONObject().put("ok", true).put("duplicate", true).toString())
                    } else {
                        val id = (before.maxOfOrNull { it.id } ?: 0L) + 1L
                        val list = before + CountdownEvent(id, title, date)
                        store.save(list)
                        EventWidgetProvider.refresh(context)
                        onUndo(AiUndo.Events(before))
                        ToolOutcome(tr(lang, "Event created: $title ($date)", "已创建纪念日：$title（$date）"), JSONObject().put("ok", true).put("title", title).put("date", date).toString())
                    }
                }
            }
            "convert_unit" -> {
                val catKey = args.optString("category").trim()
                val fromKey = args.optString("from").trim()
                val toKey = args.optString("to").trim()
                val value = args.optDouble("value", Double.NaN)
                val cat = UNIT_CATEGORIES.firstOrNull { it.id.equals(catKey, true) || it.en.equals(catKey, true) || it.zh == catKey }
                fun findUnit(c: UnitCategory, key: String) = c.units.indexOfFirst { it.id.equals(key, true) || it.en.equals(key, true) || it.zh == key }
                if (cat == null || value.isNaN()) {
                    ToolOutcome(tr(lang, "Unit conversion: unknown category or value", "单位换算：未知类别或数值无效"), JSONObject().put("ok", false).put("error", "unknown category or value").toString())
                } else {
                    val fi = findUnit(cat, fromKey)
                    val ti = findUnit(cat, toKey)
                    if (fi < 0 || ti < 0) {
                        ToolOutcome(tr(lang, "Unit conversion: unknown unit ($fromKey → $toKey)", "单位换算：未知单位（$fromKey → $toKey）"), JSONObject().put("ok", false).put("error", "unknown unit").toString())
                    } else {
                        val v = convertUnit(cat, fi, ti, value)
                        val formatted = CalcEngine.format(v)
                        ToolOutcome(
                            tr(lang, "Converted: $value ${cat.units[fi].en} = $formatted ${cat.units[ti].en}", "已换算：$value ${cat.units[fi].en} = $formatted ${cat.units[ti].en}"),
                            JSONObject().put("ok", true).put("result", formatted).put("unit", cat.units[ti].en).toString(),
                        )
                    }
                }
            }
            "date_calc" -> {
                val expr = args.optString("expression").trim()
                val res = runCatching { TextCalc.evaluateLines(expr).firstOrNull { it.isNotBlank() } }.getOrNull()
                if (res == null || res == "?") {
                    ToolOutcome(tr(lang, "Date calculation failed: $expr", "日期计算失败：$expr"), JSONObject().put("ok", false).put("error", "invalid expression").toString())
                } else {
                    ToolOutcome(tr(lang, "Date: $res", "日期结果：$res"), JSONObject().put("ok", true).put("result", res).toString())
                }
            }
            "create_sticky_note" -> {
                val text = args.optString("text").trim()
                if (text.isBlank()) {
                    ToolOutcome(tr(lang, "Sticky note: empty text", "便利贴：内容为空"), JSONObject().put("ok", false).put("error", "empty").toString())
                } else {
                    val store = ScratchStore(context)
                    val notes = store.loadNotes().toMutableList()
                    notes.add(StickyNote(60f, 80f, text))
                    store.saveNotes(notes)
                    ToolOutcome(tr(lang, "Sticky note added to scratchpad: ${text.take(30)}", "已在草稿纸添加便利贴：${text.take(30)}"), JSONObject().put("ok", true).toString())
                }
            }
            "show_image", "show_video" -> {
                val url = args.optString("url").trim()
                val kind = if (name == "show_video") "video" else "image"
                val valid = url.startsWith("http://") || url.startsWith("https://") ||
                    (kind == "image" && url.startsWith("data:image")) || url.startsWith("file://") ||
                    runCatching { java.io.File(url).exists() }.getOrDefault(false)
                if (!valid) {
                    ToolOutcome(tr(lang, "Media: invalid URL", "媒体：链接无效"), JSONObject().put("ok", false).put("error", "invalid url").toString())
                } else {
                    ToolOutcome(
                        tr(lang, if (kind == "video") "Video ready" else "Image ready", if (kind == "video") "视频已显示" else "图片已显示"),
                        JSONObject().put("ok", true).put("url", url).toString(),
                        media = listOf(AiMedia(url, kind)),
                    )
                }
            }
            "generate_image" -> {
                val prompt = args.optString("prompt").trim()
                if (prompt.isBlank()) {
                    ToolOutcome(tr(lang, "Image generation: empty prompt", "图片生成：提示词为空"), JSONObject().put("ok", false).put("error", "empty prompt").toString())
                } else if (imageModel.isBlank()) {
                    ToolOutcome(tr(lang, "Set an image model in provider settings first.", "请先在提供方设置里填写图像生成模型。"), JSONObject().put("ok", false).put("error", "image model not configured").toString())
                } else {
                    val (url, problem) = generateMediaViaApi(context, baseUrl, apiKey, imageModel, prompt, "image")
                    if (url != null) {
                        ToolOutcome(
                            tr(lang, "Image generated", "已生成图片"),
                            JSONObject().put("ok", true).put("url", url).toString(),
                            media = listOf(AiMedia(url, "image")),
                        )
                    } else {
                        ToolOutcome(tr(lang, "Image generation failed: ${problem ?: "unknown error"}", "图片生成失败：${problem ?: "未知错误"}"), JSONObject().put("ok", false).put("error", problem ?: "failed").toString())
                    }
                }
            }
            "generate_video" -> {
                val prompt = args.optString("prompt").trim()
                if (prompt.isBlank()) {
                    ToolOutcome(tr(lang, "Video generation: empty prompt", "视频生成：提示词为空"), JSONObject().put("ok", false).put("error", "empty prompt").toString())
                } else if (videoModel.isBlank()) {
                    ToolOutcome(tr(lang, "Set a video model in provider settings first.", "请先在提供方设置里填写视频生成模型。"), JSONObject().put("ok", false).put("error", "video model not configured").toString())
                } else {
                    val (url, problem) = generateMediaViaApi(context, baseUrl, apiKey, videoModel, prompt, "video")
                    if (url != null) {
                        ToolOutcome(
                            tr(lang, "Video generated", "已生成视频"),
                            JSONObject().put("ok", true).put("url", url).toString(),
                            media = listOf(AiMedia(url, "video")),
                        )
                    } else {
                        ToolOutcome(tr(lang, "Video generation failed: ${problem ?: "unknown error"}", "视频生成失败：${problem ?: "未知错误"}"), JSONObject().put("ok", false).put("error", problem ?: "failed").toString())
                    }
                }
            }
            "export_function_image" -> {
                val arr = args.optJSONArray("expressions")
                val exprs = if (arr != null) (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotEmpty() } else emptyList()
                val effective = exprs.ifEmpty { listOf(args.optString("expression").trim()).filter { it.isNotBlank() } }
                if (effective.isEmpty()) {
                    ToolOutcome(tr(lang, "No function to render", "没有可渲染的函数"), JSONObject().put("ok", false).put("error", "no expressions").toString())
                } else {
                    val path = renderFunctionImage(context, effective, args.optString("title").trim())
                    if (path != null) {
                        ToolOutcome(
                            tr(lang, "Function image saved", "函数图像已生成"),
                            JSONObject().put("ok", true).put("path", path).toString(),
                            media = listOf(AiMedia(path, "image")),
                        )
                    } else {
                        ToolOutcome(tr(lang, "Function image failed", "函数图像生成失败"), JSONObject().put("ok", false).put("error", "render failed").toString())
                    }
                }
            }
            "animate_function" -> {
                val arr = args.optJSONArray("expressions")
                val exprs = if (arr != null) (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotEmpty() } else emptyList()
                val first = exprs.firstOrNull()
                if (first == null) {
                    ToolOutcome(tr(lang, "No function to animate", "没有可动画的函数"), JSONObject().put("ok", false).put("error", "no expressions").toString())
                } else {
                    ToolOutcome(
                        tr(lang, "Graph animation ready", "函数图像动画已就绪"),
                        JSONObject().put("ok", true).put("expressions", JSONArray(exprs)).toString(),
                        graph = first,
                        animated = true,
                        extraGraphs = exprs.drop(1),
                    )
                }
            }
            "add_math_problem" -> {
                val q = args.optString("question").trim()
                if (q.isBlank()) {
                    ToolOutcome(tr(lang, "Math error: empty question", "数学错题：题目为空"), JSONObject().put("ok", false).put("error", "empty question").toString())
                } else {
                    val store = MathStore(context)
                    val list = store.load().toMutableList()
                    val id = (list.maxOfOrNull { it.id } ?: 0L) + 1L
                    list.add(0, MathProblem(id, args.optString("topic").trim(), q, args.optString("answer").trim(), args.optString("mistake").trim(), System.currentTimeMillis()))
                    store.save(list)
                    ToolOutcome(tr(lang, "Math problem saved to error book", "已保存到数学错题本"), JSONObject().put("ok", true).put("id", id).toString())
                }
            }
            "get_math_problems" -> {
                val list = MathStore(context).load()
                val arr = JSONArray()
                list.take(50).forEach { p ->
                    arr.put(JSONObject().put("id", p.id).put("topic", p.topic).put("question", p.question).put("answer", p.answer).put("mistake", p.mistake))
                }
                ToolOutcome(tr(lang, "Read ${list.size} math error entries", "读取了 ${list.size} 道错题"), JSONObject().put("ok", true).put("count", list.size).put("problems", arr).toString())
            }
            "geometry_calc" -> {
                val shape = args.optString("shape").trim()
                val res = geometryResult(shape, args)
                if (res.optBoolean("ok")) {
                    ToolOutcome(tr(lang, "Geometry result: ${res.toString()}", "几何计算结果：${res.toString()}"), res.toString())
                } else {
                    ToolOutcome(tr(lang, "Geometry failed: ${res.optString("error")}", "几何计算失败：${res.optString("error")}"), res.toString())
                }
            }
            "statistics_calc" -> {
                val arr = args.optJSONArray("values")
                val values = mutableListOf<Double>()
                if (arr != null) {
                    for (i in 0 until arr.length()) values.add(arr.optDouble(i, Double.NaN))
                } else {
                    args.optString("values").split(',', ' ', ';').forEach { part -> part.trim().toDoubleOrNull()?.let { values.add(it) } }
                }
                val clean = values.filter { !it.isNaN() }
                val res = statsResult(args.optString("mode"), clean)
                if (res.optBoolean("ok")) ToolOutcome(tr(lang, "Statistics: ${res.toString()}", "统计结果：${res.toString()}"), res.toString())
                else ToolOutcome(tr(lang, "Statistics failed: ${res.optString("error")}", "统计计算失败：${res.optString("error")}"), res.toString())
            }
            "plot_function" -> {
                val raw = args.optString("expression").trim()
                val expr = raw.removePrefix("y=").removePrefix("y =").trim()
                    .replace('[', '(').replace(']', ')').replace('{', '(').replace('}', ')')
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

private fun extractMediaFromText(text: String): List<AiMedia> {
    val out = mutableListOf<AiMedia>()
    val imageRegex = Regex("!\\[[^\\]]*\\]\\((https?://[^)\\s]+)\\)")
    imageRegex.findAll(text).forEach { out.add(AiMedia(it.groupValues[1], "image")) }
    val videoRegex = Regex(
        "\\[(?:video|视频)\\]\\((https?://[^)\\s]+)\\)|(https?://[^\\s)]+\\.(?:mp4|webm|mov)(?:\\?[^\\s)]*)?)",
        RegexOption.IGNORE_CASE,
    )
    videoRegex.findAll(text).forEach { m ->
        val url = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }
        if (url != null) out.add(AiMedia(url, "video"))
    }
    return out.distinctBy { it.url }
}

private suspend fun generateMediaViaApi(
    context: Context,
    baseUrl: String,
    apiKey: String,
    model: String,
    prompt: String,
    kind: String,
): Pair<String?, String?> = withContext(Dispatchers.IO) {
    runCatching {
        val endpoint = baseUrl.trim().trimEnd('/') + (if (kind == "video") "/videos/generations" else "/images/generations")
        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 180_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LumenCalcAI/10.5.0")
        }
        try {
            val payload = JSONObject().put("model", model).put("prompt", prompt)
            if (kind == "image") {
                payload.put("n", 1)
                payload.put("size", "1024x1024")
            }
            conn.outputStream.use { out -> out.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = runCatching {
                (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull().orEmpty()
            if (code !in 200..299) return@runCatching null to "HTTP $code: ${jsonError(body)}"
            val obj = JSONObject(body)
            var mediaUrl = obj.optString("url").ifBlank { obj.optString("video_url") }
            val first = obj.optJSONArray("data")?.optJSONObject(0)
            if (mediaUrl.isBlank()) mediaUrl = first?.optString("url").orEmpty()
            val b64 = first?.optString("b64_json").orEmpty().ifBlank { obj.optString("b64_json") }
            if (mediaUrl.isBlank() && b64.isNotBlank()) {
                val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                if (bytes != null) {
                    val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
                    val ext = if (kind == "video") "mp4" else "png"
                    val file = java.io.File(dir, "ai_${kind}_${System.currentTimeMillis()}.$ext")
                    file.writeBytes(bytes)
                    mediaUrl = file.absolutePath
                }
            }
            if (mediaUrl.isBlank()) {
                val task = obj.optString("id").ifBlank { obj.optString("task_id") }
                val status = obj.optString("status")
                val err = if (task.isNotBlank() || status.isNotBlank()) {
                    "provider returned task ${task.ifBlank { status }}; asynchronous generation is not supported yet"
                } else "no media URL in response"
                null to err
            } else mediaUrl to null
        } finally {
            runCatching { conn.disconnect() }
        }
    }.getOrElse { e -> null to (e.message ?: "network error") }
}

private fun renderFunctionImage(context: Context, expressions: List<String>, title: String?): String? {
    return runCatching {
        val w = 960
        val h = 640
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val cx = w / 2f
        val cy = h / 2f
        val xRange = 8.0
        val yRange = 6.0
        val sx = (w / 2f / xRange).toFloat()
        val sy = (h / 2f / yRange).toFloat()
        val grid = AndroidPaint().apply { color = 0xFFE6E6E6.toInt(); strokeWidth = 1f; style = AndroidPaint.Style.STROKE }
        val axis = AndroidPaint().apply { color = 0xFF888888.toInt(); strokeWidth = 2f; style = AndroidPaint.Style.STROKE }
        for (gx in -8..8) canvas.drawLine(cx + gx * sx, 0f, cx + gx * sx, h.toFloat(), grid)
        for (gy in -6..6) canvas.drawLine(0f, cy + gy * sy, w.toFloat(), cy + gy * sy, grid)
        canvas.drawLine(0f, cy, w.toFloat(), cy, axis)
        canvas.drawLine(cx, 0f, cx, h.toFloat(), axis)
        val palette = intArrayOf(
            0xFF1565C0.toInt(), 0xFFC62828.toInt(), 0xFF2E7D32.toInt(),
            0xFF6A1B9A.toInt(), 0xFFEF6C00.toInt(), 0xFF00838F.toInt(),
        )
        expressions.forEachIndexed { colorIndex, expr ->
            val paint = AndroidPaint().apply {
                color = palette[colorIndex % palette.size]
                isAntiAlias = true
                style = AndroidPaint.Style.STROKE
                strokeWidth = 4f
                strokeCap = AndroidPaint.Cap.ROUND
                strokeJoin = AndroidPaint.Join.ROUND
            }
            val segments = curveSegments(expr, -xRange, xRange, (1f / sx).toDouble())
            segments.forEach { seg ->
                if (seg.size == 1) {
                    val p = seg[0]
                    canvas.drawCircle((cx + p.first * sx).toFloat(), (cy - p.second * sy).toFloat(), 3f, paint)
                } else if (seg.size > 1) {
                    val path = AndroidPath()
                    seg.forEachIndexed { i, p ->
                        val px = (cx + p.first * sx).toFloat()
                        val py = (cy - p.second * sy).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    canvas.drawPath(path, paint)
                }
            }
        }
        val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
        val file = java.io.File(dir, "ai_function_${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file.absolutePath
    }.getOrNull()
}

internal fun aiToolsJson(enabled: Set<String>): JSONArray {
    val defs = linkedMapOf<String, JSONObject>()
    defs["create_vocabulary"] = JSONObject(
        """{"type":"function","function":{"name":"create_vocabulary","description":"Create English words in the app's vocabulary trainer. Use when the user sends a word list (text or image). Put the part of speech in pos (e.g. n., v., adj.) and the unit/deck in tag (e.g. Unit1, Unit2). Optional example is an example sentence or memory tip. Skip words that already exist in the same tag.","parameters":{"type":"object","properties":{"words":{"type":"array","items":{"type":"object","properties":{"word":{"type":"string"},"meaning":{"type":"string"},"pos":{"type":"string"},"tag":{"type":"string"},"example":{"type":"string"}},"required":["word","meaning"]}}},"required":["words"]}}}"""
    )
    defs["create_todos"] = JSONObject(
        """{"type":"function","function":{"name":"create_todos","description":"Create to-do items in the app's to-do list. Use when the user sends a homework sheet or task list. Each item has a short title and optional subtasks; subtasks are stored as indented lines inside the item.","parameters":{"type":"object","properties":{"items":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"},"subtasks":{"type":"array","items":{"type":"string"}},"due":{"type":"string"}},"required":["title"]}}},"required":["items"]}}}"""
    )
    defs["update_vocabulary_word"] = JSONObject(
        """{"type":"function","function":{"name":"update_vocabulary_word","description":"Update an existing vocabulary word's meaning, part of speech or example/memory tip. Find the word by word (and optional tag).","parameters":{"type":"object","properties":{"word":{"type":"string"},"tag":{"type":"string"},"meaning":{"type":"string"},"pos":{"type":"string"},"example":{"type":"string"}},"required":["word"]}}}"""
    )
    defs["get_vocabulary"] = JSONObject(
        """{"type":"function","function":{"name":"get_vocabulary","description":"Read vocabulary words from the app. filter: all | due | wrong | flagged | new; optional tag (unit); optional limit (default 60).","parameters":{"type":"object","properties":{"filter":{"type":"string"},"tag":{"type":"string"},"limit":{"type":"integer"}}}}}"""
    )
    defs["get_todos"] = JSONObject(
        """{"type":"function","function":{"name":"get_todos","description":"Read the app's to-do list.","parameters":{"type":"object","properties":{}}}}"""
    )
    defs["get_stats"] = JSONObject(
        """{"type":"function","function":{"name":"get_stats","description":"Read today's study statistics: pomodoros, focus minutes, words reviewed, total/due/wrong words and to-do counts.","parameters":{"type":"object","properties":{}}}}"""
    )
    defs["plot_function"] = JSONObject(
        """{"type":"function","function":{"name":"plot_function","description":"Plot one curve on the app's function graph. Use x as the variable, parentheses (not square brackets), and supported functions sin, cos, tan, log, ln, sqrt, abs. To draw multiple curves (e.g. a heart), call this tool once per curve; all calls in one turn are shown together in different colours.","parameters":{"type":"object","properties":{"expression":{"type":"string"}},"required":["expression"]}}}"""
    )
    defs["calculate"] = JSONObject(
        """{"type":"function","function":{"name":"calculate","description":"Evaluate an arithmetic expression using the app's calculator.","parameters":{"type":"object","properties":{"expression":{"type":"string"}},"required":["expression"]}}}"""
    )
    defs["create_event"] = JSONObject(
        """{"type":"function","function":{"name":"create_event","description":"Create an anniversary / event countdown in the Clock tab. Date format YYYY-MM-DD.","parameters":{"type":"object","properties":{"title":{"type":"string"},"date":{"type":"string"}},"required":["title","date"]}}}"""
    )
    defs["convert_unit"] = JSONObject(
        """{"type":"function","function":{"name":"convert_unit","description":"Convert units in category length / area / volume / mass / temp / data. Example: category=length, from=cm, to=in, value=12.5.","parameters":{"type":"object","properties":{"category":{"type":"string"},"from":{"type":"string"},"to":{"type":"string"},"value":{"type":"number"}},"required":["category","from","to","value"]}}}"""
    )
    defs["date_calc"] = JSONObject(
        """{"type":"function","function":{"name":"date_calc","description":"Date calculation. expression examples: 'today + 30 days', 'days until 2026-12-31'.","parameters":{"type":"object","properties":{"expression":{"type":"string"}},"required":["expression"]}}}"""
    )
    defs["create_sticky_note"] = JSONObject(
        """{"type":"function","function":{"name":"create_sticky_note","description":"Add a sticky note with the given text to the scratchpad.","parameters":{"type":"object","properties":{"text":{"type":"string"}},"required":["text"]}}}"""
    )
    defs["show_image"] = JSONObject(
        """{"type":"function","function":{"name":"show_image","description":"Display an image in the chat. Use for image URLs, image links or data:image URLs the user asked to see.","parameters":{"type":"object","properties":{"url":{"type":"string"},"caption":{"type":"string"}},"required":["url"]}}}"""
    )
    defs["show_video"] = JSONObject(
        """{"type":"function","function":{"name":"show_video","description":"Display and play a video in the chat from an http(s) URL.","parameters":{"type":"object","properties":{"url":{"type":"string"},"caption":{"type":"string"}},"required":["url"]}}}"""
    )
    defs["generate_image"] = JSONObject(
        """{"type":"function","function":{"name":"generate_image","description":"Generate an image using the current provider's OpenAI-compatible /images/generations endpoint. Use when the user asks for a picture/photo/illustration/diagram image. Requires an image model configured in provider settings.","parameters":{"type":"object","properties":{"prompt":{"type":"string"},"caption":{"type":"string"}},"required":["prompt"]}}}"""
    )
    defs["generate_video"] = JSONObject(
        """{"type":"function","function":{"name":"generate_video","description":"Generate a video using the current provider's OpenAI-compatible /videos/generations endpoint. Requires a video model configured in provider settings; if the endpoint is asynchronous or unsupported it will return an error.","parameters":{"type":"object","properties":{"prompt":{"type":"string"},"caption":{"type":"string"}},"required":["prompt"]}}}"""
    )
    defs["export_function_image"] = JSONObject(
        """{"type":"function","function":{"name":"export_function_image","description":"Render function curves locally into a PNG image and show it in the chat. expressions is a list like ['abs(x)^(2/3)+sqrt(1-x^2)', 'abs(x)^(2/3)-sqrt(1-x^2)'].","parameters":{"type":"object","properties":{"expressions":{"type":"array","items":{"type":"string"}},"title":{"type":"string"}},"required":["expressions"]}}}"""
    )
    defs["animate_function"] = JSONObject(
        """{"type":"function","function":{"name":"animate_function","description":"Animate one or more function curves locally inside the chat (no video file). Use when the user asks to animate / play a function graph.","parameters":{"type":"object","properties":{"expressions":{"type":"array","items":{"type":"string"}}},"required":["expressions"]}}}"""
    )
    defs["add_math_problem"] = JSONObject(
        """{"type":"function","function":{"name":"add_math_problem","description":"Save a math problem to the local math error book. Fields: question (required), topic, answer, mistake.","parameters":{"type":"object","properties":{"question":{"type":"string"},"topic":{"type":"string"},"answer":{"type":"string"},"mistake":{"type":"string"}},"required":["question"]}}}"""
    )
    defs["get_math_problems"] = JSONObject(
        """{"type":"function","function":{"name":"get_math_problems","description":"Read saved math error-book entries so you can create variant questions or review plans.","parameters":{"type":"object","properties":{}}}}"""
    )
    defs["geometry_calc"] = JSONObject(
        """{"type":"function","function":{"name":"geometry_calc","description":"Local geometry calculator. shape: rectangle, triangle, circle, trapezoid, cuboid/box, cube, cylinder, cone, sphere. Put measurements in values, e.g. {shape:'circle', values:{r:3}}; triangle uses base+height or a,b,c.","parameters":{"type":"object","properties":{"shape":{"type":"string"},"values":{"type":"object"}},"required":["shape","values"]}}}"""
    )
    defs["statistics_calc"] = JSONObject(
        """{"type":"function","function":{"name":"statistics_calc","description":"Local statistics calculator: count, sum, mean, median, min, max, range, variance, stddev. values is an array of numbers.","parameters":{"type":"object","properties":{"values":{"type":"array","items":{"type":"number"}},"mode":{"type":"string"}},"required":["values"]}}}"""
    )
    val out = JSONArray()
    defs.forEach { (name, obj) -> if (name in enabled) out.put(obj) }
    return out
}

private fun buildTranscript(
    model: String,
    history: List<AiMessage>,
    imageDataUrls: List<String>,
    compatMode: Boolean,
): MutableList<JSONObject> {
    var trimmed = history
    var earlierSummary = ""
    val totalChars = history.sumOf { it.content.length + (it.display ?: "").length }
    if (totalChars > 60_000 && history.size > 2) {
        val kept = mutableListOf<AiMessage>()
        var sum = 0
        for (m in history.asReversed()) {
            val len = m.content.length + (m.display ?: "").length
            if (kept.isNotEmpty() && sum + len > 60_000) break
            kept.add(m)
            sum += len
        }
        trimmed = kept.asReversed()
        val dropped = history.take(history.size - kept.size)
        val topics = dropped.filter { it.role == "user" && it.content.isNotBlank() }
            .takeLast(8)
            .joinToString(" | ") { (it.display ?: it.content).replace('\n', ' ').take(140) }
        earlierSummary = if (topics.isNotBlank()) "\n(Earlier conversation summary: $topics)" else ""
    }
    val list = mutableListOf<JSONObject>()
    val systemContent = DEFAULT_SYSTEM + if (trimmed.size != history.size) "\n(Note: earlier messages were shortened to fit the context.)$earlierSummary" else ""
    if (systemContent.isNotBlank()) {
        list.add(JSONObject().put("role", if (compatMode) "user" else "system").put("content", systemContent))
    }
    val lastIndex = trimmed.indexOfLast { it.role == "user" }
    trimmed.forEachIndexed { index, m ->
        val withImage = imageDataUrls.isNotEmpty() && index == lastIndex
        if (m.content.isBlank() && !withImage) return@forEachIndexed
        val content: Any = if (withImage) {
            val parts = JSONArray()
                .put(JSONObject().put("type", "text").put("text", m.display ?: m.content))
            imageDataUrls.forEach { url ->
                parts.put(
                    JSONObject().put("type", "image_url")
                        .put("image_url", JSONObject().put("url", url))
                )
            }
            parts
        } else {
            m.content
        }
        val role = if (compatMode && (m.role == "system" || m.role == "developer")) "user" else m.role
        list.add(JSONObject().put("role", role).put("content", content))
    }
    return list
}

private fun buildAiPayload(
    model: String,
    transcript: List<JSONObject>,
    enabledTools: Set<String>,
    reasoning: String,
    includeStreamOptions: Boolean = true,
): JSONObject {
    val arr = JSONArray()
    transcript.forEach { arr.put(it) }
    val payload = JSONObject()
        .put("model", model)
        .put("messages", arr)
        .put("stream", true)
        .put("temperature", 0.7)
    if (includeStreamOptions) {
        payload.put("stream_options", JSONObject().put("include_usage", true))
    }
    val tools = aiToolsJson(enabledTools)
    if (tools.length() > 0) payload.put("tools", tools)
    if (reasoning == "low" || reasoning == "medium" || reasoning == "high") {
        payload.put("reasoning_effort", reasoning)
    }
    return payload
}

private data class ToolCallData(val id: String, val name: String, val arguments: String)
private data class StreamResult(val content: String, val toolCalls: List<ToolCallData>)

private class AiHttpException(
    val status: Int,
    val providerMessage: String,
    val rawBody: String,
) : IOException("HTTP $status: $providerMessage")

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
    onUsage: (Int, Int, Int) -> Unit = { _, _, _ -> },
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
        setRequestProperty("User-Agent", "LumenCalcAI/10.4.0")
    }
    try {
        conn.outputStream.use { out -> out.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) {
            val errBody = runCatching {
                conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull().orEmpty()
            throw AiHttpException(code, jsonError(errBody), errBody.take(1200))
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
                        obj?.optJSONObject("usage")?.let { u ->
                            onUsage(u.optInt("prompt_tokens", 0), u.optInt("completion_tokens", 0), u.optInt("total_tokens", 0))
                        }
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
                obj.optJSONObject("usage")?.let { u ->
                    onUsage(u.optInt("prompt_tokens", 0), u.optInt("completion_tokens", 0), u.optInt("total_tokens", 0))
                }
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
    val http = e as? AiHttpException
    val msg = e.message.orEmpty()
    val status = http?.status ?: Regex("HTTP (\\d{3})").find(msg)?.groupValues?.get(1)?.toIntOrNull()
    val providerMsg = http?.providerMessage?.takeIf { it.isNotBlank() } ?: msg
    val rawDetail = http?.rawBody?.trim()?.take(320).orEmpty().takeIf {
        it.isNotBlank() && !it.contains(providerMsg.take(60))
    }
    val detail = if (rawDetail != null) "\n" + tr(lang, "Provider response: ", "提供方返回：") + rawDetail else ""
    return when {
        status == 401 ->
            tr(lang, "API key invalid/expired (HTTP 401). Check the key in provider settings.", "API Key 无效或已过期（401），请在提供方设置里检查。") + detail
        status == 403 ->
            tr(lang, "Request forbidden (HTTP 403): $providerMsg\nThis may be model/endpoint permission, quota, region, content policy, or the model not supporting images/tool calling in this request.", "请求被拒绝（403）：$providerMsg\n可能是模型/接口权限、额度、地区、内容策略，或该模型/接口不支持本次图片/工具调用。") + detail
        status == 404 ->
            tr(lang, "Endpoint not found (HTTP 404). Check Base URL and model name.", "接口未找到（404），请检查 Base URL 与模型名。") + detail
        status == 413 ->
            tr(lang, "Request too large (HTTP 413). Try fewer or smaller images.", "请求内容过大（413），请减少图片数量或换更小的图片。") + detail
        status == 429 ->
            tr(lang, "Rate limited or out of quota (HTTP 429): $providerMsg", "请求太频繁或额度不足（429）：$providerMsg") + detail
        status == 400 ->
            tr(lang, "Bad request (HTTP 400): $providerMsg\nIf you sent images, set a vision model in provider settings or switch to a model that supports images; if tools failed, the endpoint/model may not support tool calling.", "请求参数有误（400）：$providerMsg\n如果发送了图片，请在提供方设置填写视觉模型或切换支持图片的模型；如果是工具调用报错，可能是该模型/接口不支持 tools。") + detail
        status != null && status in 500..599 ->
            tr(lang, "Provider server error (HTTP $status): $providerMsg", "提供方服务错误（HTTP $status）：$providerMsg") + detail
        e is SocketTimeoutException || msg.contains("timed out", true) || msg.contains("timeout", true) ->
            tr(lang, "Request timed out. Check the network and Base URL.", "请求超时，请检查网络与接口地址。")
        msg.contains("Unable to resolve host") || msg.contains("Failed to connect") || (e is IOException && msg.contains("connect", true)) ->
            tr(lang, "Network error — check your connection and Base URL.", "网络连接失败，请检查网络与接口地址。")
        else ->
            tr(lang, "Request failed: ${msg.ifBlank { e.javaClass.simpleName }}", "请求失败：${msg.ifBlank { e.javaClass.simpleName }}")
    }
}
