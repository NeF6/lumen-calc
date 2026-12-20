package com.lumen.calc

import android.content.Context
import org.json.JSONObject

object Backup {
    private val names = listOf("lumen_prefs", "lumen_words", "lumen_scratch", "lumen_history", "lumen_focus", "lumen_todos", "lumen_events", "lumen_math")

    fun exportBackup(context: Context): String {
        val root = JSONObject()
        names.forEach { name ->
            val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val obj = JSONObject()
            sp.all.forEach { (k, v) ->
                when (v) {
                    is Boolean, is Int, is Long, is String -> obj.put(k, v)
                    is Float -> obj.put(k, v.toDouble())
                }
            }
            root.put(name, obj)
        }
        return root.toString(2)
    }

    fun importBackup(context: Context, text: String) {
        val root = JSONObject(text)
        names.forEach { name ->
            val obj = root.optJSONObject(name) ?: return@forEach
            val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val ed = sp.edit()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                when (val v = obj.opt(k)) {
                    is Boolean -> ed.putBoolean(k, v)
                    is Int -> ed.putInt(k, v)
                    is Long -> ed.putLong(k, v)
                    is Double -> ed.putFloat(k, v.toFloat())
                    is String -> ed.putString(k, v)
                }
            }
            ed.apply()
        }
    }
}
