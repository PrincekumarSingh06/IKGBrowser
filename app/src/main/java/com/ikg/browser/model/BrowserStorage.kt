package com.ikg.browser.model

import android.content.Context
import android.content.SharedPreferences
import com.ikg.browser.R
import org.json.JSONArray
import org.json.JSONObject

/** Represents a saved bookmark or history visit. */
data class SavedEntry(
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Persistent SharedPreferences JSON storage for profile name, custom shortcuts,
 * bookmarks, and non-Incognito browsing history.
 */
class BrowserStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ikg_browser_storage", Context.MODE_PRIVATE)

    var profileName: String
        get() = prefs.getString(KEY_PROFILE_NAME, "PrincekumarSingh06") ?: "PrincekumarSingh06"
        set(value) {
            val clean = value.trim().ifEmpty { "PrincekumarSingh06" }
            prefs.edit().putString(KEY_PROFILE_NAME, clean).apply()
        }

    fun getCustomShortcuts(): MutableList<ShortcutItem> {
        val raw = prefs.getString(KEY_CUSTOM_SHORTCUTS, null) ?: return mutableListOf()
        val list = mutableListOf<ShortcutItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    ShortcutItem(
                        title = obj.getString("title"),
                        url = obj.getString("url"),
                        iconRes = R.drawable.ic_site_google,
                        isAddButton = false,
                        isCustom = true
                    )
                )
            }
        }
        return list
    }

    fun saveCustomShortcuts(items: List<ShortcutItem>) {
        val arr = JSONArray()
        items.filter { it.isCustom && !it.isAddButton }.forEach { item ->
            arr.put(JSONObject().apply {
                put("title", item.title)
                put("url", item.url)
            })
        }
        prefs.edit().putString(KEY_CUSTOM_SHORTCUTS, arr.toString()).apply()
    }

    fun getBookmarks(): MutableList<SavedEntry> = readEntries(KEY_BOOKMARKS)

    fun isBookmarked(url: String): Boolean {
        if (url.isBlank()) return false
        return getBookmarks().any { it.url.equals(url, ignoreCase = true) }
    }

    fun toggleBookmark(title: String, url: String): Boolean {
        if (url.isBlank()) return false
        val list = getBookmarks()
        val existingIdx = list.indexOfFirst { it.url.equals(url, ignoreCase = true) }
        val added = if (existingIdx >= 0) {
            list.removeAt(existingIdx)
            false
        } else {
            list.add(0, SavedEntry(title.ifBlank { url }, url))
            true
        }
        writeEntries(KEY_BOOKMARKS, list)
        return added
    }

    fun removeBookmark(url: String) {
        val list = getBookmarks().apply { removeAll { it.url.equals(url, ignoreCase = true) } }
        writeEntries(KEY_BOOKMARKS, list)
    }

    fun getHistory(): MutableList<SavedEntry> = readEntries(KEY_HISTORY)

    fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url == "about:blank") return
        val list = getHistory()
        list.removeAll { it.url.equals(url, ignoreCase = true) }
        list.add(0, SavedEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
        if (list.size > MAX_HISTORY) {
            writeEntries(KEY_HISTORY, list.take(MAX_HISTORY))
        } else {
            writeEntries(KEY_HISTORY, list)
        }
    }

    fun removeHistoryItem(url: String) {
        val list = getHistory().apply { removeAll { it.url.equals(url, ignoreCase = true) } }
        writeEntries(KEY_HISTORY, list)
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun readEntries(key: String): MutableList<SavedEntry> {
        val raw = prefs.getString(key, null) ?: return mutableListOf()
        val list = mutableListOf<SavedEntry>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    SavedEntry(
                        title = obj.optString("title", ""),
                        url = obj.optString("url", ""),
                        timestamp = obj.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
        }
        return list
    }

    private fun writeEntries(key: String, entries: List<SavedEntry>) {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(JSONObject().apply {
                put("title", entry.title)
                put("url", entry.url)
                put("ts", entry.timestamp)
            })
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    companion object {
        private const val KEY_PROFILE_NAME = "profile_name"
        private const val KEY_CUSTOM_SHORTCUTS = "custom_shortcuts"
        private const val KEY_BOOKMARKS = "bookmarks"
        private const val KEY_HISTORY = "history"
        private const val MAX_HISTORY = 100
    }
}
