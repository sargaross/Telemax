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

class MainActivity : Activity() {
    private enum class Service(val title: String, val url: String, val allowedHosts: List<String>) {
        TELEGRAM("Telegram", "https://web.telegram.org/", listOf("telegram.org", "t.me")),
        MAX("MAX", "https://web.max.ru/", listOf("max.ru"))
    }

    private lateinit var content: FrameLayout
    private lateinit var telegramView: WebView
    private lateinit var maxView: WebView
    private lateinit var telegramTab: TextView
    private lateinit var maxTab: TextView
    private lateinit var progress: ProgressBar
    private lateinit var refresh: TextView
    private lateinit var notificationSettings: TextView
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
        CookieManager.getInstance().setAcceptCookie(true)
        buildLayout()
        telegramView = createServiceView(Service.TELEGRAM)
        maxView = createServiceView(Service.MAX)
        content.addView(telegramView, matchParent())
        content.addView(maxView, matchParent())
        select(if (intent.getStringExtra(MessengerNotificationListener.EXTRA_SOURCE) == MessengerNotificationListener.SOURCE_MAX) Service.MAX else Service.TELEGRAM)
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

        val brandColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val brand = TextView(this).apply {
            text = "telemax"
            textSize = 21f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            letterSpacing = -0.02f
        }

        val subtitle = TextView(this).apply {
            text = "YOUR MESSENGERS, ONE PLACE"
            textSize = 9f
            letterSpacing = 0.12f
            setTextColor(mutedText)
            setPadding(1, dp(2), 0, 0)
        }

        brandColumn.addView(brand)
        brandColumn.addView(subtitle)

        notificationSettings = TextView(this).apply {
            text = "⚙"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(220, 232, 244))
            background = roundedDrawable(panelColor, dp(14))
            contentDescription = "Notification settings"
            isClickable = true
            isFocusable = true
            setOnClickListener { showNotificationSettings() }
        }

        refresh = TextView(this).apply {
            text = "↻"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(220, 232, 244))
            background = roundedDrawable(panelColor, dp(14))
            contentDescription = "Refresh current messenger"
            isClickable = true
            isFocusable = true
            setOnClickListener {
                currentWebView().reload()
            }
        }

        topLine.addView(brandColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topLine.addView(notificationSettings, LinearLayout.LayoutParams(dp(42), dp(42)).apply {
            marginEnd = dp(8)
        })
        topLine.addView(refresh, LinearLayout.LayoutParams(dp(42), dp(42)))

        val switcher = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = roundedDrawable(panelColor, dp(16))
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        telegramTab = makeTab("Telegram")
        maxTab = makeTab("MAX")
        switcher.addView(telegramTab, LinearLayout.LayoutParams(0, dp(42), 1f))
        switcher.addView(maxTab, LinearLayout.LayoutParams(0, dp(42), 1f))

        header.addView(topLine)
        header.addView(switcher, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(50)
        ).apply {
            topMargin = dp(14)
        })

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

        telegramTab.setOnClickListener { select(Service.TELEGRAM) }
        maxTab.setOnClickListener { select(Service.MAX) }
    }

    private fun showNotificationSettings() {
        val listenerEnabled = MessengerNotificationListener.isAccessEnabled(this)
        val postPermissionGranted = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        val message = buildString {
            append("Доступ к уведомлениям: ")
            append(if (listenerEnabled) "включён" else "не включён")
            append("\\nПоказ уведомлений Telemax: ")
            append(if (postPermissionGranted) "разрешён" else "не разрешён")
            append("\\n\\nВключите доступ к уведомлениям Android, чтобы Telemax мог дублировать уведомления установленных приложений Telegram и MAX.")
        }

        AlertDialog.Builder(this)
            .setTitle("Уведомления")
            .setMessage(message)
            .setPositiveButton("Доступ к уведомлениям") { _, _ ->
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            .setNeutralButton("Разрешить показ") { _, _ ->
                if (Build.VERSION.SDK_INT >= 33 && !postPermissionGranted) {
                    requestPermissions(
                        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                        NOTIFICATION_PERMISSION_REQUEST
                    )
                } else {
                    val appSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    startActivity(appSettings)
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()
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

    private fun makeTab(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        setTextColor(mutedText)
        background = roundedDrawable(Color.TRANSPARENT, dp(12))
        isClickable = true
        isFocusable = true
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

    private fun select(service: Service) {
        active = service
        telegramView.visibility = if (service == Service.TELEGRAM) View.VISIBLE else View.GONE
        maxView.visibility = if (service == Service.MAX) View.VISIBLE else View.GONE
        updateTab(telegramTab, service == Service.TELEGRAM)
        updateTab(maxTab, service == Service.MAX)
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
