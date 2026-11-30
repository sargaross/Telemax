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
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.ValueCallback
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private enum class Service(val title: String, val url: String, val allowedHosts: List<String>) {
        TELEGRAM("Telegram", "https://web.telegram.org/", listOf("telegram.org", "t.me")),
        MAX("MAX", "https://web.max.ru/", listOf("max.ru"))
    }

    private lateinit var content: FrameLayout
    private lateinit var telegramView: WebView
    private lateinit var maxView: WebView
    private lateinit var brand: TextView
    private lateinit var telegramTab: LinearLayout
    private lateinit var maxTab: LinearLayout
    private lateinit var navBar: LinearLayout
    private lateinit var progress: ProgressBar
    private var active = Service.TELEGRAM
    private val uiHandler = Handler(Looper.getMainLooper())
    private var navHidden = false
    private var navSuppressedByComposer = false
    private var navSuppressedByMediaViewer = false
    private var navSuppressedByChat = false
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
        private const val STARTUP_MEDIA_PERMISSION_REQUEST = 4104
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        applyThemePalette()
        hideStatusBar()
        CookieManager.getInstance().setAcceptCookie(true)
        buildLayout()
        telegramView = createServiceView(Service.TELEGRAM)
        maxView = createServiceView(Service.MAX)
        content.addView(telegramView, webViewLayoutParams())
        content.addView(maxView, webViewLayoutParams())
        navBar.bringToFront()
        select(if (intent.getStringExtra(MessengerNotificationListener.EXTRA_SOURCE) == MessengerNotificationListener.SOURCE_MAX) Service.MAX else Service.TELEGRAM)
        installNavAutoHide()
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
        window.navigationBarColor = pageBackground
        window.statusBarColor = pageBackground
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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBackground)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setBackgroundColor(headerColor)
        }

        val topLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        brand = TextView(this).apply {
            text = "Telemax"
            textSize = 17f
            typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
            setTextColor(primaryText)
            letterSpacing = -0.035f
            includeFontPadding = false
        }

        topLine.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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

        root.addView(header, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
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
        root.viewTreeObserver.addOnGlobalLayoutListener {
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

    private fun hideStatusBar() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                if (!darkTheme && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
            )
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
                    "• Для уведомлений сначала разрешите обычные уведомления, затем включите специальный доступ Telemax в настройках Android.\n" +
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

    private fun requestMediaPermissionsOnLaunch() {
        val missingPermissions = arrayOf(
            android.Manifest.permission.RECORD_AUDIO,
            android.Manifest.permission.CAMERA
        ).filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isNotEmpty()) {
            requestPermissions(
                missingPermissions.toTypedArray(),
                STARTUP_MEDIA_PERMISSION_REQUEST
            )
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

    private fun createServiceView(service: Service): WebView {
        return WebView(this).apply {
            setBackgroundColor(pageBackground)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                settings.forceDark = WebSettings.FORCE_DARK_AUTO
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    if (service == Service.MAX) {
                        val host = request.url.host?.lowercase().orEmpty()
                        val isTelemetry = maxTelemetryHosts.any {
                            host == it || host.endsWith(".$it")
                        }
                        if (isTelemetry) {
                            return WebResourceResponse(
                                "text/plain",
                                "UTF-8",
                                java.io.ByteArrayInputStream(ByteArray(0))
                            )
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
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
                    if (scheme == "https" && service.allowedHosts.any {
                            host == it || host.endsWith(".$it")
                        }) {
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
            addJavascriptInterface(NavBridge(), "TelemaxNav")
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
                        val originHost = request.origin.host?.lowercase().orEmpty()
                        val originAllowed = service.allowedHosts.any {
                            originHost == it || originHost.endsWith(".$it")
                        }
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
                            requestPermissions(
                                missingPermissions.toTypedArray(),
                                WEB_PERMISSION_REQUEST
                            )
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
            loadDataWithBaseURL("https://demo.telemax.local/", demoMessengerHtml(service), "text/html", "UTF-8", null)
        }
    }

    private fun demoMessengerHtml(service: Service): String {
        val telegram = service == Service.TELEGRAM
        val title = if (telegram) "Telegram" else "MAX"
        val accent = if (telegram) "#2AABEE" else "#6C5CE7"
        val data = if (telegram) listOf(
            arrayOf("А","Александр Волков","Привет! Как насчёт встречи?","10:42","#4D9DE0"),
            arrayOf("М","Мария Соколова","Отправила фотографии","09:18","#E879A5"),
            arrayOf("Д","Дмитрий Орлов","Спасибо, договорились","Вчера","#36A88A"),
            arrayOf("Е","Екатерина Миронова","Увидимся завтра","Вчера","#D99A42"),
            arrayOf("И","Илья Ковалёв","Отличная идея","Пн","#8B78D6"),
            arrayOf("А","Анна Белова","Голосовое сообщение","Вс","#D47D67")
        ) else listOf(
            arrayOf("Н","Никита Смирнов","Ты уже посмотрел файл?","11:05","#27A78B"),
            arrayOf("О","Ольга Фёдорова","Хорошо, до встречи","10:20","#E58B63"),
            arrayOf("С","Сергей Павлов","Созвонимся вечером","Вчера","#6689D8"),
            arrayOf("В","Виктория Лебедева","Спасибо!","Вчера","#C477A5"),
            arrayOf("П","Павел Морозов","Переслал документ","Пн","#9A83D5"),
            arrayOf("Т","Татьяна Романова","Доброе утро","Вс","#C49A4A")
        )
        val rows = data.joinToString("") { c ->
            """<button class="contact" onclick="openChat('${c[1]}','${c[0]}','${c[4]}','${c[2]}')">
            <span class="avatar" style="background:${c[4]}">${c[0]}</span>
            <span class="contact-main"><span class="name">${c[1]}</span><span class="preview">${c[2]}</span></span>
            <span class="time">${c[3]}</span></button>"""
        }
        return """
        <!doctype html><html lang="ru"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
        <style>
        *{box-sizing:border-box}body{margin:0;background:#fff;color:#17212b;font-family:Arial,sans-serif}
        .search{margin:12px 14px 8px;background:#e9eef4;border-radius:12px;padding:12px 14px;color:#7b8794;font-size:14px}
        .section{padding:10px 18px 7px;color:#8793a1;font-size:11px;font-weight:700;letter-spacing:1px}
        .contact{width:100%;border:0;background:transparent;display:flex;align-items:center;text-align:left;padding:11px 15px;gap:12px;min-height:72px;color:inherit}
        .contact:active{background:#e8eef5}.avatar{width:49px;height:49px;border-radius:50%;display:grid;place-items:center;color:white;font-size:20px;font-weight:600;flex-shrink:0}
        .contact-main{display:flex;flex-direction:column;gap:6px;min-width:0;flex:1;border-bottom:1px solid #edf0f4;padding-bottom:13px}
        .name{font-size:15px;font-weight:600}.preview{font-size:13px;color:#84909e;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
        .time{font-size:11px;color:#9aa4af;align-self:flex-start;padding-top:3px}
        .hint{margin:16px 16px 100px;padding:12px 14px;border-radius:12px;background:#eaf3fb;color:#718096;font-size:12px;line-height:1.5;text-align:center}
        .fab{position:fixed;right:22px;bottom:26px;width:56px;height:56px;border:0;border-radius:18px;background:$accent;color:white;font-size:27px}
        .chat{display:none;position:fixed;inset:0;background:#e9eff5;z-index:5;flex-direction:column}
        .chat-head{height:62px;background:#fff;display:flex;align-items:center;padding:0 14px;gap:12px}
        .back{border:0;background:transparent;font-size:26px;color:$accent}.chat-person{font-size:15px;font-weight:700;flex:1}
        .messages{flex:1;overflow:auto;padding:18px 13px;display:flex;flex-direction:column;gap:10px}
        .bubble{max-width:82%;background:#fff;border-radius:14px 14px 14px 4px;padding:11px 13px;font-size:14px;line-height:1.4}
        .mine{align-self:flex-end;background:#d9f3ff;border-radius:14px 14px 4px 14px}
        .composer{display:flex;gap:8px;padding:10px;background:#fff}.composer input{flex:1;border:0;background:#f0f3f6;border-radius:22px;padding:12px 15px;font-size:14px;outline:none}
        .send{border:0;border-radius:50%;width:43px;height:43px;background:$accent;color:white;font-size:18px}
        .topbar{height:54px;display:flex;align-items:center;padding:0 16px;gap:12px;background:#fff}.topbar strong{font-size:20px;font-weight:600;flex:1}.topbar span{font-size:9px;letter-spacing:1px;color:#9aa4af}.topbar button{border:0;background:transparent;color:#7b8794;font-size:23px}.stories{height:91px;display:flex;gap:14px;align-items:flex-start;padding:7px 13px 10px;overflow-x:auto;background:#fff}.story{width:55px;flex-shrink:0;text-align:center}.story b{width:52px;height:52px;border-radius:50%;border:2px solid $accent;padding:3px;display:grid;place-items:center;background:#e9eef4;color:#fff;font-size:20px}.story small{display:block;font-size:10px;color:#78838e;margin-top:5px;white-space:nowrap}.search{margin:8px 13px 7px;background:#f1f3f5;border-radius:11px;padding:11px 14px;color:#8b96a1;font-size:14px}.section{padding:9px 16px 7px;color:#8b96a1;font-size:11px;font-weight:700;letter-spacing:.8px}.contact{min-height:74px;padding:10px 14px;gap:13px}.avatar{width:52px;height:52px;font-size:21px}.contact-main{gap:5px;padding-bottom:12px}.name{font-size:15px;font-weight:600}.preview{font-size:13px;color:#87929d}.time{font-size:11px;color:#9aa4af}.hint{margin:12px 14px 90px;background:#f1f4f7;color:#84909c}.fab{bottom:24px;right:18px;border-radius:50%;box-shadow:0 3px 12px #0003}.chat-head{height:58px;box-shadow:0 1px 2px #0001}.messages{background-color:#e8eef3;background-image:radial-gradient(#cbd5df .6px,transparent .6px);background-size:13px 13px}.bubble{box-shadow:0 1px 1px #0000000c}.composer{padding:8px;background:#f7f8f9}.composer input{background:#fff}</style></head><body>
        <div id="list"><div class="topbar"><strong>$title</strong><span>DEMO</span><button aria-label="Меню">⋮</button></div><div class="search">⌕ &nbsp; Поиск</div><div class="stories"><div class="story"><b>＋</b><small>Моя история</small></div><div class="story"><b style="background:#d58b62">М</b><small>Мария</small></div><div class="story"><b style="background:#658cc8">А</b><small>Александр</small></div><div class="story"><b style="background:#a77ac4">Е</b><small>Екатерина</small></div><div class="story"><b style="background:#51a58b">И</b><small>Илья</small></div></div><div class="section">ПОСЛЕДНИЕ ЧАТЫ</div>$rows
        <div class="hint">Демонстрационный режим · Все контакты и сообщения вымышлены.</div>
        <button class="fab" onclick="alert('Демонстрационный режим')">＋</button></div>
        <section class="chat chat-view" id="chat"><div class="chat-head"><button class="back" onclick="closeChat()">‹</button><span class="avatar" id="chatAvatar" style="width:40px;height:40px"></span><span class="chat-person" id="chatName"></span></div>
        <div class="messages" id="messages"></div><form class="composer" onsubmit="sendMessage(event)"><input id="messageInput" placeholder="Сообщение" autocomplete="off"><button class="send" type="submit">➤</button></form></section>
        <script>
        function openChat(n,l,c,last){document.getElementById('chatName').textContent=n;let a=document.getElementById('chatAvatar');a.textContent=l;a.style.background=c;
        document.getElementById('messages').innerHTML='<div class="bubble">'+last+'</div><div class="bubble">Привет! Это тестовый диалог в Telemax.</div><div class="bubble mine">Проверяю демонстрационный режим.</div>';
        document.getElementById('list').style.display='none';document.getElementById('chat').style.display='flex';}
        function closeChat(){document.getElementById('chat').style.display='none';document.getElementById('list').style.display='block';}
        function sendMessage(e){e.preventDefault();let i=document.getElementById('messageInput'),t=i.value.trim();if(!t)return;let b=document.createElement('div');b.className='bubble mine';b.textContent=t;document.getElementById('messages').appendChild(b);i.value='';b.scrollIntoView({behavior:'smooth'});}
        </script></body></html>
        """.trimIndent()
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
            pendingWebPermissionRequest?.deny()
            pendingWebPermissionRequest = null
            pendingWebPermissionNames = emptyArray()
        }
    }

    private fun select(service: Service, animate: Boolean = false) {
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        navSuppressedByMediaViewer = false
        navSuppressedByChat = false
        navSuppressedByComposer = false
        if (::telegramView.isInitialized) {
            telegramView.evaluateJavascript("window.__telemaxResetComposer && window.__telemaxResetComposer()", null)
        }
        if (::maxView.isInitialized) {
            maxView.evaluateJavascript("window.__telemaxResetComposer && window.__telemaxResetComposer()", null)
        }
        navRevealTask?.let(uiHandler::removeCallbacks)
        navRevealTask = null
        if (::navBar.isInitialized) revealNavBar()
        if (active == service && telegramView.visibility == View.VISIBLE && maxView.visibility == View.GONE ||
            active == service && maxView.visibility == View.VISIBLE && telegramView.visibility == View.GONE
        ) {
            updateTab(telegramTab, service == Service.TELEGRAM)
            updateTab(maxTab, service == Service.MAX)
            return
        }
        val target = if (service == Service.TELEGRAM) telegramView else maxView
        active = service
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
        if (animate) {
            target.alpha = 0f
            target.translationY = dp(7).toFloat()
            target.animate().alpha(1f).translationY(0f).setDuration(230).start()
        } else {
            target.translationY = 0f
        }
        val currentProgress = currentWebView().progress
        progress.progress = currentProgress
        progress.visibility = if (currentProgress in 1..99) View.VISIBLE else View.GONE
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

    private inner class NavBridge {
        @JavascriptInterface
        fun mediaViewerChanged(visible: Boolean, serviceName: String) {
            runOnUiThread {
                if (serviceName != active.name) return@runOnUiThread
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

        @JavascriptInterface
        fun chatViewChanged(visible: Boolean, serviceName: String) {
            runOnUiThread {
                if (serviceName != active.name) return@runOnUiThread
                navSuppressedByChat = visible
                if (visible) {
                    navRevealTask?.let(uiHandler::removeCallbacks)
                    navRevealTask = null
                    hideNavBar()
                } else if (!navSuppressedByMediaViewer && !imeVisible) {
                    // Leaving a chat is authoritative: clear stale composer
                    // suppression left behind by the chat's message editor.
                    navRevealTask?.let(uiHandler::removeCallbacks)
                    navRevealTask = null
                    navSuppressedByComposer = false
                    revealNavBar()
                }
            }
        }

        @JavascriptInterface
        fun mainScrollChanged(scrolling: Boolean) {
            runOnUiThread {
                if (navSuppressedByChat || imeVisible || navSuppressedByComposer ||
                    navSuppressedByMediaViewer) return@runOnUiThread
                if (scrolling) {
                    navHideTask?.let(uiHandler::removeCallbacks)
                    navHideTask = null
                    hideNavBar()
                } else {
                    navHideTask?.let(uiHandler::removeCallbacks)
                    navHideTask = Runnable {
                        navHideTask = null
                        revealNavBar()
                    }.also { uiHandler.postDelayed(it, 650) }
                }
            }
        }
        @JavascriptInterface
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

        @JavascriptInterface
        fun composerInactive() {
            runOnUiThread {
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

        @JavascriptInterface
        fun browsingInteraction() {
            runOnUiThread {
                if (imeVisible || navSuppressedByMediaViewer) return@runOnUiThread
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
              var browseTimer = null;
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
                  if (bridge) bridge.composerActive();
                }
              }, true);
              ['pointerup', 'pointercancel'].forEach(function(type) {
                document.addEventListener(type, function() {
                  if (!recordingPointer) return;
                  recordingPointer = false;
                  clearTimeout(timer);
                  timer = setTimeout(function() {
                    if (recordingVisible()) { if (bridge) bridge.composerActive(); }
                    else { showIfIdle(); }
                  }, 450);
                }, true);
              });
              window.__telemaxResetComposer = function() {
                recordingPointer = false;
                clearTimeout(timer);
                if (isComposer(document.activeElement) && document.activeElement.blur) document.activeElement.blur();
                if (bridge) bridge.composerInactive();
              };
              var observer = new MutationObserver(function() {
                if (recordingVisible()) {
                  if (bridge) bridge.composerActive();
                } else if (!recordingPointer && !isComposer(document.activeElement)) {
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
              function check() {
                var state = chatOpen();
                if (state !== lastState) {
                  lastState = state;
                  if (bridge) bridge.chatViewChanged(state, '__SERVICE_NAME__');
                }
              }
              window.addEventListener('hashchange', check, true);
              window.addEventListener('popstate', check, true);
              window.addEventListener('resize', check, true);
              new MutationObserver(function() {
                clearTimeout(timer);
                timer = setTimeout(check, 180);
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
                button.style.setProperty('translate', '0 -76px', 'important');
                button.style.setProperty('transition', 'opacity 180ms ease, visibility 180ms ease, translate 180ms ease', 'important');
                applyScrollState();
              }
              function applyScrollState() {
                if (!button) button = findButton();
                if (!button) return;
                var inChat = !!(window.__telemaxIsChatOpen && window.__telemaxIsChatOpen());
                var hidden = scrolling || inChat;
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
                scrolling = true;
                applyScrollState();
                clearTimeout(scrollTimer);
                scrollTimer = setTimeout(function() {
                  scrolling = false;
                  applyScrollState();
                }, 650);
              }, true);
              lift();
              new MutationObserver(function() {
                clearTimeout(timer);
                timer = setTimeout(lift, 120);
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
              var targets = {};
              var observerTimer = null;

              var definitions = [
                {key:'contacts', title:'Контакты', pattern:/^(contacts?|контакты?)$/i, icon:'●'},
                {key:'calls', title:'Звонки', pattern:/^(calls?|звонки?|вызовы?)$/i, icon:'☎'},
                {key:'chats', title:'Чаты', pattern:/^(chats?|чаты?)$/i, icon:'▤'},
                {key:'settings', title:'Настройки', pattern:/^(settings?|настройки)$/i, icon:'⚙'}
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
                  'position:fixed;right:18px;bottom:88px;z-index:2147483647;' +
                  'display:flex;flex-direction:column;align-items:flex-end;' +
                  'font-family:Arial,sans-serif;pointer-events:none;';
                var panel = document.createElement('div');
                panel.style.cssText =
                  'display:none;min-width:190px;margin-bottom:10px;padding:7px;' +
                  'border:1px solid rgba(140,150,165,.28);border-radius:18px;' +
                  'background:rgba(248,250,253,.96);color:#182230;' +
                  'box-shadow:0 8px 30px rgba(0,0,0,.2);backdrop-filter:blur(20px);' +
                  '-webkit-backdrop-filter:blur(20px);pointer-events:auto;';
                panel.id = 'telemax-max-nav-panel';

                definitions.forEach(function(def) {
                  var item = document.createElement('button');
                  item.type = 'button';
                  item.style.cssText =
                    'display:flex;align-items:center;gap:13px;width:100%;height:46px;' +
                    'padding:0 13px;border:0;border-radius:12px;background:transparent;' +
                    'color:inherit;font-size:15px;text-align:left;';
                  item.innerHTML =
                    '<span style="width:24px;text-align:center;font-size:18px">' +
                    def.icon + '</span><span>' + def.title + '</span>';
                  item.addEventListener('click', function() {
                    var target = targets[def.key];
                    if (target) {
                      panel.style.display = 'none';
                      try { target.click(); } catch (e) {}
                    }
                  });
                  panel.appendChild(item);
                });

                var toggle = document.createElement('button');
                toggle.type = 'button';
                toggle.setAttribute('aria-label', 'Открыть навигацию MAX');
                toggle.style.cssText =
                  'width:54px;height:54px;border:1px solid rgba(140,150,165,.3);' +
                  'border-radius:50%;background:rgba(248,250,253,.96);color:#182230;' +
                  'box-shadow:0 5px 22px rgba(0,0,0,.2);font-size:27px;' +
                  'line-height:1;pointer-events:auto;backdrop-filter:blur(20px);' +
                  '-webkit-backdrop-filter:blur(20px);';
                toggle.innerHTML =
                  '<svg width="25" height="25" viewBox="0 0 24 24" fill="none" ' +
                  'stroke="currentColor" stroke-width="2.2" stroke-linecap="round">' +
                  '<path d="M4 6h16M4 12h16M4 18h16"/></svg>';
                toggle.addEventListener('click', function(event) {
                  event.stopPropagation();
                  panel.style.display = panel.style.display === 'none' ? 'block' : 'none';
                });
                document.addEventListener('click', function(event) {
                  if (!menuRoot.contains(event.target)) panel.style.display = 'none';
                }, true);
                menuRoot.appendChild(panel);
                menuRoot.appendChild(toggle);
                document.body.appendChild(menuRoot);
              }

              function refresh() {
                if (navRoot && navRoot.isConnected) {
                  if (menuRoot) menuRoot.style.display = 'flex';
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
                    if (panel) panel.style.display = 'none';
                  }
                }
              }

              refresh();
              new MutationObserver(function() {
                clearTimeout(observerTimer);
                observerTimer = setTimeout(refresh, 180);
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
              setInterval(check, 800);
              check();
            })();
        """.trimIndent().replace("__SERVICE_NAME__", service.name)
        view.evaluateJavascript(script, null)
    }

    private fun installNavAutoHide() {
        // Avoid resizing WebView on touch-down: it can cancel press-and-hold recording gestures.
        val touchListener = View.OnTouchListener { _, _ -> false }
        telegramView.setOnTouchListener(touchListener)
        maxView.setOnTouchListener(touchListener)
        navBar.setOnClickListener { revealNavBar() }
    }

    private fun scheduleNavHide() {
        // Automatic idle hiding is intentionally disabled.
        navHideTask?.let(uiHandler::removeCallbacks)
        navHideTask = null
    }

    private fun revealNavBar() {
        if (navSuppressedByComposer || navSuppressedByMediaViewer || navSuppressedByChat) return
        navHideTask?.let(uiHandler::removeCallbacks)
        navHideTask = null
        if (!navHidden) {
            navBar.alpha = 1f
            navBar.translationY = 0f
            return
        }
        navHidden = false
        navBar.visibility = View.VISIBLE
        navBar.layoutParams = navBar.layoutParams.apply { height = dp(62) }
        updateWebViewBottomInset(dp(76))
        navBar.alpha = 0f
        navBar.translationY = dp(18).toFloat()
        navBar.animate().cancel()
        navBar.animate().alpha(1f).translationY(0f).setDuration(180).withLayer().start()
    }

    private fun hideNavBar(preserveWebViewInset: Boolean = false) {
        if (navHidden || isFinishing) return
        navHidden = true
        navBar.animate().cancel()
        navBar.animate().alpha(0f).translationY(dp(18).toFloat()).setDuration(180).withLayer()
            .withEndAction {
                if (navHidden) {
                    navBar.visibility = View.GONE
                    navBar.layoutParams = navBar.layoutParams.apply { height = 0 }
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
    )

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
        val current = currentWebView()
        if (current.canGoBack()) current.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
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
