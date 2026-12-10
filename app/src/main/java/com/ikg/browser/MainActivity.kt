package com.ikg.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.ikg.browser.databinding.ActivityMainBinding
import com.ikg.browser.databinding.DialogAddShortcutBinding
import com.ikg.browser.databinding.DialogSettingsBinding
import com.ikg.browser.databinding.DialogTabsBinding
import com.ikg.browser.model.BrowserSettings
import com.ikg.browser.model.BrowserTab
import com.ikg.browser.model.SearchEngine
import com.ikg.browser.model.ShortcutItem
import com.ikg.browser.model.TipAction
import com.ikg.browser.model.TipItem
import com.ikg.browser.ui.ShortcutAdapter
import com.ikg.browser.ui.TabsAdapter
import com.ikg.browser.ui.TipsPagerAdapter

/**
 * Main activity hosting both the Chrome-inspired Material You New Tab Home UI
 * and the multi-tab WebView browser interface for IKGBrowser.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var settings: BrowserSettings

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private var nextTabId = 1L

    private val shortcuts = mutableListOf<ShortcutItem>()
    private lateinit var shortcutAdapter: ShortcutAdapter
    private lateinit var tipsAdapter: TipsPagerAdapter

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val query = matches?.firstOrNull()?.trim()
            if (!query.isNullOrEmpty()) {
                navigateCurrentTab(query)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        settings = BrowserSettings(this)
        tabs.add(BrowserTab(id = nextTabId++))

        setupShortcuts()
        setupTipsCarousel()
        setupHomeControls()
        setupBrowserControls()
        setupBackNavigation()

        handleIncomingIntent(intent)
        renderActiveTab()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.dataString
        if (intent?.action == Intent.ACTION_VIEW && !data.isNullOrBlank()) {
            openUrlInNewTab(data, incognito = false)
        }
    }

    private fun currentTab(): BrowserTab = tabs[activeTabIndex]

    private fun setupShortcuts() {
        shortcuts.addAll(
            listOf(
                ShortcutItem("IKG AI", "https://www.perplexity.ai", R.drawable.ic_site_google),
                ShortcutItem("Facebook", "https://m.facebook.com", R.drawable.ic_site_facebook),
                ShortcutItem("Cricbuzz.c…", "https://www.cricbuzz.com", R.drawable.ic_site_cricbuzz),
                ShortcutItem("YouTube", "https://m.youtube.com", R.drawable.ic_site_youtube),
                ShortcutItem("Wikipedia", "https://en.m.wikipedia.org", R.drawable.ic_site_wiki),
                ShortcutItem("GitHub", "https://github.com", R.drawable.ic_site_github),
                ShortcutItem("Add", "", R.drawable.ic_add, isAddButton = true)
            )
        )

        shortcutAdapter = ShortcutAdapter(
            items = shortcuts,
            onClick = { item ->
                if (item.isAddButton) {
                    showAddShortcutDialog()
                } else {
                    navigateCurrentTab(item.url)
                }
            },
            onLongClick = { item ->
                if (item.isCustom) {
                    AlertDialog.Builder(this)
                        .setTitle("Remove shortcut")
                        .setMessage("Remove \"${item.title}\" from shortcuts?")
                        .setPositiveButton("Remove") { _, _ ->
                            val idx = shortcuts.indexOf(item)
                            if (idx >= 0) {
                                shortcuts.removeAt(idx)
                                shortcutAdapter.notifyItemRemoved(idx)
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        )

        binding.rvShortcuts.apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = shortcutAdapter
        }
    }

    private fun setupTipsCarousel() {
        val tips = listOf(
            TipItem(
                title = "Enhance your security",
                subtitle = "Get IKGBrowser's strongest protection against online threats",
                actionLabel = getString(R.string.go_to_settings),
                iconRes = R.drawable.ic_shield_browser,
                actionType = TipAction.OPEN_SETTINGS
            ),
            TipItem(
                title = "Browse privately anytime",
                subtitle = "Open an Incognito tab so history and cookies aren't saved",
                actionLabel = getString(R.string.try_incognito),
                iconRes = R.drawable.ic_incognito,
                actionType = TipAction.OPEN_INCOGNITO
            ),
            TipItem(
                title = "Get instant AI answers",
                subtitle = "Switch on AI Mode in the search bar for smart summaries",
                actionLabel = "Enable AI Mode",
                iconRes = R.drawable.ic_ai_mode,
                actionType = TipAction.ENABLE_AI_MODE
            ),
            TipItem(
                title = "Pin your favorite sites",
                subtitle = "Add one-tap shortcuts to the sites you visit every day",
                actionLabel = getString(R.string.add_shortcut),
                iconRes = R.drawable.ic_bolt,
                actionType = TipAction.ADD_SHORTCUT
            )
        )

        tipsAdapter = TipsPagerAdapter(tips) { action ->
            when (action) {
                TipAction.OPEN_SETTINGS -> showSettingsSheet()
                TipAction.OPEN_INCOGNITO -> openNewTab(incognito = true)
                TipAction.ENABLE_AI_MODE -> toggleAiMode(forceOn = true)
                TipAction.ADD_SHORTCUT -> showAddShortcutDialog()
            }
        }

        binding.vpTips.adapter = tipsAdapter
        binding.vpTips.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateCarouselDots(position)
            }
        })
    }

    private fun updateCarouselDots(selected: Int) {
        val dots = listOf(binding.dot0, binding.dot1, binding.dot2, binding.dot3)
        dots.forEachIndexed { index, view ->
            view.setBackgroundResource(
                if (index == selected) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive
            )
        }
    }

    private fun setupHomeControls() {
        binding.btnHomeTop.setOnClickListener {
            binding.homeScrollView.smoothScrollTo(0, 0)
        }

        binding.btnProfile.setOnClickListener {
            Toast.makeText(this, "Signed in as PrincekumarSingh06", Toast.LENGTH_SHORT).show()
        }

        binding.btnHomeTabs.setOnClickListener { showTabsSheet() }
        binding.btnHomeMenu.setOnClickListener { showHomeOverflowMenu(it) }

        binding.btnSearchAdd.setOnClickListener { openNewTab(incognito = currentTab().isIncognito) }

        binding.etHomeSearch.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                actionId == EditorInfo.IME_ACTION_GO ||
                isEnter
            ) {
                val query = binding.etHomeSearch.text.toString().trim()
                if (query.isNotEmpty()) {
                    hideKeyboard(binding.etHomeSearch)
                    navigateCurrentTab(query)
                }
                true
            } else {
                false
            }
        }

        binding.btnVoiceSearch.setOnClickListener { launchVoiceSearch() }
        binding.btnLensSearch.setOnClickListener {
            Toast.makeText(this, getString(R.string.lens_prompt), Toast.LENGTH_SHORT).show()
        }

        binding.chipAiMode.setOnClickListener { toggleAiMode() }

        binding.chipIncognito.setOnClickListener {
            if (currentTab().isIncognito) {
                val normalIndex = tabs.indexOfFirst { !it.isIncognito }
                if (normalIndex >= 0) {
                    activeTabIndex = normalIndex
                    renderActiveTab()
                } else {
                    openNewTab(incognito = false)
                }
            } else {
                openNewTab(incognito = true)
            }
        }

        binding.feedPreviewCard.setOnClickListener {
            navigateCurrentTab("https://github.com/PrincekumarSingh06/IKGBrowser")
        }
    }

    private fun setupBrowserControls() {
        binding.btnBrowserHome.setOnClickListener {
            currentTab().isHome = true
            renderActiveTab()
        }

        binding.etBrowserUrl.setOnEditorActionListener { _, actionId, event ->
            val isEnter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                isEnter
            ) {
                val input = binding.etBrowserUrl.text.toString().trim()
                if (input.isNotEmpty()) {
                    hideKeyboard(binding.etBrowserUrl)
                    navigateCurrentTab(input)
                }
                true
            } else {
                false
            }
        }

        binding.btnReload.setOnClickListener {
            currentTab().webView?.reload()
        }

        binding.btnBrowserTabs.setOnClickListener { showTabsSheet() }
        binding.btnBrowserMenu.setOnClickListener { showBrowserOverflowMenu(it) }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val tab = currentTab()
                if (!tab.isHome) {
                    val webView = tab.webView
                    if (webView != null && webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        tab.isHome = true
                        renderActiveTab()
                    }
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun toggleAiMode(forceOn: Boolean? = null) {
        val tab = currentTab()
        tab.isAiMode = forceOn ?: !tab.isAiMode
        applyThemeForTab(tab)
        if (tab.isAiMode) {
            binding.etHomeSearch.requestFocus()
            showKeyboard(binding.etHomeSearch)
        }
    }

    private fun navigateCurrentTab(rawInput: String) {
        val tab = currentTab()
        val targetUrl = settings.buildTargetUrl(rawInput, tab.isAiMode)
        tab.url = targetUrl
        tab.isHome = false
        val webView = getOrCreateWebView(tab)
        renderActiveTab()
        webView.loadUrl(targetUrl)
    }

    private fun openUrlInNewTab(url: String, incognito: Boolean) {
        val tab = BrowserTab(
            id = nextTabId++,
            title = url,
            url = url,
            isIncognito = incognito,
            isHome = false
        )
        tabs.add(tab)
        activeTabIndex = tabs.lastIndex
        val webView = getOrCreateWebView(tab)
        renderActiveTab()
        webView.loadUrl(url)
    }

    private fun openNewTab(incognito: Boolean) {
        tabs.add(BrowserTab(id = nextTabId++, isIncognito = incognito, isHome = true))
        activeTabIndex = tabs.lastIndex
        binding.etHomeSearch.text?.clear()
        renderActiveTab()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebView(tab: BrowserTab): WebView {
        tab.webView?.let { existing ->
            applyWebViewPreferences(existing, tab.isIncognito)
            return existing
        }

        val webView = WebView(this).apply {
            applyWebViewPreferences(this, tab.isIncognito)

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (currentTab().id != tab.id) return
                    binding.webProgressBar.progress = newProgress
                    binding.webProgressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        tab.title = title
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase()
                    return if (scheme == "http" || scheme == "https") {
                        false
                    } else {
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        true
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) {
                        tab.url = url
                        if (currentTab().id == tab.id && !binding.etBrowserUrl.hasFocus()) {
                            binding.etBrowserUrl.setText(url)
                        }
                        updateSecurityIcon(url)
                    }
                }
            }
        }
        tab.webView = webView
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyWebViewPreferences(webView: WebView, isIncognito: Boolean) {
        val defaultUa = WebSettings.getDefaultUserAgent(this)
        webView.settings.apply {
            javaScriptEnabled = settings.javascriptEnabled
            domStorageEnabled = !isIncognito
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            userAgentString = if (settings.desktopMode) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            } else {
                defaultUa
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = settings.enhancedSecurity
            }
        }
        CookieManager.getInstance().setAcceptCookie(!isIncognito)
    }

    private fun renderActiveTab() {
        val tab = currentTab()
        val tabCountStr = tabs.size.toString()
        binding.tvHomeTabCount.text = tabCountStr
        binding.tvBrowserTabCount.text = tabCountStr

        applyThemeForTab(tab)

        if (tab.isHome) {
            binding.homeScrollView.visibility = View.VISIBLE
            binding.browserContainer.visibility = View.GONE
            binding.webViewHost.removeAllViews()
        } else {
            binding.homeScrollView.visibility = View.GONE
            binding.browserContainer.visibility = View.VISIBLE
            val webView = getOrCreateWebView(tab)
            if (webView.parent !== binding.webViewHost) {
                binding.webViewHost.removeAllViews()
                binding.webViewHost.addView(webView)
            }
            binding.etBrowserUrl.setText(tab.url)
            updateSecurityIcon(tab.url)
        }
    }

    private fun updateSecurityIcon(url: String) {
        val isHttps = url.startsWith("https://", ignoreCase = true)
        binding.ivSiteSecurity.alpha = if (isHttps) 1.0f else 0.45f
    }

    private fun applyThemeForTab(tab: BrowserTab) {
        val isIncognito = tab.isIncognito
        val bgHome = ContextCompat.getColor(this, if (isIncognito) R.color.bg_incognito else R.color.bg_home)
        val cardColor = ContextCompat.getColor(
            this, if (isIncognito) R.color.surface_incognito_card else R.color.surface_card
        )
        val pillColor = ContextCompat.getColor(
            this, if (isIncognito) R.color.surface_incognito_pill else R.color.surface_pill
        )
        val textPrimary = ContextCompat.getColor(
            this, if (isIncognito) R.color.text_incognito_primary else R.color.text_primary
        )
        val textSecondary = ContextCompat.getColor(
            this, if (isIncognito) R.color.text_incognito_secondary else R.color.text_secondary
        )

        window.statusBarColor = bgHome
        window.navigationBarColor = bgHome
        WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = !isIncognito

        binding.rootContainer.setBackgroundColor(bgHome)
        binding.browserToolbar.setBackgroundColor(bgHome)
        binding.tvIncognitoBanner.visibility = if (isIncognito) View.VISIBLE else View.GONE

        // Top bar tinting
        val primaryTint = ColorStateList.valueOf(textPrimary)
        binding.btnHomeTop.imageTintList = primaryTint
        binding.btnHomeMenu.imageTintList = primaryTint
        binding.btnBrowserHome.imageTintList = primaryTint
        binding.btnBrowserMenu.imageTintList = primaryTint
        binding.btnReload.imageTintList = primaryTint
        binding.tvHomeTabCount.setTextColor(textPrimary)
        binding.tvBrowserTabCount.setTextColor(textPrimary)

        // Wordmark styling
        if (isIncognito) {
            binding.tvWordmark.text = getString(R.string.app_name)
            binding.tvWordmark.setTextColor(textPrimary)
        } else {
            binding.tvWordmark.text = buildMulticolorWordmark(getString(R.string.app_name))
        }

        // Search pill & AI Mode / Incognito pills
        binding.searchPillContainer.backgroundTintList = ColorStateList.valueOf(pillColor)
        binding.omniboxPill.backgroundTintList = ColorStateList.valueOf(pillColor)
        binding.etHomeSearch.setTextColor(textPrimary)
        binding.etHomeSearch.setHintTextColor(textSecondary)
        binding.etHomeSearch.setHint(if (tab.isAiMode) R.string.search_hint_ai else R.string.search_hint)
        binding.etBrowserUrl.setTextColor(textPrimary)
        binding.etBrowserUrl.setHintTextColor(textSecondary)
        binding.btnSearchAdd.imageTintList = primaryTint
        binding.btnVoiceSearch.imageTintList = primaryTint
        binding.btnLensSearch.imageTintList = primaryTint

        val aiBg = if (tab.isAiMode) {
            ContextCompat.getColor(
                this,
                if (isIncognito) R.color.primary_incognito_accent else R.color.badge_scallop_bg
            )
        } else {
            pillColor
        }
        val aiFg = if (tab.isAiMode) {
            ContextCompat.getColor(
                this,
                if (isIncognito) R.color.primary_incognito_on_accent else R.color.primary_action_blue
            )
        } else {
            textPrimary
        }
        binding.chipAiMode.backgroundTintList = ColorStateList.valueOf(aiBg)
        binding.ivAiModeIcon.imageTintList = ColorStateList.valueOf(aiFg)
        binding.tvAiModeLabel.setTextColor(aiFg)

        binding.chipIncognito.backgroundTintList = ColorStateList.valueOf(pillColor)
        binding.ivIncognitoIcon.imageTintList = primaryTint
        binding.tvIncognitoLabel.setTextColor(textPrimary)
        binding.tvIncognitoLabel.setText(if (isIncognito) R.string.exit_incognito else R.string.incognito)

        // Cards
        binding.shortcutsCard.backgroundTintList = ColorStateList.valueOf(cardColor)
        binding.tipsCard.backgroundTintList = ColorStateList.valueOf(cardColor)
        binding.tvTipsHeader.setTextColor(textSecondary)

        shortcutAdapter.isIncognito = isIncognito
        tipsAdapter.isIncognito = isIncognito
    }

    private fun buildMulticolorWordmark(word: String): SpannableString {
        val palette = intArrayOf(
            ContextCompat.getColor(this, R.color.brand_blue),
            ContextCompat.getColor(this, R.color.brand_red),
            ContextCompat.getColor(this, R.color.brand_yellow),
            ContextCompat.getColor(this, R.color.brand_blue),
            ContextCompat.getColor(this, R.color.brand_green),
            ContextCompat.getColor(this, R.color.brand_red),
            ContextCompat.getColor(this, R.color.brand_blue),
            ContextCompat.getColor(this, R.color.brand_yellow),
            ContextCompat.getColor(this, R.color.brand_green),
            ContextCompat.getColor(this, R.color.brand_red)
        )
        return SpannableString(word).apply {
            for (i in indices) {
                setSpan(
                    ForegroundColorSpan(palette[i % palette.size]),
                    i,
                    i + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }

    private fun showHomeOverflowMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, getString(R.string.new_tab))
            menu.add(0, 2, 1, getString(R.string.new_incognito_tab))
            menu.add(0, 3, 2, getString(R.string.add_shortcut))
            menu.add(0, 4, 3, "Settings")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> openNewTab(incognito = false)
                    2 -> openNewTab(incognito = true)
                    3 -> showAddShortcutDialog()
                    4 -> showSettingsSheet()
                }
                true
            }
            show()
        }
    }

    private fun showBrowserOverflowMenu(anchor: View) {
        val webView = currentTab().webView
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, "Back").isEnabled = webView?.canGoBack() == true
            menu.add(0, 2, 1, "Forward").isEnabled = webView?.canGoForward() == true
            menu.add(0, 3, 2, getString(R.string.new_tab))
            menu.add(0, 4, 3, getString(R.string.new_incognito_tab))
            menu.add(0, 5, 4, if (settings.desktopMode) "Mobile site" else "Desktop site")
            menu.add(0, 6, 5, "Share URL")
            menu.add(0, 7, 6, "Settings")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> webView?.goBack()
                    2 -> webView?.goForward()
                    3 -> openNewTab(incognito = false)
                    4 -> openNewTab(incognito = true)
                    5 -> {
                        settings.desktopMode = !settings.desktopMode
                        webView?.let {
                            applyWebViewPreferences(it, currentTab().isIncognito)
                            it.reload()
                        }
                    }
                    6 -> shareCurrentUrl()
                    7 -> showSettingsSheet()
                }
                true
            }
            show()
        }
    }

    private fun shareCurrentUrl() {
        val url = currentTab().url
        if (url.isBlank()) return
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(Intent.createChooser(shareIntent, "Share link"))
    }

    private fun showTabsSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetBinding = DialogTabsBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        lateinit var tabsAdapter: TabsAdapter
        tabsAdapter = TabsAdapter(
            tabs = tabs,
            activeTabId = currentTab().id,
            onSelectTab = { selected ->
                val idx = tabs.indexOfFirst { it.id == selected.id }
                if (idx >= 0) {
                    activeTabIndex = idx
                    renderActiveTab()
                }
                dialog.dismiss()
            },
            onCloseTab = { toClose ->
                val idx = tabs.indexOfFirst { it.id == toClose.id }
                if (idx >= 0) {
                    toClose.webView?.destroy()
                    tabs.removeAt(idx)
                    if (tabs.isEmpty()) {
                        tabs.add(BrowserTab(id = nextTabId++))
                        activeTabIndex = 0
                    } else if (activeTabIndex >= tabs.size) {
                        activeTabIndex = tabs.lastIndex
                    }
                    tabsAdapter.notifyDataSetChanged()
                    renderActiveTab()
                    if (tabs.size == 1 && tabs[0].isHome) {
                        dialog.dismiss()
                    }
                }
            }
        )

        sheetBinding.rvTabs.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = tabsAdapter
        }

        sheetBinding.btnNewTab.setOnClickListener {
            openNewTab(incognito = false)
            dialog.dismiss()
        }
        sheetBinding.btnNewIncognitoTab.setOnClickListener {
            openNewTab(incognito = true)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showSettingsSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetBinding = DialogSettingsBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        when (settings.searchEngine) {
            SearchEngine.GOOGLE -> sheetBinding.rbGoogle.isChecked = true
            SearchEngine.DUCKDUCKGO -> sheetBinding.rbDuckDuckGo.isChecked = true
            SearchEngine.BING -> sheetBinding.rbBing.isChecked = true
        }

        sheetBinding.rgSearchEngine.setOnCheckedChangeListener { _, checkedId ->
            settings.searchEngine = when (checkedId) {
                R.id.rbDuckDuckGo -> SearchEngine.DUCKDUCKGO
                R.id.rbBing -> SearchEngine.BING
                else -> SearchEngine.GOOGLE
            }
        }

        sheetBinding.swEnhancedSecurity.isChecked = settings.enhancedSecurity
        sheetBinding.swJavaScript.isChecked = settings.javascriptEnabled
        sheetBinding.swDesktopMode.isChecked = settings.desktopMode

        sheetBinding.swEnhancedSecurity.setOnCheckedChangeListener { _, isChecked ->
            settings.enhancedSecurity = isChecked
            currentTab().webView?.let { applyWebViewPreferences(it, currentTab().isIncognito) }
        }
        sheetBinding.swJavaScript.setOnCheckedChangeListener { _, isChecked ->
            settings.javascriptEnabled = isChecked
            currentTab().webView?.let { applyWebViewPreferences(it, currentTab().isIncognito) }
        }
        sheetBinding.swDesktopMode.setOnCheckedChangeListener { _, isChecked ->
            settings.desktopMode = isChecked
            currentTab().webView?.let {
                applyWebViewPreferences(it, currentTab().isIncognito)
                it.reload()
            }
        }

        sheetBinding.btnClearData.setOnClickListener {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            tabs.forEach { it.webView?.clearCache(true) }
            Toast.makeText(this, "Cleared cache and cookies", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showAddShortcutDialog() {
        val dlgBinding = DialogAddShortcutBinding.inflate(layoutInflater)
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.add_shortcut))
            .setView(dlgBinding.root)
            .setPositiveButton("Add") { _, _ ->
                val name = dlgBinding.etShortcutName.text.toString().trim()
                val rawUrl = dlgBinding.etShortcutUrl.text.toString().trim()
                if (name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val normalizedUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                        rawUrl
                    } else {
                        "https://$rawUrl"
                    }
                    val insertPos = (shortcuts.size - 1).coerceAtLeast(0)
                    shortcuts.add(
                        insertPos,
                        ShortcutItem(
                            title = name,
                            url = normalizedUrl,
                            iconRes = R.drawable.ic_site_google,
                            isCustom = true
                        )
                    )
                    shortcutAdapter.notifyItemInserted(insertPos)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search in IKGBrowser")
        }
        runCatching {
            voiceLauncher.launch(intent)
        }.onFailure {
            Toast.makeText(this, getString(R.string.voice_prompt), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard(view: View) {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(view.windowToken, 0)
    }

    override fun onDestroy() {
        tabs.forEach { it.webView?.destroy() }
        super.onDestroy()
    }
}
