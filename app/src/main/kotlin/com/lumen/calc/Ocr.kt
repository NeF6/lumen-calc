package com.lumen.calc

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

object Ocr {
    fun recognizeUri(
        context: Context,
        uri: Uri,
        onText: (String) -> Unit,
        onError: (String) -> Unit = {},
    ) {
        runCatching {
            val image = runCatching { InputImage.fromFilePath(context, uri) }.getOrElse {
                val bitmap = decodeBitmap(context, uri) ?: error("Could not read the image")
                InputImage.fromBitmap(bitmap, 0)
            }
            process(image, onText, onError)
        }.onFailure { onError(it.message ?: it.javaClass.simpleName) }
    }

    fun recognizeBitmap(
        bitmap: Bitmap,
        onText: (String) -> Unit,
        onError: (String) -> Unit = {},
    ) {
        runCatching {
            process(InputImage.fromBitmap(bitmap, 0), onText, onError)
        }.onFailure { onError(it.message ?: it.javaClass.simpleName) }
    }

    private fun process(image: InputImage, onText: (String) -> Unit, onError: (String) -> Unit) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                runCatching { onText(result.text) }.onFailure { onError(it.message ?: "Could not read the result") }
            }
            .addOnFailureListener { e -> onError(e.message ?: e.javaClass.simpleName) }
            .addOnCompleteListener { runCatching { recognizer.close() } }
    }

    private fun decodeBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.getOrNull()

    /**
     * Pick the most math-like line out of raw OCR text and normalise it into an
     * expression our parser understands. Returns null when nothing plausible is found.
     */
    fun extractExpression(text: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var best: String? = null
        var bestScore = -1
        for (raw in lines) {
            var line = raw
                .replace('×', '*').replace('✕', '*').replace('✖', '*')
                .replace('÷', '/').replace('−', '-').replace('–', '-').replace('—', '-').replace('−', '-')
                .replace('·', '*').replace('∙', '*').replace('⋅', '*')
                .replace('（', '(').replace('）', ')')
                .replace("²", "^2").replace("³", "^3")
                .replace(" ", "")
            line = line.replace(Regex("(?<=\\d)[xX](?=\\d)"), "*")
            line = line.replace(Regex("(?<=\\d)[xX](?=[(+\\-*/])"), "*")
            val expr = line.substringBefore('=').ifBlank { line.substringAfter('=') }
                .replace(Regex("[^0-9A-Za-z+\\-*/^().%]"), "")
            if (expr.isEmpty()) continue
            val digits = expr.count { it.isDigit() }
            val ops = expr.count { it in "+-*/^" }
            if (digits == 0 || ops == 0) continue
            val score = digits + ops * 2
            val valid = runCatching { CalcEngine.evaluate(expr, degrees = true) }.getOrNull()
                ?.let { !it.isNaN() && !it.isInfinite() } == true
            val total = score + if (valid) 100 else 0
            if (total > bestScore) {
                bestScore = total
                best = expr
            }
            if (valid) return expr
        }
        return best
    }
}
