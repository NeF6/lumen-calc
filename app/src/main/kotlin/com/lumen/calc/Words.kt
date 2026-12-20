package com.lumen.calc

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.max

private const val DAY_MS = 86_400_000L
private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

private fun dayKey(offsetDays: Int = 0): String {
    val c = Calendar.getInstance()
    c.add(Calendar.DAY_OF_YEAR, offsetDays)
    return dateFmt.format(c.time)
}

data class VocabWord(
    val id: Long,
    val word: String,
    val meaning: String,
    val pos: String = "",
    val example: String = "",
    val tag: String = "",
    val flagged: Boolean = false,
    val ease: Float = 2.5f,
    val intervalDays: Int = 0,
    val dueAt: Long = 0L,
    val reps: Int = 0,
    val lapses: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Simplified SM-2 style scheduler (Anki-like Again / Hard / Good / Easy). */
object WordSrs {
    fun rate(w: VocabWord, quality: Int, now: Long = System.currentTimeMillis()): VocabWord = when (quality) {
        0 -> w.copy(
            ease = max(1.3f, w.ease - 0.2f),
            intervalDays = 0,
            dueAt = now + 10 * 60_000L,
            lapses = w.lapses + 1,
        )
        1 -> {
            val days = max(1, (w.intervalDays * 1.2f).toInt())
            w.copy(
                ease = max(1.3f, w.ease - 0.15f),
                intervalDays = days,
                dueAt = now + days * DAY_MS,
                reps = w.reps + 1,
            )
        }
        2 -> {
            val days = when {
                w.reps == 0 -> 1
                w.reps == 1 -> 3
                else -> max(1, (w.intervalDays * w.ease).toInt())
            }
            w.copy(intervalDays = days, dueAt = now + days * DAY_MS, reps = w.reps + 1)
        }
        else -> {
            val days = if (w.reps == 0) 4 else max(w.intervalDays + 1, (w.intervalDays * w.ease * 1.3f).toInt())
            w.copy(
                ease = w.ease + 0.15f,
                intervalDays = days,
                dueAt = now + days * DAY_MS,
                reps = w.reps + 1,
            )
        }
    }
}

class VocabStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_words", Context.MODE_PRIVATE)

    fun load(): List<VocabWord> {
        val raw = sp.getString("words", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                VocabWord(
                    id = o.optLong("id", i + 1L),
                    word = o.optString("word"),
                    meaning = o.optString("meaning"),
                    pos = o.optString("pos", ""),
                    example = o.optString("example", ""),
                    tag = o.optString("tag", ""),
                    flagged = o.optBoolean("flagged", false),
                    ease = o.optDouble("ease", 2.5).toFloat(),
                    intervalDays = o.optInt("intervalDays", 0),
                    dueAt = o.optLong("dueAt", 0L),
                    reps = o.optInt("reps", 0),
                    lapses = o.optInt("lapses", 0),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                )
            }.filter { it.word.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun save(words: List<VocabWord>) {
        val arr = JSONArray()
        words.forEach { w ->
            arr.put(
                JSONObject()
                    .put("id", w.id)
                    .put("word", w.word)
                    .put("meaning", w.meaning)
                    .put("pos", w.pos)
                    .put("example", w.example)
                    .put("tag", w.tag)
                    .put("flagged", w.flagged)
                    .put("ease", w.ease.toDouble())
                    .put("intervalDays", w.intervalDays)
                    .put("dueAt", w.dueAt)
                    .put("reps", w.reps)
                    .put("lapses", w.lapses)
                    .put("createdAt", w.createdAt)
            )
        }
        sp.edit().putString("words", arr.toString()).apply()
    }

    fun goal(): Int = sp.getInt("goal", 10).coerceIn(1, 200)
    fun setGoal(g: Int) = sp.edit().putInt("goal", g).apply()

    fun units(): List<String> = runCatching {
        val arr = JSONArray(sp.getString("units", "[]") ?: "[]")
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.distinct()
    }.getOrDefault(emptyList())

    fun saveUnits(units: List<String>) {
        val arr = JSONArray()
        units.forEach { arr.put(it) }
        sp.edit().putString("units", arr.toString()).apply()
    }

    fun log(): Map<String, Int> = runCatching {
        val obj = JSONObject(sp.getString("log", "{}") ?: "{}")
        val m = mutableMapOf<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            m[k] = obj.optInt(k, 0)
        }
        m
    }.getOrDefault(emptyMap())

    fun recordReview() {
        val m = log().toMutableMap()
        val k = dayKey()
        m[k] = (m[k] ?: 0) + 1
        val obj = JSONObject()
        m.forEach { (key, value) -> obj.put(key, value) }
        sp.edit().putString("log", obj.toString()).apply()
    }

    fun todayCount(): Int = log()[dayKey()] ?: 0

    fun streak(): Int {
        val m = log()
        var streak = 0
        var offset = if ((m[dayKey()] ?: 0) > 0) 0 else -1
        while ((m[dayKey(offset)] ?: 0) > 0) {
            streak++
            offset--
        }
        return streak
    }

    fun last7(): List<Int> = (-6..0).map { log()[dayKey(it)] ?: 0 }

    fun xp(): Int = sp.getInt("xp", 0)
    fun addXp(n: Int): Int {
        val v = xp() + n
        sp.edit().putInt("xp", v).apply()
        return v
    }

    fun recordQuiz(mode: Int, correct: Boolean) {
        val keyT = "quiz_${mode}_t"
        val keyC = "quiz_${mode}_c"
        sp.edit()
            .putInt(keyT, sp.getInt(keyT, 0) + 1)
            .putInt(keyC, sp.getInt(keyC, 0) + if (correct) 1 else 0)
            .apply()
    }

    fun quizStats(mode: Int): Pair<Int, Int> {
        val t = sp.getInt("quiz_${mode}_t", 0)
        val c = sp.getInt("quiz_${mode}_c", 0)
        return c to t
    }

    fun totalQuiz(): Pair<Int, Int> {
        var c = 0; var t = 0
        for (m in 0..2) { val p = quizStats(m); c += p.first; t += p.second }
        return c to t
    }
}

private fun clozeFront(text: String): String = Regex("\\{\\{c\\d*::(.*?)\\}\\}").replace(text, "____")

private fun clozeBack(text: String): String = Regex("\\{\\{c\\d*::(.*?)\\}\\}").replace(text) { it.groupValues[1] }

private fun importApkg(context: Context, uri: Uri): List<Triple<String, String, String>> {
    val dir = File(context.cacheDir, "apkg_tmp").apply { deleteRecursively(); mkdirs() }
    val dbFile = File(dir, "collection.db")
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name == "collection.anki2" || entry.name == "collection.anki21") {
                        dbFile.outputStream().use { out -> zip.copyTo(out) }
                        break
                    }
                    entry = zip.nextEntry
                }
            }
        }
    }
    if (!dbFile.exists()) return emptyList()
    val out = mutableListOf<Triple<String, String, String>>()
    runCatching {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        db.rawQuery("SELECT flds FROM notes", null).use { c ->
            while (c.moveToNext()) {
                val flds = c.getString(0).orEmpty().split('\u001f').map { it.replace(Regex("<[^>]+>"), "").trim() }
                if (flds.size >= 2 && flds[0].isNotBlank() && flds[1].isNotBlank()) {
                    out.add(Triple(flds[0], flds[1], ""))
                }
            }
        }
        db.close()
    }
    return out.distinctBy { it.first.lowercase() }
}

