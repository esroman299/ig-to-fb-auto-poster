package com.example.igtofb

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object LocalHistoryStore {
    private const val FILE_NAME = "post_history.json"
    private const val MAX_ITEMS = 100

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    @Synchronized
    fun readAll(context: Context): JSONArray {
        val file = storeFile(context)
        if (!file.exists()) return JSONArray()
        return try {
            JSONArray(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            JSONArray()
        }
    }

    @Synchronized
    fun isDuplicate(context: Context, igKey: String): Boolean {
        if (igKey.isBlank()) return false
        val items = readAll(context)
        for (i in 0 until items.length()) {
            val obj = items.getJSONObject(i)
            if (obj.optString("ig_key") == igKey && obj.optString("status") == "POSTED") {
                return true
            }
        }
        return false
    }

    @Synchronized
    fun record(
        context: Context,
        igKey: String,
        caption: String,
        status: String,
        note: String = ""
    ) {
        val current = readAll(context)
        val entry = JSONObject()
            .put("ig_key", igKey)
            .put("title", caption.lineSequence().firstOrNull().orEmpty().take(90))
            .put("status", status)
            .put("note", note)
            .put("timestamp", System.currentTimeMillis())

        val updated = JSONArray().put(entry)
        val limit = minOf(current.length(), MAX_ITEMS - 1)
        for (i in 0 until limit) {
            updated.put(current.getJSONObject(i))
        }
        storeFile(context).writeText(updated.toString(), Charsets.UTF_8)
    }

    fun normalizeInstagramKey(url: String): String {
        val match = Regex("""instagram\.com/(?:reel|reels|p|tv)/([A-Za-z0-9_-]+)""")
            .find(url)
        return match?.groupValues?.get(1) ?: url.substringBefore("?").trim()
    }
}
