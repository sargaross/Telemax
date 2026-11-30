package app.telemax.unified

enum class Messenger(val label: String) {
    TELEGRAM("Telegram"), MAX("MAX")
}
data class UnifiedChat(
    val id: String, val title: String, val preview: String, val time: String,
    val messenger: Messenger, val unreadCount: Int = 0, val isGroup: Boolean = false
)
data class UnifiedMessage(
    val id: String, val chatId: String, val sender: String, val text: String,
    val time: String, val outgoing: Boolean = false
)
