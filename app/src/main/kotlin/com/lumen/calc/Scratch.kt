package com.lumen.calc

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject

data class InkStroke(val points: List<Offset>, val color: Color, val width: Float)

data class StickyNote(val x: Float, val y: Float, val text: String)

class ScratchStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_scratch", Context.MODE_PRIVATE)

    fun load(): Pair<List<List<InkStroke>>, Int> {
        val raw = sp.getString("data", "{}") ?: "{}"
        return runCatching {
            val root = JSONObject(raw)
            val pagesArr = root.optJSONArray("pages") ?: JSONArray()
            val pages = (0 until pagesArr.length()).map { i ->
                val strokesArr = pagesArr.optJSONArray(i) ?: JSONArray()
                (0 until strokesArr.length()).mapNotNull { j ->
                    val o = strokesArr.optJSONObject(j) ?: return@mapNotNull null
                    val ptsArr = o.optJSONArray("p") ?: JSONArray()
                    val pts = (0 until ptsArr.length()).mapNotNull { k ->
                        val pair = ptsArr.optJSONArray(k) ?: return@mapNotNull null
                        Offset(pair.optDouble(0, 0.0).toFloat(), pair.optDouble(1, 0.0).toFloat())
                    }
                    val width = o.optDouble("w", 5.0).toFloat()
                    val argb = o.optLong("c", 0xFF000000L).toInt()
                    InkStroke(pts, Color(argb), width)
                }
            }.ifEmpty { listOf(emptyList<InkStroke>()) }
            pages to root.optInt("page", 0)
        }.getOrDefault(listOf(emptyList<InkStroke>()) to 0)
    }

    fun loadNotes(): List<StickyNote> = runCatching {
        val arr = JSONArray(sp.getString("notes", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            StickyNote(o.optDouble("x", 0.0).toFloat(), o.optDouble("y", 0.0).toFloat(), o.optString("text"))
        }.filter { it.text.isNotBlank() }
    }.getOrDefault(emptyList())

    fun saveNotes(notes: List<StickyNote>) {
        runCatching {
            val arr = JSONArray()
            notes.forEach { n ->
                arr.put(JSONObject().put("x", n.x.toDouble()).put("y", n.y.toDouble()).put("text", n.text))
            }
            sp.edit().putString("notes", arr.toString()).apply()
        }
    }

    fun save(pages: List<List<InkStroke>>, pageIndex: Int) {
        runCatching {
            val pagesArr = JSONArray()
            pages.forEach { strokes ->
                val strokesArr = JSONArray()
                strokes.forEach { s ->
                    val pts = JSONArray()
                    s.points.forEach { p -> pts.put(JSONArray().put(p.x.toDouble()).put(p.y.toDouble())) }
                    strokesArr.put(
                        JSONObject()
                            .put("c", s.color.toArgb().toLong())
                            .put("w", s.width.toDouble())
                            .put("p", pts)
                    )
                }
                pagesArr.put(strokesArr)
            }
            val root = JSONObject().put("pages", pagesArr).put("page", pageIndex)
            sp.edit().putString("data", root.toString()).apply()
        }
    }
}
