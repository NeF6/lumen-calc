package com.lumen.calc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

internal data class MathProblem(
    val id: Long,
    val topic: String,
    val question: String,
    val answer: String,
    val mistake: String,
    val createdAt: Long,
)

internal class MathStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_math", Context.MODE_PRIVATE)

    fun load(): List<MathProblem> = runCatching {
        val arr = JSONArray(sp.getString("problems", "[]") ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val q = o.optString("question")
            if (q.isBlank()) null else MathProblem(
                id = o.optLong("id", i + 1L),
                topic = o.optString("topic"),
                question = q,
                answer = o.optString("answer"),
                mistake = o.optString("mistake"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
    }.getOrDefault(emptyList())

    fun save(list: List<MathProblem>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { p ->
                arr.put(
                    JSONObject().put("id", p.id).put("topic", p.topic).put("question", p.question)
                        .put("answer", p.answer).put("mistake", p.mistake).put("createdAt", p.createdAt)
                )
            }
            sp.edit().putString("problems", arr.toString()).apply()
        }
    }
}

internal fun prettyMath(input: String): String {
    var s = input
    s = s.replace("\\left", "").replace("\\right", "")
    repeat(3) {
        s = Regex("\\\\frac\\{([^{}]+)\\}\\{([^{}]+)\\}").replace(s) { "(${it.groupValues[1]})/(${it.groupValues[2]})" }
    }
    s = Regex("\\\\sqrt\\{([^{}]+)\\}").replace(s) { "√(${it.groupValues[1]})" }
    s = s.replace("\\sqrt", "√").replace("\\times", "×").replace("\\div", "÷").replace("\\cdot", "·")
    s = s.replace("\\le", "≤").replace("\\leq", "≤").replace("\\ge", "≥").replace("\\geq", "≥")
    s = s.replace("\\neq", "≠").replace("\\approx", "≈").replace("\\pm", "±").replace("\\infty", "∞")
    s = s.replace("\\pi", "π").replace("\\alpha", "α").replace("\\beta", "β").replace("\\gamma", "γ")
    s = s.replace("\\theta", "θ").replace("\\Delta", "Δ").replace("\\lambda", "λ").replace("\\mu", "μ")
    s = s.replace("\\sum", "Σ").replace("\\int", "∫").replace("\\partial", "∂").replace("\\to", "→")
    s = s.replace("\\,", " ").replace("\\;", " ").replace("\\!", "").replace("\\quad", " ").replace("\\qquad", " ")
    val sup = mapOf('0' to '⁰','1' to '¹','2' to '²','3' to '³','4' to '⁴','5' to '⁵','6' to '⁶','7' to '⁷','8' to '⁸','9' to '⁹','+' to '⁺','-' to '⁻','n' to 'ⁿ')
    s = Regex("\\^\\{([0-9+\\-n]+)\\}").replace(s) { m -> m.groupValues[1].map { sup[it] ?: it }.joinToString("") }
    s = Regex("\\^([0-9])").replace(s) { m -> sup[m.groupValues[1][0]]?.toString() ?: m.value }
    s = s.replace("$", "")
    return s
}

private fun jsonNum(o: JSONObject, vararg keys: String): Double? {
    keys.forEach { k ->
        if (o.has(k)) return o.optDouble(k, Double.NaN).takeIf { !it.isNaN() }
    }
    return null
}

internal fun geometryResult(shapeRaw: String, args: JSONObject): JSONObject {
    val shape = shapeRaw.trim().lowercase()
    val o = args.optJSONObject("values") ?: args
    fun res(fields: Map<String, Double>, note: String = ""): JSONObject {
        val j = JSONObject().put("ok", true).put("shape", shape)
        fields.forEach { (k, v) -> j.put(k, CalcEngine.format(v)) }
        if (note.isNotBlank()) j.put("formula", note)
        return j
    }
    return when (shape) {
        "rectangle", "rect" -> {
            val w = jsonNum(o, "w", "width", "a") ?: return JSONObject().put("ok", false).put("error", "width missing")
            val h = jsonNum(o, "h", "height", "b") ?: return JSONObject().put("ok", false).put("error", "height missing")
            res(mapOf("area" to w * h, "perimeter" to 2 * (w + h)), "area=w×h, perimeter=2(w+h)")
        }
        "triangle" -> {
            val base = jsonNum(o, "base", "b")
            val height = jsonNum(o, "height", "h")
            val a = jsonNum(o, "a"); val b = jsonNum(o, "b"); val c = jsonNum(o, "c")
            if (base != null && height != null) {
                val f = mutableMapOf("area" to base * height / 2)
                if (a != null && b != null && c != null) f["perimeter"] = a + b + c
                res(f, "area=base×height/2")
            } else if (a != null && b != null && c != null) {
                val p = (a + b + c) / 2
                val area = sqrt(max(0.0, p * (p - a) * (p - b) * (p - c)))
                res(mapOf("area" to area, "perimeter" to a + b + c), "Heron's formula")
            } else JSONObject().put("ok", false).put("error", "need base+height or a,b,c")
        }
        "circle" -> {
            val r = jsonNum(o, "r", "radius") ?: return JSONObject().put("ok", false).put("error", "radius missing")
            res(mapOf("area" to Math.PI * r * r, "circumference" to 2 * Math.PI * r), "area=πr², circumference=2πr")
        }
        "trapezoid", "trapezium" -> {
            val a = jsonNum(o, "a"); val b = jsonNum(o, "b"); val h = jsonNum(o, "h", "height")
            if (a == null || b == null || h == null) JSONObject().put("ok", false).put("error", "a,b,h missing")
            else res(mapOf("area" to (a + b) * h / 2), "area=(a+b)×h/2")
        }
        "cuboid", "box" -> {
            val w = jsonNum(o, "w", "width"); val h = jsonNum(o, "h", "height"); val d = jsonNum(o, "d", "depth", "length")
            if (w == null || h == null || d == null) JSONObject().put("ok", false).put("error", "w,h,d missing")
            else res(mapOf("volume" to w * h * d, "surface" to 2 * (w * h + w * d + h * d)), "V=whd, S=2(wh+wd+hd)")
        }
        "cube" -> {
            val a = jsonNum(o, "a", "side") ?: return JSONObject().put("ok", false).put("error", "side missing")
            res(mapOf("volume" to a * a * a, "surface" to 6 * a * a), "V=a³, S=6a²")
        }
        "cylinder" -> {
            val r = jsonNum(o, "r", "radius"); val h = jsonNum(o, "h", "height")
            if (r == null || h == null) JSONObject().put("ok", false).put("error", "r,h missing")
            else res(mapOf("volume" to Math.PI * r * r * h, "surface" to 2 * Math.PI * r * (r + h)), "V=πr²h, S=2πr(r+h)")
        }
        "cone" -> {
            val r = jsonNum(o, "r", "radius"); val h = jsonNum(o, "h", "height")
            if (r == null || h == null) JSONObject().put("ok", false).put("error", "r,h missing")
            else res(mapOf("volume" to Math.PI * r * r * h / 3, "surface" to Math.PI * r * (r + sqrt(r * r + h * h))), "V=πr²h/3, S=πr(r+√(r²+h²))")
        }
        "sphere" -> {
            val r = jsonNum(o, "r", "radius") ?: return JSONObject().put("ok", false).put("error", "radius missing")
            res(mapOf("volume" to 4.0 / 3.0 * Math.PI * r.pow(3), "surface" to 4 * Math.PI * r * r), "V=4πr³/3, S=4πr²")
        }
        else -> JSONObject().put("ok", false).put("error", "unknown shape")
    }
}

internal fun statsResult(modeRaw: String, values: List<Double>): JSONObject {
    if (values.isEmpty()) return JSONObject().put("ok", false).put("error", "no values")
    val mode = modeRaw.trim().lowercase()
    val sorted = values.sorted()
    val n = values.size
    val mean = values.sum() / n
    fun variance(): Double = values.sumOf { (it - mean) * (it - mean) } / n
    val median = if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
    val result = JSONObject().put("ok", true).put("count", n)
        .put("sum", CalcEngine.format(values.sum()))
        .put("mean", CalcEngine.format(mean))
        .put("median", CalcEngine.format(median))
        .put("min", CalcEngine.format(sorted.first()))
        .put("max", CalcEngine.format(sorted.last()))
        .put("range", CalcEngine.format(sorted.last() - sorted.first()))
        .put("variance", CalcEngine.format(variance()))
        .put("stddev", CalcEngine.format(sqrt(variance())))
    if (mode.isNotBlank()) result.put("requested", mode)
    return result
}

internal fun exportConversationPdf(context: Context, title: String, messages: List<AiMessage>): File? = runCatching {
    val doc = PdfDocument()
    val pageW = 595
    val pageH = 842
    val margin = 40f
    val paint = Paint().apply { isAntiAlias = true; textSize = 11f; color = 0xFF222222.toInt() }
    val titlePaint = Paint().apply { isAntiAlias = true; textSize = 18f; color = 0xFF111111.toInt(); isFakeBoldText = true }
    val rolePaint = Paint().apply { isAntiAlias = true; textSize = 10f; color = 0xFF1565C0.toInt(); isFakeBoldText = true }
    var page: PdfDocument.Page? = null
    var canvas: Canvas? = null
    var y = margin
    var pageNumber = 0
    fun newPage() {
        page?.let { doc.finishPage(it) }
        pageNumber += 1
        page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber).create())
        canvas = page!!.canvas
        y = margin
    }
    fun ensureSpace(h: Float) { if (y + h > pageH - margin) newPage() }
    fun drawWrapped(text: String, paint: Paint, x: Float, width: Float, lineHeight: Float) {
        text.split('\n').forEach { rawLine ->
            if (rawLine.isEmpty()) { ensureSpace(lineHeight); y += lineHeight; return@forEach }
            var line = rawLine
            while (line.isNotEmpty()) {
                var cut = line.length
                while (cut > 1 && paint.measureText(line.substring(0, cut)) > width) cut--
                ensureSpace(lineHeight)
                canvas?.drawText(line.substring(0, cut), x, y, paint)
                y += lineHeight
                line = line.substring(cut)
            }
        }
    }
    newPage()
    canvas?.drawText(prettyMath(title), margin, y + 18f, titlePaint)
    y += 34f
    messages.forEach { m ->
        val isUser = m.role == "user"
        drawWrapped(if (isUser) "You / 用户" else "AI", rolePaint, margin, pageW - margin * 2, 14f)
        y += 2f
        drawWrapped(prettyMath(m.display ?: m.content), paint, margin, pageW - margin * 2, 14f)
        y += 10f
    }
    page?.let { doc.finishPage(it) }
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "lumen_ai_report_${System.currentTimeMillis()}.pdf")
    file.outputStream().use { doc.writeTo(it) }
    doc.close()
    file
}.getOrNull()
