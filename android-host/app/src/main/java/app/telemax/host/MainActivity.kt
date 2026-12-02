package app.telemax.host

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import android.webkit.ValueCallback
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private enum class Service(
        val title: String,
        val url: String,
        val allowedHosts: List<String>,
        val bridgeOrigin: String
    ) {
        TELEGRAM("Telegram", "https://web.telegram.org/", listOf("telegram.org", "t.me"), "https://web.telegram.org"),
        MAX("MAX", "https://web.max.ru/", listOf("max.ru"), "https://web.max.ru")
    }

    private val navBridge = NavBridge()
    private val renderRecoveries = mutableMapOf<Service, MutableList<Long>>()

    private lateinit var content: FrameLayout
    private lateinit var appRoot: LinearLayout
    private var systemTopInset = 0
    private var imeBottomInset = 0
    private lateinit var telegramView: WebView
    private lateinit var maxView: WebView
    private lateinit var brand: TextView
    private lateinit var brandIcon: TextView
    private lateinit var header: LinearLayout
    private lateinit var telegramTab: LinearLayout
    private lateinit var maxTab: LinearLayout
    private lateinit var navBar: LinearLayout
    private lateinit var progress: ProgressBar
    private var active = Service.TELEGRAM
    private var maxLoadStarted = false
    private val uiHandler = Handler(Looper.getMainLooper())
    private var navHidden = false
    private var navSuppressedByComposer = false
    private var navSuppressedByMediaViewer = false
    private var navSuppressedByChat = false
    private var navSuppressedByRecording = false
    private var imeVisible = false
    private var navHideTask: Runnable? = null
    private var navRevealTask: Runnable? = null
    private var pendingFileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermissionRequest: PermissionRequest? = null
    private var pendingWebPermissionNames: Array<String> = emptyArray()

    private var darkTheme = false
    private var pageBackground = Color.rgb(244, 247, 251)
    private var panelColor = Color.WHITE
    private var headerColor = Color.WHITE
    private var navBackground = Color.WHITE
    private var selectedColor = Color.rgb(220, 238, 255)
    private var mutedText = Color.rgb(100, 116, 139)
    private var primaryText = Color.rgb(23, 33, 43)

    // Known third-party analytics/advertising endpoints. Applied only to MAX;
    // core MAX domains and unknown hosts are deliberately left untouched.
    private val maxTelemetryHosts = setOf(
        "mc.yandex.ru",
        "appmetrica.yandex.com",
        "appmetrica.yandex.net",
        "top.mail.ru",
        "google-analytics.com",
        "googletagmanager.com",
        "clarity.ms",
        "hotjar.com",
        "doubleclick.net"
    )

    companion object {
        private const val FILE_CHOOSER_REQUEST = 4101
        private const val WEB_PERMISSION_REQUEST = 4102
        private const val NOTIFICATION_PERMISSION_REQUEST = 4103
        private const val RENDER_RECOVERY_WINDOW_MS = 60_000L
        private const val RENDER_RECOVERY_LIMIT = 2
        private const val RENDER_RECOVERY_DELAY_MS = 10_000L
    }

    override fun onPause() {
        // Persist WebView cookies before the app is backgrounded or replaced by an update.
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onStop() {
        // flush() is safe to call more than once and helps avoid losing the latest login state.
        CookieManager.getInstance().flush()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        // Let Android resize the WebView viewport naturally when the keyboard opens.
        window.setSoftInputMode(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            else
                android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        applyThemePalette()
        hideStatusBar()
        CookieManager.getInstance().setAcceptCookie(true)
        buildLayout()
        telegramView = createServiceView(Service.TELEGRAM)
        // Start MAX only when its tab is first opened. Loading both large SPAs
        // at startup can contend for the shared WebView/Chromium resources.
        maxView = createServiceView(Service.MAX, autoLoad = false)
        content.addView(telegramView, webViewLayoutParams())
        content.addView(maxView, webViewLayoutParams())
        navBar.bringToFront()
        select(if (intent.getStringExtra(MessengerNotificationListener.EXTRA_SOURCE) == MessengerNotificationListener.SOURCE_MAX) Service.MAX else Service.TELEGRAM)
        installNavAutoHide()
        showFirstLaunchGuideIfNeeded()
    }

    private fun applyThemePalette() {
        darkTheme = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        if (darkTheme) {
            pageBackground = Color.rgb(10, 16, 25)
            panelColor = Color.rgb(20, 30, 44)
            headerColor = Color.rgb(13, 21, 32)
            navBackground = Color.argb(174, 17, 26, 39)
            selectedColor = Color.argb(172, 42, 91, 132)
            mutedText = Color.rgb(151, 169, 190)
            primaryText = Color.WHITE
        } else {
            pageBackground = Color.rgb(244, 247, 251)
            panelColor = Color.WHITE
            headerColor = Color.WHITE
            navBackground = Color.argb(174, 255, 255, 255)
            selectedColor = Color.rgb(220, 238, 255)
            mutedText = Color.rgb(100, 116, 139)
            primaryText = Color.rgb(23, 33, 43)
        }
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        window.statusBarColor = Color.TRANSPARENT
        window.setBackgroundDrawable(ColorDrawable(pageBackground))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (darkTheme) {
                window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
            } else {
                window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            }
        }
    }

    private fun buildLayout() {
        appRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBackground)
        }
        val root = appRoot

        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setBackgroundColor(if (darkTheme) Color.rgb(18, 22, 29) else Color.rgb(248, 249, 251))
        }

        val topLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        brandIcon = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 25f
            includeFontPadding = false
            setTextColor(Color.WHITE)
            setPadding(dp(11), dp(7), dp(11), dp(7))
            background = roundedDrawable(Color.rgb(42, 145, 218), dp(14))
            elevation = dp(1).toFloat()
        }
        brand = TextView(this).apply {
            text = "Telegram"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(primaryText)
            letterSpacing = -0.025f
            includeFontPadding = false
            setPadding(dp(12), dp(4), dp(8), dp(4))
        }
        topLine.addView(brandIcon, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)
        ))
        topLine.addView(brand, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        header.addView(topLine)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(45, 151, 220))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(pageBackground)
            visibility = View.GONE
        }

        content = FrameLayout(this).apply {
            setBackgroundColor(pageBackground)
        }
        root.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(2)
        ))
        root.addView(content, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                setColor(navBackground)
                cornerRadius = dp(25).toFloat()
                setStroke(dp(1), if (darkTheme) Color.argb(85, 155, 190, 225) else Color.argb(105, 255, 255, 255))
            }
            elevation = dp(10).toFloat()
        }
        telegramTab = createNavTab(Service.TELEGRAM)
        maxTab = createNavTab(Service.MAX)
        navBar.addView(telegramTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        navBar.addView(maxTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        val navParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(62), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            setMargins(dp(18), dp(5), dp(18), dp(9))
        }
        content.addView(navBar, navParams)
        setContentView(root)
        root.setOnApplyWindowInsetsListener { _, insets ->
            val topInset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(
                    android.view.WindowInsets.Type.statusBars() or
                        android.view.WindowInsets.Type.displayCutout()
                ).top
            } else {
                @Suppress("DEPRECATION")
                insets.systemWindowInsetTop
            }
            val cutoutTop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                insets.displayCutout?.safeInsetTop ?: 0
            } else {
                0
            }
            systemTopInset = maxOf(topInset, cutoutTop)
            imeBottomInset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets.getInsets(android.view.WindowInsets.Type.ime()).bottom
            } else {
                0
            }
            applyWebViewInsets()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val keyboardNowVisible = insets.isVisible(android.view.WindowInsets.Type.ime())
                if (keyboardNowVisible != imeVisible) {
                    imeVisible = keyboardNowVisible
                    if (imeVisible) {
                        navRevealTask?.let(uiHandler::removeCallbacks)
                        navRevealTask = null
                        navSuppressedByComposer = true
                        hideNavBar()
                    } else if (!navSuppressedByChat && !navSuppressedByMediaViewer &&
                        !navSuppressedByRecording) {
                        navSuppressedByComposer = false
                        revealNavBar()
                    }
                }
            }
            navBar.layoutParams = (navBar.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = dp(9)
            }
            insets
        }
        root.requestApplyInsets()

        root.viewTreeObserver.addOnGlobalLayoutListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return@addOnGlobalLayoutListener
            val visibleFrame = Rect()
            root.getWindowVisibleDisplayFrame(visibleFrame)
            val obscuredHeight = root.rootView.height - visibleFrame.bottom
            val keyboardNowVisible = obscuredHeight > dp(160)
            if (keyboardNowVisible != imeVisible) {
                imeVisible = keyboardNowVisible
                if (imeVisible) {
                    navRevealTask?.let(uiHandler::removeCallbacks)
                    navRevealTask = null
                    navSuppressedByComposer = true
                    hideNavBar()
                } else {
                    navSuppressedByComposer = false
                    revealNavBar()
                }
            }
        }
    }

    private fun applyWebViewInsets() {
        val top = systemTopInset
        fun update(view: WebView) {
            val params = view.layoutParams as? FrameLayout.LayoutParams ?: return
            val bottom = imeBottomInset
            if (params.topMargin != top || params.bottomMargin != bottom) {
                params.topMargin = top
                params.bottomMargin = bottom
                view.layoutParams = params
            }
        }
        if (::telegramView.isInitialized) update(telegramView)
        if (::maxView.isInitialized) update(maxView)
    }

    private fun applyChatBottomInset() {
        applyWebViewInsets()
    }

    private fun updateSystemNavigationBarForChat(inChat: Boolean) {
        // System navigation geometry and flags stay identical in lists and chats.
        // Only the content state changes; this avoids Android's navigation-bar relayout flicker.
        applyChatBottomInset()
        applyStableSystemBars()
        if (::navBar.isInitialized) {
            navBar.layoutParams = (navBar.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = dp(9)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun applyStableSystemBars() {
        window.navigationBarColor = if (darkTheme) Color.rgb(18, 25, 36) else Color.rgb(245, 247, 250)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val flags = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            (if (!darkTheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        if (window.decorView.systemUiVisibility != flags) {
            window.decorView.systemUiVisibility = flags
        }
    }

    private fun hideStatusBar() {
        // Reapply exactly the same flags on focus changes; never toggle nav-bar layout modes.
        applyStableSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideStatusBar()
    }

    private fun showFirstLaunchGuideIfNeeded() {
        val prefs = getSharedPreferences("telemax_classic", MODE_PRIVATE)
        if (prefs.getBoolean("first_guide_shown", false)) return

        AlertDialog.Builder(this)
            .setTitle("Добро пожаловать в Telemax")
            .setMessage(
                "Telemax открывает Telegram и MAX в одном приложении.\n\n" +
                    "• Переключайтесь между Telegram и MAX с помощью панели внизу.\n" +
                    "• Войдите в каждый сервис под своей учётной записью.\n" +
                    "• Если включить доступ к уведомлениям, Telemax сможет читать заголовки и текст уведомлений установленных Telegram и MAX, чтобы показывать их копии. Содержимое обрабатывается на устройстве: приложение не сохраняет его и не отправляет на сервер. Уведомления с уровнем конфиденциальности «Секретное» не копируются.\n" +
                    "• Для показа копий разрешите уведомления, затем включите специальный доступ Telemax в настройках Android.\n" +
                    "• Для отправки фото и документов используйте системный выбор файлов Android.\n\n" +
                    "Важно: переписки и функции мессенджеров предоставляет их веб-версия."
            )
            .setPositiveButton("Настроить уведомления") { _, _ ->
                prefs.edit().putBoolean("first_guide_shown", true).apply()
                startNotificationSetup()
            }
            .setNegativeButton("Позже") { _, _ ->
                prefs.edit().putBoolean("first_guide_shown", true).apply()
            }
            .setCancelable(false)
            .show()
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences("telemax_classic", MODE_PRIVATE)
        if (prefs.getBoolean("awaiting_notification_listener_return", false)) {
            prefs.edit().putBoolean("awaiting_notification_listener_return", false).apply()
            if (MessengerNotificationListener.isAccessEnabled(this)) {
                Toast.makeText(this, "Доступ к уведомлениям включён", Toast.LENGTH_SHORT).show()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Доступ не включён")
                    .setMessage("Чтобы Telemax мог показывать копии уведомлений, включите переключатель Telemax на системном экране доступа к уведомлениям.")
                    .setPositiveButton("Повторить") { _, _ -> openNotificationListenerSettings() }
                    .setNegativeButton("Позже", null)
                    .show()
            }
        }
    }

    private fun startNotificationSetup() {
        if (MessengerNotificationListener.isAccessEnabled(this)) {
            Toast.makeText(this, "Доступ к уведомлениям уже включён", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
        } else {
            openNotificationListenerSettings()
        }
    }

    private fun openNotificationListenerSettings() {
        getSharedPreferences("telemax_classic", MODE_PRIVATE)
            .edit().putBoolean("awaiting_notification_listener_return", true).apply()
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!::telegramView.isInitialized || !::maxView.isInitialized) return
        val target = if (
            intent.getStringExtra(MessengerNotificationListener.EXTRA_SOURCE) ==
            MessengerNotificationListener.SOURCE_MAX
        ) Service.MAX else Service.TELEGRAM
        select(target)
    }

    private fun roundedDrawable(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun createServiceView(service: Service, autoLoad: Boolean = true): WebView {
        return WebView(this).apply {
            setBackgroundColor(pageBackground)
            // Keep the renderer important while this WebView is temporarily hidden.
            // Otherwise Android may waive its renderer priority after switching tabs,
            // which can leave the retained MAX/Telegram surface black after memory pressure.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)
            }
            // MAX Web login may rely on cross-site cookies during device linking/auth.
            // Android WebView blocks third-party cookies by default on modern targets.
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, service == Service.MAX)
            // Explicitly enable Chromium Safe Browsing for supported WebView versions.
            settings.safeBrowsingEnabled = true
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                settings.forceDark = if (service == Service.MAX) {
                    WebSettings.FORCE_DARK_OFF
                } else {
                    WebSettings.FORCE_DARK_AUTO
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    super.onReceivedError(view, request, error)
                    if (request.isForMainFrame && service == Service.MAX) {
                        runOnUiThread {
                            if (active == service && view.visibility == View.VISIBLE) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "MAX: ошибка загрузки (" + error.errorCode + "). Проверьте интернет и повторите попытку.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (request.isForMainFrame && service == Service.MAX) {
                        runOnUiThread {
                            if (active == service && view.visibility == View.VISIBLE) {
                                Toast.makeText(
                                    this@MainActivity,
                                    "MAX: сервер вернул HTTP " + errorResponse.statusCode + ".",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    android.util.Log.e(
                        "TelemaxWebView",
                        "${service.title} renderer terminated; didCrash=${detail.didCrash()}"
                    )
                    recoverWebView(service, view)
                    return true
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    installBridgeShim(view)
                    installComposerDetection(view)
                    installChatViewDetection(view, service)
                    installComposeButtonLift(view)
                    if (service == Service.MAX) installMaxNavigationMenu(view)
                    installMediaViewerDetection(view, service)
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase()
                    val host = uri.host?.lowercase().orEmpty()
                    // MAX may complete page loading and authentication through
                    // trusted HTTPS origins outside max.ru. Keep HTTPS navigation
                    // inside its WebView; the native bridge remains restricted to
                    // the exact MAX origin in installNativeBridge().
                    if (scheme == "https" && (
                            service == Service.MAX || service.allowedHosts.any {
                                host == it || host.endsWith(".$it")
                            }
                        )) {
                        return false
                    }
                    if (scheme == "tel") {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_DIAL, uri))
                        }
                        return true
                    }
                    if (scheme == "https" || scheme == "http") {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }
                    }
                    return true
                }
            }
            installNativeBridge(this, service)
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView,
                    filePathCallback: ValueCallback<Array<Uri>>,
                    fileChooserParams: FileChooserParams
                ): Boolean {
                    pendingFileChooserCallback?.onReceiveValue(null)
                    pendingFileChooserCallback = filePathCallback

                    val acceptedTypes = fileChooserParams.acceptTypes
                        .filter { it.isNotBlank() }
                        .flatMap { it.split(",") }
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()

                    val pickIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = when {
                            acceptedTypes.isEmpty() -> "*/*"
                            acceptedTypes.size == 1 -> acceptedTypes.first()
                            else -> "*/*"
                        }
                        if (acceptedTypes.size > 1) {
                            putExtra(Intent.EXTRA_MIME_TYPES, acceptedTypes.toTypedArray())
                        }
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                    }

                    return try {
                        startActivityForResult(
                            Intent.createChooser(pickIntent, "Выберите файл"),
                            FILE_CHOOSER_REQUEST
                        )
                        true
                    } catch (_: Exception) {
                        pendingFileChooserCallback = null
                        filePathCallback.onReceiveValue(null)
                        Toast.makeText(this@MainActivity, "Не удалось открыть выбор файлов", Toast.LENGTH_SHORT).show()
                        false
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest) {
                    runOnUiThread {
                        // Camera and microphone are granted only to the exact official
                        // WebView origin, never to arbitrary subdomains or MAX auth redirects.
                        val originAllowed = request.origin.toString() == service.bridgeOrigin
                        if (!originAllowed) {
                            request.deny()
                            return@runOnUiThread
                        }

                        val supportedResources = request.resources.filter {
                            it == PermissionRequest.RESOURCE_VIDEO_CAPTURE ||
                                it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                        }.toTypedArray()
                        if (supportedResources.isEmpty()) {
                            request.deny()
                            return@runOnUiThread
                        }

                        val requiredPermissions = buildList {
                            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in supportedResources) {
                                add(android.Manifest.permission.CAMERA)
                            }
                            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in supportedResources) {
                                add(android.Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        val missingPermissions = requiredPermissions.filter {
                            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
                        }

                        pendingWebPermissionRequest?.deny()
                        pendingWebPermissionRequest = request
                        pendingWebPermissionNames = supportedResources

                        if (missingPermissions.isEmpty()) {
                            grantPendingWebPermissions()
                        } else {
                            confirmWebRuntimePermissions(missingPermissions)
                        }
                    }
                }

                override fun onPermissionRequestCanceled(request: PermissionRequest) {
                    if (pendingWebPermissionRequest == request) {
                        pendingWebPermissionRequest = null
                        pendingWebPermissionNames = emptyArray()
                    }
                }

                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    if (service == active) {
                        this@MainActivity.progress.progress = newProgress
                        this@MainActivity.progress.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                    }
                }
            }
            if (autoLoad) loadUrl(service.url)
        }
    }

    private fun grantPendingWebPermissions() {
        val request = pendingWebPermissionRequest ?: return
        val resources = pendingWebPermissionNames
        pendingWebPermissionRequest = null
        pendingWebPermissionNames = emptyArray()
        request.grant(resources)
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != FILE_CHOOSER_REQUEST) return

        val callback = pendingFileChooserCallback ?: return
        pendingFileChooserCallback = null
        val results = if (resultCode == RESULT_OK) {
            WebChromeClient.FileChooserParams.parseResult(resultCode, data)
        } else {
            null
        }
        callback.onReceiveValue(results)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            openNotificationListenerSettings()
            return
        }
        if (requestCode != WEB_PERMISSION_REQUEST) return
        val allGranted = grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        if (allGranted) {
            grantPendingWebPermissions()
        } else {
            val deniedPermissions = permissions.indices
                .filter { index ->
                    grantResults.getOrNull(index) != PackageManager.PERMISSION_GRANTED
                }
                .map { index -> permissions[index] }
            denyPendingWebPermission()

            val prefs = getSharedPreferences("telemax_classic", MODE_PRIVATE)
            val permanentlyDenied = deniedPermissions.filter { permission ->
                prefs.getBoolean("web_permission_requested_$permission", false) &&
                    !shouldShowRequestPermissionRationale(permission)
            }
            if (permanentlyDenied.isNotEmpty()) {
                showWebPermissionSettingsDialog(permanentlyDenied)
            }
        }
    }

    private fun confirmWebRuntimePermissions(missingPermissions: List<String>) {
        val prefs = getSharedPreferences("telemax_classic", MODE_PRIVATE)
        val permanentlyDenied = missingPermissions.filter { permission ->
            prefs.getBoolean("web_permission_requested_$permission", false) &&
                !shouldShowRequestPermissionRationale(permission)
        }
        if (permanentlyDenied.isNotEmpty()) {
            showWebPermissionSettingsDialog(permanentlyDenied)
            return
        }

        val needsCamera = android.Manifest.permission.CAMERA in missingPermissions
        val needsMicrophone = android.Manifest.permission.RECORD_AUDIO in missingPermissions
        val requestedResources = buildList {
            if (needsCamera) add("камере")
            if (needsMicrophone) add("микрофону")
        }.joinToString(" и ")

        AlertDialog.Builder(this)
            .setTitle("Разрешить доступ к устройствам?")
            .setMessage(
                "Для записи голосовых сообщений и видеокружков Telemax нужен доступ к $requestedResources. " +
                    "После подтверждения Android покажет системный запрос разрешения."
            )
            .setPositiveButton("Продолжить") { _, _ ->
                if (pendingWebPermissionRequest == null) return@setPositiveButton
                prefs.edit().apply {
                    missingPermissions.forEach { permission ->
                        putBoolean("web_permission_requested_$permission", true)
                    }
                }.apply()
                requestPermissions(
                    missingPermissions.toTypedArray(),
                    WEB_PERMISSION_REQUEST
                )
            }
            .setNegativeButton("Не сейчас") { _, _ ->
                denyPendingWebPermission()
            }
            .setOnCancelListener {
                denyPendingWebPermission()
            }
            .show()
    }

    private fun showWebPermissionSettingsDialog(permissions: List<String>) {
        val needsCamera = android.Manifest.permission.CAMERA in permissions
        val needsMicrophone = android.Manifest.permission.RECORD_AUDIO in permissions
        val blockedResources = buildList {
            if (needsCamera) add("камеры")
            if (needsMicrophone) add("микрофона")
        }.joinToString(" и ")

        AlertDialog.Builder(this)
            .setTitle("Разрешение заблокировано")
            .setMessage(
                "Android больше не показывает системный запрос для доступа к $blockedResources. " +
                    "Разрешите доступ вручную в настройках приложения Telemax."
            )
            .setPositiveButton("Открыть настройки") { _, _ ->
                denyPendingWebPermission()
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            .setNegativeButton("Отмена") { _, _ ->
                denyPendingWebPermission()
            }
            .setOnCancelListener {
                denyPendingWebPermission()
            }
            .show()
    }

    private fun denyPendingWebPermission() {
        pendingWebPermissionRequest?.let { request ->
            runCatching { request.deny() }
        }
        pendingWebPermissionRequest = null
        pendingWebPermissionNames = emptyArray()
    }

    private fun select(service: Service, animate: Boolean = false) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        updateBrandForService(service)
        // Hold the dock hidden until the destination SPA reports its chat state.
        // This avoids a visible flash and repeated WebView resizing on tab changes.
        navRevealTask?.let(uiHandler::removeCallbacks)
        navRevealTask = null
        // Preserve the previous chat inset until the destination reports its
        // real state; only hide the dock immediately to prevent it flashing.
        navSuppressedByComposer = false
        navSuppressedByMediaViewer = false
        hideNavBar(immediate = true)
        if (active == service && telegramView.visibility == View.VISIBLE && maxView.visibility == View.GONE ||
            active == service && maxView.visibility == View.VISIBLE && telegramView.visibility == View.GONE
        ) {
            updateTab(telegramTab, service == Service.TELEGRAM)
            updateTab(maxTab, service == Service.MAX)
            currentWebView().evaluateJavascript(
                "window.__telemaxCheckChatView && window.__telemaxCheckChatView(true)", null
            )
            return
        }
        val target = if (service == Service.TELEGRAM) telegramView else maxView
        active = service
        if (service == Service.MAX && !maxLoadStarted) {
            maxLoadStarted = true
            target.loadUrl(Service.MAX.url)
        }
        telegramView.animate().cancel()
        maxView.animate().cancel()
        telegramView.translationX = 0f
        maxView.translationX = 0f
        telegramView.alpha = 1f
        maxView.alpha = 1f
        telegramView.visibility = if (service == Service.TELEGRAM) View.VISIBLE else View.GONE
        maxView.visibility = if (service == Service.MAX) View.VISIBLE else View.GONE
        updateTab(telegramTab, service == Service.TELEGRAM)
        updateTab(maxTab, service == Service.MAX)
        brand.contentDescription = "Telemax. Открыта вкладка " + service.title
        updateBrandForService(service)
        if (animate) {
            target.alpha = 0f
            target.translationY = dp(7).toFloat()
            target.animate().alpha(1f).translationY(0f).setDuration(230).start()
        } else {
            target.translationY = 0f
        }
        // Re-check the retained SPA state after switching; the bridge will
        // reveal the dock only if the destination is not inside a chat.
        target.post {
            target.evaluateJavascript("window.__telemaxCheckChatView && window.__telemaxCheckChatView(true)", null)
        }
        val currentProgress = currentWebView().progress
        progress.progress = currentProgress
        progress.visibility = if (currentProgress in 1..99) View.VISIBLE else View.GONE
    }

    private fun updateBrandForService(service: Service) {
        val telegram = service == Service.TELEGRAM
        val accent = if (telegram) Color.rgb(42, 145, 218) else Color.rgb(24, 164, 139)
        // Quiet neutral surface; messenger identity is carried by its own mark.
        header.setBackgroundColor(if (darkTheme) Color.rgb(20, 23, 29) else Color.rgb(249, 250, 252))
        brand.text = if (telegram) "Telegram" else "MAX"
        brand.setTextColor(primaryText)
        brand.textSize = 19f
        brand.letterSpacing = -0.02f
        brand.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        // Telegram's paper-plane mark and a distinct geometric MAX monogram.
        brandIcon.text = if (telegram) "➤" else "M"
        brandIcon.textSize = if (telegram) 25f else 22f
        brandIcon.rotation = if (telegram) -35f else 0f
        brandIcon.setTextColor(Color.WHITE)
        brandIcon.background = roundedDrawable(accent, dp(13))
        brandIcon.contentDescription = if (telegram) "Значок Telegram" else "Значок MAX"
        brandIcon.elevation = dp(1).toFloat()
        header.setPadding(dp(18), dp(10), dp(18), dp(10))
    }

    private fun createNavTab(service: Service): LinearLayout {
        val tab = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setPadding(dp(8), 0, dp(8), 0)
            foreground = RippleDrawable(
                android.content.res.ColorStateList.valueOf(
                    if (darkTheme) Color.argb(55, 190, 220, 255) else Color.argb(35, 40, 100, 160)
                ),
                null,
                roundedDrawable(if (darkTheme) Color.WHITE else Color.BLACK, dp(17))
            )
        }
        val icon = TextView(this).apply {
            text = if (service == Service.TELEGRAM) "➤" else "M"
            textSize = if (service == Service.TELEGRAM) 22f else 19f
            typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
            gravity = Gravity.CENTER
            includeFontPadding = false
            rotation = if (service == Service.TELEGRAM) -35f else 0f
            background = roundedDrawable(Color.TRANSPARENT, dp(16))
        }
        val label = TextView(this).apply {
            text = service.title
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            setPadding(dp(8), 0, 0, 0)
        }
        tab.addView(icon, LinearLayout.LayoutParams(dp(30), dp(32)))
        tab.addView(label, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        tab.tag = listOf(icon, label)
        tab.setOnClickListener {
            revealNavBar()
            tab.animate().cancel()
            tab.scaleX = 1f
            tab.scaleY = 1f
            tab.animate().scaleX(0.94f).scaleY(0.94f).setDuration(75)
                .withEndAction {
                    tab.animate().scaleX(1f).scaleY(1f).setDuration(190).start()
                    select(service, true)
                }.start()
        }
        return tab
    }

    private fun updateTab(tab: LinearLayout, selected: Boolean) {
        tab.background = if (selected) GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.rgb(38, 164, 232), Color.rgb(91, 91, 224))
        ).apply {
            cornerRadius = dp(19).toFloat()
        } else roundedDrawable(Color.TRANSPARENT, dp(19))
        val children = tab.tag as? List<*> ?: return
        val icon = children.getOrNull(0) as? TextView ?: return
        val label = children.getOrNull(1) as? TextView ?: return
        icon.setTextColor(if (selected) Color.WHITE else mutedText)
        icon.background = roundedDrawable(
            if (selected) Color.argb(42, 255, 255, 255) else Color.TRANSPARENT,
            dp(16)
        )
        label.setTextColor(if (selected) Color.WHITE else mutedText)
        tab.alpha = if (selected) 1f else 0.88f
        tab.animate().cancel()
        tab.animate().scaleX(if (selected) 1f else 0.98f).scaleY(if (selected) 1f else 0.98f)
            .setDuration(180).start()
    }

    private fun webViewFor(service: Service): WebView =
        if (service == Service.TELEGRAM) telegramView else maxView

    // Only the exact service origin and the main frame can send native messages.
    private fun installNativeBridge(view: WebView, service: Service) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        runCatching {
            WebViewCompat.addWebMessageListener(
                view, "TelemaxNative", setOf(service.bridgeOrigin)
            ) { _, message, _, isMainFrame, _ ->
                if (!isMainFrame) return@addWebMessageListener
                handleBridgeMessage(service, message.data)
            }
        }
    }

    private fun handleBridgeMessage(service: Service, raw: String?) {
        if (raw == null || raw.length > 200) return
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val flag = json.optBoolean("v", false)
        when (json.optString("m")) {
            "mediaViewerChanged" -> navBridge.mediaViewerChanged(flag, service)
            "chatViewChanged" -> navBridge.chatViewChanged(flag, service)
            "mainScrollChanged" -> navBridge.mainScrollChanged(flag)
            "composerActive" -> navBridge.composerActive()
            "composerInactive" -> navBridge.composerInactive()
            "recordingChanged" -> navBridge.recordingChanged(flag)
            "browsingInteraction" -> navBridge.browsingInteraction()
        }
    }

    // Preserve the existing window.TelemaxNav API used by injected page scripts.
    private fun installBridgeShim(view: WebView) {
        val script = """
            (function() {
              var native = window.TelemaxNative;
              if (!native || window.TelemaxNav) return;
              function send(m, v) {
                try { native.postMessage(JSON.stringify({m: m, v: v})); } catch (e) {}
              }
              window.TelemaxNav = {
                mediaViewerChanged: function(v) { send('mediaViewerChanged', !!v); },
                chatViewChanged: function(v) { send('chatViewChanged', !!v); },
                mainScrollChanged: function(v) { send('mainScrollChanged', !!v); },
                composerActive: function() { send('composerActive'); },
                composerInactive: function() { send('composerInactive'); },
                recordingChanged: function(v) { send('recordingChanged', !!v); },
                browsingInteraction: function() { send('browsingInteraction'); }
              };
            })();
        """.trimIndent()
        view.evaluateJavascript(script, null)
    }

    // Recreate a WebView if Chromium terminates its renderer process.
    private fun recoverWebView(service: Service, dead: WebView) {
        uiHandler.post {
            if (isFinishing || isDestroyed || webViewFor(service) !== dead) return@post

            val now = SystemClock.elapsedRealtime()
            val history = renderRecoveries.getOrPut(service) { mutableListOf() }
            history.removeAll { now - it > RENDER_RECOVERY_WINDOW_MS }
            val throttled = history.size >= RENDER_RECOVERY_LIMIT
            history.add(now)

            val wasVisible = dead.visibility == View.VISIBLE
            content.removeView(dead)
            dead.destroy()

            val fresh = createServiceView(service, autoLoad = !throttled)
            fresh.visibility = if (wasVisible) View.VISIBLE else View.GONE
            if (service == Service.TELEGRAM) telegramView = fresh else maxView = fresh
            content.addView(fresh, webViewLayoutParams())
                navBar.bringToFront()

            if (throttled) {
                uiHandler.postDelayed({
                    if (!isFinishing && !isDestroyed && webViewFor(service) === fresh) {
                        fresh.loadUrl(service.url)
                    }
                }, RENDER_RECOVERY_DELAY_MS)
            }
            if (service == active) {
                navSuppressedByMediaViewer = false
                navSuppressedByChat = true
                navSuppressedByComposer = false
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                updateSystemNavigationBarForChat(true)
                hideNavBar(immediate = true)
                progress.visibility = View.GONE
            }
            Toast.makeText(this, "${service.title}: страница перезагружена", Toast.LENGTH_SHORT).show()
        }
    }

    private inner class NavBridge {
        fun mediaViewerChanged(visible: Boolean, service: Service) {
            runOnUiThread {
                if (service != active) return@runOnUiThread
                navSuppressedByMediaViewer = visible
                requestedOrientation = if (visible) ActivityInfo.SCREEN_ORIENTATION_SENSOR
                    else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                if (visible) {
                    navHideTask?.let(uiHandler::removeCallbacks)
                    navHideTask = null
                    hideNavBar()
                } else if (!navSuppressedByComposer && !imeVisible) {
                    revealNavBar()
                }
            }
        }

        fun chatViewChanged(visible: Boolean, service: Service) {
            runOnUiThread {
                if (service != active) return@runOnUiThread
                navSuppressedByChat = visible
                updateSystemNavigationBarForChat(visible)
                if (visible) {
                    navRevealTask?.let(uiHandler::removeCallbacks)
                    navRevealTask = null
                    hideNavBar(immediate = true)
                } else if (!navSuppressedByMediaViewer && !imeVisible && !navSuppressedByRecording) {
                    // Leaving a chat is authoritative: clear stale composer
                    // suppression left behind by the chat's message editor.
                    navRevealTask?.let(uiHandler::removeCallbacks)
                    navRevealTask = null
                    navSuppressedByComposer = false
                    revealNavBar()
                }
            }
        }

        fun mainScrollChanged(scrolling: Boolean) {
            // Keep the native dock and Telegram compose button stable while scrolling.
            // Scrolling the messenger's chat list must not toggle app-level navigation.
        }
        fun composerActive() {
            runOnUiThread {
                navRevealTask?.let(uiHandler::removeCallbacks)
                navRevealTask = null
                navSuppressedByComposer = true
                navHideTask?.let(uiHandler::removeCallbacks)
                navHideTask = null
                hideNavBar(preserveWebViewInset = true)
            }
        }

        fun composerInactive() {
            runOnUiThread {
                if (navSuppressedByRecording) return@runOnUiThread
                navRevealTask?.let(uiHandler::removeCallbacks)
                navRevealTask = null
                if (imeVisible) {
                    navSuppressedByComposer = true
                    hideNavBar()
                } else {
                    navSuppressedByComposer = true
                    navRevealTask = Runnable {
                        navRevealTask = null
                        if (!imeVisible && !navSuppressedByMediaViewer) {
                            navSuppressedByComposer = false
                            revealNavBar()
                        }
                    }.also { uiHandler.postDelayed(it, 280) }
                }
            }
        }

        fun recordingChanged(recording: Boolean) {
            runOnUiThread {
                if (recording) {
                    navSuppressedByRecording = true
                    navSuppressedByComposer = true
                    navRevealTask?.let(uiHandler::removeCallbacks)
                    navRevealTask = null
                    navHideTask?.let(uiHandler::removeCallbacks)
                    navHideTask = null
                    hideNavBar(immediate = true)
                    updateSystemNavigationBarForChat(true)
                } else if (navSuppressedByRecording) {
                    navSuppressedByRecording = false
                    updateSystemNavigationBarForChat(navSuppressedByChat)
                    if (!navSuppressedByChat && !imeVisible && !navSuppressedByMediaViewer) {
                        navSuppressedByComposer = false
                        revealNavBar()
                    }
                }
            }
        }

        fun browsingInteraction() {
            runOnUiThread {
                if (imeVisible || navSuppressedByMediaViewer || navSuppressedByRecording) return@runOnUiThread
                navSuppressedByComposer = false
                revealNavBar()
            }
        }
    }

    private fun installComposerDetection(view: WebView) {
        val script = """
            (function() {
              if (window.__telemaxComposerDetection) return;
              window.__telemaxComposerDetection = true;
              var bridge = window.TelemaxNav;
              var timer = null;
              var recordingPointer = false;
              var recordingActive = false;
              var browseTimer = null;
              function setRecording(active) {
                if (recordingActive === active) return;
                recordingActive = active;
                if (bridge) bridge.recordingChanged(active);
              }
              function isComposer(el) {
                if (!el || !el.matches) return false;
                return el.matches('textarea, [contenteditable="true"], [role="textbox"]');
              }
              function label(el) {
                if (!el) return '';
                return [
                  el.getAttribute && el.getAttribute('aria-label'),
                  el.getAttribute && el.getAttribute('title'),
                  el.getAttribute && el.getAttribute('data-testid'),
                  el.innerText,
                  el.textContent
                ].filter(Boolean).join(' ').toLowerCase();
              }
              function isRecordControl(el) {
                var node = el && el.closest ? el.closest('button,[role=button], [aria-label], [title]') : null;
                return /record|microphone|voice|video message|round video|запис|голос|видео|кружок|микрофон/.test(label(node || el));
              }
              function recordingVisible() {
                var nodes = document.querySelectorAll(
                  '[aria-label], [title], [data-testid], button, [role="button"]'
                );
                for (var i = 0; i < nodes.length; i++) {
                  var node = nodes[i];
                  if (!node.getClientRects().length) continue;
                  var rect = node.getBoundingClientRect();
                  if (rect.bottom < window.innerHeight * 0.55) continue;
                  var style = window.getComputedStyle(node);
                  if (style.display === 'none' || style.visibility === 'hidden' || Number(style.opacity) === 0) continue;
                  var s = [
                    label(node),
                    node.className && String(node.className),
                    node.getAttribute && node.getAttribute('data-state')
                  ].filter(Boolean).join(' ').toLowerCase();
                  if (/recording|record audio|record video|stop recording|cancel recording|voice recording|audio recording|send voice|voice message recording|record-voice|recording-voice|recording-audio|идет запись|идёт запись|остановить запись|отменить запись|запись аудио|запись видео|запись голос|голосовое сообщение/.test(s)) return true;
                }
                return false;
              }
              function showIfIdle() {
                if (!recordingPointer && !recordingVisible() && !isComposer(document.activeElement)) {
                  setRecording(false);
                  bridge && bridge.composerInactive();
                }
              }
              var scrollStopTimer = null;
              document.addEventListener('scroll', function() {
                if (window.__telemaxIsChatOpen && window.__telemaxIsChatOpen()) return;
                if (!recordingVisible() && !isComposer(document.activeElement) && bridge) {
                  bridge.mainScrollChanged(true);
                  clearTimeout(scrollStopTimer);
                  scrollStopTimer = setTimeout(function() {
                    if (!(window.__telemaxIsChatOpen && window.__telemaxIsChatOpen())) {
                      bridge.mainScrollChanged(false);
                    }
                  }, 650);
                }
              }, true);
              document.addEventListener('focusin', function(e) {
                if (isComposer(e.target)) { if (bridge) bridge.composerActive(); }
              }, true);
              document.addEventListener('focusout', function(e) {
                if (isComposer(e.target)) { clearTimeout(timer); showIfIdle(); }
              }, true);
              document.addEventListener('pointerdown', function(e) {
                if (isRecordControl(e.target)) {
                  recordingPointer = true;
                  setRecording(true);
                  if (bridge) bridge.composerActive();
                }
              }, true);
              ['pointerup', 'pointercancel'].forEach(function(type) {
                document.addEventListener(type, function() {
                  if (!recordingPointer) return;
                  recordingPointer = false;
                  clearTimeout(timer);
                  timer = setTimeout(function() {
                    if (recordingVisible()) {
                      setRecording(true);
                      if (bridge) bridge.composerActive();
                    } else {
                      setRecording(false);
                      showIfIdle();
                    }
                  }, 450);
                }, true);
              });
              window.__telemaxResetComposer = function() {
                recordingPointer = false;
                clearTimeout(timer);
                setRecording(false);
                if (isComposer(document.activeElement) && document.activeElement.blur) document.activeElement.blur();
                if (bridge) bridge.composerInactive();
              };
              var observer = new MutationObserver(function() {
                if (recordingVisible()) {
                  setRecording(true);
                  if (bridge) bridge.composerActive();
                } else if (!recordingPointer && !isComposer(document.activeElement)) {
                  setRecording(false);
                  clearTimeout(timer);
                  timer = setTimeout(showIfIdle, 700);
                }
              });
              observer.observe(document.documentElement, {subtree:true, childList:true, attributes:true, attributeFilter:['aria-label','title','class','data-testid']});
            })();
        """.trimIndent()
        view.evaluateJavascript(script, null)
    }


    private fun installChatViewDetection(view: WebView, service: Service) {
        val script = """
            (function() {
              if (window.__telemaxChatViewDetection) return;
              window.__telemaxChatViewDetection = true;
              var bridge = window.TelemaxNav;
              var lastState = null;
              var timer = null;
              function visible(el) {
                if (!el || !el.getClientRects().length) return false;
                var s = getComputedStyle(el);
                return s.display !== 'none' && s.visibility !== 'hidden' && Number(s.opacity) > 0.02;
              }
              function chatOpen() {
                var path = (location.pathname + location.hash).toLowerCase();
                if (/(^|[\\/#])(chat|conversation|messages?)([\\/?#]|$)/.test(path)) return true;
                var editors = Array.from(document.querySelectorAll(
                  'textarea, [contenteditable="true"], [role="textbox"], input'
                )).filter(visible);
                var messageEditor = editors.some(function(el) {
                  var hint = [el.getAttribute('placeholder'), el.getAttribute('aria-label'),
                    el.getAttribute('data-placeholder'), el.getAttribute('title')].join(' ').toLowerCase();
                  var rect = el.getBoundingClientRect();
                  return /(message|сообщен|написать|write a message|send a message)/.test(hint) &&
                    rect.bottom > window.innerHeight * 0.55;
                });
                if (messageEditor) return true;
                var pane = document.querySelector(
                  '[data-testid*="message-list"], [data-testid*="chat-view"], ' +
                  '[class*="messages-container"], [class*="message-list"], ' +
                  '[class*="message-history"], [class*="chat-view"], ' +
                  '[class*="conversation-view"], [class*="bubbles"], ' +
                  '[class*="chat-info"], [class*="chat-header"]'
                );
                return visible(pane) && editors.some(function(el) {
                  return el.getBoundingClientRect().bottom > window.innerHeight * 0.55;
                });
              }
              window.__telemaxIsChatOpen = chatOpen;
              function check(force) {
                var state = chatOpen();
                if (state && window.__telemaxMaxMenuHide) window.__telemaxMaxMenuHide();
                if (force || state !== lastState) {
                  lastState = state;
                  if (bridge) bridge.chatViewChanged(state, '__SERVICE_NAME__');
                }
              }
              window.__telemaxCheckChatView = check;
              window.addEventListener('hashchange', check, true);
              window.addEventListener('popstate', check, true);
              window.addEventListener('resize', check, true);
              new MutationObserver(function() {
                clearTimeout(timer);
                timer = setTimeout(check, 35);
              }).observe(document.documentElement, {
                subtree:true, childList:true, attributes:true,
                attributeFilter:['class','style','aria-hidden','data-testid']
              });
              check();
            })();
        """.trimIndent().replace("__SERVICE_NAME__", service.name)
        view.evaluateJavascript(script, null)
    }

    private fun installComposeButtonLift(view: WebView) {
        val script = """
            (function() {
              if (window.__telemaxComposeButtonLift) return;
              window.__telemaxComposeButtonLift = true;
              var timer = null;
              var scrollTimer = null;
              var scrolling = false;
              var dockVisible = true;
              var button = null;
              function label(el) {
                return [
                  el.getAttribute && el.getAttribute('aria-label'),
                  el.getAttribute && el.getAttribute('title'),
                  el.getAttribute && el.getAttribute('data-testid')
                ].filter(Boolean).join(' ').toLowerCase();
              }
              function findButton() {
                var nodes = document.querySelectorAll('button, [role="button"], [aria-label], [title]');
                for (var i = 0; i < nodes.length; i++) {
                  var el = nodes[i];
                  if (!el.getClientRects().length) continue;
                  if (/(compose|new message|new chat|write message|создать чат|новый чат|новое сообщение|написать сообщение)/.test(label(el))) {
                    var style = getComputedStyle(el);
                    if (style.position === 'fixed' || style.position === 'absolute') return el;
                    var parent = el.parentElement;
                    if (parent) {
                      var ps = getComputedStyle(parent);
                      if (ps.position === 'fixed' || ps.position === 'absolute') return parent;
                    }
                  }
                }
                return null;
              }
              function lift() {
                button = findButton();
                if (!button) return;
                button.style.setProperty('translate', '0 -74px', 'important');
                button.style.setProperty('transition', 'opacity 180ms ease, visibility 180ms ease, translate 180ms ease', 'important');
                applyScrollState();
              }
              function applyScrollState() {
                if (!button) button = findButton();
                if (!button) return;
                var inChat = !!(window.__telemaxIsChatOpen && window.__telemaxIsChatOpen());
                var hidden = inChat || !dockVisible;
                button.style.setProperty('opacity', hidden ? '0' : '1', 'important');
                button.style.setProperty('visibility', hidden ? 'hidden' : 'visible', 'important');
                button.style.setProperty('pointer-events', hidden ? 'none' : 'auto', 'important');
              }
              document.addEventListener('scroll', function() {
                if (window.__telemaxIsChatOpen && window.__telemaxIsChatOpen()) {
                  scrolling = false;
                  clearTimeout(scrollTimer);
                  applyScrollState();
                  return;
                }
                scrolling = false;
                applyScrollState();
              }, true);
              window.__telemaxSetDockVisible = function(visible) {
                dockVisible = !!visible;
                applyScrollState();
              };
              lift();
              new MutationObserver(function() {
                clearTimeout(timer);
                timer = setTimeout(lift, 240);
              }).observe(document.documentElement, {
                subtree:true, childList:true, attributes:true,
                attributeFilter:['aria-label','title','data-testid','class','style']
              });
            })();
        """.trimIndent()
        view.evaluateJavascript(script, null)
    }

    private fun installMaxNavigationMenu(view: WebView) {
        val script = """
            (function() {
              if (window.__telemaxMaxMenuInstalled) return;
              window.__telemaxMaxMenuInstalled = true;

              var menuRoot = null;
              var navRoot = null;
              window.__telemaxMaxMenuHide = function() {
                if (menuRoot) {
                  menuRoot.style.display = 'none';
                  var panel = document.getElementById('telemax-max-nav-panel');
                  if (panel) {
                    panel.style.visibility = 'hidden';
                    panel.style.opacity = '0';
                    panel.style.pointerEvents = 'none';
                    panel.style.transform = 'translateY(10px) scale(.96)';
                  }
                  var toggle = menuRoot.querySelector('button[aria-expanded]');
                  if (toggle) toggle.setAttribute('aria-expanded', 'false');
                }
              };
              var targets = {};
              var observerTimer = null;

              var definitions = [
                {key:'contacts', title:'Контакты', pattern:/^(contacts?|контакты?)$/i, icon:'<svg viewBox="0 0 24 24"><circle cx="12" cy="8" r="3.2"/><path d="M5.5 20c.5-3.5 2.7-5.3 6.5-5.3s6 1.8 6.5 5.3"/></svg>'},
                {key:'calls', title:'Звонки', pattern:/^(calls?|звонки?|вызовы?)$/i, icon:'<svg viewBox="0 0 24 24"><path d="M7 3.8 4.8 5c-.9.5-1.2 1.6-.8 2.6 2.2 5.6 6.8 10.2 12.4 12.4 1 .4 2.1.1 2.6-.8l1.2-2.2-4.1-3-2 2c-2.5-1.1-4.5-3.1-5.6-5.6l2-2-3.5-4.6Z"/></svg>'},
                {key:'chats', title:'Чаты', pattern:/^(chats?|чаты?)$/i, icon:'<svg viewBox="0 0 24 24"><path d="M4 5.5A2.5 2.5 0 0 1 6.5 3h11A2.5 2.5 0 0 1 20 5.5v9a2.5 2.5 0 0 1-2.5 2.5H10l-5 4v-4.7A2.5 2.5 0 0 1 4 14V5.5Z"/><path d="M8 8h8M8 12h5"/></svg>'},
                {key:'settings', title:'Настройки', pattern:/^(settings?|настройки)$/i, icon:'<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="3"/><path d="m19.4 15 .1.1 1.1.9-1.5 2.6-1.4-.5a7.8 7.8 0 0 1-1.5.9l-.2 1.5h-3l-.2-1.5a7.8 7.8 0 0 1-1.5-.9l-1.4.5-1.5-2.6 1.1-.9a7 7 0 0 1 0-1.8l-1.1-.9 1.5-2.6 1.4.5a7.8 7.8 0 0 1 1.5-.9l.2-1.5h3l.2 1.5a7.8 7.8 0 0 1 1.5.9l1.4-.5 1.5 2.6-1.1.9a7 7 0 0 1-.1 1.8Z"/></svg>'}
              ];

              function matchesDefinition(el, definition) {
                if (!el) return false;
                var values = [
                  el.getAttribute && el.getAttribute('aria-label'),
                  el.getAttribute && el.getAttribute('title'),
                  el.getAttribute && el.getAttribute('data-testid'),
                  el.innerText,
                  el.textContent
                ].filter(Boolean);
                return values.some(function(value) {
                  return definition.pattern.test(String(value).replace(/\s+/g, ' ').trim());
                });
              }

              function visible(el) {
                if (!el || !el.getClientRects().length) return false;
                var s = getComputedStyle(el);
                return s.display !== 'none' && s.visibility !== 'hidden' &&
                  Number(s.opacity) > 0.02;
              }

              function findTargets() {
                var found = {};
                var nodes = document.querySelectorAll(
                  'button, [role="button"], a, [aria-label], [title], [data-testid]'
                );
                for (var i = 0; i < nodes.length; i++) {
                  var el = nodes[i];
                  if (!visible(el)) continue;
                  var rect = el.getBoundingClientRect();
                  if (rect.bottom < window.innerHeight * 0.62) continue;
                  for (var j = 0; j < definitions.length; j++) {
                    var d = definitions[j];
                    if (found[d.key] || !matchesDefinition(el, d)) continue;
                    var clickable = el.closest('button, [role="button"], a') || el;
                    if (clickable && visible(clickable)) found[d.key] = clickable;
                  }
                }
                return found;
              }

              function findNavRoot(found) {
                var first = found.contacts || found.calls || found.chats || found.settings;
                if (!first) return null;
                var node = first;
                for (var depth = 0; node && depth < 8; depth++, node = node.parentElement) {
                  var rect = node.getBoundingClientRect();
                  if (rect.bottom < window.innerHeight * 0.72) continue;
                  if (rect.height > window.innerHeight * 0.42) continue;
                  var count = Object.keys(found).filter(function(key) {
                    return node.contains(found[key]);
                  }).length;
                  if (count >= 3) return node;
                }
                return null;
              }

              function buildMenu() {
                if (menuRoot) return;
                menuRoot = document.createElement('div');
                menuRoot.id = 'telemax-max-nav-menu';
                menuRoot.style.cssText =
                  'position:fixed;right:18px;bottom:96px;z-index:2147483647;' +
                  'display:flex;flex-direction:column;align-items:flex-end;' +
                  'font-family:Arial,sans-serif;pointer-events:none;';
                var panel = document.createElement('div');
                panel.style.cssText =
                  'position:absolute;right:0;bottom:70px;min-width:204px;padding:8px;' +
                  'border:1px solid rgba(255,255,255,.72);border-radius:20px;' +
                  'background:rgba(250,252,255,.97);color:#182230;' +
                  'box-shadow:0 14px 38px rgba(16,35,70,.24),0 2px 8px rgba(16,35,70,.08);' +
                  'backdrop-filter:blur(24px);-webkit-backdrop-filter:blur(24px);' +
                  'pointer-events:none;visibility:hidden;opacity:0;' +
                  'transform:translateY(10px) scale(.96);transform-origin:bottom right;' +
                  'transition:opacity .22s ease,transform .28s cubic-bezier(.2,.8,.2,1),visibility .22s;';
                panel.id = 'telemax-max-nav-panel';

                definitions.forEach(function(def) {
                  var item = document.createElement('button');
                  item.type = 'button';
                  item.style.cssText =
                    'display:flex;align-items:center;gap:12px;width:100%;height:48px;' +
                    'padding:0 12px;border:0;border-radius:14px;background:transparent;' +
                    'color:inherit;font-size:14px;font-weight:600;text-align:left;' +
                    'transition:background .16s ease,transform .16s ease;';
                  item.innerHTML =
                    '<span style="display:grid;place-items:center;width:34px;height:34px;' +
                    'flex:0 0 34px;border-radius:12px;background:rgba(67,117,220,.11);' +
                    'color:#4778d5"><span style="display:block;width:19px;height:19px;' +
                    'fill:none;stroke:currentColor;stroke-width:1.8;stroke-linecap:round;' +
                    'stroke-linejoin:round">' + def.icon + '</span></span>' +
                    '<span style="flex:1">' + def.title + '</span>' +
                    '<span style="color:#98a2b3;font-size:19px;font-weight:400">›</span>';
                  item.addEventListener('pointerdown', function() {
                    item.style.background = 'rgba(67,117,220,.12)';
                    item.style.transform = 'scale(.985)';
                  });
                  ['pointerup','pointercancel','pointerleave'].forEach(function(type) {
                    item.addEventListener(type, function() {
                      item.style.background = 'transparent';
                      item.style.transform = 'scale(1)';
                    });
                  });
                  item.addEventListener('click', function() {
                    var target = targets[def.key];
                    if (target) {
                      setMenuOpen(false);
                      try { target.click(); } catch (e) {}
                    }
                  });
                  panel.appendChild(item);
                });

                var toggle = document.createElement('button');
                toggle.type = 'button';
                toggle.setAttribute('aria-label', 'Открыть навигацию MAX');
                toggle.style.cssText =
                  'display:grid;place-items:center;width:58px;height:58px;padding:0;' +
                  'border:1px solid rgba(255,255,255,.7);border-radius:50%;' +
                  'background:linear-gradient(145deg,#43c5f5 0%,#477fe9 50%,#785ee9 100%);' +
                  'color:#fff;box-shadow:0 10px 26px rgba(48,91,190,.32),' +
                  'inset 0 1px 0 rgba(255,255,255,.48);' +
                  'line-height:1;pointer-events:auto;backdrop-filter:blur(20px);' +
                  '-webkit-backdrop-filter:blur(20px);' +
                  'transition:transform .24s cubic-bezier(.2,.8,.2,1),box-shadow .24s ease;' +
                  'will-change:transform;';
                toggle.innerHTML =
                  '<svg width="27" height="27" viewBox="0 0 24 24" fill="none" ' +
                  'stroke="currentColor" stroke-width="2" stroke-linecap="round">' +
                  '<path class="tm-line-top" d="M4.5 6.5h15"/>' +
                  '<path class="tm-line-mid" d="M7 12h12.5"/>' +
                  '<path class="tm-line-bottom" d="M4.5 17.5h15"/></svg>' +
                  '<style>' +
                  '#telemax-max-nav-menu .tm-line-top,#telemax-max-nav-menu .tm-line-mid,' +
                  '#telemax-max-nav-menu .tm-line-bottom{transform-box:fill-box;' +
                  'transition:transform .24s cubic-bezier(.2,.8,.2,1),opacity .16s ease;}' +
                  '#telemax-max-nav-menu .tm-line-top,#telemax-max-nav-menu .tm-line-bottom{' +
                  'transform-origin:center;}' +
                  '#telemax-max-nav-menu button[aria-expanded="true"] .tm-line-top{' +
                  'transform:translateY(5.5px) rotate(45deg);}' +
                  '#telemax-max-nav-menu button[aria-expanded="true"] .tm-line-mid{' +
                  'opacity:0;transform:scaleX(.2);}' +
                  '#telemax-max-nav-menu button[aria-expanded="true"] .tm-line-bottom{' +
                  'transform:translateY(-5.5px) rotate(-45deg);}' +
                  '</style>';
                function setMenuOpen(open) {
                  toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
                  panel.style.visibility = open ? 'visible' : 'hidden';
                  panel.style.opacity = open ? '1' : '0';
                  panel.style.pointerEvents = open ? 'auto' : 'none';
                  panel.style.transform = open
                    ? 'translateY(0) scale(1)' : 'translateY(10px) scale(.96)';
                  toggle.style.transform = open ? 'scale(1.06)' : 'scale(1)';
                  toggle.style.boxShadow = open
                    ? '0 13px 30px rgba(48,91,190,.43),inset 0 1px 0 rgba(255,255,255,.5)'
                    : '0 10px 26px rgba(48,91,190,.32),inset 0 1px 0 rgba(255,255,255,.48)';
                  toggle.setAttribute('aria-label', open ? 'Закрыть навигацию MAX' : 'Открыть навигацию MAX');
                }
                toggle.setAttribute('aria-expanded', 'false');
                toggle.addEventListener('click', function(event) {
                  event.stopPropagation();
                  setMenuOpen(toggle.getAttribute('aria-expanded') !== 'true');
                });
                document.addEventListener('click', function(event) {
                  if (!menuRoot.contains(event.target)) setMenuOpen(false);
                }, true);
                menuRoot.appendChild(panel);
                menuRoot.appendChild(toggle);
                document.body.appendChild(menuRoot);
              }

              function refresh() {
                if (navRoot && navRoot.isConnected) {
                  if (menuRoot) menuRoot.style.display =
                    (window.__telemaxIsChatOpen && window.__telemaxIsChatOpen()) ? 'none' : 'flex';
                  return;
                }
                if (navRoot && !navRoot.isConnected) navRoot = null;
                targets = findTargets();
                var root = findNavRoot(targets);
                if (root) {
                  if (navRoot && navRoot !== root) {
                    navRoot.style.removeProperty('display');
                    navRoot.style.removeProperty('visibility');
                    navRoot.style.removeProperty('pointer-events');
                  }
                  navRoot = root;
                  navRoot.style.setProperty('display', 'none', 'important');
                  navRoot.style.setProperty('visibility', 'hidden', 'important');
                  navRoot.style.setProperty('pointer-events', 'none', 'important');
                  buildMenu();
                  menuRoot.style.display = 'flex';
                } else {
                  if (navRoot) {
                    navRoot.style.removeProperty('display');
                    navRoot.style.removeProperty('visibility');
                    navRoot.style.removeProperty('pointer-events');
                    navRoot = null;
                  }
                  if (menuRoot) {
                    menuRoot.style.display = 'none';
                    var panel = document.getElementById('telemax-max-nav-panel');
                    if (panel) {
                      panel.style.visibility = 'hidden';
                      panel.style.opacity = '0';
                      panel.style.pointerEvents = 'none';
                      panel.style.transform = 'translateY(10px) scale(.96)';
                      var toggle = menuRoot.querySelector('button[aria-expanded]');
                      if (toggle) toggle.setAttribute('aria-expanded', 'false');
                    }
                  }
                }
              }

              refresh();
              new MutationObserver(function() {
                clearTimeout(observerTimer);
                observerTimer = setTimeout(refresh, 35);
              }).observe(document.documentElement, {
                subtree:true, childList:true, attributes:true,
                attributeFilter:['aria-label','title','class','style','data-testid']
              });
              window.addEventListener('resize', refresh, true);
            })();
        """.trimIndent()
        view.evaluateJavascript(script, null)
    }

    private fun installMediaViewerDetection(view: WebView, service: Service) {
        val script = """
            (function() {
              if (window.__telemaxMediaViewerDetection) return;
              window.__telemaxMediaViewerDetection = true;
              var bridge = window.TelemaxNav;
              var lastState = false;
              var timer = null;
              function visible(el) {
                if (!el || !el.getClientRects().length) return false;
                var s = getComputedStyle(el);
                return s.display !== 'none' && s.visibility !== 'hidden' && Number(s.opacity) > 0.02;
              }
              function mediaViewerOpen() {
                if (document.fullscreenElement) return true;
                var video = document.querySelector('video');
                if (video && visible(video) && video.webkitDisplayingFullscreen) return true;
                var explicit = document.querySelector(
                  '.media-viewer, .MediaViewer, .media-viewer-whole, .attachment-viewer, ' +
                  '[data-testid*="media-viewer"], [class*="MediaViewer"]'
                );
                if (visible(explicit) && explicit.querySelector('img, video')) return true;
                return false;
              }
              function check() {
                var state = mediaViewerOpen();
                if (state !== lastState) {
                  lastState = state;
                  if (bridge) bridge.mediaViewerChanged(state, '__SERVICE_NAME__');
                }
              }
              document.addEventListener('fullscreenchange', check, true);
              document.addEventListener('webkitfullscreenchange', check, true);
              new MutationObserver(function() {
                clearTimeout(timer);
                timer = setTimeout(check, 120);
              }).observe(document.documentElement, {
                subtree:true, childList:true, attributes:true,
                attributeFilter:['class','style','aria-hidden','aria-label']
              });
              window.addEventListener('resize', check, true);
              document.addEventListener('visibilitychange', check, true);
              check();
            })();
        """.trimIndent().replace("__SERVICE_NAME__", service.name)
        view.evaluateJavascript(script, null)
    }

    private fun installNavAutoHide() {
        // Keep the app switcher available on list screens. It is hidden only
        // while a chat, composer, recording, or media viewer needs the space.
        navBar.setOnClickListener { revealNavBar() }
    }

    private fun scheduleNavHide() {
        // Automatic idle hiding is intentionally disabled.
        navHideTask?.let(uiHandler::removeCallbacks)
        navHideTask = null
    }

    private fun revealNavBar() {
        if (navSuppressedByComposer || navSuppressedByMediaViewer ||
            navSuppressedByChat || navSuppressedByRecording) return
        navHideTask?.let(uiHandler::removeCallbacks)
        navHideTask = null
        if (!navHidden) {
            navBar.alpha = 1f
            navBar.translationY = 0f
            currentWebView().evaluateJavascript("window.__telemaxSetDockVisible && window.__telemaxSetDockVisible(true)", null)
            return
        }
        navHidden = false
        navBar.visibility = View.VISIBLE
        navBar.layoutParams = navBar.layoutParams.apply { height = dp(62) }
        currentWebView().evaluateJavascript("window.__telemaxSetDockVisible && window.__telemaxSetDockVisible(true)", null)
        updateWebViewBottomInset(dp(76))
        navBar.alpha = 0f
        navBar.translationY = dp(18).toFloat()
        navBar.animate().cancel()
        navBar.animate().alpha(1f).translationY(0f).setDuration(180).withLayer().start()
    }

    private fun hideNavBar(preserveWebViewInset: Boolean = false, immediate: Boolean = false) {
        if (isFinishing) return
        navHidden = true
        currentWebView().evaluateJavascript("window.__telemaxSetDockVisible && window.__telemaxSetDockVisible(false)", null)
        navBar.animate().cancel()
        if (immediate) {
            navBar.alpha = 0f
            navBar.translationY = 0f
            navBar.visibility = View.GONE
            if (!preserveWebViewInset) updateWebViewBottomInset(0)
            return
        }
        if (navBar.visibility != View.VISIBLE) return
        navBar.animate().alpha(0f).translationY(dp(18).toFloat()).setDuration(160).withLayer()
            .withEndAction {
                if (navHidden) {
                    navBar.visibility = View.GONE
                    if (!preserveWebViewInset) updateWebViewBottomInset(0)
                }
            }.start()
    }

    private fun currentWebView(): WebView =
        if (active == Service.TELEGRAM) telegramView else maxView

    // The WebViews occupy the full content area; the floating dock overlays them.
    // This prevents an empty reserved strip when the dock is hidden and avoids
    // changing WebView geometry during press-and-hold recording gestures.
    private fun webViewLayoutParams() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    ).apply {
        topMargin = systemTopInset
        bottomMargin = imeBottomInset
    }

    private fun updateWebViewBottomInset(inset: Int) {
        // Intentionally unused: the navigation dock is an overlay, not reserved layout space.
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        // Android back should dismiss the keyboard before navigating the web page.
        val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        val root = window.decorView
        val imeActuallyVisible = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            root.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true
        } else {
            imeVisible
        }
        if (imeVisible || imeActuallyVisible) {
            currentWebView().evaluateJavascript(
                "(function(){var e=document.activeElement;if(e&&e.blur)e.blur();})()", null
            )
            imm.hideSoftInputFromWindow(root.windowToken, 0)
            return
        }
        val current = currentWebView()
        if (current.canGoBack()) current.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        uiHandler.removeCallbacksAndMessages(null)
        pendingFileChooserCallback?.onReceiveValue(null)
        pendingFileChooserCallback = null
        pendingWebPermissionRequest?.let { request -> runCatching { request.deny() } }
        pendingWebPermissionRequest = null
        pendingWebPermissionNames = emptyArray()
        CookieManager.getInstance().flush()
        navHideTask?.let(uiHandler::removeCallbacks)
        navRevealTask?.let(uiHandler::removeCallbacks)
        navBar.animate().cancel()
        if (::telegramView.isInitialized) {
            content.removeView(telegramView)
            telegramView.destroy()
        }
        if (::maxView.isInitialized) {
            content.removeView(maxView)
            maxView.destroy()
        }
        super.onDestroy()
    }
}