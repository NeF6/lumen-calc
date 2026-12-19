package com.lumen.calc

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* ------------------------------------------------------------------ */
/*  Focus timer (Pomodoro)                                             */
/* ------------------------------------------------------------------ */

private class FocusStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_focus", Context.MODE_PRIVATE)
    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    var focusMinutes: Int
        get() = sp.getInt("focusMinutes", 25).coerceIn(5, 90)
        set(v) = sp.edit().putInt("focusMinutes", v.coerceIn(5, 90)).apply()

    var shortMinutes: Int
        get() = sp.getInt("shortMinutes", 5).coerceIn(1, 30)
        set(v) = sp.edit().putInt("shortMinutes", v.coerceIn(1, 30)).apply()

    var longMinutes: Int
        get() = sp.getInt("longMinutes", 15).coerceIn(1, 60)
        set(v) = sp.edit().putInt("longMinutes", v.coerceIn(1, 60)).apply()

    var countdownSeconds: Int
        get() = sp.getInt("countdownSeconds", 300).coerceIn(10, 7200)
        set(v) = sp.edit().putInt("countdownSeconds", v.coerceIn(10, 7200)).apply()

    fun todayCount(): Int {
        val today = dayFmt.format(Date())
        return if (sp.getString("todayDate", "") == today) sp.getInt("todayCount", 0) else 0
    }

    fun incrementToday(): Int {
        val n = todayCount() + 1
        sp.edit().putString("todayDate", dayFmt.format(Date())).putInt("todayCount", n).apply()
        return n
    }
}

/** Hoisted state for the Clock tab: it keeps running while you visit other tabs. */
internal class TimeHubState(context: Context) {
    private val store = FocusStore(context.applicationContext)

    // ---- Pomodoro ----
    var focusMinutes by mutableIntStateOf(store.focusMinutes); private set
    var shortMinutes by mutableIntStateOf(store.shortMinutes); private set
    var longMinutes by mutableIntStateOf(store.longMinutes); private set
    var pomoMode by mutableIntStateOf(0); private set
    var pomoRemainingSec by mutableIntStateOf(store.focusMinutes * 60); private set
    var pomoRunning by mutableStateOf(false); private set
    private var pomoEndAt = 0L
    var pomoMessage by mutableStateOf<String?>(null); private set
    var todayCount by mutableIntStateOf(store.todayCount()); private set

    // ---- Stopwatch ----
    var swRunning by mutableStateOf(false); private set
    var swElapsedMs by mutableLongStateOf(0L); private set
    private var swBaseMs = 0L
    private var swStartAt = 0L
    val swLaps = mutableStateListOf<Long>()

    // ---- Countdown ----
    var cdDurationSec by mutableIntStateOf(store.countdownSeconds); private set
    var cdRemainingMs by mutableLongStateOf(store.countdownSeconds * 1000L); private set
    var cdRunning by mutableStateOf(false); private set
    private var cdEndAt = 0L
    var cdMessage by mutableStateOf<String?>(null); private set

    var beepTick by mutableIntStateOf(0); private set

    fun pomoSeconds(m: Int): Int = when (m) {
        0 -> focusMinutes * 60
        1 -> shortMinutes * 60
        else -> longMinutes * 60
    }

    fun selectPomoMode(m: Int) {
        if (pomoRunning) return
        pomoMode = m
        pomoRemainingSec = pomoSeconds(m)
        pomoMessage = null
    }

    fun setPomoDuration(kind: Int, minutes: Int) {
        when (kind) {
            0 -> { focusMinutes = minutes; store.focusMinutes = minutes }
            1 -> { shortMinutes = minutes; store.shortMinutes = minutes }
            else -> { longMinutes = minutes; store.longMinutes = minutes }
        }
        if (!pomoRunning && pomoMode == kind) pomoRemainingSec = minutes * 60
    }

    fun togglePomodoro() {
        if (pomoRunning) {
            pomoRunning = false
            pomoEndAt = 0L
        } else {
            if (pomoRemainingSec <= 0) pomoRemainingSec = pomoSeconds(pomoMode)
            pomoEndAt = System.currentTimeMillis() + pomoRemainingSec * 1000L
            pomoRunning = true
            pomoMessage = null
        }
    }