private fun parseWordLines(text: String): List<Triple<String, String, String>> {
    val result = mutableListOf<Triple<String, String, String>>()
    text.lines().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty()) return@forEach
        val separators = listOf("\t", " = ", "=", " - ", ",", "，", ":", "：")
        var done = false
        for (sep in separators) {
            val i = line.indexOf(sep)
            if (i > 0) {
                val w = line.substring(0, i).trim()
                var m = line.substring(i + sep.length).trim()
                var tag = ""
                val comma = m.indexOf(',')
                if (comma > 0) {
                    tag = m.substring(comma + 1).trim()
                    m = m.substring(0, comma).trim()
                }
                if (w.isNotEmpty() && m.isNotEmpty()) {
                    result.add(Triple(w, m, tag))
                    done = true
                    break
                }
            }
        }
        if (!done) {
            val parts = line.split(Regex("\\s+"), limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                result.add(Triple(parts[0].trim(), parts[1].trim(), ""))
            }
        }
    }
    return result
}

private fun csvEscape(s: String): String =
    if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s

private fun parseCsv(text: String): List<Triple<String, String, String>> {
    val out = mutableListOf<Triple<String, String, String>>()
    text.lines().forEach { raw ->
        val line = raw.trim()
        if (line.isEmpty()) return@forEach
        val fields = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> { fields.add(sb.toString()); sb.clear() }
                else -> sb.append(ch)
            }
        }
        fields.add(sb.toString())
        if (fields.size >= 2 && fields[0].isNotBlank() && fields[1].isNotBlank()) {
            out.add(Triple(fields[0].trim(), fields[1].trim(), fields.getOrNull(2)?.trim().orEmpty()))
        }
    }
    return out
}

internal class TtsHolder(context: Context) {
    var engine: TextToSpeech? = null
    var initFailed: Boolean = false

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching {
                    val res = engine?.setLanguage(Locale.US)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine?.setLanguage(Locale.UK)
                    }
                }
            } else {
                initFailed = true
            }
        }
    }

    /** Returns false when no usable TTS engine / voice is available so the UI can explain why. */
    fun speak(text: String): Boolean {
        val e = engine ?: return false
        return runCatching {
            e.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lumen-words") == TextToSpeech.SUCCESS
        }.getOrDefault(false)
    }

    fun setLanguage(tag: String) {
        runCatching { engine?.setLanguage(java.util.Locale.forLanguageTag(tag)) }
    }

    fun stop() {
        runCatching { engine?.stop() }
    }

    /** Speak and invoke onDone (on a TTS binder thread) after the utterance finishes. */
    fun speakWithCallback(text: String, onDone: () -> Unit): Boolean {
        val e = engine ?: return false
        return runCatching {
            e.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { onDone() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { onDone() }
                override fun onError(utteranceId: String?, errorCode: Int) { onDone() }
            })
            e.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lumen-ai-call") == TextToSpeech.SUCCESS
        }.getOrDefault(false)
    }

    fun shutdown() {
        runCatching {
            engine?.stop()
            engine?.shutdown()
        }
    }
}

