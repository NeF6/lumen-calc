package com.lumen.calc

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object CalcEngine {
    fun evaluate(raw: String, degrees: Boolean): Double {
        val src = raw
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("²", "^2")
            .replace("π", "pi")
            .replace(" ", "")
        if (src.isBlank()) return Double.NaN
        return Parser(src, degrees).parse()
    }

    fun format(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "Error"
        val cleaned = if (abs(value) < 1e-12) 0.0 else value
        val absV = abs(cleaned)
        if (absV != 0.0 && (absV >= 1e12 || absV < 1e-6)) {
            return String.format(Locale.US, "%.7E", cleaned).replace(".0000000E", "E")
        }
        val bd = BigDecimal.valueOf(cleaned).setScale(10, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }
}

private class Parser(private val s: String, private val degrees: Boolean) {
    private var i = 0

    fun parse(): Double {
        val v = expr()
        if (i != s.length) throw IllegalArgumentException("Unexpected input")
        return v
    }

    private fun peek(): Char = if (i < s.length) s[i] else '\u0000'

    private fun expr(): Double {
        var v = term()
        while (true) {
            when (peek()) {
                '+' -> { i++; v += term() }
                '-' -> { i++; v -= term() }
                else -> return v
            }
        }
    }

    private fun term(): Double {
        var v = unary()
        while (true) {
            when (peek()) {
                '*', '×' -> { i++; v *= unary() }
                '/', '÷' -> { i++; v /= unary() }
                else -> {
                    val c = peek()
                    if (c == '(' || c.isLetter() || c == 'π') v *= unary() else return v
                }
            }
        }
    }

    private fun unary(): Double {
        when (peek()) {
            '-' -> { i++; return -unary() }
            '+' -> { i++; return unary() }
        }
        return power()
    }

    private fun power(): Double {
        val base = postfix()
        if (peek() == '^') {
            i++
            return base.pow(unary())
        }
        return base
    }

    private fun postfix(): Double {
        var v = primary()
        while (true) {
            when (peek()) {
                '!' -> { i++; v = factorial(v) }
                '%' -> { i++; v /= 100.0 }
                else -> return v
            }
        }
    }

    private fun primary(): Double {
        val c = peek()
        return when {
            c == '(' -> { i++; val v = expr(); expect(')'); v }
            c.isDigit() || c == '.' -> number()
            c.isLetter() || c == 'π' -> name()
            else -> throw IllegalArgumentException("Unexpected input")
        }
    }

    private fun number(): Double {
        val start = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        // Scientific notation (e.g. 1.5E10), but not the constant e
        if (i < s.length && (s[i] == 'E' || s[i] == 'e')) {
            val save = i
            i++
            if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
            val digitsStart = i
            while (i < s.length && s[i].isDigit()) i++
            if (i == digitsStart) i = save
        }
        return s.substring(start, i).toDouble()
    }

    private fun name(): Double {
        if (peek() == 'π') { i++; return PI }
        val start = i
        while (i < s.length && s[i].isLetter()) i++
        val n = s.substring(start, i).lowercase()
        when (n) {
            "pi" -> return PI
            "e" -> return E
        }
        if (peek() != '(') throw IllegalArgumentException("Unknown name")
        i++
        val a = expr()
        expect(')')
        return when (n) {
            "sin" -> sin(ang(a))
            "cos" -> cos(ang(a))
            "tan" -> tan(ang(a))
            "asin" -> deg(asin(a))
            "acos" -> deg(acos(a))
            "atan" -> deg(atan(a))
            "sqrt" -> sqrt(a)
            "abs" -> abs(a)
            "ln" -> ln(a)
            "log" -> log10(a)
            else -> throw IllegalArgumentException("Unknown function")
        }
    }

    private fun ang(x: Double): Double = if (degrees) Math.toRadians(x) else x
    private fun deg(x: Double): Double = if (degrees) Math.toDegrees(x) else x

    private fun expect(c: Char) {
        if (peek() != c) throw IllegalArgumentException("Expected $c")
        i++
    }

    private fun factorial(v: Double): Double {
        if (v < 0 || v > 170 || v != floor(v)) throw IllegalArgumentException("Bad factorial")
        var r = 1.0
        var k = 2
        while (k <= v.toInt()) { r *= k; k++ }
        return r
    }
}

enum class PresetCategory { PLANE, SOLID, MORE }

data class PresetField(val key: String, val en: String, val zh: String)

data class Preset(
    val id: String,
    val titleEn: String,
    val titleZh: String,
    val formula: String,
    val category: PresetCategory,
    val fields: List<PresetField>,
    val unit: String,
    val compute: (List<Double>, Double) -> Double,
)

val PRESETS: List<Preset> = listOf(
    Preset("circle_area", "Circle · area", "圆 · 面积", "A = π r²", PresetCategory.PLANE,
        listOf(PresetField("r", "Radius r", "半径 r")), "u²") { v, pi -> pi * v[0] * v[0] },
    Preset("circle_len", "Circle · circumference", "圆 · 周长", "C = 2 π r", PresetCategory.PLANE,
        listOf(PresetField("r", "Radius r", "半径 r")), "u") { v, pi -> 2 * pi * v[0] },
    Preset("square", "Square · area", "正方形 · 面积", "A = a²", PresetCategory.PLANE,
        listOf(PresetField("a", "Side a", "边长 a")), "u²") { v, pi -> v[0] * v[0] },
    Preset("rect", "Rectangle · area", "长方形 · 面积", "A = a × b", PresetCategory.PLANE,
        listOf(PresetField("a", "Width a", "宽 a"), PresetField("b", "Height b", "高 b")), "u²") { v, pi -> v[0] * v[1] },
    Preset("triangle", "Triangle · area", "三角形 · 面积", "A = ½ × b × h", PresetCategory.PLANE,
        listOf(PresetField("b", "Base b", "底 b"), PresetField("h", "Height h", "高 h")), "u²") { v, pi -> 0.5 * v[0] * v[1] },
    Preset("trapezoid", "Trapezoid · area", "梯形 · 面积", "A = (a + b) × h ÷ 2", PresetCategory.PLANE,
        listOf(PresetField("a", "Top a", "上底 a"), PresetField("b", "Bottom b", "下底 b"), PresetField("h", "Height h", "高 h")), "u²") { v, pi -> (v[0] + v[1]) * v[2] / 2 },
    Preset("parallelogram", "Parallelogram · area", "平行四边形 · 面积", "A = a × h", PresetCategory.PLANE,
        listOf(PresetField("a", "Base a", "底 a"), PresetField("h", "Height h", "高 h")), "u²") { v, pi -> v[0] * v[1] },
    Preset("sphere_v", "Sphere · volume", "球 · 体积", "V = 4/3 π r³", PresetCategory.SOLID,
        listOf(PresetField("r", "Radius r", "半径 r")), "u³") { v, pi -> 4.0 / 3.0 * pi * v[0] * v[0] * v[0] },
    Preset("sphere_s", "Sphere · surface", "球 · 表面积", "S = 4 π r²", PresetCategory.SOLID,
        listOf(PresetField("r", "Radius r", "半径 r")), "u²") { v, pi -> 4 * pi * v[0] * v[0] },
    Preset("cylinder_v", "Cylinder · volume", "圆柱体 · 体积", "V = π r² h", PresetCategory.SOLID,
        listOf(PresetField("r", "Radius r", "半径 r"), PresetField("h", "Height h", "高 h")), "u³") { v, pi -> pi * v[0] * v[0] * v[1] },
    Preset("cylinder_s", "Cylinder · surface", "圆柱体 · 表面积", "S = 2 π r (r + h)", PresetCategory.SOLID,
        listOf(PresetField("r", "Radius r", "半径 r"), PresetField("h", "Height h", "高 h")), "u²") { v, pi -> 2 * pi * v[0] * (v[0] + v[1]) },
    Preset("cone_v", "Cone · volume", "圆锥 · 体积", "V = ⅓ π r² h", PresetCategory.SOLID,
        listOf(PresetField("r", "Radius r", "半径 r"), PresetField("h", "Height h", "高 h")), "u³") { v, pi -> pi * v[0] * v[0] * v[1] / 3 },
    Preset("cone_l", "Cone · lateral area", "圆锥 · 侧面积", "S = π r l", PresetCategory.SOLID,
        listOf(PresetField("r", "Radius r", "半径 r"), PresetField("l", "Slant l", "母线 l")), "u²") { v, pi -> pi * v[0] * v[1] },
    Preset("cube_v", "Cube · volume", "正方体 · 体积", "V = a³", PresetCategory.SOLID,
        listOf(PresetField("a", "Edge a", "棱长 a")), "u³") { v, pi -> v[0] * v[0] * v[0] },
    Preset("prism_v", "Prism · volume", "长方体 · 体积", "V = a × b × h", PresetCategory.SOLID,
        listOf(PresetField("a", "Length a", "长 a"), PresetField("b", "Width b", "宽 b"), PresetField("h", "Height h", "高 h")), "u³") { v, pi -> v[0] * v[1] * v[2] },
    Preset("prism_s", "Prism · surface", "长方体 · 表面积", "S = 2 (ab + ah + bh)", PresetCategory.SOLID,
        listOf(PresetField("a", "Length a", "长 a"), PresetField("b", "Width b", "宽 b"), PresetField("h", "Height h", "高 h")), "u²") { v, pi -> 2 * (v[0] * v[1] + v[0] * v[2] + v[1] * v[2]) },
    Preset("pyth", "Pythagoras · hypotenuse", "勾股定理 · 斜边", "c = √(a² + b²)", PresetCategory.MORE,
        listOf(PresetField("a", "Leg a", "直角边 a"), PresetField("b", "Leg b", "直角边 b")), "u") { v, _ -> sqrt(v[0] * v[0] + v[1] * v[1]) },
    Preset("sector", "Sector · area", "扇形 · 面积", "A = π r² θ / 360", PresetCategory.MORE,
        listOf(PresetField("r", "Radius r", "半径 r"), PresetField("t", "Angle θ (°)", "圆心角 θ (°)")), "u²") { v, pi -> pi * v[0] * v[0] * v[1] / 360 },
    Preset("tri_angle", "Triangle · third angle", "三角形 · 求第三角", "C = 180° − A − B", PresetCategory.MORE,
        listOf(PresetField("a", "Angle A (°)", "角 A (°)"), PresetField("b", "Angle B (°)", "角 B (°)")), "°") { v, _ -> 180.0 - v[0] - v[1] },
    Preset("percent", "Percentage of a number", "百分数 · 求值", "x × p%", PresetCategory.MORE,
        listOf(PresetField("p", "Percent p", "百分数 p"), PresetField("x", "Number x", "数值 x")), "") { v, _ -> v[1] * v[0] / 100 },
    Preset("discount", "Discount price", "折扣 · 折后价", "P × (1 − d/100)", PresetCategory.MORE,
        listOf(PresetField("p", "Price", "原价"), PresetField("d", "Discount %", "折扣 %")), "") { v, _ -> v[0] * (1 - v[1] / 100) },
    Preset("interest", "Simple interest", "单利 · 利息", "I = P × r% × t", PresetCategory.MORE,
        listOf(PresetField("p", "Principal P", "本金 P"), PresetField("r", "Rate r%", "年利率 r%"), PresetField("t", "Years t", "年数 t")), "") { v, _ -> v[0] * v[1] * v[2] / 100 },
    Preset("bmi", "BMI", "身体质量指数", "BMI = w / h²", PresetCategory.MORE,
        listOf(PresetField("w", "Weight (kg)", "体重 (kg)"), PresetField("h", "Height (m)", "身高 (m)")), "") { v, _ -> v[0] / (v[1] * v[1]) },
    Preset("tip_split", "Tip & split", "小费与分账", "P (1 + t%) / n", PresetCategory.MORE,
        listOf(PresetField("p", "Bill P", "账单 P"), PresetField("t", "Tip %", "小费 %"), PresetField("n", "People n", "人数 n")), "") { v, _ ->
            if (v[2] == 0.0) Double.NaN else v[0] * (1 + v[1] / 100) / v[2]
        },
    Preset("unit_price", "Unit price", "单价", "price / qty", PresetCategory.MORE,
        listOf(PresetField("p", "Total price", "总价"), PresetField("q", "Quantity", "数量")), "") { v, _ ->
            if (v[1] == 0.0) Double.NaN else v[0] / v[1]
        },
)

val PI_PRECISION_OPTIONS = listOf(2, 3, 4, 5, 6, 8, 10, 15)

fun piValue(digits: Int): Double {
    val d = digits.coerceIn(0, 15)
    return if (d >= 15) PI else String.format(Locale.US, "%.${d}f", PI).toDouble()
}

fun piChipLabel(digits: Int, fullLabel: String): String {
    val d = digits.coerceIn(0, 15)
    return if (d >= 15) fullLabel else String.format(Locale.US, "%.${d}f", PI)
}

data class UnitDef(
    val id: String,
    val en: String,
    val zh: String,
    val toBase: (Double) -> Double,
    val fromBase: (Double) -> Double,
)

data class UnitCategory(
    val id: String,
    val en: String,
    val zh: String,
    val units: List<UnitDef>,
)

private fun lin(id: String, zh: String, factor: Double) =
    UnitDef(id, id, zh, { it * factor }, { it / factor })

val UNIT_CATEGORIES: List<UnitCategory> = listOf(
    UnitCategory("length", "Length", "长度", listOf(
        lin("m", "米", 1.0), lin("km", "千米", 1000.0), lin("cm", "厘米", 0.01), lin("mm", "毫米", 0.001),
        lin("in", "英寸", 0.0254), lin("ft", "英尺", 0.3048), lin("yd", "码", 0.9144), lin("mi", "英里", 1609.344),
    )),
    UnitCategory("area", "Area", "面积", listOf(
        lin("m²", "平方米", 1.0), lin("km²", "平方千米", 1_000_000.0), lin("cm²", "平方厘米", 0.0001),
        lin("ha", "公顷", 10000.0), lin("ft²", "平方英尺", 0.09290304), lin("in²", "平方英寸", 0.00064516), lin("acre", "英亩", 4046.8564224),
    )),
    UnitCategory("volume", "Volume", "体积", listOf(
        lin("L", "升", 1.0), lin("mL", "毫升", 0.001), lin("m³", "立方米", 1000.0), lin("cm³", "立方厘米", 0.001),
        lin("gal", "加仑(美)", 3.785411784), lin("ft³", "立方英尺", 28.316846592), lin("cup", "杯", 0.2365882365),
    )),
    UnitCategory("mass", "Mass", "质量", listOf(
        lin("kg", "千克", 1.0), lin("g", "克", 0.001), lin("mg", "毫克", 1e-6), lin("t", "吨", 1000.0),
        lin("lb", "磅", 0.45359237), lin("oz", "盎司", 0.028349523125),
    )),
    UnitCategory("data", "Data", "数据大小", listOf(
        lin("B", "字节", 1.0), lin("KB", "千字节", 1024.0), lin("MB", "兆字节", 1_048_576.0),
        lin("GB", "吉字节", 1_073_741_824.0), lin("TB", "太字节", 1_099_511_627_776.0),
    )),
    UnitCategory("temp", "Temperature", "温度", listOf(
        UnitDef("°C", "°C", "摄氏度", { it + 273.15 }, { it - 273.15 }),
        UnitDef("°F", "°F", "华氏度", { (it - 32) * 5 / 9 + 273.15 }, { (it - 273.15) * 9 / 5 + 32 }),
        UnitDef("K", "K", "开尔文", { it }, { it }),
    )),
)

fun convertUnit(cat: UnitCategory, from: Int, to: Int, value: Double): Double =
    cat.units[to].fromBase(cat.units[from].toBase(value))

/* ------------------------------------------------------------------ */
/*  Notepad-style text calculator                                      */
/* ------------------------------------------------------------------ */

object TextCalc {
    private val varDef = Regex("^([A-Za-z_][A-Za-z0-9_]*)\\s*=\\s*(.+)$")
    private val pctOff = Regex("^([0-9.]+)\\s*%\\s*off\\s+(.+)$")
    private val pctOf = Regex("^([0-9.]+)\\s*%\\s*of\\s+(.+)$")
    private val todayPlus = Regex("^today\\s*([+-])\\s*(\\d+)\\s*days?$")
    private val daysAgo = Regex("^(\\d+)\\s*days?\\s*ago$")
    private val daysUntil = Regex("^days?\\s*until\\s+(\\d{4}-\\d{2}-\\d{2})$")
    private val ident = Regex("[A-Za-z_][A-Za-z0-9_]*")
    private val functionNames = setOf("sin", "cos", "tan", "asin", "acos", "atan", "sqrt", "abs", "ln", "log", "pi", "e")
    private val dateFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

    fun evaluateLines(text: String): List<String> {
        val vars = mutableMapOf<String, Double>()
        return text.lines().map { raw ->
            val line = raw.trim()
            when {
                line.isEmpty() -> ""
                line.startsWith("#") || line.startsWith("//") -> ""
                else -> evalLine(line, vars)
            }
        }
    }

    private fun evalLine(line: String, vars: MutableMap<String, Double>): String {
        varDef.matchEntire(line)?.let { m ->
            val name = m.groupValues[1]
            val value = evalExpr(m.groupValues[2], vars)
            if (value != null) {
                vars[name] = value
                return "$name = ${CalcEngine.format(value)}"
            }
            return "?"
        }
        pctOff.matchEntire(line)?.let { m ->
            val p = m.groupValues[1].toDoubleOrNull()
            val base = evalExpr(m.groupValues[2], vars)
            if (p != null && base != null) return CalcEngine.format(base * (1 - p / 100))
            return "?"
        }
        pctOf.matchEntire(line)?.let { m ->
            val p = m.groupValues[1].toDoubleOrNull()
            val base = evalExpr(m.groupValues[2], vars)
            if (p != null && base != null) return CalcEngine.format(base * p / 100)
            return "?"
        }
        todayPlus.matchEntire(line)?.let { m ->
            val sign = if (m.groupValues[1] == "-") -1 else 1
            val n = m.groupValues[2].toIntOrNull() ?: return "?"
            val c = java.util.Calendar.getInstance()
            c.add(java.util.Calendar.DAY_OF_YEAR, sign * n)
            return dateFmt.format(c.time)
        }
        daysAgo.matchEntire(line)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return "?"
            val c = java.util.Calendar.getInstance()
            c.add(java.util.Calendar.DAY_OF_YEAR, -n)
            return dateFmt.format(c.time)
        }
        daysUntil.matchEntire(line)?.let { m ->
            return try {
                val target = dateFmt.parse(m.groupValues[1])
                val today = java.util.Calendar.getInstance()
                val t0 = java.util.Calendar.getInstance().apply { timeInMillis = today.timeInMillis }
                t0.set(java.util.Calendar.HOUR_OF_DAY, 0); t0.set(java.util.Calendar.MINUTE, 0); t0.set(java.util.Calendar.SECOND, 0); t0.set(java.util.Calendar.MILLISECOND, 0)
                val d0 = t0.timeInMillis
                val t1 = java.util.Calendar.getInstance().apply { timeInMillis = target!!.time }
                t1.set(java.util.Calendar.HOUR_OF_DAY, 0); t1.set(java.util.Calendar.MINUTE, 0); t1.set(java.util.Calendar.SECOND, 0); t1.set(java.util.Calendar.MILLISECOND, 0)
                ((t1.timeInMillis - d0) / 86_400_000L).toString()
            } catch (_: Exception) {
                "?"
            }
        }
        return evalExpr(line, vars)?.let { CalcEngine.format(it) } ?: "?"
    }

    private fun evalExpr(raw: String, vars: Map<String, Double>): Double? {
        var expr = raw.replace("×", "*").replace("÷", "/").replace("−", "-")
        expr = ident.replace(expr) { m ->
            val name = m.value
            val lower = name.lowercase()
            if (lower in functionNames) name
            else vars[name]?.let { it.toString() } ?: name
        }
        return runCatching { CalcEngine.evaluate(expr, degrees = false) }.getOrNull()
    }
}

