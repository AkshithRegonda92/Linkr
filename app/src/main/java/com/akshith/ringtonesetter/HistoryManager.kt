package com.akshith.ringtonesetter

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class HistoryItem(
    val id: String,
    val name: String,
    val filePath: String,
    val durationMs: Long,
    val timestamp: Long
)

object HistoryManager {
    private const val PREFS_NAME = "ringtone_history"
    private const val KEY_ITEMS = "items"
    private const val MAX_ITEMS = 15

    fun getHistory(context: Context): List<HistoryItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ITEMS, "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val result = mutableListOf<HistoryItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val path = obj.optString("filePath")
            if (path.isNotEmpty() && File(path).exists()) {
                result.add(
                    HistoryItem(
                        id = obj.optString("id"),
                        name = obj.optString("name"),
                        filePath = path,
                        durationMs = obj.optLong("durationMs", 0L),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
        }
        return result.sortedByDescending { it.timestamp }
    }

    fun addHistoryItem(context: Context, sourceFile: File, name: String, durationMs: Long) {
        if (!sourceFile.exists()) return
        val dir = File(context.filesDir, "history").apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val destFile = File(dir, "$id.m4a")
        sourceFile.copyTo(destFile, overwrite = true)

        val current = getHistory(context).toMutableList()
        current.add(
            0,
            HistoryItem(
                id = id,
                name = name,
                filePath = destFile.absolutePath,
                durationMs = durationMs,
                timestamp = System.currentTimeMillis()
            )
        )

        // Trim oldest items beyond MAX_ITEMS and delete their files
        val trimmed = current.take(MAX_ITEMS)
        current.drop(MAX_ITEMS).forEach { File(it.filePath).delete() }
        saveHistory(context, trimmed)
    }

    fun deleteHistoryItem(context: Context, id: String) {
        val current = getHistory(context)
        current.find { it.id == id }?.let { File(it.filePath).delete() }
        saveHistory(context, current.filterNot { it.id == id })
    }

    fun clearAllHistory(context: Context) {
        File(context.filesDir, "history").deleteRecursively()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ITEMS)
            .apply()
    }

    fun getHistorySizeBytes(context: Context): Long {
        return folderSize(File(context.filesDir, "history"))
    }

    fun getCacheSizeBytes(context: Context): Long {
        return folderSize(context.cacheDir)
    }

    fun clearAppCache(context: Context) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }

    private fun saveHistory(context: Context, items: List<HistoryItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("filePath", item.filePath)
                    put("durationMs", item.durationMs)
                    put("timestamp", item.timestamp)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }
}
