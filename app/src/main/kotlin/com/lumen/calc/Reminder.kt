package com.lumen.calc

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

const val REMINDER_ACTION = "com.lumen.calc.REMINDER"
const val REMINDER_CHANNEL = "lumen_reminder"

fun scheduleReminder(context: Context, enabled: Boolean) {
    val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, ReminderReceiver::class.java).setAction(REMINDER_ACTION)
    val pi = PendingIntent.getBroadcast(
        context, 1001, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    if (!enabled) {
        am.cancel(pi)
        return
    }
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 20)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
    }
    am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pi)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("lumen_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("reminderEnabled", false)) return
        val words = VocabStore(context).load()
        val due = words.count { it.dueAt <= System.currentTimeMillis() }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(REMINDER_CHANNEL, "Daily review", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, 1002,
            Intent(context, MainActivity::class.java).putExtra("tab", "words"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Lumen Calc")
            .setContentText(if (due > 0) "Time to review: $due words due" else "A few words a day keeps the forgetting away")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(2001, notification)
        } catch (_: SecurityException) {
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("lumen_prefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("reminderEnabled", false)) scheduleReminder(context, true)
        }
    }
}

class LumenWidgetProvider : AppWidgetProvider() {
    companion object {
        const val ACTION_NEXT = "com.lumen.calc.WIDGET_NEXT"
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context, appWidgetManager, appWidgetIds, advance = false)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEXT) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, LumenWidgetProvider::class.java))
            updateAll(context, mgr, ids, advance = true)
        }
    }

    private fun updateAll(context: Context, mgr: AppWidgetManager, ids: IntArray, advance: Boolean) {
        val words = VocabStore(context).load()
        val now = System.currentTimeMillis()
        val due = words.filter { it.dueAt <= now }
        val pool = if (due.isNotEmpty()) due else words
        val sp = context.getSharedPreferences("lumen_widget", Context.MODE_PRIVATE)
        var index = sp.getInt("i", 0)
        if (advance) index += 1
        if (pool.isNotEmpty()) index %= pool.size
        sp.edit().putInt("i", index).apply()
        val w = pool.getOrNull(index)
        val views = RemoteViews(context.packageName, R.layout.widget_lumen)
        views.setTextViewText(R.id.widget_word, w?.word ?: "No words yet")
        views.setTextViewText(
            R.id.widget_meaning,
            if (w == null) "Add words in the app" else "${w.meaning}  ·  ${due.size} due",
        )
        val open = PendingIntent.getActivity(
            context, 1003,
            Intent(context, MainActivity::class.java).putExtra("tab", "words"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, open)
        val next = PendingIntent.getBroadcast(
            context, 1004,
            Intent(context, LumenWidgetProvider::class.java).setAction(ACTION_NEXT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_next, next)
        mgr.updateAppWidget(ids, views)
    }
}
