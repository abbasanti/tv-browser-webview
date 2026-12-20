package com.tvbrowser.app

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.os.Bundle
import android.os.Message
import android.os.SystemClock
import android.util.Patterns
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.security.SecureRandom
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    private lateinit var mainBrowserLayout: LinearLayout
    private lateinit var webViewContainer: FrameLayout
    private lateinit var urlInput: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var topBar: LinearLayout
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var cursorView: ImageView
    private lateinit var btnCursorMode: Button
    private lateinit var btnDesktopMode: Button
    private lateinit var btnTabsCount: Button

    // Selector de pestañas estilo Chrome Android
    private lateinit var tabSwitcherOverlay: LinearLayout
    private lateinit var rvTabs: RecyclerView
    private lateinit var btnNewTab: Button
    private lateinit var btnCloseAllTabs: Button
    private lateinit var btnCloseSwitcher: Button
    private lateinit var tabsAdapter: TabsAdapter

    // Envío de links desde el celular (servidor local + código QR)
    private lateinit var sendOverlay: LinearLayout
    private lateinit var imgQr: ImageView
    private lateinit var txtSendHint: TextView
    private lateinit var txtSendAddress: TextView
    private lateinit var btnCloseSend: Button
    private lateinit var btnSendLink: Button
    private var linkServer: LinkServer? = null
    private var linkToken = ""

    private val tabs = mutableListOf<TabItem>()
    private var activeTabIndex = -1

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var cursorModeEnabled = true
    private var desktopModeEnabled = true
    private var cursorX = 500f
    private var cursorY = 350f
    private val cursorStep = 38f

    private val defaultHomeUrl = "https://www.google.com"
    private val desktopUserAgent =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val activeWebView: WebView?
        get() = if (activeTabIndex in tabs.indices) tabs[activeTabIndex].webView else null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainBrowserLayout = findViewById(R.id.mainBrowserLayout)
        webViewContainer = findViewById(R.id.webViewContainer)
        urlInput = findViewById(R.id.urlInput)
        progressBar = findViewById(R.id.progressBar)
        topBar = findViewById(R.id.topBar)
        fullscreenContainer = findViewById(R.id.fullscreenContainer)
        cursorView = findViewById(R.id.cursorView)
        btnCursorMode = findViewById(R.id.btnCursorMode)
        btnDesktopMode = findViewById(R.id.btnDesktopMode)
        btnTabsCount = findViewById(R.id.btnTabsCount)

        tabSwitcherOverlay = findViewById(R.id.tabSwitcherOverlay)
        rvTabs = findViewById(R.id.rvTabs)
        btnNewTab = findViewById(R.id.btnNewTab)
        btnCloseAllTabs = findViewById(R.id.btnCloseAllTabs)
        btnCloseSwitcher = findViewById(R.id.btnCloseSwitcher)

        sendOverlay = findViewById(R.id.sendOverlay)
        imgQr = findViewById(R.id.imgQr)
        txtSendHint = findViewById(R.id.txtSendHint)
        txtSendAddress = findViewById(R.id.txtSendAddress)
        btnCloseSend = findViewById(R.id.btnCloseSend)
        btnSendLink = findViewById(R.id.btnSendLink)

        val btnBack: Button = findViewById(R.id.btnBack)
        val btnForward: Button = findViewById(R.id.btnForward)
        val btnReload: Button = findViewById(R.id.btnReload)
        val btnHome: Button = findViewById(R.id.btnHome)
        val btnGo: Button = findViewById(R.id.btnGo)

        setupTabSwitcher()
        setupLinkReceiver()

        btnBack.setOnClickListener {
            activeWebView?.let { if (it.canGoBack()) it.goBack() }
        }

        btnForward.setOnClickListener {
            activeWebView?.let { if (it.canGoForward()) it.goForward() }
        }

        btnReload.setOnClickListener {
            activeWebView?.reload()
        }

        btnHome.setOnClickListener {
            loadUrlOrSearch(defaultHomeUrl)
        }

        btnGo.setOnClickListener {
            loadUrlOrSearch(urlInput.text.toString())
            hideKeyboard()
        }

        btnTabsCount.setOnClickListener {
            openTabSwitcher()
        }

        btnNewTab.setOnClickListener {
            createNewTab(defaultHomeUrl, switchTo = true)
            closeTabSwitcher()
        }

        btnCloseAllTabs.setOnClickListener {
            closeAllTabsAndOpenNew()
        }

        btnCloseSwitcher.setOnClickListener {
            closeTabSwitcher()
        }

        btnCursorMode.setOnClickListener {
            cursorModeEnabled = !cursorModeEnabled
            updateCursorVisibility()
            val status = if (cursorModeEnabled) {
                "Puntero virtual ACTIVADO (cruceta + OK)"
            } else {
                "Puntero virtual DESACTIVADO (scroll directo)"
            }
            Toast.makeText(this, status, Toast.LENGTH_SHORT).show()
        }

        btnDesktopMode.setOnClickListener {
            desktopModeEnabled = !desktopModeEnabled
            tabs.forEach { applyUserAgent(it.webView) }
            activeWebView?.reload()
            btnDesktopMode.text = if (desktopModeEnabled) "PC: ON" else "PC: OFF"
        }

        urlInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                loadUrlOrSearch(urlInput.text.toString())
                hideKeyboard()
                activeWebView?.requestFocus()
                true
            } else {
                false
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> exitFullscreen()
                    sendOverlay.visibility == View.VISIBLE -> closeSendOverlay()
                    tabSwitcherOverlay.visibility == View.VISIBLE -> closeTabSwitcher()
                    activeWebView?.canGoBack() == true -> activeWebView?.goBack()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })

        webViewContainer.post {
            cursorX = webViewContainer.width / 2f
            cursorY = webViewContainer.height / 2f
            updateCursorVisibility()
        }

        // Abrir la primera pestaña al iniciar
        createNewTab(defaultHomeUrl, switchTo = true)
    }

    override fun onDestroy() {
        linkServer?.stop()
        super.onDestroy()
    }

    private fun setupTabSwitcher() {
        tabsAdapter = TabsAdapter(
            tabs = tabs,
            getActiveIndex = { activeTabIndex },
            onTabSelected = { index ->
                switchToTab(index)
                closeTabSwitcher()
            },
            onTabMenu = { index ->
                showTabMenu(index)
            }
        )
        rvTabs.layoutManager = GridLayoutManager(this, 3)
        rvTabs.adapter = tabsAdapter
    }

    private fun openTabSwitcher() {
        captureCurrentTabPreview()
        tabsAdapter.notifyDataSetChanged()
        cursorView.visibility = View.GONE

        // Bloquear foco en el navegador de fondo para que el D-Pad NO se escape detrás del modal
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        mainBrowserLayout.visibility = View.INVISIBLE

        tabSwitcherOverlay.visibility = View.VISIBLE
        tabSwitcherOverlay.bringToFront()

        // Enfocar directamente la cuadrícula o el botón "+ Nueva pestaña"
        rvTabs.post {
            val targetHolder = rvTabs.findViewHolderForAdapterPosition(activeTabIndex)
            if (targetHolder != null) {
                targetHolder.itemView.requestFocus()
            } else {
                btnNewTab.requestFocus()
            }
        }
    }

    private fun closeTabSwitcher() {
        tabSwitcherOverlay.visibility = View.GONE

        // Restaurar foco y visibilidad del navegador principal
        mainBrowserLayout.visibility = View.VISIBLE
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        activeWebView?.requestFocus()
        updateCursorVisibility()
    }

    private fun captureCurrentTabPreview() {
        if (activeTabIndex !in tabs.indices) return
        val tab = tabs[activeTabIndex]
        val wv = tab.webView
        if (wv.width <= 0 || wv.height <= 0) return
        try {
            val scale = 0.25f
            val bmpWidth = max(1, (wv.width * scale).toInt())
            val bmpHeight = max(1, (wv.height * scale).toInt())
            val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            wv.draw(canvas)
            tab.preview?.recycle()
            tab.preview = bitmap
        } catch (_: Exception) {
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createNewTab(initialUrl: String?, switchTo: Boolean = true): TabItem {
        val wv = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFocusable = true
            isFocusableInTouchMode = true
        }

        val tabItem = TabItem(
            webView = wv,
            title = "Nueva pestaña",
            url = initialUrl ?: defaultHomeUrl
        )

        configureWebView(tabItem)
        tabs.add(tabItem)
        updateTabCounterBadge()

        val newIndex = tabs.size - 1
        if (switchTo) {
            switchToTab(newIndex)
        }

        if (!initialUrl.isNullOrBlank()) {
            loadUrlOrSearchInTab(tabItem, initialUrl)
        }
        return tabItem
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return

        if (activeTabIndex in tabs.indices && activeTabIndex != index) {
            tabs[activeTabIndex].webView.onPause()
        }

        activeTabIndex = index
        val selectedTab = tabs[index]

        webViewContainer.removeAllViews()
        (selectedTab.webView.parent as? ViewGroup)?.removeView(selectedTab.webView)
        webViewContainer.addView(selectedTab.webView)

        selectedTab.webView.onResume()
        if (tabSwitcherOverlay.visibility != View.VISIBLE) {
            selectedTab.webView.requestFocus()
        }

        urlInput.setText(selectedTab.url)
        progressBar.visibility = View.GONE
        updateTabCounterBadge()
        updateCursorVisibility()
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return

        val removedTab = tabs.removeAt(index)
        removedTab.preview?.recycle()
        webViewContainer.removeView(removedTab.webView)
        removedTab.webView.stopLoading()
        removedTab.webView.destroy()

        if (tabs.isEmpty()) {
            activeTabIndex = -1
            createNewTab(defaultHomeUrl, switchTo = true)
            closeTabSwitcher()
            return
        }

        if (index == activeTabIndex) {
            val nextIndex = min(index, tabs.size - 1)
            activeTabIndex = -1
            switchToTab(nextIndex)
        } else if (index < activeTabIndex) {
            activeTabIndex -= 1
        }

        updateTabCounterBadge()
        tabsAdapter.notifyDataSetChanged()

        // Mantener el foco dentro del selector tras cerrar una pestaña
        rvTabs.post {
            val focusIdx = min(index, tabs.size - 1)
            val holder = rvTabs.findViewHolderForAdapterPosition(focusIdx)
            if (holder != null) {
                holder.itemView.requestFocus()
            } else {
                btnNewTab.requestFocus()
            }
        }
    }

    private fun closeAllTabsAndOpenNew() {
        tabs.forEach { tab ->
            tab.preview?.recycle()
            tab.webView.stopLoading()
            tab.webView.destroy()
        }
        tabs.clear()
        webViewContainer.removeAllViews()
        activeTabIndex = -1
        createNewTab(defaultHomeUrl, switchTo = true)
        closeTabSwitcher()
    }

    /** Menú de una pestaña (se abre manteniendo OK sobre la tarjeta). */
    private fun showTabMenu(index: Int) {
        if (index !in tabs.indices) return
        val tab = tabs[index]

        val labels = mutableListOf("Abrir", "Cerrar pestaña")
        val actions = mutableListOf<() -> Unit>(
            { switchToTab(index); closeTabSwitcher() },
            { closeTab(index) }
        )
        if (tabs.size > 1) {
            labels.add("Cerrar las demás")
            actions.add { closeOtherTabs(index) }
        }
        labels.add("Cancelar")
        actions.add { }

        AlertDialog.Builder(this)
            .setTitle(tab.title.ifBlank { "Nueva pestaña" })
            .setItems(labels.toTypedArray()) { _, which ->
                // Se ejecuta cuando el menú ya se cerró, para no perder el foco del D-Pad
                rvTabs.post { actions[which]() }
            }
            .show()
    }

    private fun closeOtherTabs(keepIndex: Int) {
        if (keepIndex !in tabs.indices) return
        val keep = tabs[keepIndex]
        tabs.filter { it !== keep }.forEach { tab ->
            tab.preview?.recycle()
            webViewContainer.removeView(tab.webView)
            tab.webView.stopLoading()
            tab.webView.destroy()
        }
        tabs.clear()
        tabs.add(keep)
        activeTabIndex = -1
        switchToTab(0)
        updateTabCounterBadge()
        tabsAdapter.notifyDataSetChanged()
        rvTabs.post {
            rvTabs.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
                ?: btnNewTab.requestFocus()
        }
    }

    private fun updateTabCounterBadge() {
        btnTabsCount.text = "[ ${tabs.size} ]"
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(tabItem: TabItem) {
        val wv = tabItem.webView
        val settings = wv.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.setSupportMultipleWindows(true)
        settings.javaScriptCanOpenWindowsAutomatically = true

        applyUserAgent(wv)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (url != null) tabItem.url = url
                if (activeWebView == wv) {
                    progressBar.visibility = View.VISIBLE
                    if (!urlInput.hasFocus() && url != null) {
                        urlInput.setText(url)
                    }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url != null) tabItem.url = url
                val pageTitle = view?.title
                if (!pageTitle.isNullOrBlank()) {
                    tabItem.title = pageTitle
                }
                if (activeWebView == wv) {
                    progressBar.visibility = View.GONE
                    if (!urlInput.hasFocus() && url != null) {
                        urlInput.setText(url)
                    }
                }
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    tabItem.title = title
                }
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (activeWebView == wv) {
                    progressBar.progress = newProgress
                    progressBar.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?
            ): Boolean {
                captureCurrentTabPreview()
                val newTab = createNewTab(initialUrl = null, switchTo = true)
                val transport = resultMsg?.obj as? WebView.WebViewTransport
                transport?.webView = newTab.webView
                resultMsg?.sendToTarget()
                Toast.makeText(this@MainActivity, "Nueva pestaña abierta", Toast.LENGTH_SHORT).show()
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                mainBrowserLayout.visibility = View.GONE
                cursorView.visibility = View.GONE
                fullscreenContainer.visibility = View.VISIBLE
                fullscreenContainer.addView(view)
            }

            override fun onHideCustomView() {
                exitFullscreen()
            }
        }
    }

    private fun exitFullscreen() {
        if (customView == null) return
        fullscreenContainer.removeView(customView)
        fullscreenContainer.visibility = View.GONE
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        mainBrowserLayout.visibility = View.VISIBLE
        updateCursorVisibility()
    }

    private fun applyUserAgent(wv: WebView) {
        wv.settings.userAgentString = if (desktopModeEnabled) {
            desktopUserAgent
        } else {
            WebSettings.getDefaultUserAgent(this)
        }
    }

    private fun loadUrlOrSearch(rawInput: String) {
        val currentTab = if (activeTabIndex in tabs.indices) tabs[activeTabIndex] else return
        loadUrlOrSearchInTab(currentTab, rawInput)
    }

    private fun loadUrlOrSearchInTab(tabItem: TabItem, rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        val finalUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            Patterns.WEB_URL.matcher(trimmed).matches() && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${trimmed.replace(" ", "+")}"
        }
        tabItem.url = finalUrl
        tabItem.webView.loadUrl(finalUrl)
    }

    private fun updateCursorVisibility() {
        val wv = activeWebView
        if (cursorModeEnabled &&
            wv != null &&
            wv.hasFocus() &&
            customView == null &&
            tabSwitcherOverlay.visibility != View.VISIBLE &&
            sendOverlay.visibility != View.VISIBLE
        ) {
            cursorView.visibility = View.VISIBLE
            cursorView.x = cursorX
            cursorView.y = cursorY + topBar.height
            btnCursorMode.text = "Puntero: ON"
        } else {
            cursorView.visibility = View.GONE
            btnCursorMode.text = if (cursorModeEnabled) "Puntero: ON" else "Puntero: OFF"
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Pantalla del QR abierta: el D-Pad solo se mueve dentro de ella
        if (sendOverlay.visibility == View.VISIBLE) {
            cursorView.visibility = View.GONE
            if (currentFocus == null || !isViewInside(currentFocus, sendOverlay)) {
                btnCloseSend.requestFocus()
            }
            return super.dispatchKeyEvent(event)
        }

        // Si el selector de pestañas está abierto, dejar que el D-Pad navegue libremente solo dentro del selector
        if (tabSwitcherOverlay.visibility == View.VISIBLE) {
            cursorView.visibility = View.GONE
            if (currentFocus == null || !isViewInside(currentFocus, tabSwitcherOverlay)) {
                btnNewTab.requestFocus()
            }
            return super.dispatchKeyEvent(event)
        }

        val wv = activeWebView
        if (cursorModeEnabled &&
            wv != null &&
            wv.hasFocus() &&
            customView == null
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (cursorY <= 15f) {
                            cursorView.visibility = View.GONE
                            urlInput.requestFocus()
                            return true
                        }
                        cursorY = max(0f, cursorY - cursorStep)
                        if (cursorY < 60f) wv.scrollBy(0, -120)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        val maxY = max(0f, (webViewContainer.height - cursorView.height).toFloat())
                        cursorY = min(maxY, cursorY + cursorStep)
                        if (cursorY > maxY - 60f) wv.scrollBy(0, 120)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        cursorX = max(0f, cursorX - cursorStep)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val maxX = max(0f, (webViewContainer.width - cursorView.width).toFloat())
                        cursorX = min(maxX, cursorX + cursorStep)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        simulateWebViewClick(wv, cursorX + 8f, cursorY + 8f)
                        return true
                    }
                }
            }
        }
        val handled = super.dispatchKeyEvent(event)
        updateCursorVisibility()
        return handled
    }

    private fun isViewInside(child: View?, parent: ViewGroup): Boolean {
        var current = child?.parent
        while (current != null) {
            if (current === parent) return true
            current = current.parent
        }
        return false
    }

    private fun simulateWebViewClick(wv: WebView, x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        val eventTime = SystemClock.uptimeMillis() + 40
        val downEvent = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_DOWN, x, y, 0)
        val upEvent = MotionEvent.obtain(downTime, eventTime + 40, MotionEvent.ACTION_UP, x, y, 0)
        wv.dispatchTouchEvent(downEvent)
        wv.dispatchTouchEvent(upEvent)
        downEvent.recycle()
        upEvent.recycle()
    }

    // ---------- Envío de links desde el celular ----------

    private fun setupLinkReceiver() {
        linkToken = getOrCreateLinkToken()
        linkServer = LinkServer(linkToken) { url ->
            runOnUiThread { receiveLink(url) }
        }.also { it.start() }

        btnSendLink.setOnClickListener { openSendOverlay() }
        btnCloseSend.setOnClickListener { closeSendOverlay() }
    }

    /** Código de acceso fijo (se guarda) para que el acceso directo del celular siga sirviendo. */
    private fun getOrCreateLinkToken(): String {
        val prefs = getSharedPreferences("tvbrowser", MODE_PRIVATE)
        val saved = prefs.getString("link_token", null)
        if (!saved.isNullOrEmpty()) return saved
        val bytes = ByteArray(4)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString("link_token", token).apply()
        return token
    }

    private fun openSendOverlay() {
        val ip = LinkServer.findLocalIp()
        val port = linkServer?.port ?: -1

        if (ip == null || port < 0) {
            imgQr.setImageDrawable(null)
            txtSendAddress.text = if (ip == null) "La TV no está conectada a una red" else "No se pudo iniciar el servidor"
        } else {
            val address = "http://$ip:$port/?k=$linkToken"
            imgQr.setImageBitmap(buildQrBitmap(address, 480))
            txtSendAddress.text = "http://$ip:$port"
        }

        cursorView.visibility = View.GONE
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        mainBrowserLayout.visibility = View.INVISIBLE

        sendOverlay.visibility = View.VISIBLE
        sendOverlay.bringToFront()
        btnCloseSend.requestFocus()
    }

    private fun closeSendOverlay() {
        sendOverlay.visibility = View.GONE
        mainBrowserLayout.visibility = View.VISIBLE
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        activeWebView?.requestFocus()
        updateCursorVisibility()
    }

    /** Llega un link (o una búsqueda) desde el celular: se abre en una pestaña nueva. */
    private fun receiveLink(raw: String) {
        if (sendOverlay.visibility == View.VISIBLE) closeSendOverlay()
        if (tabSwitcherOverlay.visibility == View.VISIBLE) closeTabSwitcher()
        if (customView != null) exitFullscreen()
        createNewTab(raw, switchTo = true)
        Toast.makeText(this, "Link recibido desde el celular", Toast.LENGTH_LONG).show()
    }

    private fun buildQrBitmap(text: String, size: Int): Bitmap {
        val hints = mapOf<EncodeHintType, Any>(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                pixels[y * size + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(urlInput.windowToken, 0)
    }
}