/* ------------------------------------------------------------------ */
/*  Function graph / programmer / alternate results                    */
/* ------------------------------------------------------------------ */

fun evalFunction(exprRaw: String, x: Double): Double? {
    val cleaned = exprRaw.trim()
        .removePrefix("y=").removePrefix("y =").trim()
        .replace("×", "*").replace("÷", "/").replace("−", "-")
        .replace('[', '(').replace(']', ')').replace('{', '(').replace('}', ')')
    val withX = Regex("(?<![A-Za-z0-9_])x(?![A-Za-z0-9_])").replace(cleaned) { "(" + x + ")" }
    return runCatching { CalcEngine.evaluate(withX, degrees = true) }.getOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
}


/**
 * Sample a curve with bisection at domain boundaries / invalid points, so that
 * curves with sqrt / log domains end exactly at the boundary and do not jitter
 * or leave gaps while panning/zooming.
 */
fun curveSegments(
    expr: String,
    xFrom: Double,
    xTo: Double,
    step: Double,
    maxJump: Double = 1e5,
): List<List<Pair<Double, Double>>> {
    if (xTo <= xFrom || step <= 0.0) return emptyList()
    val segments = mutableListOf<List<Pair<Double, Double>>>()
    var current = mutableListOf<Pair<Double, Double>>()
    fun valid(v: Double?): Boolean = v != null && !v.isNaN() && !v.isInfinite()
    var prevX = xFrom
    var prevY = evalFunction(expr, prevX)
    var x = xFrom + step
    while (x <= xTo + step * 0.001) {
        val y = evalFunction(expr, x)
        val pv = valid(prevY)
        val v = valid(y)
        if (pv && v) {
            val yy = y!!
            if (kotlin.math.abs(yy - prevY!!) > maxJump) {
                if (current.isNotEmpty()) {
                    segments.add(current)
                    current = mutableListOf()
                }
                current.add(x to yy)
            } else {
                if (current.isEmpty()) current.add(prevX to prevY!!)
                current.add(x to yy)
            }
        } else if (pv && !v) {
            var lo = prevX
            var hi = x
            var bestY = prevY!!
            repeat(20) {
                val mid = (lo + hi) / 2
                val my = evalFunction(expr, mid)
                if (valid(my)) {
                    lo = mid
                    bestY = my!!
                } else hi = mid
            }
            if (current.isEmpty()) current.add(prevX to prevY)
            current.add(lo to bestY)
            segments.add(current)
            current = mutableListOf()
        } else if (!pv && v) {
            var lo = prevX
            var hi = x
            var bestX = x
            var bestY = y!!
            repeat(20) {
                val mid = (lo + hi) / 2
                val my = evalFunction(expr, mid)
                if (valid(my)) {
                    hi = mid
                    bestX = mid
                    bestY = my!!
                } else lo = mid
            }
            current = mutableListOf(bestX to bestY, x to y!!)
        }
        prevX = x
        prevY = y
        x += step
    }
    if (current.isNotEmpty()) segments.add(current)
    return segments
}

