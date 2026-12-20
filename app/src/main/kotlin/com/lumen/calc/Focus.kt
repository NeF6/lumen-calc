package com.lumen.calc

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.max
import kotlin.random.Random

const val TIMER_CHANNEL = "lumen_timer"

/* ------------------------------------------------------------------ */
/*  Storage                                                            */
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

    private fun today(): String = dayFmt.format(Date())

    fun todayCount(): Int = if (sp.getString("todayDate", "") == today()) sp.getInt("todayCount", 0) else 0

    private fun dayKey(offset: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, offset)
        return dayFmt.format(c.time)
    }

    private fun logMap(key: String): MutableMap<String, Int> = runCatching {
        val obj = JSONObject(sp.getString(key, "{}") ?: "{}")
        val m = mutableMapOf<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) { val k = keys.next(); m[k] = obj.optInt(k, 0) }
        m
    }.getOrDefault(mutableMapOf())

    private fun saveLogMap(key: String, map: Map<String, Int>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        sp.edit().putString(key, obj.toString()).apply()
    }

    fun incrementToday(): Int {
        val n = todayCount() + 1
        sp.edit().putString("todayDate", today()).putInt("todayCount", n).apply()
        val log = logMap("pomoLog")
        log[today()] = n
        saveLogMap("pomoLog", log)
        return n
    }

    fun todayFocusMinutes(): Int =
        if (sp.getString("focusDate", "") == today()) sp.getInt("todayFocusMinutes", 0) else 0

    fun addFocusMinutes(minutes: Int): Int {
        val n = todayFocusMinutes() + minutes
        sp.edit().putString("focusDate", today()).putInt("todayFocusMinutes", n).apply()
        val log = logMap("focusLog")
        log[today()] = n
        saveLogMap("focusLog", log)
        return n
    }

    fun last7Pomos(): List<Int> {
        val log = logMap("pomoLog")
        return (-6..0).map { log[dayKey(it)] ?: 0 }
    }

    fun last7Focus(): List<Int> {
        val log = logMap("focusLog")
        return (-6..0).map { log[dayKey(it)] ?: 0 }
    }
}

internal data class TodoItem(
    val id: Long,
    val text: String,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L,
    val focusMinutes: Int = 0,
    val dueAt: Long = 0L,
)

internal class TodoStore(context: Context) {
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
                completedAt = o.optLong("completedAt", 0L),
                focusMinutes = o.optInt("focusMinutes", 0),
                dueAt = o.optLong("dueAt", 0L),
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
                        .put("completedAt", item.completedAt)
                        .put("focusMinutes", item.focusMinutes)
                        .put("dueAt", item.dueAt)
                )
            }
            sp.edit().putString("items", arr.toString()).apply()
        }
    }
}

internal data class CountdownEvent(val id: Long, val title: String, val date: String)

internal class EventStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_events", Context.MODE_PRIVATE)

    fun load(): List<CountdownEvent> = runCatching {
        val arr = JSONArray(sp.getString("events", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title")
            val date = o.optString("date")
            if (title.isBlank() || date.isBlank()) null else CountdownEvent(o.optLong("id", i + 1L), title, date)
        }
    }.getOrDefault(emptyList())

    fun save(events: List<CountdownEvent>) {
        runCatching {
            val arr = JSONArray()
            events.forEach { e ->
                arr.put(JSONObject().put("id", e.id).put("title", e.title).put("date", e.date))
            }
            sp.edit().putString("events", arr.toString()).apply()
        }
    }
}

private fun isToday(millis: Long): Boolean = sameDay(millis, System.currentTimeMillis())

internal fun sameDay(a: Long, b: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = a }
    val cb = Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

