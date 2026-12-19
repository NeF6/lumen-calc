package com.lumen.calc

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

object Ocr {
    fun recognizeUri(context: Context, uri: Uri, onText: (String) -> Unit) {
        runCatching {
            val image = InputImage.fromFilePath(context, uri)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                .process(image)
                .addOnSuccessListener { result -> onText(result.text) }
        }
    }

    fun recognizeBitmap(bitmap: Bitmap, onText: (String) -> Unit) {
        runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                .process(image)
                .addOnSuccessListener { result -> onText(result.text) }
        }
    }

    fun sanitizeExpression(text: String): String {
        val first = text.substringBefore('=').replace("\n", " ")
        return first.replace(Regex("[^0-9A-Za-z+\\-*/^().%×÷ ]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}