fun rationalApprox(x: Double, maxDen: Int): Pair<Int, Int>? {
    if (x.isNaN() || x.isInfinite()) return null
    var sign = 1
    var v = x
    if (v < 0) { sign = -1; v = -v }
    var h1 = 1; var h0 = 0
    var k1 = 0; var k0 = 1
    var b = v
    repeat(20) {
        val a = kotlin.math.floor(b).toInt()
        val h2 = a * h1 + h0
        val k2 = a * k1 + k0
        if (k2 > maxDen) return Pair(sign * h1, k1)
        h0 = h1; h1 = h2; k0 = k1; k1 = k2
        val frac = b - a
        if (frac < 1e-12) return Pair(sign * h1, k1)
        b = 1.0 / frac
    }
    return Pair(sign * h1, k1)
}

fun altResults(value: Double): List<String> {
    if (value.isNaN() || value.isInfinite() || value == 0.0) return emptyList()
    val out = mutableListOf<String>()
    val ratio = value / PI
    val pr = rationalApprox(ratio, 12)
    if (pr != null && pr.second in 1..12 && pr.first != 0 && kotlin.math.abs(pr.first.toDouble() / pr.second - ratio) < 1e-6) {
        val num = when (pr.first) { 1 -> "π"; -1 -> "-π"; else -> "${pr.first}π" }
        out.add(if (pr.second == 1) num else "$num/${pr.second}")
    }
    val fr = rationalApprox(value, 10000)
    if (fr != null && fr.second > 1 && kotlin.math.abs(fr.first.toDouble() / fr.second - value) < 1e-6) {
        out.add("${fr.first}/${fr.second}")
    }
    return out
}

