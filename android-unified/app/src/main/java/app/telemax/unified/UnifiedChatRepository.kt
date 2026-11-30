package app.telemax.unified

import android.content.Context

/** Unified inbox repository backed by notification previews explicitly granted by Android. */
class UnifiedChatRepository(private val context: Context) {
    fun chats(): List<UnifiedChat> = NotificationInboxStore.loadChats(context).reversed()

    fun markRead(chatId: String) = NotificationInboxStore.markRead(context, chatId)

    fun messagesFor(chatId: String): List<UnifiedMessage> =
        NotificationInboxStore.loadMessages(context, chatId)
}
