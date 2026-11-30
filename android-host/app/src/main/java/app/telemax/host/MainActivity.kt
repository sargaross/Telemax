package app.telemax.host

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
    private lateinit var telegramTab: LinearLayout
    private lateinit var maxTab: LinearLayout
    private lateinit var navBar: LinearLayout
    private lateinit var progress: ProgressBar
    private var active = Service.TELEGRAM
    private var navDownX = 0f
    private var navDragging = false
    private var navOrigin = Service.TELEGRAM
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
            text = "Telemax"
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

        navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedDrawable(Color.rgb(17, 26, 39), dp(22))
            elevation = dp(10).toFloat()
        }
        telegramTab = createNavTab(Service.TELEGRAM)
        maxTab = createNavTab(Service.MAX)
        navBar.addView(telegramTab, LinearLayout.LayoutParams(0, dp(58), 1f))
        navBar.addView(maxTab, LinearLayout.LayoutParams(0, dp(58), 1f))
        val navParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(74)
        ).apply {
            setMargins(dp(16), dp(8), dp(16), dp(10))
        }
        root.addView(navBar, navParams)
        installNavDragGesture()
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
                    "• Переключайтесь между Telegram и MAX с помощью панели внизу.\n" +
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
            target.animate().alpha(1f).setDuration(180).start()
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
            setPadding(dp(10), 0, dp(10), 0)
        }
        val icon = TextView(this).apply {
            text = if (service == Service.TELEGRAM) "➤" else "M"
            textSize = if (service == Service.TELEGRAM) 23f else 20f
            typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
            gravity = Gravity.CENTER
            includeFontPadding = false
            rotation = if (service == Service.TELEGRAM) -35f else 0f
        }
        val label = TextView(this).apply {
            text = service.title
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            setPadding(dp(8), 0, 0, 0)
        }
        tab.addView(icon, LinearLayout.LayoutParams(dp(26), dp(30)))
        tab.addView(label, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        tab.tag = listOf(icon, label)
        tab.setOnClickListener { select(service, true) }
        return tab
    }

    private fun updateTab(tab: LinearLayout, selected: Boolean) {
        tab.background = roundedDrawable(
            if (selected) selectedColor else Color.TRANSPARENT,
            dp(17)
        )
        val children = tab.tag as? List<*> ?: return
        val icon = children.getOrNull(0) as? TextView ?: return
        val label = children.getOrNull(1) as? TextView ?: return
        icon.setTextColor(if (selected) Color.WHITE else mutedText)
        label.setTextColor(if (selected) Color.WHITE else mutedText)
        tab.alpha = if (selected) 1f else 0.78f
    }

    private fun installNavDragGesture() {
        val touchListener = View.OnTouchListener { view, event ->
            val width = content.width.toFloat().coerceAtLeast(1f)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    navDownX = event.rawX
                    navOrigin = active
                    navDragging = false
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - navDownX
                    if (!navDragging && kotlin.math.abs(dx) > dp(8)) navDragging = true
                    if (navDragging) {
                        val towardMax = (navOrigin == Service.TELEGRAM && dx > 0) ||
                            (navOrigin == Service.MAX && dx < 0)
                        val destination = if (towardMax) Service.MAX else Service.TELEGRAM
                        if (destination != navOrigin) {
                            val distance = kotlin.math.abs(dx).coerceAtMost(width)
                            val fraction = (distance / width).coerceIn(0f, 1f)
                            val outgoing = if (navOrigin == Service.TELEGRAM) telegramView else maxView
                            val incoming = if (destination == Service.TELEGRAM) telegramView else maxView
                            outgoing.visibility = View.VISIBLE
                            incoming.visibility = View.VISIBLE
                            outgoing.translationX = if (navOrigin == Service.TELEGRAM) -distance else distance
                            incoming.translationX = if (destination == Service.TELEGRAM) -width + distance else width - distance
                            outgoing.alpha = 1f - fraction * 0.12f
                            incoming.alpha = 0.88f + fraction * 0.12f
                        } else {
                            resetNavPreview()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = event.rawX - navDownX
                    val destination = if (
                        (navOrigin == Service.TELEGRAM && dx > dp(42)) ||
                        (navOrigin == Service.MAX && dx < -dp(42))
                    ) {
                        if (navOrigin == Service.TELEGRAM) Service.MAX else Service.TELEGRAM
                    } else navOrigin
                    val wasDrag = navDragging
                    navDragging = false
                    if (wasDrag) {
                        if (destination != navOrigin) {
                            settleNavPreview(destination)
                        } else {
                            settleNavPreview(navOrigin)
                        }
                    } else {
                        resetNavPreview()
                        if (event.actionMasked == MotionEvent.ACTION_UP) {
                            val target = if (event.rawX < view.width / 2f + view.left) Service.TELEGRAM else Service.MAX
                            select(target, true)
                        }
                    }
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> true
            }
        }
        telegramTab.setOnTouchListener(touchListener)
        maxTab.setOnTouchListener(touchListener)
    }

    private fun resetNavPreview() {
        telegramView.animate().cancel()
        maxView.animate().cancel()
        telegramView.translationX = 0f
        maxView.translationX = 0f
        telegramView.alpha = 1f
        maxView.alpha = 1f
        telegramView.visibility = if (active == Service.TELEGRAM) View.VISIBLE else View.GONE
        maxView.visibility = if (active == Service.MAX) View.VISIBLE else View.GONE
    }

    private fun settleNavPreview(destination: Service) {
        val outgoing = if (navOrigin == Service.TELEGRAM) telegramView else maxView
        val incoming = if (destination == Service.TELEGRAM) telegramView else maxView
        val width = content.width.toFloat().coerceAtLeast(1f)
        if (destination == navOrigin) {
            resetNavPreview()
            return
        }
        incoming.visibility = View.VISIBLE
        val destinationSign = if (destination == Service.MAX) 1f else -1f
        incoming.animate().translationX(0f).alpha(1f).setDuration(170).start()
        outgoing.animate()
            .translationX(-destinationSign * width)
            .alpha(0.88f)
            .setDuration(170)
            .withEndAction {
                select(destination)
            }
            .start()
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