fun formatBase(value: Long, base: Int): String = when (base) {
    16 -> value.toString(16).uppercase()
    8 -> value.toString(8)
    2 -> value.toString(2)
    else -> value.toString(10)
}

fun parseNumberAuto(text: String): Long? {
    val t = text.trim().replace(" ", "").replace(",", "").replace("_", "")
    if (t.isEmpty()) return null
    return runCatching {
        when {
            t.startsWith("0x", true) -> t.substring(2).toLong(16)
            t.startsWith("0b", true) -> t.substring(2).toLong(2)
            t.startsWith("0o", true) -> t.substring(2).toLong(8)
            else -> t.toLongOrNull() ?: t.toDouble().toLong()
        }
    }.getOrNull()
}


/** Substitute parameters a and b (as standalone identifiers) into an expression. */
fun substituteParams(expr: String, a: Double, b: Double): String {
    val withA = Regex("(?<![A-Za-z0-9_])a(?![A-Za-z0-9_])").replace(expr) { "(" + a + ")" }
    return Regex("(?<![A-Za-z0-9_])b(?![A-Za-z0-9_])").replace(withA) { "(" + b + ")" }
}

fun evalFunctionParams(exprRaw: String, x: Double, a: Double, b: Double): Double? =
    evalFunction(substituteParams(exprRaw, a, b), x)

