package com.ikg.browser.model

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri

enum class SearchEngine(val label: String, val searchTemplate: String) {
    GOOGLE("Google", "https://www.google.com/search?q="),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    BING("Bing", "https://www.bing.com/search?q=")
}

/** Persistent preferences for IKGBrowser search and security options. */
class BrowserSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ikg_browser_prefs", Context.MODE_PRIVATE)

    var searchEngine: SearchEngine
        get() = SearchEngine.entries.firstOrNull {
            it.name == prefs.getString(KEY_SEARCH_ENGINE, SearchEngine.GOOGLE.name)
        } ?: SearchEngine.GOOGLE
        set(value) = prefs.edit().putString(KEY_SEARCH_ENGINE, value.name).apply()

    var enhancedSecurity: Boolean
        get() = prefs.getBoolean(KEY_ENHANCED_SECURITY, true)
        set(value) = prefs.edit().putBoolean(KEY_ENHANCED_SECURITY, value).apply()

    var javascriptEnabled: Boolean
        get() = prefs.getBoolean(KEY_JS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_JS_ENABLED, value).apply()

    var desktopMode: Boolean
        get() = prefs.getBoolean(KEY_DESKTOP_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_DESKTOP_MODE, value).apply()

    fun buildTargetUrl(rawInput: String, aiMode: Boolean): String {
        val trimmed = rawInput.trim()
        if (aiMode) {
            return "https://www.perplexity.ai/search?q=${Uri.encode(trimmed)}"
        }
        val looksLikeUrl = !trimmed.contains(' ') &&
            (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.contains('.'))

        if (looksLikeUrl) {
            val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return if (enhancedSecurity && withScheme.startsWith("http://", ignoreCase = true)) {
                "https://" + withScheme.substring(7)
            } else {
                withScheme
            }
        }
        return searchEngine.searchTemplate + Uri.encode(trimmed)
    }

    companion object {
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_ENHANCED_SECURITY = "enhanced_security"
        private const val KEY_JS_ENABLED = "js_enabled"
        private const val KEY_DESKTOP_MODE = "desktop_mode"
    }
}