@Composable
internal fun rememberTtsHolder(): TtsHolder {
    val context = LocalContext.current
    val holder = remember { TtsHolder(context) }
    DisposableEffect(Unit) {
        onDispose { holder.shutdown() }
    }
    return holder
}

/* ------------------------------------------------------------------ */

@Composable
internal fun WordsScreen(lang: Lang) {
    val context = LocalContext.current
    val store = remember { VocabStore(context) }
    val words = remember { mutableStateListOf<VocabWord>().apply { addAll(store.load()) } }
    val customUnits = remember { mutableStateListOf<String>().apply { addAll(store.units()) } }
    var showUnits by remember { mutableStateOf(false) }
    var mode by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var deck by remember { mutableStateOf("") }
    var goal by remember { mutableIntStateOf(store.goal()) }
    var todayCount by remember { mutableIntStateOf(store.todayCount()) }
    var streak by remember { mutableIntStateOf(store.streak()) }
    var xp by remember { mutableIntStateOf(store.xp()) }
    var showAchievements by remember { mutableStateOf(false) }
    var showWordOfDay by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val now = System.currentTimeMillis()

    val tags = (customUnits + words.map { it.tag }.filter { it.isNotBlank() }).distinct()
    val filtered = when (deck) {
        "" -> words
        "__fav__" -> words.filter { it.flagged }
        "__wrong__" -> words.filter { it.lapses > 0 }
        else -> words.filter { it.tag == deck }
    }
    val due = filtered.filter { it.dueAt <= now }.sortedBy { it.dueAt }
    val mastered = words.count { it.intervalDays >= 21 }
    val week = remember(todayCount, words.size) { store.last7() }

    fun rate(word: VocabWord, quality: Int) {
        val updated = WordSrs.rate(word, quality)
        val index = words.indexOfFirst { it.id == word.id }
        if (index >= 0) words[index] = updated
        store.save(words)
        store.recordReview()
        todayCount = store.todayCount()
        streak = store.streak()
        xp = store.addXp(10)
        revealed = false
    }

    fun addWord(w: String, m: String, tag: String) {
        val id = (words.maxOfOrNull { it.id } ?: 0L) + 1L
        words.add(VocabWord(id = id, word = w, meaning = m, tag = tag))
        store.save(words)
    }

    fun addMany(list: List<Triple<String, String, String>>) {
        var nextId = (words.maxOfOrNull { it.id } ?: 0L) + 1L
        list.forEach { (w, m, tag) ->
            words.add(VocabWord(id = nextId, word = w, meaning = m, tag = tag))
            nextId += 1
        }
        store.save(words)
    }

    fun updateWord(updated: VocabWord) {
        val index = words.indexOfFirst { it.id == updated.id }
        if (index >= 0) words[index] = updated
        store.save(words)
    }

    fun deleteWord(id: Long) {
        words.removeAll { it.id == id }
        store.save(words)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text(tr(lang, "Words", "背单词"), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(2.dp))
        Text(
            tr(lang, "${words.size} words · ${due.size} due · $mastered mastered", "共 ${words.size} 词 · 待复习 ${due.size} · 已掌握 $mastered"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr(lang, "Today $todayCount/$goal · Streak ${streak}d · Lv.${1 + xp / 100}", "今日 $todayCount/$goal · 连续 ${streak} 天 · Lv.${1 + xp / 100}"),
                style = MaterialTheme.typography.labelMedium,
                color = cs.primary,
            )
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                val maxV = max(1, week.maxOrNull() ?: 1)
                week.forEach { v ->
                    Box(
                        Modifier
                            .width(6.dp)
                            .height((4 + (v.toFloat() / maxV) * 22).dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (v > 0) cs.primary else cs.surfaceVariant)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallChip(tr(lang, "All", "全部"), active = deck == "") { deck = "" }
            SmallChip("★", active = deck == "__fav__") { deck = "__fav__" }
            SmallChip(tr(lang, "Wrong", "错词"), active = deck == "__wrong__") { deck = "__wrong__" }
            tags.forEach { t ->
                SmallChip(t, active = deck == t) { deck = t }
            }
            SmallChip(tr(lang, "Units", "单元管理")) { showUnits = true }
            SmallChip(tr(lang, "Awards", "成就")) { showAchievements = true }
            SmallChip(tr(lang, "Word of day", "每日一词")) { showWordOfDay = true }
        }
        Spacer(Modifier.height(8.dp))
        SegmentedToggle(
            options = listOf(tr(lang, "Cards", "卡片"), tr(lang, "Quiz", "测验"), tr(lang, "List", "词库")),
            selected = mode,
            onSelect = { mode = it; revealed = false },
            modifier = Modifier.align(Alignment.Start),
            compact = true,
        )
        Spacer(Modifier.height(8.dp))
        when (mode) {
            0 -> CardsPane(lang, filtered, due, revealed, onReveal = { revealed = it }, onRate = { w, q -> rate(w, q) })
            1 -> QuizPane(lang, filtered, onResult = { qMode, correct ->
                store.recordQuiz(qMode, correct)
                if (correct) xp = store.addXp(5)
            })
            else -> ListPane(
                lang = lang,
                words = filtered,
                unitNames = tags,
                goal = goal,
                onGoalChange = { goal = it; store.setGoal(it) },
                onAdd = { w, m, tag -> addWord(w, m, tag) },
                onAddMany = { addMany(it) },
                onUpdate = { updateWord(it) },
                onDelete = { deleteWord(it) },
                onRestore = { restored ->
                    words.clear()
                    words.addAll(restored)
                    store.save(words)
                },
            )
        }
    }

    if (showUnits) {
        var unitInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showUnits = false },
            title = { Text(tr(lang, "Units", "单元管理")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unitInput,
                        onValueChange = { unitInput = it },
                        label = { Text(tr(lang, "New unit (e.g. Unit1)", "新单元（如 Unit1）")) },
                        singleLine = true,
                        shape = RoundedCornerShape(LocalStyleTokens.current.field),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            val name = unitInput.trim()
                            if (name.isNotEmpty() && name !in customUnits) {
                                customUnits.add(name)
                                store.saveUnits(customUnits)
                                unitInput = ""
                            }
                        }) { Text(tr(lang, "Add unit", "新建单元")) }
                    }
                    Text(
                        tr(lang, "Use the unit chips on the Words page to filter; edit a word to assign its unit.", "在单词页点单元可筛选；编辑单词可设置所属单元。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    tags.forEach { unit ->
                        val count = words.count { it.tag == unit }
                        Text("$unit · $count", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showUnits = false }) { Text(tr(lang, "Close", "关闭")) } },
        )
    }

    if (showAchievements) {
        val totalQuiz = store.totalQuiz()
        val awards = listOf(
            Triple(tr(lang, "First word", "收下第一个词"), words.isNotEmpty(), words.isNotEmpty().toString()),
            Triple(tr(lang, "First review", "第一次复习"), todayCount > 0, ""),
            Triple(tr(lang, "3-day streak", "连续 3 天"), streak >= 3, ""),
            Triple(tr(lang, "10 words", "词库满 10 个"), words.size >= 10, ""),
            Triple(tr(lang, "Mastered one", "掌握一个词"), words.any { it.intervalDays >= 21 }, ""),
            Triple(tr(lang, "100 XP", "100 经验"), xp >= 100, ""),
            Triple(tr(lang, "10 quiz correct", "测验答对 10 次"), totalQuiz.first >= 10, "${totalQuiz.first}/${totalQuiz.second}"),
        )
        AlertDialog(
            onDismissRequest = { showAchievements = false },
            title = { Text(tr(lang, "Awards", "成就")) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lv.${1 + xp / 100} · $xp XP", style = MaterialTheme.typography.titleMedium, color = cs.primary)
                    awards.forEach { (title, unlocked, extra) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (unlocked) "✓" else "○", style = MaterialTheme.typography.titleMedium, color = if (unlocked) cs.primary else cs.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text(title + if (extra.isNotEmpty()) "  ($extra)" else "", style = MaterialTheme.typography.bodyMedium, color = if (unlocked) cs.onSurface else cs.onSurfaceVariant)
                        }
                    }
                    Text(
                        tr(lang, "Quiz: choice ${store.quizStats(0).first}/${store.quizStats(0).second} · spell ${store.quizStats(1).first}/${store.quizStats(1).second} · listen ${store.quizStats(2).first}/${store.quizStats(2).second}", "测验：选择 ${store.quizStats(0).first}/${store.quizStats(0).second} · 拼写 ${store.quizStats(1).first}/${store.quizStats(1).second} · 听音 ${store.quizStats(2).first}/${store.quizStats(2).second}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAchievements = false }) { Text(tr(lang, "Close", "关闭")) } },
        )
    }

    if (showWordOfDay) {
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val w = if (words.isNotEmpty()) words[day % words.size] else null
        AlertDialog(
            onDismissRequest = { showWordOfDay = false },
            title = { Text(tr(lang, "Word of the day", "每日一词")) },
            text = {
                if (w == null) Text(tr(lang, "Add some words first.", "先添加一些单词。"))
                else Column {
                    Text(w.word, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(w.meaning, style = MaterialTheme.typography.bodyLarge, color = cs.primary)
                    if (w.example.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(w.example, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showWordOfDay = false }) { Text(tr(lang, "Close", "关闭")) } },
        )
    }
}

@Composable
private fun CardsPane(
    lang: Lang,
    words: List<VocabWord>,
    due: List<VocabWord>,
    revealed: Boolean,
    onReveal: (Boolean) -> Unit,
    onRate: (VocabWord, Int) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val tts = rememberTtsHolder()
    if (words.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr(lang, "No words yet", "还没有单词"), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                tr(lang, "Open List to add the words you want to learn.", "到「词库」里添加你想背的单词。"),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val current = due.firstOrNull()
    if (current == null) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr(lang, "All caught up", "今天复习完了"), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                tr(lang, "Come back later, or add more words in List.", "稍后再来，或去「词库」添加新词。"),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    var pronResult by remember { mutableStateOf<String?>(null) }
    var ttsHint by remember { mutableStateOf<String?>(null) }
    val ttsUnavailable = tr(lang, "Speech engine unavailable — install or update a TTS engine and English voice data", "语音引擎不可用，请安装或更新系统语音引擎与英语语音包")
    val pronUnavailable = tr(lang, "Speech recognition is unavailable on this device", "此设备没有可用的语音识别服务")
    val pronLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        val word = current.word
        pronResult = when {
            heard.isBlank() -> tr(lang, "Nothing heard", "没听清")
            heard.equals(word, true) || heard.contains(word, true) -> tr(lang, "Nice! \"$heard\"", "发音不错！")
            else -> tr(lang, "Heard: $heard", "听到：$heard")
        }
    }
    val hasCloze = current.word.contains("{{")
    val sayText = if (hasCloze) clozeBack(current.word) else current.word
    Column(Modifier.fillMaxSize().padding(bottom = LocalDockSpace.current)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr(lang, "${due.size} due", "待复习 ${due.size}"), style = MaterialTheme.typography.labelLarge, color = cs.primary)
            Text(
                if (current.reps == 0) tr(lang, "New word", "新词") else tr(lang, "Reviewed ${current.reps}×", "已复习 ${current.reps} 次"),
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        val cardShape = RoundedCornerShape(tokens.large)
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(cardShape)
                .background(cs.surfaceVariant.copy(alpha = 0.5f))
                .border(1.dp, cs.outlineVariant, cardShape)
                .clickable { onReveal(!revealed) },
            contentAlignment = Alignment.Center,
        ) {
            if (!revealed) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text(if (hasCloze) clozeFront(current.word) else current.word, style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            if (!tts.speak(sayText)) ttsHint = ttsUnavailable else ttsHint = null
                        }) { Text(tr(lang, "Speak", "发音")) }
                        TextButton(onClick = {
                            runCatching {
                                pronLauncher.launch(
                                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                                    }
                                )
                            }.onFailure {
                                pronResult = pronUnavailable
                            }
                        }) { Text(tr(lang, "Practice", "跟读")) }
                    }
                    if (pronResult != null) {
                        Text(pronResult!!, style = MaterialTheme.typography.bodySmall, color = cs.primary)
                    }
                    if (ttsHint != null) {
                        Text(ttsHint!!, style = MaterialTheme.typography.bodySmall, color = cs.error, textAlign = TextAlign.Center)
                    }
                    Text(tr(lang, "Tap card to reveal", "点卡片显示释义"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text(if (hasCloze) clozeBack(current.word) else current.word, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            if (!tts.speak(sayText)) ttsHint = ttsUnavailable else ttsHint = null
                        }) { Text(tr(lang, "Speak", "发音")) }
                        TextButton(onClick = {
                            runCatching {
                                pronLauncher.launch(
                                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                                    }
                                )
                            }.onFailure {
                                pronResult = pronUnavailable
                            }
                        }) { Text(tr(lang, "Practice", "跟读")) }
                    }
                    if (pronResult != null) {
                        Text(pronResult!!, style = MaterialTheme.typography.bodySmall, color = cs.primary)
                    }
                    if (ttsHint != null) {
                        Text(ttsHint!!, style = MaterialTheme.typography.bodySmall, color = cs.error, textAlign = TextAlign.Center)
                    }
                    if (current.pos.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(current.pos, style = MaterialTheme.typography.labelLarge, color = cs.secondary, textAlign = TextAlign.Center)
                    }
                    if (current.meaning.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(current.meaning, style = MaterialTheme.typography.titleLarge, color = cs.primary, textAlign = TextAlign.Center)
                    }
                    if (current.example.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(current.example, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(tr(lang, "Tap to hide", "点卡片背面收起"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (!revealed) {
            WordActionButton(tr(lang, "Show answer", "显示释义"), primary = true, modifier = Modifier.fillMaxWidth()) { onReveal(true) }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RateButton(tr(lang, "Again", "重来"), cs.errorContainer, cs.onErrorContainer, Modifier.weight(1f)) { onRate(current, 0) }
                RateButton(tr(lang, "Hard", "困难"), cs.secondaryContainer, cs.onSecondaryContainer, Modifier.weight(1f)) { onRate(current, 1) }
                RateButton(tr(lang, "Good", "认识"), cs.primaryContainer, cs.onPrimaryContainer, Modifier.weight(1f)) { onRate(current, 2) }
                RateButton(tr(lang, "Easy", "简单"), cs.primary, cs.onPrimary, Modifier.weight(1f)) { onRate(current, 3) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun QuizPane(lang: Lang, words: List<VocabWord>, onResult: (Int, Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val tts = rememberTtsHolder()
    var ttsHint by remember { mutableStateOf<String?>(null) }
    val ttsUnavailable = tr(lang, "Speech engine unavailable — install or update a TTS engine and English voice data", "语音引擎不可用，请安装或更新系统语音引擎与英语语音包")
    if (words.size < 2) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr(lang, "Add at least 2 words", "至少添加 2 个单词"), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                tr(lang, "The quiz needs a few words to build choices.", "测验需要几个单词来生成选项。"),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    var quizMode by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var spellInput by remember { mutableStateOf("") }
    var spellResult by remember { mutableStateOf<Boolean?>(null) }
    val quizWord = words[(round * 5 + 1) % words.size]
    val options = remember(round, words.size) {
        val others = words.map { it.meaning }.filter { it != quizWord.meaning }.distinct().shuffled().take(3)
        (listOf(quizWord.meaning) + others).shuffled()
    }

    fun next() {
        round += 1
        chosen = null
        spellInput = ""
        spellResult = null
    }

    Column(Modifier.fillMaxSize().padding(bottom = LocalDockSpace.current)) {
        SegmentedToggle(
            options = listOf(tr(lang, "Choice", "选择"), tr(lang, "Spell", "拼写"), tr(lang, "Listen", "听音")),
            selected = quizMode,
            onSelect = {
                quizMode = it
                chosen = null
                spellInput = ""
                spellResult = null
            },
            modifier = Modifier.align(Alignment.Start),
            compact = true,
        )
        Spacer(Modifier.height(10.dp))
        ttsHint?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = cs.error)
            Spacer(Modifier.height(6.dp))
        }
        when (quizMode) {
            1 -> {
                val cardShape = RoundedCornerShape(tokens.large)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(cs.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, cs.outlineVariant, cardShape)
                        .padding(22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(quizWord.meaning, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = spellInput,
                    onValueChange = { spellInput = it; spellResult = null },
                    label = { Text(tr(lang, "Type the English word", "输入英文单词")) },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                WordActionButton(tr(lang, "Check", "检查"), primary = true, modifier = Modifier.fillMaxWidth()) {
                    val ok = spellInput.trim().equals(quizWord.word.trim(), ignoreCase = true)
                    spellResult = ok
                    onResult(1, ok)
                }
                spellResult?.let { ok ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (ok) tr(lang, "Correct!", "答对了！") else tr(lang, "Answer: ${quizWord.word}", "正确答案：${quizWord.word}"),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (ok) cs.primary else cs.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    WordActionButton(tr(lang, "Next word", "下一个"), primary = false, modifier = Modifier.fillMaxWidth()) { next() }
                }
            }
            2 -> {
                val cardShape = RoundedCornerShape(tokens.large)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(cs.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, cs.outlineVariant, cardShape)
                        .padding(22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(tr(lang, "Listen and choose the meaning", "听发音，选择释义"), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        WordActionButton(tr(lang, "Play pronunciation", "播放发音"), primary = false) {
                            if (!tts.speak(quizWord.word)) ttsHint = ttsUnavailable else ttsHint = null
                        }
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = {
                            if (!tts.speak(quizWord.word)) ttsHint = ttsUnavailable else ttsHint = null
                        }) {
                            Text(tr(lang, "Replay", "再听一次"), color = cs.primary)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                QuizOptions(lang, options, quizWord.meaning, chosen, cs, tokens, onChosen = { chosen = it; onResult(quizMode, it == quizWord.meaning) })
                Spacer(Modifier.height(10.dp))
                if (chosen != null) {
                    val correct = chosen == quizWord.meaning
                    Text(
                        if (correct) tr(lang, "Correct", "答对了") else tr(lang, "Answer: ${quizWord.meaning}", "正确答案：${quizWord.meaning}"),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (correct) cs.primary else cs.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    WordActionButton(tr(lang, "Next word", "下一个"), primary = true, modifier = Modifier.fillMaxWidth()) { next() }
                }
            }
            else -> {
                val cardShape = RoundedCornerShape(tokens.large)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(cs.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, cs.outlineVariant, cardShape)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(quizWord.word, style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = {
                            if (!tts.speak(quizWord.word)) ttsHint = ttsUnavailable else ttsHint = null
                        }) { Text(tr(lang, "Speak", "发音")) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                QuizOptions(lang, options, quizWord.meaning, chosen, cs, tokens, onChosen = { chosen = it; onResult(quizMode, it == quizWord.meaning) })
                Spacer(Modifier.height(10.dp))
                if (chosen != null) {
                    val correct = chosen == quizWord.meaning
                    Text(
                        if (correct) tr(lang, "Correct", "答对了") else tr(lang, "Answer: ${quizWord.meaning}", "正确答案：${quizWord.meaning}"),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (correct) cs.primary else cs.error,
                    )
                    Spacer(Modifier.height(8.dp))
                    WordActionButton(tr(lang, "Next word", "下一个"), primary = true, modifier = Modifier.fillMaxWidth()) { next() }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun QuizOptions(
    lang: Lang,
    options: List<String>,
    correctMeaning: String,
    chosen: String?,
    cs: ColorScheme,
    tokens: StyleTokens,
    onChosen: (String) -> Unit,
) {
    val answered = chosen != null
    options.forEach { option ->
        val isCorrect = option == correctMeaning
        val isChosen = option == chosen
        val bg = when {
            !answered -> cs.surfaceVariant.copy(alpha = 0.55f)
            isCorrect -> cs.primaryContainer
            isChosen -> cs.errorContainer
            else -> cs.surfaceVariant.copy(alpha = 0.35f)
        }
        val fg = when {
            !answered -> cs.onSurface
            isCorrect -> cs.onPrimaryContainer
            isChosen -> cs.onErrorContainer
            else -> cs.onSurfaceVariant
        }
        val optShape = RoundedCornerShape(tokens.button)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(optShape)
                .background(bg)
                .border(1.dp, cs.outlineVariant, optShape)
                .clickable(enabled = !answered) { onChosen(option) }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(option, style = MaterialTheme.typography.bodyLarge, color = fg)
        }
    }
}

@Composable
private fun ListPane(
    lang: Lang,
    words: List<VocabWord>,
    unitNames: List<String> = emptyList(),
    goal: Int,
    onGoalChange: (Int) -> Unit,
    onAdd: (String, String, String) -> Unit,
    onAddMany: (List<Triple<String, String, String>>) -> Unit,
    onUpdate: (VocabWord) -> Unit,
    onDelete: (Long) -> Unit,
    onRestore: (List<VocabWord>) -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var newWord by remember { mutableStateOf("") }
    var newMeaning by remember { mutableStateOf("") }
    var newTag by remember { mutableStateOf("") }
    var batchOpen by remember { mutableStateOf(false) }
    var batchText by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<VocabWord?>(null) }
    var pendingDelete by remember { mutableStateOf<VocabWord?>(null) }
    var undoWords by remember { mutableStateOf<List<VocabWord>?>(null) }
    var undoMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(undoMsg) {
        if (undoMsg != null) {
            delay(10_000)
            undoMsg = null
            undoWords = null
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                val sb = StringBuilder()
                words.forEach { w ->
                    sb.append(csvEscape(w.word)).append(',')
                        .append(csvEscape(w.meaning)).append(',')
                        .append(csvEscape(w.tag)).append('\n')
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray()) }
            }
        }
    }
    val dictationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                val sb = StringBuilder()
                sb.append("Word,Meaning,POS,Deck\n")
                VocabStore(context).load().forEach { w ->
                    sb.append(csvEscape(w.word)).append(',')
                        .append(csvEscape(w.meaning)).append(',')
                        .append(csvEscape(w.pos)).append(',')
                        .append(csvEscape(w.tag)).append('\n')
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray()) }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val parsed = parseCsv(text)
                if (parsed.isNotEmpty()) onAddMany(parsed)
            }
        }
    }
    val apkgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val parsed = importApkg(context, uri)
                if (parsed.isNotEmpty()) onAddMany(parsed)
            }
        }
    }

    val shown = if (search.isBlank()) words else words.filter {
        it.word.contains(search, ignoreCase = true) || it.meaning.contains(search, ignoreCase = true) || it.tag.contains(search, ignoreCase = true)
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = LocalDockSpace.current + 16.dp),
    ) {
        item(key = "goal") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr(lang, "Goal", "每日目标"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                listOf(5, 10, 20, 30).forEach { g ->
                    SmallChip("$g", active = goal == g) { onGoalChange(g) }
                }
            }
        }
        item(key = "tools") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { batchOpen = !batchOpen }) { Text(tr(lang, "Batch add", "批量添加")) }
                TextButton(onClick = { runCatching { importLauncher.launch(arrayOf("text/csv", "text/*", "*/*")) } }) {
                    Text(tr(lang, "Import CSV", "导入 CSV"))
                }
                TextButton(onClick = { runCatching { exportLauncher.launch("lumen-words.csv") } }) {
                    Text(tr(lang, "Export CSV", "导出 CSV"))
                }
                TextButton(onClick = { runCatching { dictationLauncher.launch("lumen-words-dictation.csv") } }) {
                    Text(tr(lang, "Dictation", "听写导出"))
                }
                TextButton(onClick = { runCatching { apkgLauncher.launch(arrayOf("*/*")) } }) {
                    Text(tr(lang, "Anki .apkg", "Anki .apkg"))
                }
            }
        }
        item(key = "form") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallChip(tr(lang, "Paste", "粘贴")) {
                        val t = clipboard.getText()?.text?.trim().orEmpty()
                        if (t.isNotBlank()) newWord = t.lineSequence().first().take(60)
                    }
                    Text(tr(lang, "Paste an English word from the clipboard", "从剪贴板粘贴英文单词"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = newWord,
                    onValueChange = { newWord = it },
                    label = { Text(tr(lang, "Word", "单词")) },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newMeaning,
                        onValueChange = { newMeaning = it },
                        label = { Text(tr(lang, "Meaning", "释义")) },
                        singleLine = true,
                        shape = RoundedCornerShape(tokens.field),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = newTag,
                        onValueChange = { newTag = it },
                        label = { Text(tr(lang, "Unit", "单元")) },
                        singleLine = true,
                        shape = RoundedCornerShape(tokens.field),
                        modifier = Modifier.width(104.dp),
                    )
                }
                if (unitNames.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr(lang, "Unit", "单元"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        unitNames.forEach { unit ->
                            SmallChip(unit, active = newTag == unit) { newTag = unit }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    WordActionButton(tr(lang, "Add", "添加"), primary = true) {
                        val w = newWord.trim()
                        val m = newMeaning.trim()
                        if (w.isNotEmpty() && m.isNotEmpty()) {
                            onAdd(w, m, newTag.trim())
                            newWord = ""
                            newMeaning = ""
                        }
                    }
                }
                if (batchOpen) {
                    OutlinedTextField(
                        value = batchText,
                        onValueChange = { batchText = it },
                        label = { Text(tr(lang, "One per line: apple 苹果 [unit]", "每行一条：apple 苹果 [单元]")) },
                        minLines = 3,
                        shape = RoundedCornerShape(tokens.field),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    WordActionButton(tr(lang, "Import", "导入"), primary = false, modifier = Modifier.fillMaxWidth()) {
                        val parsed = parseWordLines(batchText)
                        if (parsed.isNotEmpty()) {
                            onAddMany(parsed)
                            batchText = ""
                            batchOpen = false
                        }
                    }
                }
            }
        }
        item(key = "search") {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text(tr(lang, "Search words", "搜索单词")) },
                singleLine = true,
                shape = RoundedCornerShape(tokens.field),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (shown.isEmpty()) {
            item(key = "empty") {
                Text(
                    tr(lang, "No words here. Add a few above, or paste a batch.", "这里还没有单词，在上方添加或批量导入。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
        items(shown, key = { it.id }) { w ->
            val nowMs = System.currentTimeMillis()
            val status = when {
                w.intervalDays >= 21 -> tr(lang, "Mastered", "已掌握")
                w.reps == 0 -> tr(lang, "New", "新词")
                w.dueAt <= nowMs -> tr(lang, "Due", "待复习")
                else -> {
                    val days = max(1L, (w.dueAt - nowMs + 86_399_999L) / DAY_MS)
                    tr(lang, "in ${days}d", "${days} 天后")
                }
            }
            val rowShape = RoundedCornerShape(tokens.card)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(rowShape)
                    .background(cs.surfaceVariant.copy(alpha = 0.5f))
                    .border(1.dp, cs.outlineVariant, rowShape)
                    .clickable { editing = w }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onUpdate(w.copy(flagged = !w.flagged)) }) {
                    Text(if (w.flagged) "★" else "☆", style = MaterialTheme.typography.titleMedium, color = cs.secondary)
                }
                Column(Modifier.weight(1f)) {
                    Text(w.word, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (w.pos.isNotBlank()) "${w.pos}  ${w.meaning}" else w.meaning,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (w.tag.isBlank()) status else "${w.tag} · $status",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                    )
                }
                TextButton(onClick = { pendingDelete = w }) {
                    Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
                }
            }
        }
    }
        if (undoWords != null && undoMsg != null) {
            UndoToast(
                message = undoMsg!!,
                lang = lang,
                onUndo = {
                    undoWords?.let { onRestore(it) }
                    undoMsg = null
                    undoWords = null
                },
                onDismiss = { undoMsg = null; undoWords = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            )
        }
    }

    pendingDelete?.let { w ->
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Delete this word?", "删除这个单词？"),
            message = tr(lang, "“${w.word}” will be removed from your vocabulary. You can undo within 10 seconds.", "“${w.word}” 将从单词本中删除，10 秒内可撤回。"),
            onConfirm = {
                undoWords = VocabStore(context).load()
                onDelete(w.id)
                undoMsg = tr(lang, "Word deleted", "已删除单词")
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    editing?.let { e ->
        var ew by remember(e.id) { mutableStateOf(e.word) }
        var em by remember(e.id) { mutableStateOf(e.meaning) }
        var ep by remember(e.id) { mutableStateOf(e.pos) }
        var et by remember(e.id) { mutableStateOf(e.tag) }
        var ee by remember(e.id) { mutableStateOf(e.example) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(tr(lang, "Edit word", "编辑单词")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(ew, { ew = it }, label = { Text(tr(lang, "Word", "单词")) }, singleLine = true)
                    OutlinedTextField(em, { em = it }, label = { Text(tr(lang, "Meaning", "释义")) }, singleLine = true)
                    OutlinedTextField(ep, { ep = it }, label = { Text(tr(lang, "Part of speech", "词性")) }, singleLine = true)
                    OutlinedTextField(et, { et = it }, label = { Text(tr(lang, "Unit", "单元")) }, singleLine = true)
                    if (unitNames.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            unitNames.forEach { unit ->
                                SmallChip(unit, active = et == unit) { et = unit }
                            }
                        }
                    }
                    OutlinedTextField(ee, { ee = it }, label = { Text(tr(lang, "Example (optional)", "例句（可选）")) })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (ew.isNotBlank() && em.isNotBlank()) {
                        onUpdate(e.copy(word = ew.trim(), meaning = em.trim(), pos = ep.trim(), tag = et.trim(), example = ee.trim()))
                    }
                    editing = null
                }) { Text(tr(lang, "Save", "保存")) }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text(tr(lang, "Cancel", "取消")) }
            },
        )
    }
}

@Composable
private fun RateButton(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.button)
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

@Composable
private fun WordActionButton(label: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.button)
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(if (primary) cs.primary else cs.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (primary) cs.onPrimary else cs.onSecondaryContainer,
            maxLines = 1,
        )
    }
}
