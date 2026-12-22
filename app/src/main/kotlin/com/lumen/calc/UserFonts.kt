package com.lumen.calc

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local storage for user-imported font files.
 * Font files live in app-private storage (`filesDir/user_fonts`) and metadata in `lumen_user_fonts`
 * (intentionally not part of the JSON backup, since font binaries are not backed up).
 */
internal class UserFontStore(context: Context) {
    private val appContext = context.applicationContext
    private val sp = appContext.getSharedPreferences("lumen_user_fonts", Context.MODE_PRIVATE)
    private val dir = File(appContext.filesDir, "user_fonts")
    private val trashDir = File(appContext.filesDir, "user_fonts_trash")

    init {
        purgeOldTrash()
    }

    fun load(): List<FontChoice> {
        purgeOldTrash()
        val raw = sp.getString("fonts", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        val out = mutableListOf<FontChoice>()
        var changed = false
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            val name = o.optString("name")
            val fileName = o.optString("file")
            val file = File(dir, fileName)
            if (id.isNotBlank() && file.isFile) {
                out.add(FontChoice(id = id, name = name.ifBlank { "Custom font" }, res = -1, filePath = file.absolutePath))
            } else {
                changed = true
            }
        }
        if (changed) save(out)
        return out
    }

    private fun save(list: List<FontChoice>) {
        val arr = JSONArray()
        list.forEach { c ->
            val path = c.filePath ?: return@forEach
            arr.put(JSONObject().put("id", c.id).put("name", c.name).put("file", File(path).name))
        }
        sp.edit().putString("fonts", arr.toString()).apply()
    }

    /**
     * Copies [uri] into app storage and validates it with [Typeface.createFromFile].
     * Throws on failure; partial files are removed.
     */
    fun import(uri: Uri): FontChoice {
        dir.mkdirs()
        val displayName = queryDisplayName(uri)
        val ext = displayName.substringAfterLast('.', "ttf").lowercase()
            .let { if (it == "otf" || it == "ttc") it else "ttf" }
        val baseName = displayName.substringBeforeLast('.').ifBlank { "Custom font" }.take(48)
        val id = "user_" + System.currentTimeMillis().toString(36)
        val file = File(dir, "$id.$ext")
        try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { out -> input.copyTo(out) }
            } ?: error("Cannot open the selected file")
            val maxBytes = 40L * 1024 * 1024
            if (file.length() <= 0L) error("The selected file is empty")
            if (file.length() > maxBytes) error("Font file is larger than 40 MB")
            // Reject files that do not even have a TrueType/OpenType header.
            if (!looksLikeFont(file)) error("Not a valid TTF/OTF font file")
            // Throws IllegalArgumentException for files that are not valid fonts.
            val typeface = Typeface.createFromFile(file)
            if (typeface == null) error("Not a valid font file")
            val list = load().toMutableList()
            val choice = FontChoice(id = id, name = baseName, res = -1, filePath = file.absolutePath)
            list.add(choice)
            save(list)
            return choice
        } catch (t: Throwable) {
            runCatching { file.delete() }
            throw t
        }
    }

    /** Moves the font file to a trash folder so the UI can undo within 10 seconds. */
    fun remove(choice: FontChoice): File? {
        val list = load().toMutableList()
        list.removeAll { it.id == choice.id }
        save(list)
        val src = File(choice.filePath ?: return null)
        if (!src.isFile) return null
        trashDir.mkdirs()
        val trash = File(trashDir, "${System.currentTimeMillis()}_${src.name}")
        return if (runCatching { src.renameTo(trash) }.getOrDefault(false)) {
            trash
        } else {
            runCatching { src.delete() }
            null
        }
    }

    fun restore(choice: FontChoice, trash: File) {
        dir.mkdirs()
        val dest = File(dir, File(choice.filePath ?: "font.ttf").name)
        if (runCatching { trash.renameTo(dest) }.getOrDefault(false)) {
            val list = load().toMutableList()
            if (list.none { it.id == choice.id }) {
                list.add(choice.copy(filePath = dest.absolutePath))
                save(list)
            }
        }
    }

    fun discard(trash: File?) {
        if (trash != null) runCatching { trash.delete() }
    }

    private fun looksLikeFont(file: File): Boolean {
        val header = ByteArray(4)
        val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(-1)
        if (read < 4) return false
        val signature = when {
            header[0].toInt() == 0 && header[1].toInt() == 1 && header[2].toInt() == 0 && header[3].toInt() == 0 -> "ttf"
            else -> String(header, Charsets.ISO_8859_1)
        }
        return signature in setOf("ttf", "OTTO", "true", "ttcf", "typ1")
    }

    private fun purgeOldTrash() {
        runCatching {
            val cutoff = System.currentTimeMillis() - 60_000L
            trashDir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) f.delete() }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val v = c.getString(0)
                    if (!v.isNullOrBlank()) return v
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "custom-font.ttf"
    }
}
