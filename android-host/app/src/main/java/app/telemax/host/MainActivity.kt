package app.telemax.host

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private lateinit var progress: ProgressBar
    private var active = Service.TELEGRAM
    private var pendingWebPermissionRequest: PermissionRequest? = null
    private var pendingWebPermissionNames: Array<String> = emptyArray()

    companion object {
        private const val WEB_PERMISSION_REQUEST = 4102
        private const val NOTIFICATION_PERMISSION_REQUEST = 4103
    }

    private val pageBackground = Color.rgb(10, 16, 25)
    private val panelColor = Color.rgb(20, 30, 44)
    private val selectedColor = Color.rgb(42, 91, 132)
    private val mutedText = Color.rgb(151, 169, 190)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideStatusBar()
        CookieManager.getInstance().setAcceptCookie(true)
        buildLayout()
        telegramView = createServiceView(Service.TELEGRAM)
        maxView = createServiceView(Service.MAX)
        content.addView(telegramView, matchParent())
        content.addView(maxView, matchParent())
        select(if (intent.getStringExtra(MessengerNotificationListener.EXTRA_SOURCE) == MessengerNotificationListener.SOURCE_MAX) Service.MAX else Service.TELEGRAM)
        showFirstLaunchGuideIfNeeded()
    }

    private fun buildLayout() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBackground)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setBackgroundColor(Color.rgb(13, 21, 32))
        }

        val topLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        brand = TextView(this).apply {
            text = "Telemax · Telegram"
            textSize = 24f
            typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
            setTextColor(Color.WHITE)
            letterSpacing = -0.035f
            includeFontPadding = false
        }

        topLine.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        header.addView(topLine)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(91, 176, 235))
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
        setContentView(root)

    }

    private fun hideStatusBar() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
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
                    "• Проведите пальцем влево, чтобы перейти из Telegram в MAX.\n" +
                    "• Проведите вправо, чтобы вернуться в Telegram.\n" +
                    "• Войдите в каждый сервис под своей учётной записью.\n" +
                    "• Для копий уведомлений разрешите Telemax доступ к уведомлениям Android.\n\n" +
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

    private fun createServiceView(service: Service): WebView {
        return WebView(this).apply {
            setBackgroundColor(pageBackground)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            webViewClient = object : WebViewClient() {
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
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        swipeStartX = event.rawX
                        swipeStartY = event.rawY
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = event.rawX - swipeStartX
                        val dy = event.rawY - swipeStartY
                        if (kotlin.math.abs(dx) > dp(90) && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.4f) {
                            if (dx < 0 && active == Service.TELEGRAM) select(Service.MAX, true)
                            else if (dx > 0 && active == Service.MAX) select(Service.TELEGRAM, true)
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        swipeStartX = 0f
                        swipeStartY = 0f
                    }
                }
                false
            }
            webChromeClient = object : WebChromeClient() {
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
            loadUrl(service.url)
        }
    }

    private fun grantPendingWebPermissions() {
        val request = pendingWebPermissionRequest ?: return
        val resources = pendingWebPermissionNames
        pendingWebPermissionRequest = null
        pendingWebPermissionNames = emptyArray()
        request.grant(resources)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            // Notification permission and notification-listener access are separate Android grants.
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
        if (active == service && telegramView.visibility == View.VISIBLE) return
        val target = if (service == Service.TELEGRAM) telegramView else maxView
        active = service
        telegramView.visibility = if (service == Service.TELEGRAM) View.VISIBLE else View.GONE
        maxView.visibility = if (service == Service.MAX) View.VISIBLE else View.GONE
        brand.text = if (service == Service.TELEGRAM) "Telemax · Telegram" else "Telemax · MAX"
        brand.contentDescription = "Telemax, " + service.title + ". Swipe horizontally to switch messenger."
        if (animate) {
            target.alpha = 0f
            target.animate().alpha(1f).setDuration(180).start()
        } else target.alpha = 1f
        val currentProgress = currentWebView().progress
        progress.progress = currentProgress
        progress.visibility = if (currentProgress in 1..99) View.VISIBLE else View.GONE
    }

    private fun updateTab(tab: TextView, selected: Boolean) {
        tab.background = roundedDrawable(
            if (selected) selectedColor else Color.TRANSPARENT,
            dp(12)
        )
        tab.setTextColor(if (selected) Color.WHITE else mutedText)
        tab.alpha = if (selected) 1f else 0.82f
    }

    private fun currentWebView(): WebView =
        if (active == Service.TELEGRAM) telegramView else maxView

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