    fun resetPomodoro() {
        pomoRunning = false
        pomoEndAt = 0L
        pomoRemainingSec = pomoSeconds(pomoMode)
        pomoMessage = null
    }

    fun toggleStopwatch() {
        if (swRunning) {
            swBaseMs = swElapsedMs
            swRunning = false
            swStartAt = 0L
        } else {
            swStartAt = System.currentTimeMillis()
            swRunning = true
        }
    }

    fun resetStopwatch() {
        swRunning = false
        swBaseMs = 0L
        swStartAt = 0L
        swElapsedMs = 0L
        swLaps.clear()
    }

    fun addLap() {
        if (swRunning && swElapsedMs > 0L) swLaps.add(0, swElapsedMs)
    }

    fun selectCountdown(sec: Int) {
        if (cdRunning) return
        cdDurationSec = sec
        store.countdownSeconds = sec
        cdRemainingMs = sec * 1000L
        cdMessage = null
    }

    fun toggleCountdown() {
        if (cdRunning) {
            cdRunning = false
            cdEndAt = 0L
        } else {
            if (cdRemainingMs <= 0L) cdRemainingMs = cdDurationSec * 1000L
            cdEndAt = System.currentTimeMillis() + cdRemainingMs
            cdRunning = true
            cdMessage = null
        }
    }

    fun resetCountdown() {
        cdRunning = false
        cdEndAt = 0L
        cdRemainingMs = cdDurationSec * 1000L
        cdMessage = null
    }

    /** Advance wall-clock based timers. Called from a long-lived effect in MainScreen. */
    fun tick(lang: Lang) {
        val now = System.currentTimeMillis()
        if (pomoRunning) {
            val left = pomoEndAt - now
            if (left <= 0) {
                pomoRunning = false
                pomoEndAt = 0L
                pomoRemainingSec = 0
                beepTick++
                if (pomoMode == 0) {
                    todayCount = store.incrementToday()
                    pomoMessage = tr(lang, "Focus done — take a short break.", "专注完成，休息一下吧。")
                    pomoMode = 1
                    pomoRemainingSec = pomoSeconds(1)
                } else {
                    pomoMessage = tr(lang, "Break over — ready for the next focus?", "休息结束，开始下一轮专注？")
                    pomoMode = 0
                    pomoRemainingSec = pomoSeconds(0)
                }
            } else {
                val secs = ((left + 999) / 1000).toInt()
                if (secs != pomoRemainingSec) pomoRemainingSec = secs
            }
        }
        if (swRunning) {
            swElapsedMs = swBaseMs + (now - swStartAt)
        }
        if (cdRunning) {
            val left = cdEndAt - now
            if (left <= 0) {
                cdRunning = false
                cdEndAt = 0L
                cdRemainingMs = 0L
                beepTick++
                cdMessage = tr(lang, "Time's up!", "时间到！")
            } else if (left != cdRemainingMs) {
                cdRemainingMs = left
            }
        }
    }
}

internal fun playBeep() {
    runCatching {
        val gen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
        gen.startTone(ToneGenerator.TONE_PROP_BEEP2, 450)
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { gen.release() } }, 700)
    }
}

private fun formatClockSecs(total: Int): String = "%02d:%02d".format(total / 60, total % 60)

private fun formatCountdown(ms: Long): String {
    val totalSec = ((ms + 999) / 1000).toInt()
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val sec = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

private fun formatStopwatch(ms: Long): String {
    val totalCs = ms / 10
    val cs = totalCs % 100
    val totalSec = totalCs / 100
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val sec = totalSec % 60
    return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, sec, cs)
    else "%02d:%02d.%02d".format(m, sec, cs)
}

private fun durationLabel(sec: Int, lang: Lang): String =
    if (sec < 60) "$sec ${tr(lang, "sec", "秒")}" else "${sec / 60} ${tr(lang, "min", "分")}"