internal fun parseEventDate(text: String): Calendar? = runCatching {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val d = fmt.parse(text.trim()) ?: return null
    Calendar.getInstance().apply {
        time = d
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
}.getOrNull()

internal fun daysUntil(target: Calendar): Long {
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return ((target.timeInMillis - today.timeInMillis) / 86_400_000.0).roundToLong()
}

/* ------------------------------------------------------------------ */
/*  Ambient sound while focusing (offline generated loop)              */
/* ------------------------------------------------------------------ */

internal data class AmbienceSound(val name: String, val res: Int, val volume: Float)

/** The three user-supplied white-noise tracks; labels are their file names. */
internal val AMBIENCE_SOUNDS = listOf(
    AmbienceSound("海浪", R.raw.hailang, 0.50f),
    AmbienceSound("篝火", R.raw.gouhuo, 0.95f),
    AmbienceSound("雷雨", R.raw.leiyu, 0.52f),
)

internal object FocusSounds {
    private var player: MediaPlayer? = null
    private var mode = 0

    fun set(context: Context, newMode: Int) {
        if (newMode == mode) return
        stop()
        mode = newMode
        val sound = AMBIENCE_SOUNDS.getOrNull(newMode - 1) ?: return
        runCatching {
            val mp = MediaPlayer.create(context.applicationContext, sound.res) ?: return
            mp.isLooping = true
            // The raw tracks have different loudness (-28 / -35 / -29 LUFS); these gains even them out.
            mp.setVolume(sound.volume, sound.volume)
            mp.start()
            player = mp
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }
}

/* ------------------------------------------------------------------ */
/*  Timer notifications                                                */
/* ------------------------------------------------------------------ */

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "Lumen Calc"
        val text = intent.getStringExtra("text") ?: "Timer finished"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(TIMER_CHANNEL, "Timers", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = PendingIntent.getActivity(
            context, 3010,
            Intent(context, MainActivity::class.java).putExtra("tab", "clock"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, TIMER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(3011, notification)
        } catch (_: SecurityException) {
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Shared clock hub state                                             */
/* ------------------------------------------------------------------ */

internal class TimeHubState(context: Context) {
    private val appContext = context.applicationContext
    private val store = FocusStore(appContext)
    private val todoStore = TodoStore(appContext)

    // ---- Pomodoro ----
    var focusMinutes by mutableIntStateOf(store.focusMinutes); private set
    var shortMinutes by mutableIntStateOf(store.shortMinutes); private set
    var longMinutes by mutableIntStateOf(store.longMinutes); private set
    var pomoMode by mutableIntStateOf(0); private set
    var pomoRemainingMs by mutableLongStateOf(store.focusMinutes * 60_000L); private set
    var pomoRemainingSec by mutableIntStateOf(store.focusMinutes * 60); private set
    var pomoRunning by mutableStateOf(false); private set
    private var pomoEndAt = 0L
    var pomoMessage by mutableStateOf<String?>(null); private set
    var todayCount by mutableIntStateOf(store.todayCount()); private set
    var todayFocusMinutes by mutableIntStateOf(store.todayFocusMinutes()); private set
    var focusTaskTitle by mutableStateOf<String?>(null); private set

    // ---- Stopwatch ----
    var swRunning by mutableStateOf(false); private set
    var swElapsedMs by mutableLongStateOf(0L); private set
    private var swBaseMs = 0L
    private var swStartAt = 0L
    val swLaps = mutableStateListOf<Long>()

    // ---- Countdown ----
    var cdDurationSec by mutableIntStateOf(store.countdownSeconds); private set
    var cdRemainingMs by mutableLongStateOf(store.countdownSeconds * 1000L); private set
    var cdRemainingSec by mutableIntStateOf(store.countdownSeconds); private set
    var cdRunning by mutableStateOf(false); private set
    private var cdEndAt = 0L
    var cdMessage by mutableStateOf<String?>(null); private set

    var beepTick by mutableIntStateOf(0); private set
    var ambienceMode by mutableIntStateOf(0); private set

    fun pomoSeconds(m: Int): Int = when (m) {
        0 -> focusMinutes * 60
        1 -> shortMinutes * 60
        else -> longMinutes * 60
    }

    fun linkTask(title: String?) {
        focusTaskTitle = title
    }

    fun setAmbience(mode: Int) {
        ambienceMode = mode
        FocusSounds.set(appContext, mode)
    }

    fun selectPomoMode(m: Int) {
        if (pomoRunning) return
        pomoMode = m
        val sec = pomoSeconds(m)
        pomoRemainingSec = sec
        pomoRemainingMs = sec * 1000L
        pomoMessage = null
    }

    fun setPomoDuration(kind: Int, minutes: Int) {
        when (kind) {
            0 -> { focusMinutes = minutes; store.focusMinutes = minutes }
            1 -> { shortMinutes = minutes; store.shortMinutes = minutes }
            else -> { longMinutes = minutes; store.longMinutes = minutes }
        }
        if (!pomoRunning && pomoMode == kind) {
            pomoRemainingSec = minutes * 60
            pomoRemainingMs = minutes * 60_000L
        }
    }

    fun togglePomodoro(lang: Lang) {
        if (pomoRunning) {
            val left = (pomoEndAt - System.currentTimeMillis()).coerceAtLeast(0L)
            pomoRemainingMs = left
            pomoRemainingSec = ((left + 999) / 1000).toInt()
            pomoRunning = false
            pomoEndAt = 0L
            cancelAlarm(3001)
        } else {
            if (pomoRemainingMs <= 0L) {
                pomoRemainingSec = pomoSeconds(pomoMode)
                pomoRemainingMs = pomoRemainingSec * 1000L
            }
            pomoEndAt = System.currentTimeMillis() + pomoRemainingMs
            pomoRunning = true
            pomoMessage = null
            scheduleAlarm(
                3001,
                pomoEndAt,
                tr(lang, "Focus timer finished", "专注计时结束"),
                tr(lang, "Time for a break.", "该休息一下了。"),
            )
        }
    }

    fun resetPomodoro() {
        pomoRunning = false
        pomoEndAt = 0L
        val sec = pomoSeconds(pomoMode)
        pomoRemainingSec = sec
        pomoRemainingMs = sec * 1000L
        pomoMessage = null
        cancelAlarm(3001)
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
        cdRemainingSec = sec
        cdRemainingMs = sec * 1000L
        cdMessage = null
    }

    fun toggleCountdown(lang: Lang) {
        if (cdRunning) {
            val left = (cdEndAt - System.currentTimeMillis()).coerceAtLeast(0L)
            cdRemainingMs = left
            cdRemainingSec = ((left + 999) / 1000).toInt()
            cdRunning = false
            cdEndAt = 0L
            cancelAlarm(3002)
        } else {
            if (cdRemainingMs <= 0L) {
                cdRemainingSec = cdDurationSec
                cdRemainingMs = cdDurationSec * 1000L
            }
            cdEndAt = System.currentTimeMillis() + cdRemainingMs
            cdRunning = true
            cdMessage = null
            scheduleAlarm(
                3002,
                cdEndAt,
                tr(lang, "Countdown finished", "倒计时结束"),
                tr(lang, "Time's up!", "时间到！"),
            )
        }
    }

    fun resetCountdown() {
        cdRunning = false
        cdEndAt = 0L
        cdRemainingSec = cdDurationSec
        cdRemainingMs = cdDurationSec * 1000L
        cdMessage = null
        cancelAlarm(3002)
    }

    private fun scheduleAlarm(requestCode: Int, at: Long, title: String, text: String) {
        runCatching {
            val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(appContext, TimerAlarmReceiver::class.java)
                .setAction("com.lumen.calc.TIMER_DONE")
                .putExtra("title", title)
                .putExtra("text", text)
            val pi = PendingIntent.getBroadcast(
                appContext, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancelAlarm(requestCode: Int) {
        runCatching {
            val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(appContext, TimerAlarmReceiver::class.java)
                .setAction("com.lumen.calc.TIMER_DONE")
            val pi = PendingIntent.getBroadcast(
                appContext, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            am.cancel(pi)
        }
    }

    private fun creditFocusToTask(title: String, minutes: Int) {
        runCatching {
            val todos = todoStore.load().toMutableList()
            val idx = todos.indexOfFirst { !it.done && it.text == title }
            if (idx >= 0) {
                todos[idx] = todos[idx].copy(focusMinutes = todos[idx].focusMinutes + minutes)
                todoStore.save(todos)
            }
        }
    }

    /** Advance all timers from wall clock. Called every frame from MainScreen. */
    fun tick(lang: Lang) {
        val now = System.currentTimeMillis()
        if (pomoRunning) {
            val left = pomoEndAt - now
            if (left <= 0) {
                pomoRunning = false
                pomoEndAt = 0L
                pomoRemainingMs = 0L
                pomoRemainingSec = 0
                beepTick++
                cancelAlarm(3001)
                if (pomoMode == 0) {
                    todayCount = store.incrementToday()
                    todayFocusMinutes = store.addFocusMinutes(focusMinutes)
                    focusTaskTitle?.let { creditFocusToTask(it, focusMinutes) }
                    pomoMessage = tr(lang, "Focus done — take a short break.", "专注完成，休息一下吧。")
                    pomoMode = 1
                    pomoRemainingSec = pomoSeconds(1)
                    pomoRemainingMs = pomoRemainingSec * 1000L
                } else {
                    pomoMessage = tr(lang, "Break over — ready for the next focus?", "休息结束，开始下一轮专注？")
                    pomoMode = 0
                    pomoRemainingSec = pomoSeconds(0)
                    pomoRemainingMs = pomoRemainingSec * 1000L
                }
            } else {
                pomoRemainingMs = left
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
                cdRemainingSec = 0
                beepTick++
                cancelAlarm(3002)
                cdMessage = tr(lang, "Time's up!", "时间到！")
            } else {
                cdRemainingMs = left
                val secs = ((left + 999) / 1000).toInt()
                if (secs != cdRemainingSec) cdRemainingSec = secs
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

private fun formatCountdown(sec: Int): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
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

/* ------------------------------------------------------------------ */
/*  UI                                                                 */
/* ------------------------------------------------------------------ */

@Composable
private fun TimeRing(progress: () -> Float, content: @Composable () -> Unit) {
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
            val f = progress().coerceIn(0f, 1f)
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
private fun LiveClock(lang: Lang) {
    val cs = MaterialTheme.colorScheme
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
    Column(horizontalAlignment = Alignment.End) {
        Text(timeFmt.format(Date(now)), style = MaterialTheme.typography.titleLarge, color = cs.primary)
        Text(dateFmt.format(Date(now)), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    }
}

@Composable
internal fun TimeScreen(lang: Lang, state: TimeHubState) {
    val cs = MaterialTheme.colorScheme
    var tool by remember { mutableIntStateOf(0) }
    val toolLabels = listOf(
        tr(lang, "Pomodoro", "番茄钟"),
        tr(lang, "Stopwatch", "计时器"),
        tr(lang, "Countdown", "倒计时"),
        tr(lang, "World", "世界时钟"),
        tr(lang, "Dates", "纪念日"),
        tr(lang, "Stats", "统计"),
    )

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
                    tr(lang, "Pomodoro · Stopwatch · Countdown · World · Dates", "番茄钟 · 计时器 · 倒计时 · 世界时钟 · 纪念日"),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            LiveClock(lang)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            toolLabels.forEachIndexed { i, label ->
                SmallChip(label, active = tool == i) { tool = i }
            }
        }
        Spacer(Modifier.height(16.dp))
        when (tool) {
            1 -> StopwatchPanel(lang, state)
            2 -> CountdownPanel(lang, state)
            3 -> WorldClockPanel(lang)
            4 -> EventsPanel(lang)
            5 -> StatsPanel(lang)
            else -> PomodoroPanel(lang, state)
        }
        Spacer(Modifier.height(LocalDockSpace.current + 24.dp))
    }
}

@Composable
private fun PomodoroPanel(lang: Lang, state: TimeHubState) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    SegmentedToggle(
        options = listOf(tr(lang, "Focus", "专注"), tr(lang, "Short", "短休"), tr(lang, "Long", "长休")),
        selected = state.pomoMode,
        onSelect = { state.selectPomoMode(it) },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val totalSec = state.pomoSeconds(state.pomoMode).coerceAtLeast(1)
        TimeRing(progress = { state.pomoRemainingMs / (totalSec * 1000f) }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    formatClockSecs(state.pomoRemainingSec),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 62.sp, lineHeight = 68.sp, letterSpacing = (-1).sp),
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.pomoRunning) tr(lang, "focusing…", "进行中…") else when (state.pomoMode) {
                        0 -> tr(lang, "Focus", "专注")
                        1 -> tr(lang, "Short break", "短休")
                        else -> tr(lang, "Long break", "长休")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (state.pomoRunning) cs.primary else cs.onSurfaceVariant,
                )
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    state.focusTaskTitle?.let { title ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            SmallChip(tr(lang, "Task: $title  ×", "关联待办：$title  ×")) { state.linkTask(null) }
        }
        Spacer(Modifier.height(6.dp))
    }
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
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(tr(lang, "Ambience", "背景声"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        SmallChip(tr(lang, "Off", "关"), active = state.ambienceMode == 0) { state.setAmbience(0) }
        AMBIENCE_SOUNDS.forEachIndexed { i, sound ->
            SmallChip(sound.name, active = state.ambienceMode == i + 1) { state.setAmbience(i + 1) }
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FocusButton(tr(lang, "Reset", "重置"), primary = false, modifier = Modifier.weight(1f)) { state.resetPomodoro() }
        FocusButton(
            if (state.pomoRunning) tr(lang, "Pause", "暂停") else tr(lang, "Start", "开始"),
            primary = true,
            modifier = Modifier.weight(1f),
        ) { state.togglePomodoro(lang) }
    }
    state.pomoMessage?.let { msg ->
        Spacer(Modifier.height(10.dp))
        Text(msg, style = MaterialTheme.typography.bodyMedium, color = cs.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(12.dp))
    ClockStatsCard(lang, state)
}

@Composable
private fun ClockStatsCard(lang: Lang, state: TimeHubState) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val todoStore = remember { TodoStore(context) }
    val vocabStore = remember { VocabStore(context) }
    val pomos = state.todayCount
    val focusMins = state.todayFocusMinutes
    val doneToday = todoStore.load().count { it.done && it.completedAt > 0L && isToday(it.completedAt) }
    val wordsToday = vocabStore.todayCount()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.card))
            .background(cs.surfaceVariant.copy(alpha = 0.5f))
            .padding(12.dp),
    ) {
        Text(
            tr(lang, "Today", "今日"),
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatCell(tr(lang, "Pomodoros", "番茄"), "$pomos")
            StatCell(tr(lang, "Focus", "专注"), "${focusMins}m")
            StatCell(tr(lang, "Tasks done", "完成待办"), "$doneToday")
            StatCell(tr(lang, "Words", "复习单词"), "$wordsToday")
        }
    }
}

@Composable
private fun StatCell(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = cs.primary, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun StatsPanel(lang: Lang) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val vocabStore = remember { VocabStore(context) }
    val todoStore = remember { TodoStore(context) }
    val focusStore = remember { FocusStore(context) }
    val pomos = focusStore.last7Pomos()
    val focusMins = focusStore.last7Focus()
    val words = vocabStore.last7()
    val todos = todoStore.load()
    val dayStarts = (-6..0).map { off ->
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, off)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todoDone = dayStarts.map { day -> todos.count { it.done && it.completedAt > 0L && sameDay(it.completedAt, day) } }
    val fmt = remember(lang) { java.text.SimpleDateFormat("E", if (lang == Lang.ZH) Locale.CHINA else Locale.US) }
    val labels = dayStarts.map { fmt.format(Date(it)) }
    Column(Modifier.fillMaxWidth()) {
        Text(
            tr(lang, "Last 7 days", "近 7 天"),
            style = MaterialTheme.typography.titleMedium,
            color = cs.onSurface,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        StatsBars(tr(lang, "Pomodoros", "番茄数"), pomos, labels, tr(lang, "total", "合计"), lang, tokens)
        Spacer(Modifier.height(8.dp))
        StatsBars(tr(lang, "Focus minutes", "专注分钟"), focusMins, labels, tr(lang, "min", "分钟"), lang, tokens)
        Spacer(Modifier.height(8.dp))
        StatsBars(tr(lang, "Words reviewed", "复习单词"), words, labels, tr(lang, "words", "词"), lang, tokens)
        Spacer(Modifier.height(8.dp))
        StatsBars(tr(lang, "Tasks completed", "完成待办"), todoDone, labels, tr(lang, "tasks", "项"), lang, tokens)
    }
}

@Composable
private fun StatsBars(title: String, values: List<Int>, labels: List<String>, unit: String, lang: Lang, tokens: StyleTokens) {
    val cs = MaterialTheme.colorScheme
    val maxV = max(1, values.maxOrNull() ?: 1)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.card))
            .background(cs.surfaceVariant.copy(alpha = 0.42f))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("${values.sum()} $unit", style = MaterialTheme.typography.labelSmall, color = cs.primary)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().height(82.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            values.forEachIndexed { i, v ->
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(if (v > 0) "$v" else "", style = MaterialTheme.typography.labelSmall, color = cs.primary, maxLines = 1)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((5 + 44f * v / maxV).dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (v > 0) cs.primary else cs.outlineVariant.copy(alpha = 0.45f))
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(labels.getOrElse(i) { "" }, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StopwatchReadout(state: TimeHubState) {
    val cs = MaterialTheme.colorScheme
    Text(
        formatStopwatch(state.swElapsedMs),
        style = MaterialTheme.typography.displayLarge.copy(fontSize = 56.sp, lineHeight = 62.sp, letterSpacing = (-1).sp),
        color = cs.onSurface,
    )
}

@Composable
private fun StopwatchPanel(lang: Lang, state: TimeHubState) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TimeRing(progress = { (state.swElapsedMs % 60000L) / 60000f }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                StopwatchReadout(state)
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
}

@Composable
private fun CountdownPanel(lang: Lang, state: TimeHubState) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val totalMs = state.cdDurationSec * 1000f
        TimeRing(progress = { if (totalMs > 0f) state.cdRemainingMs / totalMs else 0f }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    formatCountdown(state.cdRemainingSec),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 62.sp, lineHeight = 68.sp, letterSpacing = (-1).sp),
                    color = cs.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.cdRunning) tr(lang, "counting down…", "倒计时中…")
                    else if (state.cdRemainingMs <= 0L && state.cdRemainingSec <= 0) tr(lang, "done", "时间到")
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
        ) { state.toggleCountdown(lang) }
    }
    state.cdMessage?.let { msg ->
        Spacer(Modifier.height(10.dp))
        Text(msg, style = MaterialTheme.typography.bodyMedium, color = cs.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

private data class WorldCity(val tz: String, val en: String, val zh: String)

private val WORLD_CITIES = listOf(
    WorldCity("Asia/Shanghai", "Beijing", "北京"),
    WorldCity("Asia/Tokyo", "Tokyo", "东京"),
    WorldCity("Asia/Singapore", "Singapore", "新加坡"),
    WorldCity("Europe/London", "London", "伦敦"),
    WorldCity("Europe/Paris", "Paris", "巴黎"),
    WorldCity("America/New_York", "New York", "纽约"),
    WorldCity("America/Los_Angeles", "Los Angeles", "洛杉矶"),
    WorldCity("Australia/Sydney", "Sydney", "悉尼"),
)

@Composable
private fun WorldClockPanel(lang: Lang) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val localOffset = TimeZone.getDefault().getOffset(now)
    WORLD_CITIES.forEach { city ->
        val tz = TimeZone.getTimeZone(city.tz)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }
        val dayFmt = SimpleDateFormat("EEE", if (lang == Lang.ZH) Locale.CHINA else Locale.US).apply { timeZone = tz }
        val diffMin = (tz.getOffset(now) - localOffset) / 60000
        val sign = if (diffMin >= 0) "+" else "-"
        val absMin = kotlin.math.abs(diffMin)
        val diffLabel = when {
            diffMin == 0 -> tr(lang, "same as local", "与本地相同")
            else -> "$sign${absMin / 60}:${"%02d".format(absMin % 60)}"
        }
        val shape = RoundedCornerShape(tokens.card)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(shape)
                .background(cs.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr(lang, city.en, city.zh), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                Text(
                    tr(lang, "${city.tz.replace('_', ' ')} · $diffLabel", "${city.tz.replace('_', ' ')} · $diffLabel"),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(timeFmt.format(Date(now)), style = MaterialTheme.typography.headlineMedium, color = cs.primary)
                Text(dayFmt.format(Date(now)), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EventsPanel(lang: Lang) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val store = remember { EventStore(context) }
    val events = remember { mutableStateListOf<CountdownEvent>().apply { addAll(store.load()) } }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDeleteEvent by remember { mutableStateOf<CountdownEvent?>(null) }
    var undoEvents by remember { mutableStateOf<List<CountdownEvent>?>(null) }
    var undoMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(undoMsg) {
        if (undoMsg != null) {
            delay(10_000)
            undoMsg = null
            undoEvents = null
        }
    }

    fun add() {
        val t = title.trim()
        val d = date.trim()
        val cal = parseEventDate(d)
        if (t.isEmpty()) {
            error = tr(lang, "Enter a title first", "先输入标题")
            return
        }
        if (cal == null) {
            error = tr(lang, "Use a date like 2026-12-31", "日期格式示例：2026-12-31")
            return
        }
        val id = (events.maxOfOrNull { it.id } ?: 0L) + 1L
        events.add(CountdownEvent(id, t, d))
        store.save(events)
        EventWidgetProvider.refresh(context)
        title = ""
        date = ""
        error = null
    }

    Box(Modifier.fillMaxWidth()) {
    Column {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it; error = null },
            placeholder = { Text(tr(lang, "Event title…", "事件标题…")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.weight(1.25f),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = date,
            onValueChange = { date = it; error = null },
            placeholder = { Text("2026-12-31") },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = { add() },
            shape = RoundedCornerShape(tokens.button),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        ) { Text(tr(lang, "Add", "添加")) }
    }
    error?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = cs.error)
    }
    Spacer(Modifier.height(10.dp))
    if (events.isEmpty()) {
        Text(
            tr(lang, "Add birthdays, exams or holidays and see the day count here.", "添加生日、考试、假期，这里会显示还有多少天。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    } else {
        val sorted = events.sortedBy { parseEventDate(it.date)?.timeInMillis ?: Long.MAX_VALUE }
        sorted.forEach { ev ->
            val cal = parseEventDate(ev.date)
            val days = cal?.let { daysUntil(it) }
            val shape = RoundedCornerShape(tokens.card)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(shape)
                    .background(cs.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(ev.title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                    Text(ev.date, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    val label = when {
                        days == null -> "—"
                        days == 0L -> tr(lang, "Today", "就是今天")
                        days > 0 -> tr(lang, "in $days days", "还有 $days 天")
                        else -> tr(lang, "${-days} days ago", "已过 ${-days} 天")
                    }
                    Text(label, style = MaterialTheme.typography.titleMedium, color = if (days != null && days >= 0) cs.primary else cs.onSurfaceVariant, maxLines = 1)
                }
                TextButton(onClick = { pendingDeleteEvent = ev }) {
                    Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
                }
            }
        }
    }
    }
        if (undoEvents != null && undoMsg != null) {
            UndoToast(
                message = undoMsg!!,
                lang = lang,
                onUndo = {
                    undoEvents?.let { events.clear(); events.addAll(it); store.save(events); EventWidgetProvider.refresh(context) }
                    undoEvents = null
                    undoMsg = null
                },
                onDismiss = { undoEvents = null; undoMsg = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            )
        }
    }

    pendingDeleteEvent?.let { ev ->
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Delete this countdown?", "删除这个纪念日？"),
            message = tr(lang, "“${ev.title}” will be removed. You can undo within 10 seconds.", "“${ev.title}” 将被删除，10 秒内可撤回。"),
            onConfirm = {
                undoEvents = events.toList()
                events.removeAll { it.id == ev.id }
                store.save(events)
                EventWidgetProvider.refresh(context)
                undoMsg = tr(lang, "Countdown deleted", "已删除纪念日")
                pendingDeleteEvent = null
            },
            onDismiss = { pendingDeleteEvent = null },
        )
    }
}


/* ------------------------------------------------------------------ */
/*  Todo list                                                          */
/* ------------------------------------------------------------------ */

@Composable
internal fun TodosScreen(lang: Lang, onFocusTask: (String) -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val style = LocalUiStyle.current
    val context = LocalContext.current
    val store = remember { TodoStore(context) }
    val items = remember { mutableStateListOf<TodoItem>().apply { addAll(store.load()) } }
    var newText by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<TodoItem?>(null) }
    var pendingTodoDelete by remember { mutableStateOf<TodoItem?>(null) }
    var pendingClearDone by remember { mutableStateOf(false) }
    var undoItems by remember { mutableStateOf<List<TodoItem>?>(null) }
    var undoMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(undoMsg) {
        if (undoMsg != null) {
            delay(10_000)
            undoMsg = null
            undoItems = null
        }
    }
    var showCalendar by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf<Long?>(null) }
    var monthAnchor by remember {
        mutableLongStateOf(
            Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        )
    }

    val activeCount = items.count { !it.done }
    val doneCount = items.size - activeCount
    val baseShown = when (filter) {
        1 -> items.filter { !it.done }
        2 -> items.filter { it.done }
        else -> items
    }
    val daySel = selectedDay
    val shown = if (daySel == null) baseShown else baseShown.filter {
        sameDay(it.createdAt, daySel) || (it.done && it.completedAt > 0L && sameDay(it.completedAt, daySel)) ||
            (it.dueAt > 0L && sameDay(it.dueAt, daySel))
    }
    val frac = if (items.isEmpty()) 0f else doneCount.toFloat() / items.size

    fun save() {
        store.save(items)
        TodoWidgetProvider.refresh(context)
    }

    fun addTask() {
        val text = newText.trim()
        if (text.isEmpty()) return
        val id = (items.maxOfOrNull { it.id } ?: 0L) + 1L
        items.add(0, TodoItem(id = id, text = text))
        newText = ""
        save()
    }

    Box(Modifier.fillMaxSize()) {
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
                SmallChip(tr(lang, "Clear done", "清除已完成")) { pendingClearDone = true }
            }
            SmallChip(tr(lang, "Calendar", "日历"), active = showCalendar) { showCalendar = !showCalendar }
            daySel?.let { d ->
                val fmt = remember(lang) { java.text.SimpleDateFormat("M/d", Locale.US) }
                SmallChip(tr(lang, "${fmt.format(java.util.Date(d))} ×", "${fmt.format(java.util.Date(d))} ×")) { selectedDay = null }
            }
        }
        if (showCalendar && daySel == null) {
            Spacer(Modifier.height(8.dp))
            TodoCalendar(lang, monthAnchor, items, onMonthChange = { monthAnchor = it }, onSelectDay = { selectedDay = it; showCalendar = false })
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
                                        val nowDone = !item.done
                                        items[idx] = item.copy(
                                            done = nowDone,
                                            completedAt = if (nowDone) System.currentTimeMillis() else 0L,
                                        )
                                        save()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (item.done) Text("✓", style = MaterialTheme.typography.bodySmall, color = cs.onPrimary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(
                            Modifier.weight(1f).clickable { editing = item }.padding(vertical = 4.dp)
                        ) {
                            Text(
                                item.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (item.done) cs.onSurfaceVariant else cs.onSurface,
                                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.dueAt > 0L) {
                                val dueText = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(item.dueAt))
                                Text(
                                    tr(lang, "Due $dueText", "截止 $dueText"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!item.done && item.dueAt < System.currentTimeMillis()) cs.error else cs.onSurfaceVariant,
                                )
                            }
                            if (item.focusMinutes > 0) {
                                Text(
                                    tr(lang, "Focused ${item.focusMinutes} min", "已专注 ${item.focusMinutes} 分钟"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.primary,
                                )
                            }
                        }
                        if (!item.done) {
                            TextButton(onClick = { onFocusTask(item.text) }) {
                                Text(tr(lang, "Focus", "专注"), style = MaterialTheme.typography.labelLarge, color = cs.primary)
                            }
                        }
                        TextButton(onClick = { pendingTodoDelete = item }) {
                            Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(LocalDockSpace.current + 24.dp))
    }
        if (undoItems != null && undoMsg != null) {
            UndoToast(
                message = undoMsg!!,
                lang = lang,
                onUndo = {
                    undoItems?.let { items.clear(); items.addAll(it); save() }
                    undoMsg = null
                    undoItems = null
                },
                onDismiss = { undoMsg = null; undoItems = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            )
        }
    }

    pendingTodoDelete?.let { item ->
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Delete this task?", "删除这个待办？"),
            message = tr(lang, "This task will be removed. You can undo within 10 seconds.", "这个待办将被删除，10 秒内可撤回。"),
            onConfirm = {
                undoItems = items.toList()
                items.removeAll { it.id == item.id }
                save()
                undoMsg = tr(lang, "Task deleted", "已删除待办")
                pendingTodoDelete = null
            },
            onDismiss = { pendingTodoDelete = null },
        )
    }
    if (pendingClearDone) {
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Clear completed tasks?", "清除已完成待办？"),
            message = tr(lang, "${doneCount} completed task(s) will be removed. You can undo within 10 seconds.", "将删除 ${doneCount} 项已完成待办，10 秒内可撤回。"),
            onConfirm = {
                undoItems = items.toList()
                items.removeAll { it.done }
                save()
                undoMsg = tr(lang, "Completed tasks cleared", "已清除已完成待办")
                pendingClearDone = false
            },
            onDismiss = { pendingClearDone = false },
        )
    }

    editing?.let { item ->
        var editText by remember(item.id) { mutableStateOf(item.text) }
        var editDue by remember(item.id) {
            mutableStateOf(
                if (item.dueAt > 0L) java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(item.dueAt)) else ""
            )
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(tr(lang, "Edit task", "编辑待办")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        label = { Text(tr(lang, "Task", "内容")) },
                        shape = RoundedCornerShape(LocalStyleTokens.current.field),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editDue,
                        onValueChange = { editDue = it },
                        label = { Text(tr(lang, "Due date (YYYY-MM-DD, optional)", "截止日期（YYYY-MM-DD，可留空）")) },
                        singleLine = true,
                        shape = RoundedCornerShape(LocalStyleTokens.current.field),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = editText.trim()
                    if (t.isNotEmpty()) {
                        val idx = items.indexOfFirst { it.id == item.id }
                        if (idx >= 0) {
                            val due = if (editDue.isBlank()) 0L else parseEventDate(editDue.trim())?.timeInMillis ?: item.dueAt
                            items[idx] = item.copy(text = t, dueAt = due)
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

@Composable
private fun TodoCalendar(
    lang: Lang,
    monthAnchor: Long,
    items: List<TodoItem>,
    onMonthChange: (Long) -> Unit,
    onSelectDay: (Long) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val cal = remember(monthAnchor) {
        Calendar.getInstance().apply {
            timeInMillis = monthAnchor
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDow = cal.get(Calendar.DAY_OF_WEEK) // Sunday = 1
    val leading = if (firstDow == Calendar.SUNDAY) 6 else firstDow - 2 // Monday-first grid
    val monthTitle = remember(monthAnchor, lang) {
        java.text.SimpleDateFormat(if (lang == Lang.ZH) "yyyy年M月" else "MMMM yyyy", if (lang == Lang.ZH) Locale.CHINA else Locale.US)
            .format(java.util.Date(monthAnchor))
    }
    val dowLabels = if (lang == Lang.ZH) listOf("一", "二", "三", "四", "五", "六", "日") else listOf("M", "T", "W", "T", "F", "S", "S")
    fun shiftMonth(delta: Int): Long = Calendar.getInstance().apply {
        timeInMillis = monthAnchor
        add(Calendar.MONTH, delta)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(tokens.card))
            .background(cs.surfaceVariant.copy(alpha = 0.4f))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onMonthChange(shiftMonth(-1)) }) { Text("‹", style = MaterialTheme.typography.titleLarge) }
            Text(monthTitle, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            TextButton(onClick = { onMonthChange(shiftMonth(1)) }) { Text("›", style = MaterialTheme.typography.titleLarge) }
        }
        Row(Modifier.fillMaxWidth()) {
            dowLabels.forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        var dayCounter = 1
        val now = System.currentTimeMillis()
        for (week in 0 until 6) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val cell = week * 7 + col
                    Box(Modifier.weight(1f).height(46.dp), contentAlignment = Alignment.Center) {
                        if (cell >= leading && dayCounter <= daysInMonth) {
                            val day = dayCounter++
                            val cellCal = Calendar.getInstance().apply {
                                time = cal.time
                                set(Calendar.DAY_OF_MONTH, day)
                            }
                            val millis = cellCal.timeInMillis
                            val count = items.count {
                                sameDay(it.createdAt, millis) || (it.done && it.completedAt > 0L && sameDay(it.completedAt, millis)) ||
                                    (it.dueAt > 0L && sameDay(it.dueAt, millis))
                            }
                            val today = sameDay(millis, now)
                            val cellShape = RoundedCornerShape(tokens.small)
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(cellShape)
                                    .background(
                                        when {
                                            count > 0 -> cs.primaryContainer
                                            today -> cs.surface
                                            else -> Color.Transparent
                                        }
                                    )
                                    .border(
                                        if (today) 1.5.dp else 0.dp,
                                        if (today) cs.primary else Color.Transparent,
                                        cellShape,
                                    )
                                    .clickable { onSelectDay(millis) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "$day",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (count > 0) cs.onPrimaryContainer else cs.onSurface,
                                    )
                                    if (count > 0) {
                                        Text(
                                            "•$count",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.primary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(
            tr(lang, "Tap a day to show tasks created or completed that day.", "点某一天可筛选当天创建或完成的待办。"),
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )
    }
}
