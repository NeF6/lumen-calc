package com.lumen.calc

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

private fun appPendingIntent(context: Context, requestCode: Int, tab: String, autostart: Boolean = false): PendingIntent =
    PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java).putExtra("tab", tab).putExtra("autostart", autostart),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

class TodoWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateOne(context, appWidgetManager, id) }
    }

    private fun updateOne(context: Context, mgr: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_todo)
        val active = TodoStore(context).load().filter { !it.done }.take(3)
        val texts = listOf(
            active.getOrNull(0)?.text ?: "暂无待办",
            active.getOrNull(1)?.text ?: "",
            active.getOrNull(2)?.text ?: "",
        )
        views.setTextViewText(R.id.widget_todo_1, texts[0])
        views.setTextViewText(R.id.widget_todo_2, texts[1])
        views.setTextViewText(R.id.widget_todo_3, texts[2])
        views.setOnClickPendingIntent(R.id.widget_todo_root, appPendingIntent(context, 4001, "todos"))
        mgr.updateAppWidget(id, views)
    }

    companion object {
        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, TodoWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val provider = TodoWidgetProvider()
                ids.forEach { provider.updateOne(context, mgr, it) }
            }
        }
    }
}

class EventWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateOne(context, appWidgetManager, id) }
    }

    private fun updateOne(context: Context, mgr: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_event)
        val events = EventStore(context).load()
        val withDays = events.mapNotNull { e -> parseEventDate(e.date)?.let { cal -> Triple(e, cal, daysUntil(cal)) } }
        val upcoming = withDays.filter { it.third >= 0 }.minByOrNull { it.third }
        val past = withDays.filter { it.third < 0 }.maxByOrNull { it.third }
        val chosen = upcoming ?: past
        if (chosen == null) {
            views.setTextViewText(R.id.widget_event_title, "暂无纪念日")
            views.setTextViewText(R.id.widget_event_days, "")
            views.setTextViewText(R.id.widget_event_date, "在 时钟 → 纪念日 添加")
        } else {
            val (event, _, days) = chosen
            views.setTextViewText(R.id.widget_event_title, event.title)
            views.setTextViewText(
                R.id.widget_event_days,
                when {
                    days == 0L -> "就是今天"
                    days > 0 -> "还有 $days 天"
                    else -> "已过 ${-days} 天"
                },
            )
            views.setTextViewText(R.id.widget_event_date, event.date)
        }
        views.setOnClickPendingIntent(R.id.widget_event_root, appPendingIntent(context, 4002, "clock"))
        mgr.updateAppWidget(id, views)
    }

    companion object {
        fun refresh(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, EventWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val provider = EventWidgetProvider()
                ids.forEach { provider.updateOne(context, mgr, it) }
            }
        }
    }
}

class FocusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val focusMin = context.getSharedPreferences("lumen_focus", Context.MODE_PRIVATE).getInt("focusMinutes", 25).coerceIn(5, 90)
        appWidgetIds.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_focus)
            views.setTextViewText(R.id.widget_focus_text, "番茄钟 · $focusMin 分钟")
            val pi = appPendingIntent(context, 4003, "clock", autostart = true)
            views.setOnClickPendingIntent(R.id.widget_focus_root, pi)
            views.setOnClickPendingIntent(R.id.widget_focus_start, pi)
            appWidgetManager.updateAppWidget(id, views)
        }
    }
}