@Composable
private fun TimeRing(fraction: Float, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 18.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = cs.surfaceVariant,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val f = fraction.coerceIn(0f, 1f)
            if (f > 0.001f) {
                drawArc(
                    color = cs.primary,
                    startAngle = -90f,
                    sweepAngle = 360f * f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

@Composable
private fun FocusButton(label: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.button)
    Box(
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .background(if (primary) cs.primary else cs.secondaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = if (primary) cs.onPrimary else cs.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

@Composable
internal fun TimeScreen(lang: Lang, state: TimeHubState) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var tool by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val dateFmt = remember(lang) {
        SimpleDateFormat(
            if (lang == Lang.ZH) "M月d日 EEEE" else "EEE, MMM d",
            if (lang == Lang.ZH) Locale.CHINA else Locale.US,
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr(lang, "Clock", "时钟"), style = MaterialTheme.typography.headlineLarge)
                Text(
                    tr(lang, "Pomodoro · Stopwatch · Countdown", "番茄钟 · 计时器 · 倒计时"),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(timeFmt.format(Date(now)), style = MaterialTheme.typography.titleLarge, color = cs.primary)
                Text(dateFmt.format(Date(now)), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(14.dp))
        SegmentedToggle(
            options = listOf(tr(lang, "Pomodoro", "番茄钟"), tr(lang, "Stopwatch", "计时器"), tr(lang, "Countdown", "倒计时")),
            selected = tool,
            onSelect = { tool = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        when (tool) {
            1 -> {
                val totalMinuteMs = 60000f
                val frac = (state.swElapsedMs % 60000L) / totalMinuteMs
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimeRing(frac) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                formatStopwatch(state.swElapsedMs),
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 56.sp, lineHeight = 62.sp, letterSpacing = (-1).sp),
                                color = cs.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (state.swRunning) tr(lang, "running…", "计时中…")
                                else if (state.swElapsedMs > 0L) tr(lang, "paused", "已暂停") else tr(lang, "ready", "准备就绪"),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (state.swRunning) cs.primary else cs.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FocusButton(tr(lang, "Reset", "重置"), primary = false, modifier = Modifier.weight(1f)) { state.resetStopwatch() }
                    FocusButton(tr(lang, "Lap", "计次"), primary = false, modifier = Modifier.weight(1f)) { state.addLap() }
                    FocusButton(
                        if (state.swRunning) tr(lang, "Pause", "暂停") else tr(lang, "Start", "开始"),
                        primary = true,
                        modifier = Modifier.weight(1f),
                    ) { state.toggleStopwatch() }
                }
                Spacer(Modifier.height(12.dp))
                if (state.swLaps.isEmpty()) {
                    Text(
                        tr(lang, "Laps will appear here — tap Lap while running.", "计次会显示在这里；运行中点「计次」。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                } else {
                    state.swLaps.forEachIndexed { i, total ->
                        val prev = state.swLaps.getOrNull(i + 1) ?: 0L
                        val diff = total - prev
                        val lapNo = state.swLaps.size - i
                        val rowShape = RoundedCornerShape(tokens.small)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(rowShape)
                                .background(cs.surfaceVariant.copy(alpha = 0.5f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tr(lang, "Lap $lapNo", "第 $lapNo 次"),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.width(72.dp),
                            )
                            Text(formatStopwatch(diff), style = MaterialTheme.typography.titleMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
                            Text(formatStopwatch(total), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            2 -> {
                val totalMs = state.cdDurationSec * 1000f
                val frac = if (totalMs > 0f) state.cdRemainingMs / totalMs else 0f
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimeRing(frac) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                formatCountdown(state.cdRemainingMs),
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 62.sp, lineHeight = 68.sp, letterSpacing = (-1).sp),
                                color = cs.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (state.cdRunning) tr(lang, "counting down…", "倒计时中…")
                                else if (state.cdRemainingMs <= 0L) tr(lang, "done", "时间到")
                                else tr(lang, "ready", "准备就绪"),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (state.cdRunning) cs.primary else cs.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val presets = listOf(30, 60, 180, 300, 600, 900, 1800)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(lang, "Length", "时长"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    presets.forEach { sec ->
                        SmallChip(durationLabel(sec, lang), active = state.cdDurationSec == sec) {
                            if (!state.cdRunning) state.selectCountdown(sec)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FocusButton(tr(lang, "Reset", "重置"), primary = false, modifier = Modifier.weight(1f)) { state.resetCountdown() }
                    FocusButton(
                        if (state.cdRunning) tr(lang, "Pause", "暂停") else tr(lang, "Start", "开始"),
                        primary = true,
                        modifier = Modifier.weight(1f),
                    ) { state.toggleCountdown() }
                }
                state.cdMessage?.let { msg ->
                    Spacer(Modifier.height(10.dp))
                    Text(msg, style = MaterialTheme.typography.bodyMedium, color = cs.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(10.dp))
            }
            else -> {
                val total = state.pomoSeconds(state.pomoMode).coerceAtLeast(1)
                val frac = state.pomoRemainingSec.toFloat() / total
                val modeLabel = when (state.pomoMode) {
                    0 -> tr(lang, "Focus", "专注")
                    1 -> tr(lang, "Short break", "短休")
                    else -> tr(lang, "Long break", "长休")
                }
                SegmentedToggle(
                    options = listOf(tr(lang, "Focus", "专注"), tr(lang, "Short", "短休"), tr(lang, "Long", "长休")),
                    selected = state.pomoMode,
                    onSelect = { state.selectPomoMode(it) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimeRing(frac) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                formatClockSecs(state.pomoRemainingSec),
                                style = MaterialTheme.typography.displayLarge.copy(fontSize = 62.sp, lineHeight = 68.sp, letterSpacing = (-1).sp),
                                color = cs.onSurface,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (state.pomoRunning) tr(lang, "focusing…", "进行中…") else modeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (state.pomoRunning) cs.primary else cs.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val durationOptions = when (state.pomoMode) {
                    0 -> listOf(15, 25, 45, 60)
                    1 -> listOf(5, 10)
                    else -> listOf(15, 20)
                }
                val currentMinutes = when (state.pomoMode) {
                    0 -> state.focusMinutes
                    1 -> state.shortMinutes
                    else -> state.longMinutes
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(lang, "Length", "时长"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                    durationOptions.forEach { m ->
                        SmallChip("$m ${tr(lang, "min", "分")}", active = currentMinutes == m) {
                            if (!state.pomoRunning) state.setPomoDuration(state.pomoMode, m)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FocusButton(tr(lang, "Reset", "重置"), primary = false, modifier = Modifier.weight(1f)) { state.resetPomodoro() }
                    FocusButton(
                        if (state.pomoRunning) tr(lang, "Pause", "暂停") else tr(lang, "Start", "开始"),
                        primary = true,
                        modifier = Modifier.weight(1f),
                    ) { state.togglePomodoro() }
                }
                state.pomoMessage?.let { msg ->
                    Spacer(Modifier.height(10.dp))
                    Text(msg, style = MaterialTheme.typography.bodyMedium, color = cs.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(tokens.card))
                        .background(cs.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(lang, "Completed today", "今日完成"), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(tr(lang, "${state.todayCount} pomodoros", "${state.todayCount} 个番茄"), style = MaterialTheme.typography.titleMedium, color = cs.primary)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/* ------------------------------------------------------------------ */
/*  Todo list                                                          */
/* ------------------------------------------------------------------ */

private data class TodoItem(
    val id: Long,
    val text: String,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

private class TodoStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_todos", Context.MODE_PRIVATE)

    fun load(): List<TodoItem> = runCatching {
        val arr = JSONArray(sp.getString("items", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val text = o.optString("text")
            if (text.isBlank()) null
            else TodoItem(
                id = o.optLong("id", i + 1L),
                text = text,
                done = o.optBoolean("done", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
    }.getOrDefault(emptyList())

    fun save(items: List<TodoItem>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("text", item.text)
                        .put("done", item.done)
                        .put("createdAt", item.createdAt)
                )
            }
            sp.edit().putString("items", arr.toString()).apply()
        }
    }
}

@Composable
internal fun TodosScreen(lang: Lang) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val style = LocalUiStyle.current
    val context = LocalContext.current
    val store = remember { TodoStore(context) }
    val items = remember { mutableStateListOf<TodoItem>().apply { addAll(store.load()) } }
    var newText by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<TodoItem?>(null) }

    val activeCount = items.count { !it.done }
    val doneCount = items.size - activeCount
    val shown = when (filter) {
        1 -> items.filter { !it.done }
        2 -> items.filter { it.done }
        else -> items
    }
    val frac = if (items.isEmpty()) 0f else doneCount.toFloat() / items.size

    fun save() = store.save(items)

    fun addTask() {
        val text = newText.trim()
        if (text.isEmpty()) return
        val id = (items.maxOfOrNull { it.id } ?: 0L) + 1L
        items.add(0, TodoItem(id = id, text = text))
        newText = ""
        save()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(tr(lang, "To-do", "待办"), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(2.dp))
        Text(
            if (items.isEmpty()) tr(lang, "Nothing planned yet.", "还没有待办。")
            else tr(lang, "$activeCount to do · $doneCount done", "$activeCount 项未完成 · $doneCount 项已完成"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(tokens.small))
                .background(cs.surfaceVariant)
        ) {
            if (frac > 0.001f) {
                Box(
                    Modifier
                        .fillMaxWidth(frac)
                        .height(8.dp)
                        .clip(RoundedCornerShape(tokens.small))
                        .background(cs.primary)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                placeholder = { Text(tr(lang, "Add a task…", "添加一项待办…")) },
                singleLine = true,
                shape = RoundedCornerShape(tokens.field),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { addTask() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { addTask() },
                shape = RoundedCornerShape(tokens.button),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Text(tr(lang, "Add", "添加"))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallChip(tr(lang, "All ${items.size}", "全部 ${items.size}"), active = filter == 0) { filter = 0 }
            SmallChip(tr(lang, "To do $activeCount", "未完成 $activeCount"), active = filter == 1) { filter = 1 }
            SmallChip(tr(lang, "Done $doneCount", "已完成 $doneCount"), active = filter == 2) { filter = 2 }
            if (doneCount > 0) {
                SmallChip(tr(lang, "Clear done", "清除已完成")) {
                    items.removeAll { it.done }
                    save()
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (shown.isEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 26.dp)
                    .clip(RoundedCornerShape(tokens.card))
                    .background(cs.surfaceVariant.copy(alpha = 0.4f))
                    .padding(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (filter) {
                        1 -> tr(lang, "All clear — nothing left to do.", "全部完成，没有待办了。")
                        2 -> tr(lang, "No finished tasks yet.", "还没有已完成的待办。")
                        else -> tr(lang, "Add your first task above.", "在上方添加第一项待办。")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            shown.forEach { item ->
                key(item.id) {
                    val shape = RoundedCornerShape(tokens.card)
                    val checkShape = if (style == UiStyle.ROUNDED) CircleShape else RoundedCornerShape(tokens.small)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(shape)
                            .background(if (item.done) cs.surfaceVariant.copy(alpha = 0.35f) else cs.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(checkShape)
                                .background(if (item.done) cs.primary else Color.Transparent)
                                .border(1.6.dp, if (item.done) cs.primary else cs.outline, checkShape)
                                .clickable {
                                    val idx = items.indexOfFirst { it.id == item.id }
                                    if (idx >= 0) {
                                        items[idx] = item.copy(done = !item.done)
                                        save()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.done) Text("✓", style = MaterialTheme.typography.bodySmall, color = cs.onPrimary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            item.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (item.done) cs.onSurfaceVariant else cs.onSurface,
                            textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).clickable { editing = item }.padding(vertical = 4.dp),
                        )
                        TextButton(onClick = {
                            items.removeAll { it.id == item.id }
                            save()
                        }) {
                            Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    editing?.let { item ->
        var editText by remember(item.id) { mutableStateOf(item.text) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(tr(lang, "Edit task", "编辑待办")) },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    label = { Text(tr(lang, "Task", "内容")) },
                    shape = RoundedCornerShape(LocalStyleTokens.current.field),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = editText.trim()
                    if (t.isNotEmpty()) {
                        val idx = items.indexOfFirst { it.id == item.id }
                        if (idx >= 0) {
                            items[idx] = item.copy(text = t)
                            save()
                        }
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
