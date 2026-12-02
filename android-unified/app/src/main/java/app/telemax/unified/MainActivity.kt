package app.telemax.unified

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var repository: UnifiedChatRepository
    private val bg = Color.rgb(9, 15, 25)
    private val surface = Color.rgb(20, 29, 43)
    private val muted = Color.rgb(145, 162, 183)
    private val accent = Color.rgb(91, 166, 225)
    private var filter = "Все"
    private var query = ""
    private var isInbox = true
    private lateinit var body: LinearLayout
    private lateinit var search: EditText
    private lateinit var accessStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = UnifiedChatRepository(this)
        showInbox()
    }

    override fun onResume() {
        super.onResume()
        if (isInbox && ::body.isInitialized) {
            updateAccessStatus()
            renderChats()
        }
    }

    private fun hasNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        return enabled.split(":").any { it.contains(packageName) }
    }

    private fun openNotificationAccessSettings() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun rounded(color: Int, radius: Int = 18) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }
    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            includeFontPadding = false
        }

    private fun base(title: String, subtitle: String? = null) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(18))
            setBackgroundColor(bg)
        }
        header.addView(text(title, 28f, Color.WHITE, true))
        if (subtitle != null) header.addView(text(subtitle, 13f, muted).apply {
            setPadding(0, dp(7), 0, 0)
        })
        root.addView(header)
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), 0, dp(18), dp(20))
        }
        root.addView(ScrollView(this).apply {
            isFillViewport = true
            addView(body)
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun updateAccessStatus() {
        if (!::accessStatus.isInitialized) return
        accessStatus.text = if (hasNotificationAccess()) {
            "Доступ включён · входящие уведомления будут собираться здесь"
        } else {
            "Нажмите, чтобы разрешить Telemax читать уведомления Telegram и MAX"
        }
    }

    private fun showInbox() {
        isInbox = true
        base("Telemax", "Единый список входящих сообщений")
        accessStatus = text("", 12f, if (hasNotificationAccess()) Color.rgb(133, 190, 164) else accent, true).apply {
            setPadding(dp(13), dp(13), dp(13), dp(13))
            background = rounded(surface, 14)
            setOnClickListener { openNotificationAccessSettings() }
        }
        body.addView(accessStatus, LinearLayout.LayoutParams(-1, -2))
        updateAccessStatus()

        search = EditText(this).apply {
            hint = "Поиск по чатам"
            setSingleLine(true)
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setPadding(dp(16), 0, dp(16), 0)
            background = rounded(surface, 14)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s?.toString().orEmpty()
                    renderChats()
                }
                override fun afterTextChanged(s: android.text.Editable?) = Unit
            })
        }
        body.addView(search, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(12) })

        val filters = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, dp(14))
        }
        listOf("Все", "Непрочитанные", "Telegram", "MAX").forEach { label ->
            filters.addView(text(label, 12f, if (filter == label) Color.WHITE else muted, filter == label).apply {
                setPadding(dp(11), dp(10), dp(11), dp(10))
                background = rounded(if (filter == label) Color.rgb(43, 91, 132) else surface, 30)
                setOnClickListener {
                    filter = label
                    renderChats()
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
        }
        body.addView(filters)
        body.addView(View(this).apply {
            setBackgroundColor(Color.rgb(38, 49, 65))
        }, LinearLayout.LayoutParams(-1, dp(1)))
        renderChats()
    }

    private fun renderChats() {
        if (!::body.isInitialized || !::search.isInitialized) return
        while (body.childCount > 4) body.removeViewAt(4)
        val filtered = repository.chats().filter { chat ->
            val matchesFilter = when (filter) {
                "Непрочитанные" -> chat.unreadCount > 0
                "Telegram" -> chat.messenger == Messenger.TELEGRAM
                "MAX" -> chat.messenger == Messenger.MAX
                else -> true
            }
            matchesFilter && (chat.title.contains(query, true) || chat.preview.contains(query, true))
        }
        if (filtered.isEmpty()) {
            val emptyText = if (hasNotificationAccess()) {
                "Пока нет входящих сообщений. Новые уведомления появятся здесь."
            } else {
                "Чтобы увидеть сообщения, включите доступ к уведомлениям выше. На телефоне должны быть установлены Telegram и MAX, а их уведомления — включены."
            }
            body.addView(text(emptyText, 14f, muted).apply {
                setPadding(dp(8), dp(26), dp(8), dp(12))
            })
        }
        filtered.forEach { chat ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(13), dp(15), dp(13), dp(15))
                background = rounded(surface)
                setOnClickListener { showChat(chat) }
            }
            row.addView(TextView(this).apply {
                text = chat.title.take(1).uppercase()
                textSize = 19f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = rounded(
                    if (chat.messenger == Messenger.TELEGRAM) Color.rgb(39, 111, 160)
                    else Color.rgb(67, 91, 111), 30
                )
            }, LinearLayout.LayoutParams(dp(48), dp(48)))

            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
            }
            val titleLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            titleLine.addView(text(chat.title, 16f, Color.WHITE, true),
                LinearLayout.LayoutParams(0, -2, 1f))
            titleLine.addView(text(chat.time, 11f, muted))
            details.addView(titleLine)
            details.addView(text(chat.preview, 13f, muted).apply {
                maxLines = 1
                setPadding(0, dp(7), 0, 0)
            })
            details.addView(text(chat.messenger.label, 10f,
                if (chat.messenger == Messenger.TELEGRAM) accent else Color.rgb(133, 190, 164), true
            ).apply { setPadding(0, dp(7), 0, 0) })
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            if (chat.unreadCount > 0) {
                row.addView(text(chat.unreadCount.toString(), 11f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    background = rounded(accent, 20)
                }, LinearLayout.LayoutParams(dp(22), dp(22)))
            }
            body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        }
    }

    private fun showChat(chat: UnifiedChat) {
        isInbox = false
        repository.markRead(chat.id)
        base(chat.title, "Уведомления · ${chat.messenger.label}")
        body.addView(text("‹  Все чаты", 15f, accent, true).apply {
            setPadding(0, 0, 0, dp(18))
            setOnClickListener { showInbox() }
        })
        if (chat.messenger == Messenger.MAX) {
            body.addView(text(
                "Диагностика ответа: " + NotificationInboxStore.replyDiagnostics(this, chat.id),
                12f, accent
            ).apply {
                setPadding(dp(13), dp(13), dp(13), dp(13))
                background = rounded(surface, 14)
            })
        }
        val messages = repository.messagesFor(chat.id)
        if (messages.isEmpty()) {
            body.addView(text("История переписки недоступна через системные уведомления.", 13f, muted))
        }
        messages.forEach { message ->
            val bubble = text(message.text, 15f, Color.WHITE).apply {
                setPadding(dp(14), dp(11), dp(14), dp(11))
                background = rounded(surface, 16)
            }
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.START
                addView(bubble, LinearLayout.LayoutParams(dp(260), -2))
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
            body.addView(text(message.sender + " · " + message.time, 10f, muted).apply {
                setPadding(dp(4), 0, dp(4), dp(12))
            })
        }
        if (chat.messenger == Messenger.MAX && MessengerNotificationListener.canReply(chat.id)) {
            val composer = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val input = EditText(this).apply {
                hint = "Сообщение"
                setSingleLine(true)
                textSize = 15f
                setTextColor(Color.WHITE)
                setHintTextColor(muted)
                setPadding(dp(13), dp(10), dp(13), dp(10))
                background = rounded(surface, 14)
            }
            composer.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
            composer.addView(Button(this).apply {
                text = "Отправить"
                isAllCaps = false
                setOnClickListener {
                    val message = input.text?.toString().orEmpty().trim()
                    if (message.isBlank()) return@setOnClickListener
                    if (MessengerNotificationListener.sendReply(this@MainActivity, chat.id, message)) {
                        NotificationInboxStore.addOutgoing(this@MainActivity, chat.id, message)
                        showChat(chat)
                    } else {
                        Toast.makeText(this@MainActivity,
                            "Действие ответа MAX больше недоступно. Дождитесь нового уведомления.",
                            Toast.LENGTH_LONG).show()
                    }
                }
            }, LinearLayout.LayoutParams(-2, dp(48)).apply { marginStart = dp(8) })
            body.addView(composer, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            })
            body.addView(text("Ответ отправляется через действие быстрого ответа из уведомления MAX. Доступность зависит от последнего уведомления.", 11f, muted))
        } else {
            body.addView(text(
                "Здесь показаны только тексты, переданные уведомлениями Android. Это не полная история чата. Ответ доступен только если MAX предоставил действие быстрого ответа.",
                12f, muted
            ).apply {
                setPadding(dp(13), dp(13), dp(13), dp(13))
                background = rounded(surface, 14)
            })
        }
    }
}
