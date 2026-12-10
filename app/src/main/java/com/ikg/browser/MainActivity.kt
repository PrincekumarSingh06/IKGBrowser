package com.ikg.browser

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.ikg.browser.databinding.ActivityMainBinding
import com.ikg.browser.databinding.DialogAddShortcutBinding
import com.ikg.browser.databinding.DialogLensBinding
import com.ikg.browser.databinding.DialogListSheetBinding
import com.ikg.browser.databinding.DialogProfileBinding
import com.ikg.browser.databinding.DialogSettingsBinding
import com.ikg.browser.databinding.DialogTabsBinding
import com.ikg.browser.model.BrowserSettings
import com.ikg.browser.model.BrowserStorage
import com.ikg.browser.model.BrowserTab
import com.ikg.browser.model.SavedEntry
import com.ikg.browser.model.SearchEngine
import com.ikg.browser.model.ShortcutItem
import com.ikg.browser.model.TipAction
import com.ikg.browser.model.TipItem
import com.ikg.browser.ui.HistoryBookmarksAdapter
import com.ikg.browser.ui.ShortcutAdapter
import com.ikg.browser.ui.TabsAdapter
import com.ikg.browser.ui.TipsPagerAdapter
import kotlin.math.abs

/**
 * Main activity hosting both the Chrome-inspired Material You New Tab Home UI
 * and the multi-tab WebView browser interface for IKGBrowser.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var settings: BrowserSettings
    private lateinit var storage: BrowserStorage

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private var nextTabId = 1L
    private var currentIsIncognitoTheme = false

    private val shortcuts = mutableListOf<ShortcutItem>()
    private lateinit var shortcutAdapter: ShortcutAdapter
    private lateinit var tipsAdapter: TipsPagerAdapter

    private var activeDotIndex = 0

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

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            Toast.makeText(this, "Opening Google Lens visual search…", Toast.LENGTH_SHORT).show()
            navigateCurrentTab("https://lens.google.com/uploadbyurl")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupSolidSystemBarsInsets()

        settings = BrowserSettings(this)
        storage = BrowserStorage(this)
        tabs.add(BrowserTab(id = nextTabId++))

        setupShortcuts()
        setupTipsCarousel()
        setupHomeControls()
        setupBrowserControls()
        setupFindBar()
        setupPressAnimations()
        setupBackNavigation()

        refreshProfileBadge()
        handleIncomingIntent(intent)
        renderActiveTab(animateTransition = false)
        animateHomeEntrance()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun setupSolidSystemBarsInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { view, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(sysBars.left, sysBars.top, sysBars.right, sysBars.bottom)
            insets
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.dataString
        if (intent?.action == Intent.ACTION_VIEW && !data.isNullOrBlank()) {
            openUrlInNewTab(data, incognito = false)
        }
    }

    private fun currentTab(): BrowserTab = tabs[activeTabIndex]

    private fun refreshProfileBadge() {
        val initial = storage.profileName.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
        binding.tvAvatarInitial.text = initial
    }

    private fun setupShortcuts() {
        loadShortcutsList()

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
                        .setTitle("Manage shortcut")
                        .setItems(arrayOf("Edit shortcut", "Remove shortcut")) { _, which ->
                            if (which == 0) {
                                showEditShortcutDialog(item)
                            } else {
                                val idx = shortcuts.indexOf(item)
                                if (idx >= 0) {
                                    shortcuts.removeAt(idx)
                                    storage.saveCustomShortcuts(shortcuts)
                                    shortcutAdapter.notifyItemRemoved(idx)
                                }
                            }
                        }
                        .show()
                }
            }
        )

        binding.rvShortcuts.apply {
            layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
            adapter = shortcutAdapter
        }
    }

    private fun loadShortcutsList() {
        shortcuts.clear()
        shortcuts.addAll(
            listOf(
                ShortcutItem("IKG AI", "https://www.perplexity.ai", R.drawable.ic_site_google),
                ShortcutItem("Facebook", "https://m.facebook.com", R.drawable.ic_site_facebook),
                ShortcutItem("Cricbuzz.c…", "https://www.cricbuzz.com", R.drawable.ic_site_cricbuzz),
                ShortcutItem("YouTube", "https://m.youtube.com", R.drawable.ic_site_youtube),
                ShortcutItem("Wikipedia", "https://en.m.wikipedia.org", R.drawable.ic_site_wiki),
                ShortcutItem("GitHub", "https://github.com", R.drawable.ic_site_github)
            )
        )
        shortcuts.addAll(storage.getCustomShortcuts())
        shortcuts.add(ShortcutItem("Add", "", R.drawable.ic_add, isAddButton = true))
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
        binding.vpTips.setPageTransformer { page, position ->
            val absPos = abs(position)
            page.alpha = 1f - (absPos * 0.35f).coerceAtMost(0.6f)
            val scale = 1f - (absPos * 0.05f).coerceAtMost(0.05f)
            page.scaleX = scale
            page.scaleY = scale
        }
        binding.vpTips.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateCarouselDots(position)
            }
        })
    }

    private fun updateCarouselDots(selected: Int) {
        if (selected == activeDotIndex) return
        val dots = listOf(binding.dot0, binding.dot1, binding.dot2, binding.dot3)
        val density = resources.displayMetrics.density
        val smallW = (7 * density).toInt()
        val activeW = (18 * density).toInt()

        dots.forEachIndexed { index, view ->
            val isNowActive = index == selected
            view.setBackgroundResource(
                if (isNowActive) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive
            )
            val targetW = if (isNowActive) activeW else smallW
            val startW = view.layoutParams.width
            if (startW != targetW) {
                ValueAnimator.ofInt(startW, targetW).apply {
                    duration = 200
                    interpolator = DecelerateInterpolator()
                    addUpdateListener { anim ->
                        val lp = view.layoutParams
                        lp.width = anim.animatedValue as Int
                        view.layoutParams = lp
                    }
                    start()
                }
            }
        }
        activeDotIndex = selected
    }

    private fun setupHomeControls() {
        binding.btnHomeTop.setOnClickListener {
            binding.homeScrollView.smoothScrollTo(0, 0)
        }

        binding.btnProfile.setOnClickListener { showProfileSheet() }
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
        binding.btnLensSearch.setOnClickListener { showLensSheet() }
        binding.chipAiMode.setOnClickListener { toggleAiMode() }

        binding.chipIncognito.setOnClickListener {
            if (currentTab().isIncognito) {
                val normalIndex = tabs.indexOfFirst { !it.isIncognito }
                if (normalIndex >= 0) {
                    activeTabIndex = normalIndex
                    renderActiveTab(animateTransition = false)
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
        val goHome = {
            currentTab().isHome = true
            binding.findBar.visibility = View.GONE
            currentTab().webView?.clearMatches()
            renderActiveTab(animateTransition = true)
        }

        binding.btnBrowserHome.setOnClickListener { goHome() }
        binding.btnNavHome.setOnClickListener { goHome() }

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
            val wv = currentTab().webView ?: return@setOnClickListener
            if (binding.webProgressBar.visibility == View.VISIBLE) {
                wv.stopLoading()
                binding.webProgressBar.visibility = View.GONE
                binding.btnReload.setImageResource(R.drawable.ic_refresh)
            } else {
                wv.reload()
            }
        }

        binding.btnNavBack.setOnClickListener {
            val wv = currentTab().webView
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
            } else {
                goHome()
            }
        }

        binding.btnNavForward.setOnClickListener {
            val wv = currentTab().webView
            if (wv != null && wv.canGoForward()) {
                wv.goForward()
            }
        }

        binding.btnNavBookmark.setOnClickListener { toggleBookmarkForCurrentTab() }

        binding.btnBrowserTabs.setOnClickListener { showTabsSheet() }
        binding.btnNavTabs.setOnClickListener { showTabsSheet() }
        binding.btnBrowserMenu.setOnClickListener { showBrowserOverflowMenu(it) }
    }

    private fun setupFindBar() {
        binding.etFindQuery.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString().orEmpty()
                val wv = currentTab().webView ?: return
                if (query.isEmpty()) {
                    wv.clearMatches()
                    binding.tvFindMatches.text = "0/0"
                } else {
                    wv.findAllAsync(query)
                }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.btnFindPrev.setOnClickListener { currentTab().webView?.findNext(false) }
        binding.btnFindNext.setOnClickListener { currentTab().webView?.findNext(true) }
        binding.btnFindClose.setOnClickListener {
            binding.findBar.visibility = View.GONE
            binding.etFindQuery.text?.clear()
            currentTab().webView?.clearMatches()
            hideKeyboard(binding.etFindQuery)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPressAnimations() {
        val interactiveViews = listOf(
            binding.chipAiMode,
            binding.chipIncognito,
            binding.searchPillContainer,
            binding.feedPreviewCard
        )
        interactiveViews.forEach { target ->
            target.setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140)
                            .setInterpolator(DecelerateInterpolator()).start()
                    }
                }
                false
            }
        }
    }

    private fun animateHomeEntrance() {
        val views = listOf(
            binding.tvWordmark,
            binding.searchPillContainer,
            binding.chipAiMode,
            binding.chipIncognito,
            binding.shortcutsCard,
            binding.tipsCard,
            binding.feedPreviewCard
        )
        views.forEachIndexed { idx, view ->
            view.alpha = 0f
            view.translationY = 22f
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((idx * 35).toLong())
                .setDuration(260)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.findBar.visibility == View.VISIBLE) {
                    binding.btnFindClose.performClick()
                    return
                }
                val tab = currentTab()
                if (!tab.isHome) {
                    val webView = tab.webView
                    if (webView != null && webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        tab.isHome = true
                        renderActiveTab(animateTransition = true)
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
        applyThemeForTab(tab, animateColors = true)
        binding.ivAiModeIcon.animate().rotationBy(360f).setDuration(320).start()
        if (tab.isAiMode) {
            binding.etHomeSearch.requestFocus()
            showKeyboard(binding.etHomeSearch)
        }
    }

    private fun navigateCurrentTab(rawInput: String) {
        val tab = currentTab()
        val targetUrl = settings.buildTargetUrl(rawInput, tab.isAiMode)
        val wasHome = tab.isHome
        tab.url = targetUrl
        tab.isHome = false
        val webView = getOrCreateWebView(tab)
        renderActiveTab(animateTransition = wasHome)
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
        renderActiveTab(animateTransition = true)
        webView.loadUrl(url)
    }

    private fun openNewTab(incognito: Boolean) {
        tabs.add(BrowserTab(id = nextTabId++, isIncognito = incognito, isHome = true))
        activeTabIndex = tabs.lastIndex
        binding.etHomeSearch.text?.clear()
        renderActiveTab(animateTransition = true)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebView(tab: BrowserTab): WebView {
        tab.webView?.let { existing ->
            applyWebViewPreferences(existing, tab.isIncognito)
            return existing
        }

        val webView = WebView(this).apply {
            applyWebViewPreferences(this, tab.isIncognito)

            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                if (currentTab().id != tab.id) return@setFindListener
                val current = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0
                binding.tvFindMatches.text = "$current/$numberOfMatches"
            }

            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                enqueueDownload(url, userAgent, contentDisposition, mimeType)
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (currentTab().id != tab.id) return
                    if (newProgress in 1..99) {
                        binding.webProgressBar.alpha = 1f
                        binding.webProgressBar.visibility = View.VISIBLE
                        binding.webProgressBar.progress = newProgress
                        binding.btnReload.setImageResource(R.drawable.ic_close)
                    } else {
                        binding.webProgressBar.animate().alpha(0f).setDuration(200).withEndAction {
                            binding.webProgressBar.visibility = View.GONE
                        }.start()
                        binding.btnReload.setImageResource(R.drawable.ic_refresh)
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        tab.title = title
                        if (!tab.isIncognito && tab.url.isNotBlank()) {
                            storage.recordHistory(title, tab.url)
                        }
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

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    if (currentTab().id == tab.id) {
                        updateBrowserNavButtons()
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) {
                        tab.url = url
                        if (!tab.isIncognito) {
                            storage.recordHistory(tab.title, url)
                        }
                        if (currentTab().id == tab.id) {
                            if (!binding.etBrowserUrl.hasFocus()) {
                                binding.etBrowserUrl.setText(url)
                            }
                            updateSecurityIcon(url)
                            updateBrowserNavButtons()
                        }
                    }
                }
            }
        }
        tab.webView = webView
        return webView
    }

    private fun enqueueDownload(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String
    ) {
        runCatching {
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent)
                setTitle(fileName)
                setDescription("Downloading via IKGBrowser")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "Downloading $fileName…", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "Could not start download", Toast.LENGTH_SHORT).show()
        }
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

    private fun renderActiveTab(animateTransition: Boolean) {
        val tab = currentTab()
        val tabCountStr = tabs.size.toString()
        binding.tvHomeTabCount.text = tabCountStr
        binding.tvBrowserTabCount.text = tabCountStr
        binding.tvNavTabCount.text = tabCountStr

        applyThemeForTab(tab, animateColors = true)

        if (tab.isHome) {
            binding.webViewHost.removeAllViews()
            if (animateTransition && binding.homeScrollView.visibility != View.VISIBLE) {
                binding.browserContainer.visibility = View.GONE
                binding.homeScrollView.alpha = 0f
                binding.homeScrollView.translationY = 18f
                binding.homeScrollView.visibility = View.VISIBLE
                binding.homeScrollView.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                binding.browserContainer.visibility = View.GONE
                binding.homeScrollView.alpha = 1f
                binding.homeScrollView.translationY = 0f
                binding.homeScrollView.visibility = View.VISIBLE
            }
        } else {
            val webView = getOrCreateWebView(tab)
            if (webView.parent !== binding.webViewHost) {
                binding.webViewHost.removeAllViews()
                binding.webViewHost.addView(webView)
            }
            binding.etBrowserUrl.setText(tab.url)
            updateSecurityIcon(tab.url)
            updateBrowserNavButtons()

            if (animateTransition && binding.browserContainer.visibility != View.VISIBLE) {
                binding.homeScrollView.visibility = View.GONE
                binding.browserContainer.alpha = 0f
                binding.browserContainer.translationY = 20f
                binding.browserContainer.visibility = View.VISIBLE
                binding.browserContainer.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                binding.homeScrollView.visibility = View.GONE
                binding.browserContainer.alpha = 1f
                binding.browserContainer.translationY = 0f
                binding.browserContainer.visibility = View.VISIBLE
            }
        }
    }

    private fun updateBrowserNavButtons() {
        val tab = currentTab()
        val wv = tab.webView
        val canBack = wv?.canGoBack() == true
        val canForward = wv?.canGoForward() == true

        binding.btnNavBack.alpha = if (canBack) 1.0f else 0.45f
        binding.btnNavForward.isEnabled = canForward
        binding.btnNavForward.alpha = if (canForward) 1.0f else 0.35f

        val bookmarked = storage.isBookmarked(tab.url)
        binding.btnNavBookmark.setImageResource(
            if (bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark
        )
        if (!bookmarked) {
            val fg = ContextCompat.getColor(
                this,
                if (tab.isIncognito) R.color.text_incognito_primary else R.color.text_primary
            )
            binding.btnNavBookmark.imageTintList = ColorStateList.valueOf(fg)
        } else {
            binding.btnNavBookmark.imageTintList = null
        }
    }

    private fun toggleBookmarkForCurrentTab() {
        val tab = currentTab()
        if (tab.url.isBlank()) return
        val added = storage.toggleBookmark(tab.title, tab.url)
        updateBrowserNavButtons()
        binding.btnNavBookmark.animate()
            .scaleX(1.22f).scaleY(1.22f).setDuration(110)
            .withEndAction {
                binding.btnNavBookmark.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }.start()
        Toast.makeText(
            this,
            if (added) "Bookmark saved" else "Bookmark removed",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun updateSecurityIcon(url: String) {
        val isHttps = url.startsWith("https://", ignoreCase = true)
        binding.ivSiteSecurity.setImageResource(if (isHttps) R.drawable.ic_lock else R.drawable.ic_globe)
        binding.ivSiteSecurity.alpha = if (isHttps) 1.0f else 0.55f
    }

    private fun applyThemeForTab(tab: BrowserTab, animateColors: Boolean) {
        val isIncognito = tab.isIncognito
        val fromBg = (binding.rootContainer.background as? ColorDrawable)?.color
            ?: ContextCompat.getColor(
                this,
                if (currentIsIncognitoTheme) R.color.bg_incognito else R.color.bg_home
            )
        val targetBg = ContextCompat.getColor(
            this,
            if (isIncognito) R.color.bg_incognito else R.color.bg_home
        )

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

        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !isIncognito
        controller.isAppearanceLightNavigationBars = !isIncognito

        if (animateColors && fromBg != targetBg) {
            ValueAnimator.ofArgb(fromBg, targetBg).apply {
                duration = 260
                addUpdateListener { anim ->
                    val c = anim.animatedValue as Int
                    window.statusBarColor = c
                    window.navigationBarColor = c
                    binding.rootContainer.setBackgroundColor(c)
                    binding.browserToolbar.setBackgroundColor(c)
                    binding.browserBottomNav.setBackgroundColor(c)
                    binding.findBar.setBackgroundColor(c)
                }
                start()
            }
        } else {
            window.statusBarColor = targetBg
            window.navigationBarColor = targetBg
            binding.rootContainer.setBackgroundColor(targetBg)
            binding.browserToolbar.setBackgroundColor(targetBg)
            binding.browserBottomNav.setBackgroundColor(targetBg)
            binding.findBar.setBackgroundColor(targetBg)
        }
        currentIsIncognitoTheme = isIncognito

        binding.tvIncognitoBanner.visibility = if (isIncognito) View.VISIBLE else View.GONE

        val primaryTint = ColorStateList.valueOf(textPrimary)
        binding.btnHomeTop.imageTintList = primaryTint
        binding.btnHomeMenu.imageTintList = primaryTint
        binding.btnBrowserHome.imageTintList = primaryTint
        binding.btnBrowserMenu.imageTintList = primaryTint
        binding.btnReload.imageTintList = primaryTint
        binding.btnNavBack.imageTintList = primaryTint
        binding.btnNavForward.imageTintList = primaryTint
        binding.btnNavHome.imageTintList = primaryTint
        binding.btnFindPrev.imageTintList = primaryTint
        binding.btnFindNext.imageTintList = primaryTint
        binding.btnFindClose.imageTintList = primaryTint

        binding.tvHomeTabCount.setTextColor(textPrimary)
        binding.tvBrowserTabCount.setTextColor(textPrimary)
        binding.tvNavTabCount.setTextColor(textPrimary)

        if (isIncognito) {
            binding.tvWordmark.text = getString(R.string.app_name)
            binding.tvWordmark.setTextColor(textPrimary)
        } else {
            binding.tvWordmark.text = buildMulticolorWordmark(getString(R.string.app_name))
        }

        binding.searchPillContainer.backgroundTintList = ColorStateList.valueOf(pillColor)
        binding.omniboxPill.backgroundTintList = ColorStateList.valueOf(pillColor)
        binding.etFindQuery.backgroundTintList = ColorStateList.valueOf(pillColor)
        binding.etHomeSearch.setTextColor(textPrimary)
        binding.etHomeSearch.setHintTextColor(textSecondary)
        binding.etHomeSearch.setHint(if (tab.isAiMode) R.string.search_hint_ai else R.string.search_hint)
        binding.etBrowserUrl.setTextColor(textPrimary)
        binding.etBrowserUrl.setHintTextColor(textSecondary)
        binding.etFindQuery.setTextColor(textPrimary)
        binding.etFindQuery.setHintTextColor(textSecondary)
        binding.tvFindMatches.setTextColor(textSecondary)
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

        binding.shortcutsCard.backgroundTintList = ColorStateList.valueOf(cardColor)
        binding.tipsCard.backgroundTintList = ColorStateList.valueOf(cardColor)
        binding.tvTipsHeader.setTextColor(textSecondary)

        shortcutAdapter.isIncognito = isIncognito
        tipsAdapter.isIncognito = isIncognito
        updateBrowserNavButtons()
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
            menu.add(0, 3, 2, getString(R.string.bookmarks_title))
            menu.add(0, 4, 3, getString(R.string.history_title))
            menu.add(0, 5, 4, getString(R.string.add_shortcut))
            menu.add(0, 6, 5, "Settings")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> openNewTab(incognito = false)
                    2 -> openNewTab(incognito = true)
                    3 -> showBookmarksSheet()
                    4 -> showHistorySheet()
                    5 -> showAddShortcutDialog()
                    6 -> showSettingsSheet()
                }
                true
            }
            show()
        }
    }

    private fun showBrowserOverflowMenu(anchor: View) {
        val tab = currentTab()
        val webView = tab.webView
        val bookmarked = storage.isBookmarked(tab.url)
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, if (bookmarked) "Remove bookmark" else "Bookmark page")
            menu.add(0, 2, 1, getString(R.string.bookmarks_title))
            menu.add(0, 3, 2, getString(R.string.history_title))
            menu.add(0, 4, 3, "Find in page")
            menu.add(0, 5, 4, getString(R.string.new_tab))
            menu.add(0, 6, 5, getString(R.string.new_incognito_tab))
            menu.add(0, 7, 6, if (settings.desktopMode) "Mobile site" else "Desktop site")
            menu.add(0, 8, 7, "Share URL")
            menu.add(0, 9, 8, "Open in external app")
            menu.add(0, 10, 9, "Settings")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> toggleBookmarkForCurrentTab()
                    2 -> showBookmarksSheet()
                    3 -> showHistorySheet()
                    4 -> {
                        binding.findBar.visibility = View.VISIBLE
                        binding.etFindQuery.requestFocus()
                        showKeyboard(binding.etFindQuery)
                    }
                    5 -> openNewTab(incognito = false)
                    6 -> openNewTab(incognito = true)
                    7 -> {
                        settings.desktopMode = !settings.desktopMode
                        webView?.let {
                            applyWebViewPreferences(it, tab.isIncognito)
                            it.reload()
                        }
                    }
                    8 -> shareCurrentUrl()
                    9 -> openCurrentInExternalApp()
                    10 -> showSettingsSheet()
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

    private fun openCurrentInExternalApp() {
        val url = currentTab().url
        if (url.isBlank()) return
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(this, "No external app found for this link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showProfileSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetBinding = DialogProfileBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        val updateHeader = {
            val name = storage.profileName
            sheetBinding.tvProfileName.text = name
            sheetBinding.tvProfileSheetAvatar.text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
            val bookmarkCount = storage.getBookmarks().size
            sheetBinding.tvProfileStats.text =
                "${tabs.size} open tab${if (tabs.size == 1) "" else "s"} • $bookmarkCount bookmark${if (bookmarkCount == 1) "" else "s"}"
        }
        updateHeader()

        sheetBinding.btnEditProfile.setOnClickListener {
            val input = EditText(this).apply {
                setText(storage.profileName)
                setSelection(text.length)
            }
            AlertDialog.Builder(this)
                .setTitle("Edit profile name")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    storage.profileName = input.text.toString()
                    refreshProfileBadge()
                    updateHeader()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        sheetBinding.btnProfileBookmarks.setOnClickListener {
            dialog.dismiss()
            showBookmarksSheet()
        }
        sheetBinding.btnProfileHistory.setOnClickListener {
            dialog.dismiss()
            showHistorySheet()
        }
        sheetBinding.btnProfileSettings.setOnClickListener {
            dialog.dismiss()
            showSettingsSheet()
        }

        dialog.show()
    }

    private fun showLensSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetBinding = DialogLensBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipText = clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        sheetBinding.tvLensClipboardLabel.text = if (clipText.isNotEmpty()) {
            "Search clipboard: $clipText"
        } else {
            "Clipboard is empty"
        }

        sheetBinding.btnLensClipboard.setOnClickListener {
            if (clipText.isNotEmpty()) {
                dialog.dismiss()
                navigateCurrentTab(clipText)
            } else {
                Toast.makeText(this, "Copy a URL or text first", Toast.LENGTH_SHORT).show()
            }
        }

        sheetBinding.btnLensPickImage.setOnClickListener {
            dialog.dismiss()
            imagePickerLauncher.launch("image/*")
        }

        sheetBinding.btnLensOpenWeb.setOnClickListener {
            dialog.dismiss()
            navigateCurrentTab("https://lens.google.com")
        }

        dialog.show()
    }

    private fun showBookmarksSheet() {
        val entries = storage.getBookmarks()
        showEntriesSheet(
            title = getString(R.string.bookmarks_title),
            entries = entries,
            iconRes = R.drawable.ic_bookmark_filled,
            emptyMessage = "No bookmarks yet — tap the bookmark icon while browsing",
            showClearAll = false,
            onDeleteEntry = { entry -> storage.removeBookmark(entry.url) },
            onClearAll = {}
        )
    }

    private fun showHistorySheet() {
        val entries = storage.getHistory()
        showEntriesSheet(
            title = getString(R.string.history_title),
            entries = entries,
            iconRes = R.drawable.ic_history,
            emptyMessage = "No browsing history yet",
            showClearAll = entries.isNotEmpty(),
            onDeleteEntry = { entry -> storage.removeHistoryItem(entry.url) },
            onClearAll = { storage.clearHistory() }
        )
    }

    private fun showEntriesSheet(
        title: String,
        entries: MutableList<SavedEntry>,
        iconRes: Int,
        emptyMessage: String,
        showClearAll: Boolean,
        onDeleteEntry: (SavedEntry) -> Unit,
        onClearAll: () -> Unit
    ) {
        val dialog = BottomSheetDialog(this)
        val sheetBinding = DialogListSheetBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        sheetBinding.tvSheetTitle.text = title
        sheetBinding.tvEmptyState.text = emptyMessage
        sheetBinding.btnSheetAction.visibility = if (showClearAll) View.VISIBLE else View.GONE

        lateinit var adapter: HistoryBookmarksAdapter
        val updateEmptyState = {
            val empty = entries.isEmpty()
            sheetBinding.tvEmptyState.visibility = if (empty) View.VISIBLE else View.GONE
            sheetBinding.rvEntries.visibility = if (empty) View.GONE else View.VISIBLE
            if (empty) sheetBinding.btnSheetAction.visibility = View.GONE
        }

        adapter = HistoryBookmarksAdapter(
            entries = entries,
            iconRes = iconRes,
            onOpen = { entry ->
                dialog.dismiss()
                navigateCurrentTab(entry.url)
            },
            onDelete = { entry, pos ->
                onDeleteEntry(entry)
                entries.removeAt(pos)
                adapter.notifyItemRemoved(pos)
                updateEmptyState()
            }
        )

        sheetBinding.rvEntries.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = adapter
        }

        sheetBinding.btnSheetAction.setOnClickListener {
            onClearAll()
            entries.clear()
            adapter.notifyDataSetChanged()
            updateEmptyState()
        }

        updateEmptyState()
        dialog.show()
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
                    renderActiveTab(animateTransition = false)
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
                    renderActiveTab(animateTransition = false)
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
            storage.clearHistory()
            Toast.makeText(this, "Cleared cache, cookies, and history", Toast.LENGTH_SHORT).show()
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
                    storage.saveCustomShortcuts(shortcuts)
                    shortcutAdapter.notifyItemInserted(insertPos)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showEditShortcutDialog(item: ShortcutItem) {
        val dlgBinding = DialogAddShortcutBinding.inflate(layoutInflater)
        dlgBinding.etShortcutName.setText(item.title)
        dlgBinding.etShortcutUrl.setText(item.url)
        AlertDialog.Builder(this)
            .setTitle("Edit shortcut")
            .setView(dlgBinding.root)
            .setPositiveButton("Save") { _, _ ->
                val name = dlgBinding.etShortcutName.text.toString().trim()
                val rawUrl = dlgBinding.etShortcutUrl.text.toString().trim()
                val idx = shortcuts.indexOf(item)
                if (idx >= 0 && name.isNotEmpty() && rawUrl.isNotEmpty()) {
                    val normalizedUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                        rawUrl
                    } else {
                        "https://$rawUrl"
                    }
                    shortcuts[idx] = item.copy(title = name, url = normalizedUrl)
                    storage.saveCustomShortcuts(shortcuts)
                    shortcutAdapter.notifyItemChanged(idx)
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
            val input = EditText(this).apply {
                hint = "Type search query…"
                setSingleLine(true)
            }
            AlertDialog.Builder(this)
                .setTitle("Quick Search")
                .setMessage("Speech service unavailable on this device. Enter a search query:")
                .setView(input)
                .setPositiveButton("Search") { _, _ ->
                    val q = input.text.toString().trim()
                    if (q.isNotEmpty()) navigateCurrentTab(q)
                }
                .setNegativeButton("Cancel", null)
                .show()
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
