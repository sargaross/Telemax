package app.telemax.host

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private enum class Service(val title: String, val url: String, val allowedHosts: List<String>) {
        TELEGRAM("Telegram", "https://web.telegram.org/", listOf("telegram.org", "t.me")),
        MAX("MAX", "https://web.max.ru/", listOf("max.ru"))
    }

    private lateinit var content: FrameLayout
    private lateinit var telegramView: WebView
    private lateinit var maxView: WebView
    private lateinit var telegramTab: Button
    private lateinit var maxTab: Button
    private lateinit var status: TextView
    private var active = Service.TELEGRAM

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CookieManager.getInstance().setAcceptCookie(true)
        buildLayout()
        telegramView = createServiceView(Service.TELEGRAM)
        maxView = createServiceView(Service.MAX)
        content.addView(telegramView, matchParent())
        content.addView(maxView, matchParent())
        select(Service.TELEGRAM)
    }

    private fun buildLayout() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(16, 23, 34))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.rgb(20, 30, 43))
        }

        val brand = TextView(this).apply {
            text = "Telemax"
            textSize = 18f
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(14), 0)
        }

        telegramTab = makeTab("Telegram")
        maxTab = makeTab("MAX")
        status = TextView(this).apply {
            text = " "
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }

        header.addView(brand)
        header.addView(telegramTab)
        header.addView(maxTab)
        header.addView(status, LinearLayout.LayoutParams(0, dp(40), 1f))

        content = FrameLayout(this)
        root.addView(header, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(60)
        ))
        root.addView(content, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)

        telegramTab.setOnClickListener { select(Service.TELEGRAM) }
        maxTab.setOnClickListener { select(Service.MAX) }
    }

    private fun makeTab(label: String): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(37, 55, 75))
        minWidth = dp(88)
    }

    private fun createServiceView(service: Service): WebView {
        return WebView(this).apply {
            setBackgroundColor(Color.rgb(15, 23, 34))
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
                    if (scheme == "https" || scheme == "http") {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }
                    }
                    return true
                }
            }
            webChromeClient = WebChromeClient()
            loadUrl(service.url)
        }
    }

    private fun select(service: Service) {
        active = service
        telegramView.visibility = if (service == Service.TELEGRAM) View.VISIBLE else View.GONE
        maxView.visibility = if (service == Service.MAX) View.VISIBLE else View.GONE
        telegramTab.alpha = if (service == Service.TELEGRAM) 1f else 0.65f
        maxTab.alpha = if (service == Service.MAX) 1f else 0.65f
        status.text = service.title
    }

    private fun matchParent() = FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onBackPressed() {
        val current = if (active == Service.TELEGRAM) telegramView else maxView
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
