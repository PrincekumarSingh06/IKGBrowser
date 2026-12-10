package com.ikg.browser.model

import android.webkit.WebView
import androidx.annotation.DrawableRes

/** Represents a single browser tab and its optional live WebView instance. */
data class BrowserTab(
    val id: Long,
    var title: String = "New Tab",
    var url: String = "",
    val isIncognito: Boolean = false,
    var isHome: Boolean = true,
    var isAiMode: Boolean = false,
    var webView: WebView? = null
)

/** Represents a pinned quick-access shortcut on the home screen card. */
data class ShortcutItem(
    val title: String,
    val url: String,
    @DrawableRes val iconRes: Int,
    val isAddButton: Boolean = false,
    val isCustom: Boolean = false
)

/** Represents a tip card page inside the IKGBrowser tips carousel. */
data class TipItem(
    val title: String,
    val subtitle: String,
    val actionLabel: String,
    @DrawableRes val iconRes: Int,
    val actionType: TipAction
)

enum class TipAction {
    OPEN_SETTINGS,
    OPEN_INCOGNITO,
    ENABLE_AI_MODE,
    ADD_SHORTCUT
}