fun numericDerivative(exprRaw: String, x: Double, a: Double = 1.0, b: Double = 1.0): Double? {
    val h = 1e-5
    val y1 = evalFunctionParams(exprRaw, x + h, a, b) ?: return null
    val y0 = evalFunctionParams(exprRaw, x - h, a, b) ?: return null
    val d = (y1 - y0) / (2 * h)
    return d.takeIf { !it.isNaN() && !it.isInfinite() }
}

fun numericIntegral(exprRaw: String, from: Double, to: Double, a: Double = 1.0, b: Double = 1.0): Double? {
    if (to == from) return 0.0
    val steps = 1200
    val h = (to - from) / steps
    var sum = 0.0
    var prev = evalFunctionParams(exprRaw, from, a, b) ?: return null
    for (i in 1..steps) {
        val x = from + h * i
        val cur = evalFunctionParams(exprRaw, x, a, b) ?: return null
        sum += (prev + cur) / 2.0 * h
        prev = cur
    }
    return sum.takeIf { !it.isNaN() && !it.isInfinite() }
}

/** Local extrema as (x, y) pairs, found by sign changes of the numeric derivative. */
fun findExtrema(exprRaw: String, a: Double = 1.0, b: Double = 1.0, from: Double = -10.0, to: Double = 10.0): List<Pair<Double, Double>> {
    val result = mutableListOf<Pair<Double, Double>>()
    val steps = 600
    val h = (to - from) / steps
    var prevX = from
    var prevD = numericDerivative(exprRaw, prevX, a, b)
    for (i in 1..steps) {
        val x = from + h * i
        val d = numericDerivative(exprRaw, x, a, b)
        if (prevD != null && d != null && prevD != 0.0 && d != 0.0 && (prevD > 0) != (d > 0)) {
            var lo = prevX
            var hi = x
            repeat(20) {
                val mid = (lo + hi) / 2
                val dm = numericDerivative(exprRaw, mid, a, b)
                if (dm == null) return@repeat
                if ((prevD > 0) == (dm > 0)) lo = mid else hi = mid
            }
            val ex = (lo + hi) / 2
            evalFunctionParams(exprRaw, ex, a, b)?.let { ey -> result.add(ex to ey) }
        }
        prevX = x
        prevD = d
    }
    return result
}

fun findIntersections(expr1: String, expr2: String, a: Double = 1.0, b: Double = 1.0, from: Double = -10.0, to: Double = 10.0): List<Double> {
    val result = mutableListOf<Double>()
    fun diff(x: Double): Double? {
        val y1 = evalFunctionParams(expr1, x, a, b) ?: return null
        val y2 = evalFunctionParams(expr2, x, a, b) ?: return null
        return y1 - y2
    }
    val steps = 600
    val h = (to - from) / steps
    var prevX = from
    var prevD = diff(prevX)
    for (i in 1..steps) {
        val x = from + h * i
        val d = diff(x)
        if (prevD != null && d != null && (prevD == 0.0 || (prevD > 0) != (d > 0))) {
            var lo = prevX
            var hi = x
            repeat(20) {
                val mid = (lo + hi) / 2
                val dm = diff(mid) ?: return@repeat
                if ((prevD > 0) == (dm > 0)) lo = mid else hi = mid
            }
            result.add((lo + hi) / 2)
        }
        prevX = x
        prevD = d
    }
    return result
}
