package com.cleantube.turbo

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Message
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity(), PlaybackBridge.MediaActionListener {

    private data class BrowserTab(
        val id: Int,
        val webView: TurboWebView,
        var title: String = "YouTube"
    )

    private lateinit var mainContent: LinearLayout
    private lateinit var topBarContainer: FrameLayout
    private lateinit var brandBar: LinearLayout
    private lateinit var searchBar: LinearLayout
    private lateinit var btnBackNav: ImageView
    private lateinit var tvTabCount: TextView
    private lateinit var etSearch: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var webViewContainer: FrameLayout
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var fullscreenContainer: FrameLayout

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = 0
    private var nextTabId = 1

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    @Volatile private var adBlockEnabled = true
    @Volatile private var sponsorBlockEnabled = true
    @Volatile private var bgPlayEnabled = true
    @Volatile private var hideShortsEnabled = false

    @Volatile private var mediaCurrentlyPlaying = false
    @Volatile private var lastKnownTitle = "CleanTube Music"
    @Volatile private var lastKnownArtist = "YouTube"
    private var isServiceRunning = false

    private val activeWebView: TurboWebView
        get() = tabs[activeTabIndex].webView

    private val adHosts = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "adservice.google.ca"
    )

    private val adPathKeywords = listOf(
        "/pagead/",
        "/ptracking",
        "/api/stats/ads",
        "/youtubei/v1/player/ad_break",
        "/youtubei/v1/log_event",
        "/get_midroll_",
        "/videogoodput"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        setContentView(R.layout.activity_main)

        PlaybackBridge.listener = this
        requestPermissionsIfNeeded()
        bindViews()
        setupInsets()
        setupTopBarAndSearch()
        setupBottomNav()
        setupBackNavigation()

        openNewTab("https://m.youtube.com", switchToTab = true)
    }

    private fun requestPermissionsIfNeeded() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        if (perms.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 101)
        }
    }

    private fun bindViews() {
        mainContent = findViewById(R.id.mainContent)
        topBarContainer = findViewById(R.id.topBarContainer)
        brandBar = findViewById(R.id.brandBar)
        searchBar = findViewById(R.id.searchBar)
        btnBackNav = findViewById(R.id.btnBackNav)
        tvTabCount = findViewById(R.id.tvTabCount)
        etSearch = findViewById(R.id.etSearch)
        progressBar = findViewById(R.id.progressBar)
        webViewContainer = findViewById(R.id.webViewContainer)
        bottomNav = findViewById(R.id.bottomNav)
        fullscreenContainer = findViewById(R.id.fullscreenContainer)
    }

    private fun setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(topBarContainer) { view, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            view.setPadding(dp(12), top + dp(8), dp(8), dp(8))
            insets
        }
    }

    private fun setupTopBarAndSearch() {
        val btnDownload: ImageButton = findViewById(R.id.btnDownload)
        val btnTabs: FrameLayout = findViewById(R.id.btnTabs)
        val btnSearchToggle: ImageButton = findViewById(R.id.btnSearchToggle)
        val btnSearchClose: ImageButton = findViewById(R.id.btnSearchClose)
        val btnSearchClear: ImageButton = findViewById(R.id.btnSearchClear)
        val btnSettings: ImageButton = findViewById(R.id.btnSettings)

        btnBackNav.setOnClickListener {
            if (activeWebView.canGoBack()) activeWebView.goBack()
        }

        btnDownload.setOnClickListener {
            val currentUrl = activeWebView.url ?: ""
            val currentTitle = activeWebView.title ?: "YouTube Video"
            if (isYouTubeVideoUrl(currentUrl)) {
                showDownloadSheet(currentUrl, currentTitle)
            } else {
                Toast.makeText(this, "Open a video first, or long-press any video to download", Toast.LENGTH_SHORT).show()
            }
        }

        btnTabs.setOnClickListener {
            showTabsSheet()
        }

        btnSearchToggle.setOnClickListener {
            brandBar.visibility = View.GONE
            searchBar.visibility = View.VISIBLE
            etSearch.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etSearch, InputMethodManager.SHOW_IMPLICIT)
        }

        btnSearchClose.setOnClickListener { closeSearchBar() }
        btnSearchClear.setOnClickListener { etSearch.text.clear() }

        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val query = etSearch.text.toString().trim()
                if (query.isNotEmpty()) {
                    val encoded = Uri.encode(query)
                    activeWebView.loadUrl("https://m.youtube.com/results?search_query=$encoded")
                    closeSearchBar()
                }
                true
            } else {
                false
            }
        }

        btnSettings.setOnClickListener { showControlsBottomSheet() }
    }

    private fun closeSearchBar() {
        searchBar.visibility = View.GONE
        brandBar.visibility = View.VISIBLE
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearch.windowToken, 0)
    }

    // ==================== MULTI-TAB MANAGEMENT ====================

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(): TurboWebView {
        val wv = TurboWebView(this).apply {
            backgroundPlayEnabled = bgPlayEnabled
            setBackgroundColor(Color.parseColor("#030303"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val settings = wv.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(wv, true)

        wv.addJavascriptInterface(AndroidJsBridge(), "AndroidBridge")

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(
                wv,
                getDocumentStartScript(),
                setOf("*")
            )
        }

        // Long-press any video thumbnail or link to Open in New Tab / Download
        wv.setOnLongClickListener {
            val result = wv.hitTestResult
            val url = result.extra
            if (!url.isNullOrBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
                showLinkActionSheet(url)
                true
            } else {
                // Fallback: ask JS for the nearest <a> video link at the last touch point
                wv.evaluateJavascript("window.__ctLastTouchedHref || ''") { raw ->
                    val cleaned = raw?.trim('"')?.replace("\\u0026", "&") ?: ""
                    if (cleaned.startsWith("http")) {
                        showLinkActionSheet(cleaned)
                    }
                }
                false
            }
        }

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (!adBlockEnabled || request == null) {
                    return super.shouldInterceptRequest(view, request)
                }
                val url = request.url.toString()
                val host = request.url.host?.lowercase() ?: ""
                val isAdHost = adHosts.any { host == it || host.endsWith(".$it") }
                val isAdPath = adPathKeywords.any { url.contains(it) }

                if (isAdHost || isAdPath) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val host = uri.host?.lowercase() ?: ""
                if (host.endsWith("youtube.com") ||
                    host.endsWith("youtu.be") ||
                    host.endsWith("google.com") ||
                    host.endsWith("gstatic.com")
                ) {
                    return false
                }
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: Exception) {
                }
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val tab = tabs.find { it.webView === view }
                if (tab != null && !view?.title.isNullOrBlank()) {
                    tab.title = view?.title?.replace(" - YouTube", "")?.trim() ?: "YouTube"
                }
                if (view === activeWebView) {
                    btnBackNav.visibility = if (activeWebView.canGoBack()) View.VISIBLE else View.GONE
                }
                view?.evaluateJavascript(getRuntimeScript(), null)
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view !== activeWebView) return
                if (newProgress < 100) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                val tab = tabs.find { it.webView === view }
                if (tab != null && !title.isNullOrBlank()) {
                    tab.title = title.replace(" - YouTube", "").trim()
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                val newTab = openNewTab(url = null, switchToTab = true)
                val transport = resultMsg?.obj as? WebView.WebViewTransport
                transport?.webView = newTab.webView
                resultMsg?.sendToTarget()
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                fullscreenContainer.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                fullscreenContainer.visibility = View.VISIBLE
                mainContent.visibility = View.GONE
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                hideSystemBars()
            }

            override fun onHideCustomView() {
                if (customView == null) return
                fullscreenContainer.removeView(customView)
                customView = null
                fullscreenContainer.visibility = View.GONE
                mainContent.visibility = View.VISIBLE
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                showSystemBars()
            }
        }

        return wv
    }

    private fun openNewTab(url: String?, switchToTab: Boolean): BrowserTab {
        val wv = createConfiguredWebView()
        val tab = BrowserTab(id = nextTabId++, webView = wv, title = "New Tab")
        tabs.add(tab)
        webViewContainer.addView(wv)

        if (!url.isNullOrBlank()) {
            wv.loadUrl(url)
        }

        if (switchToTab) {
            switchToTab(tabs.lastIndex)
        } else {
            wv.visibility = View.GONE
            updateTabCounter()
        }
        return tab
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        activeTabIndex = index
        tabs.forEachIndexed { i, tab ->
            tab.webView.visibility = if (i == activeTabIndex) View.VISIBLE else View.GONE
        }
        btnBackNav.visibility = if (activeWebView.canGoBack()) View.VISIBLE else View.GONE
        updateTabCounter()
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        if (tabs.size == 1) {
            tabs[0].webView.loadUrl("https://m.youtube.com")
            return
        }
        val removed = tabs.removeAt(index)
        webViewContainer.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.destroy()

        if (activeTabIndex >= tabs.size) {
            activeTabIndex = tabs.lastIndex
        }
        switchToTab(activeTabIndex)
    }

    private fun updateTabCounter() {
        tvTabCount.text = tabs.size.toString()
    }

    private fun showTabsSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_tabs, null)
        dialog.setContentView(view)

        val btnNewTab = view.findViewById<MaterialButton>(R.id.btnNewTab)
        val listContainer = view.findViewById<LinearLayout>(R.id.tabsListContainer)

        btnNewTab.setOnClickListener {
            openNewTab("https://m.youtube.com", switchToTab = true)
            dialog.dismiss()
        }

        fun renderTabs() {
            listContainer.removeAllViews()
            tabs.forEachIndexed { idx, tab ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    val isCurrent = idx == activeTabIndex
                    setBackgroundColor(Color.parseColor(if (isCurrent) "#242424" else "#151515"))
                    setPadding(dp(14), dp(12), dp(8), dp(12))
                    val lp = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    lp.bottomMargin = dp(8)
                    layoutParams = lp
                    setOnClickListener {
                        switchToTab(idx)
                        dialog.dismiss()
                    }
                }

                val titleView = TextView(this).apply {
                    text = if (idx == activeTabIndex) "▶  ${tab.title}" else tab.title
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }

                val closeBtn = ImageButton(this).apply {
                    setImageResource(R.drawable.ic_close)
                    setBackgroundColor(Color.TRANSPARENT)
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                    setOnClickListener {
                        closeTab(idx)
                        if (tabs.size == 1) dialog.dismiss() else renderTabs()
                    }
                }

                row.addView(titleView)
                row.addView(closeBtn)
                listContainer.addView(row)
            }
        }

        renderTabs()
        dialog.show()
    }

    private fun showLinkActionSheet(url: String) {
        val dialog = BottomSheetDialog(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
            setPadding(dp(20), dp(18), dp(20), dp(24))
        }

        val header = TextView(this).apply {
            text = url
            setTextColor(Color.parseColor("#AAAAAA"))
            textSize = 12f
            maxLines = 2
            setPadding(0, 0, 0, dp(14))
        }
        container.addView(header)

        fun addAction(label: String, accent: Boolean = false, onClick: () -> Unit) {
            val btn = MaterialButton(this).apply {
                text = label
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor(if (accent) "#FF0033" else "#1E1E1E"))
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(8)
                layoutParams = lp
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }
            container.addView(btn)
        }

        addAction("Open in New Tab", accent = true) {
            openNewTab(url, switchToTab = true)
        }
        addAction("Open in Background Tab") {
            openNewTab(url, switchToTab = false)
            Toast.makeText(this, "Opened in background tab (${tabs.size} tabs)", Toast.LENGTH_SHORT).show()
        }
        if (isYouTubeVideoUrl(url)) {
            addAction("Download Video / MP3") {
                showDownloadSheet(url, "YouTube Video")
            }
        }
        addAction("Copy Link") {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("YouTube Link", url))
            Toast.makeText(this, "Link copied", Toast.LENGTH_SHORT).show()
        }

        dialog.setContentView(container)
        dialog.show()
    }

    // ==================== DOWNLOAD SHEET ====================

    private fun isYouTubeVideoUrl(url: String): Boolean {
        return url.contains("youtube.com/watch") ||
            url.contains("youtu.be/") ||
            url.contains("youtube.com/shorts/")
    }

    private fun showDownloadSheet(videoUrl: String, title: String) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_download, null)
        dialog.setContentView(view)

        val tvTitle = view.findViewById<TextView>(R.id.tvDownloadTitle)
        tvTitle.text = title.replace(" - YouTube", "").trim().ifEmpty { videoUrl }

        fun bind(id: Int, preset: VideoDownloader.DownloadPreset) {
            view.findViewById<MaterialButton>(id).setOnClickListener {
                dialog.dismiss()
                VideoDownloader.startDownload(this, videoUrl, title, preset)
            }
        }

        bind(R.id.btnMp3High, VideoDownloader.DownloadPreset.MP3_HIGH)
        bind(R.id.btnMp3Std, VideoDownloader.DownloadPreset.MP3_STD)
        bind(R.id.btn360p, VideoDownloader.DownloadPreset.VIDEO_360P)
        bind(R.id.btn480p, VideoDownloader.DownloadPreset.VIDEO_480P)
        bind(R.id.btn720p, VideoDownloader.DownloadPreset.VIDEO_720P)
        bind(R.id.btn1080p, VideoDownloader.DownloadPreset.VIDEO_1080P)
        bind(R.id.btn1440p, VideoDownloader.DownloadPreset.VIDEO_1440P)
        bind(R.id.btn2160p, VideoDownloader.DownloadPreset.VIDEO_2160P)
        bind(R.id.btnBestVideo, VideoDownloader.DownloadPreset.VIDEO_BEST)

        dialog.show()
    }

    // ==================== CONTROLS SHEET ====================

    private fun showControlsBottomSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.bottom_sheet_controls, null)
        dialog.setContentView(view)

        val switchBgPlay = view.findViewById<MaterialSwitch>(R.id.switchBgPlay)
        val switchAdBlock = view.findViewById<MaterialSwitch>(R.id.switchAdBlock)
        val switchSponsorBlock = view.findViewById<MaterialSwitch>(R.id.switchSponsorBlock)
        val switchHideShorts = view.findViewById<MaterialSwitch>(R.id.switchHideShorts)
        val btnReloadPage = view.findViewById<MaterialButton>(R.id.btnReloadPage)
        val btnUpdateYtdlp = view.findViewById<MaterialButton>(R.id.btnUpdateYtdlp)
        val btnStopBgNow = view.findViewById<MaterialButton>(R.id.btnStopBgNow)

        switchBgPlay.isChecked = bgPlayEnabled
        switchAdBlock.isChecked = adBlockEnabled
        switchSponsorBlock.isChecked = sponsorBlockEnabled
        switchHideShorts.isChecked = hideShortsEnabled

        switchBgPlay.setOnCheckedChangeListener { _, checked ->
            bgPlayEnabled = checked
            tabs.forEach { it.webView.backgroundPlayEnabled = checked }
            if (!checked) stopBackgroundService()
        }

        switchAdBlock.setOnCheckedChangeListener { _, checked ->
            adBlockEnabled = checked
            tabs.forEach { it.webView.evaluateJavascript("window.__ctAdBlock = $checked;", null) }
            activeWebView.reload()
        }

        switchSponsorBlock.setOnCheckedChangeListener { _, checked ->
            sponsorBlockEnabled = checked
            tabs.forEach { it.webView.evaluateJavascript("window.__ctSponsorBlock = $checked;", null) }
        }

        switchHideShorts.setOnCheckedChangeListener { _, checked ->
            hideShortsEnabled = checked
            tabs.forEach {
                it.webView.evaluateJavascript("window.__ctSetHideShorts && window.__ctSetHideShorts($checked);", null)
            }
        }

        btnReloadPage.setOnClickListener {
            activeWebView.reload()
            dialog.dismiss()
        }

        btnUpdateYtdlp.setOnClickListener {
            dialog.dismiss()
            VideoDownloader.updateEngine(this)
        }

        btnStopBgNow.setOnClickListener {
            onMediaPause()
            stopBackgroundService()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun setupBottomNav() {
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    activeWebView.loadUrl("https://m.youtube.com")
                    true
                }
                R.id.nav_music -> {
                    activeWebView.loadUrl("https://m.youtube.com/channel/UC-9-kyTW8ZkZNDHQJ6FgpwQ")
                    true
                }
                R.id.nav_explore -> {
                    activeWebView.loadUrl("https://m.youtube.com/feed/explore")
                    true
                }
                R.id.nav_library -> {
                    activeWebView.loadUrl("https://m.youtube.com/feed/library")
                    true
                }
                else -> false
            }
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> activeWebView.webChromeClient?.onHideCustomView()
                    searchBar.visibility == View.VISIBLE -> closeSearchBar()
                    activeWebView.canGoBack() -> activeWebView.goBack()
                    tabs.size > 1 -> closeTab(activeTabIndex)
                    else -> {
                        if (bgPlayEnabled && mediaCurrentlyPlaying) {
                            moveTaskToBack(true)
                        } else {
                            finish()
                        }
                    }
                }
            }
        })
    }

    override fun onPause() {
        super.onPause()
        if (bgPlayEnabled) {
            tabs.forEach {
                it.webView.evaluateJavascript("window.__ctInBackground = true;", null)
                it.webView.onResume()
                it.webView.resumeTimers()
            }
            if (mediaCurrentlyPlaying && !isServiceRunning) {
                updateBackgroundService(lastKnownTitle, lastKnownArtist, true)
            }
        } else {
            tabs.forEach { it.webView.onPause() }
            stopBackgroundService()
        }
    }

    override fun onResume() {
        super.onResume()
        tabs.forEach {
            it.webView.evaluateJavascript("window.__ctInBackground = false;", null)
            it.webView.onResume()
            it.webView.resumeTimers()
        }
    }

    override fun onDestroy() {
        PlaybackBridge.listener = null
        stopBackgroundService()
        tabs.forEach {
            it.webView.stopLoading()
            it.webView.destroy()
        }
        tabs.clear()
        super.onDestroy()
    }

    override fun onMediaPlay() {
        runOnUiThread {
            activeWebView.evaluateJavascript(
                "window.__ctUserPaused = false; const v = document.querySelector('video'); if (v) v.play().catch(()=>{});",
                null
            )
        }
    }

    override fun onMediaPause() {
        runOnUiThread {
            tabs.forEach {
                it.webView.evaluateJavascript(
                    "window.__ctUserPaused = true; const v = document.querySelector('video'); if (v) v.pause();",
                    null
                )
            }
        }
    }

    override fun onMediaNext() {
        runOnUiThread {
            activeWebView.evaluateJavascript(
                "const btn = document.querySelector('.ytp-next-button, button[aria-label*=\"Next\"]'); if (btn) btn.click();",
                null
            )
        }
    }

    override fun onMediaPrevious() {
        runOnUiThread {
            activeWebView.evaluateJavascript(
                "const v = document.querySelector('video'); if (v && v.currentTime > 4) { v.currentTime = 0; } else { history.back(); }",
                null
            )
        }
    }

    override fun onMediaStop() {
        runOnUiThread {
            mediaCurrentlyPlaying = false
            isServiceRunning = false
            tabs.forEach {
                it.webView.evaluateJavascript(
                    "window.__ctUserPaused = true; const v = document.querySelector('video'); if (v) v.pause();",
                    null
                )
            }
        }
    }

    private fun updateBackgroundService(title: String, artist: String, playing: Boolean) {
        if (!bgPlayEnabled) return
        val intent = Intent(this, BackgroundPlayService::class.java).apply {
            action = BackgroundPlayService.ACTION_UPDATE
            putExtra(BackgroundPlayService.EXTRA_TITLE, title)
            putExtra(BackgroundPlayService.EXTRA_ARTIST, artist)
            putExtra(BackgroundPlayService.EXTRA_IS_PLAYING, playing)
        }
        try {
            ContextCompat.startForegroundService(this, intent)
            isServiceRunning = true
        } catch (_: Exception) {
        }
    }

    private fun stopBackgroundService() {
        isServiceRunning = false
        val intent = Intent(this, BackgroundPlayService::class.java).apply {
            action = BackgroundPlayService.ACTION_STOP
        }
        try {
            stopService(intent)
        } catch (_: Exception) {
        }
    }

    inner class AndroidJsBridge {
        @JavascriptInterface
        fun onPlaybackChanged(isPlaying: Boolean, title: String?, artist: String?) {
            mediaCurrentlyPlaying = isPlaying
            val cleanTitle = (title ?: "").replace(" - YouTube", "").trim().ifEmpty { "CleanTube Music" }
            val cleanArtist = (artist ?: "").trim().ifEmpty { "CleanTube Music" }
            lastKnownTitle = cleanTitle
            lastKnownArtist = cleanArtist

            runOnUiThread {
                if (bgPlayEnabled && (isPlaying || isServiceRunning)) {
                    updateBackgroundService(cleanTitle, cleanArtist, isPlaying)
                }
            }
        }

        @JavascriptInterface
        fun openUrlInNewTab(url: String?) {
            if (url.isNullOrBlank()) return
            runOnUiThread {
                openNewTab(url, switchToTab = true)
            }
        }
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun showSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun getDocumentStartScript(): String = """
(function() {
  try {
    Object.defineProperty(document, 'hidden', { get: () => false, configurable: true });
    Object.defineProperty(document, 'webkitHidden', { get: () => false, configurable: true });
    Object.defineProperty(document, 'visibilityState', { get: () => 'visible', configurable: true });
    Object.defineProperty(document, 'webkitVisibilityState', { get: () => 'visible', configurable: true });
    document.hasFocus = () => true;

    const blockedEvents = new Set(['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze', 'blur']);
    const origDocAdd = Document.prototype.addEventListener;
    Document.prototype.addEventListener = function(type, listener, options) {
      if (blockedEvents.has(type)) return;
      return origDocAdd.call(this, type, listener, options);
    };
    const origWinAdd = Window.prototype.addEventListener;
    Window.prototype.addEventListener = function(type, listener, options) {
      if (blockedEvents.has(type)) return;
      return origWinAdd.call(this, type, listener, options);
    };
  } catch (_) {}
})();
"""

    private fun getRuntimeScript(): String = """
(function () {
  if (window.__ctMusicRuntimeInit) return;
  window.__ctMusicRuntimeInit = true;
  window.__ctAdBlock = $adBlockEnabled;
  window.__ctSponsorBlock = $sponsorBlockEnabled;
  window.__ctInBackground = false;
  window.__ctUserPaused = false;
  window.__ctLastTouchedHref = '';

  // Track nearest link on touchstart so long-press works on any video card
  document.addEventListener('touchstart', (e) => {
    const a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
    window.__ctLastTouchedHref = a ? a.href : '';
  }, { passive: true, capture: true });

  // 1. YT Music OLED Dark Polish + Hide duplicate web bars & ads
  const style = document.createElement('style');
  style.id = 'cleantube-ytm-css';
  style.textContent = `
    html, body, ytm-app, .page-container {
      background-color: #030303 !important;
    }
    ytm-pivot-bar-renderer,
    ytm-mobile-topbar-renderer,
    ytm-mealbar-promo-renderer,
    ytm-upsell-dialog-renderer,
    ytm-promoted-sparkles-web-renderer,
    ytm-promoted-video-renderer,
    ytm-companion-ad-renderer,
    ytm-ad-slot-renderer,
    ytm-in-feed-ad-layout-renderer,
    .ad-showing .video-ads,
    .ytp-ad-overlay-container,
    .ytp-ad-message-container {
      display: none !important;
    }
    .page-container {
      padding-top: 0 !important;
      padding-bottom: 12px !important;
    }
  `;
  (document.head || document.documentElement).appendChild(style);

  window.__ctSetHideShorts = function(hide) {
    let s = document.getElementById('cleantube-hide-shorts');
    if (hide && !s) {
      s = document.createElement('style');
      s.id = 'cleantube-hide-shorts';
      s.textContent = 'ytm-reel-shelf-renderer, ytm-shorts-lockup-view-model { display: none !important; }';
      (document.head || document.documentElement).appendChild(s);
    } else if (!hide && s) {
      s.remove();
    }
  };
  window.__ctSetHideShorts($hideShortsEnabled);

  // 2. Bind <video> playback events to Android MediaSession & Background Auto-Resume Guard
  function getTrackInfo() {
    const titleEl = document.querySelector('h2.slim-video-information-title, .slim-video-metadata-header h2, title');
    const artistEl = document.querySelector('.slim-owner-channel-name, ytm-slim-owner-renderer .yt-core-attributed-string');
    const title = (titleEl && titleEl.textContent ? titleEl.textContent : document.title).trim();
    const artist = (artistEl && artistEl.textContent ? artistEl.textContent : 'YouTube').trim();
    return { title, artist };
  }

  function attachVideoHooks() {
    const video = document.querySelector('video');
    if (!video || video.__ctHooked) return;
    video.__ctHooked = true;

    video.addEventListener('playing', () => {
      window.__ctUserPaused = false;
      const info = getTrackInfo();
      if (window.AndroidBridge) {
        window.AndroidBridge.onPlaybackChanged(true, info.title, info.artist);
      }
    });

    video.addEventListener('pause', () => {
      if (window.__ctInBackground && !window.__ctUserPaused && !video.ended) {
        setTimeout(() => {
          if (window.__ctInBackground && !window.__ctUserPaused && video.paused && !video.ended) {
            video.play().catch(() => {});
          }
        }, 120);
        return;
      }
      const info = getTrackInfo();
      if (window.AndroidBridge) {
        window.AndroidBridge.onPlaybackChanged(false, info.title, info.artist);
      }
    });
  }

  // 3. Lightweight ad skipper + video hook checker
  const skipSelectors = '.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, button[id^="skip-button"]';
  setInterval(() => {
    attachVideoHooks();
    if (!window.__ctAdBlock) return;
    const player = document.querySelector('#movie_player, .html5-video-player');
    if (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) {
      const video = document.querySelector('video');
      if (video) {
        video.muted = true;
        if (isFinite(video.duration) && video.duration > 0) {
          video.currentTime = video.duration;
        } else {
          video.playbackRate = 16;
        }
      }
      const btn = document.querySelector(skipSelectors);
      if (btn) btn.click();
    }
  }, 500);

  // 4. Lightweight SponsorBlock
  let lastVideoId = null;
  let sponsorSegments = [];

  async function loadSponsorSegments(videoId) {
    sponsorSegments = [];
    if (!videoId || !window.__ctSponsorBlock) return;
    try {
      const resp = await fetch(
        'https://sponsor.ajay.app/api/skipSegments?videoID=' +
        encodeURIComponent(videoId) +
        '&categories=' + encodeURIComponent(JSON.stringify(['sponsor', 'selfpromo']))
      );
      if (resp.ok) {
        const data = await resp.json();
        if (Array.isArray(data)) {
          sponsorSegments = data.map(item => item.segment).filter(Boolean);
        }
      }
    } catch (_) {}
  }

  setInterval(() => {
    if (!window.__ctSponsorBlock) return;
    const params = new URLSearchParams(location.search);
    const vid = params.get('v');
    if (vid !== lastVideoId) {
      lastVideoId = vid;
      loadSponsorSegments(vid);
    }
    if (sponsorSegments.length > 0) {
      const video = document.querySelector('video');
      if (video && !video.paused) {
        const t = video.currentTime;
        for (const [start, end] of sponsorSegments) {
          if (t >= start && t < end - 0.5) {
            video.currentTime = end;
            break;
          }
        }
      }
    }
  }, 800);
})();
"""
}
