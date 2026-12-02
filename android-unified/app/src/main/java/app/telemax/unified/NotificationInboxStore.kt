package app.telemax.unified

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Persists only notification-derived previews received from Android's notification listener. */
object NotificationInboxStore {
    private const val PREFS = "unified_notification_inbox"
    private const val KEY_CHATS = "chats"
    private const val KEY_MESSAGES = "messages"
    private const val KEY_REPLY_DIAGNOSTICS = "max_reply_diagnostics"

    @Synchronized
    fun recordReplyDiagnostics(context: Context, chatId: String, actionCount: Int, remoteInputLabels: List<String>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val diagnostics = readObject(prefs.getString(KEY_REPLY_DIAGNOSTICS, null))
        diagnostics.put(chatId, JSONObject()
            .put("actionCount", actionCount)
            .put("remoteInputCount", remoteInputLabels.size)
            .put("labels", JSONArray(remoteInputLabels)))
        prefs.edit().putString(KEY_REPLY_DIAGNOSTICS, diagnostics.toString()).apply()
    }

    fun replyDiagnostics(context: Context, chatId: String): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val item = readObject(prefs.getString(KEY_REPLY_DIAGNOSTICS, null)).optJSONObject(chatId)
            ?: return "Для последнего уведомления MAX ещё нет диагностических данных."
        val actions = item.optInt("actionCount")
        val inputs = item.optInt("remoteInputCount")
        val labels = item.optJSONArray("labels") ?: JSONArray()
        return when {
            inputs > 0 -> "MAX предоставил $inputs поле(я) ответа в $actions действии(ях). " +
                (0 until labels.length()).joinToString { labels.optString(it) }
            actions > 0 -> "MAX предоставил $actions действие(я), но RemoteInput не найден."
            else -> "В последнем уведомлении MAX нет действий ответа."
        }
    }

    @Synchronized
    fun add(context: Context, messenger: Messenger, chatTitle: String, sender: String, body: String, timestamp: Long) {
        if (body.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chats = readArray(prefs.getString(KEY_CHATS, null))
        val messages = readArray(prefs.getString(KEY_MESSAGES, null))
        val chatId = messenger.name + "|" + chatTitle
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        var unread = 1
        for (i in 0 until chats.length()) {
            val item = chats.optJSONObject(i) ?: continue
            if (item.optString("id") == chatId) {
                unread = item.optInt("unreadCount") + 1
                chats.remove(i)
                break
            }
        }
        chats.put(JSONObject()
            .put("id", chatId)
            .put("title", chatTitle)
            .put("preview", body)
            .put("time", time)
            .put("messenger", messenger.name)
            .put("unreadCount", unread)
            .put("isGroup", false))
        messages.put(JSONObject()
            .put("id", "$chatId|$timestamp")
            .put("chatId", chatId)
            .put("sender", sender)
            .put("text", body)
            .put("time", time)
            .put("outgoing", false)
            .put("timestamp", timestamp))
        while (messages.length() > 500) messages.remove(0)
        prefs.edit()
            .putString(KEY_CHATS, chats.toString())
            .putString(KEY_MESSAGES, messages.toString())
            .apply()
    }


    @Synchronized
    fun addOutgoing(context: Context, chatId: String, body: String, timestamp: Long = System.currentTimeMillis()) {
        if (body.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chats = readArray(prefs.getString(KEY_CHATS, null))
        val messages = readArray(prefs.getString(KEY_MESSAGES, null))
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        for (i in 0 until chats.length()) {
            val item = chats.optJSONObject(i) ?: continue
            if (item.optString("id") == chatId) {
                item.put("preview", body).put("time", time)
                chats.remove(i)
                chats.put(item)
                break
            }
        }
        messages.put(JSONObject()
            .put("id", chatId + "|out|" + timestamp)
            .put("chatId", chatId)
            .put("sender", "Вы")
            .put("text", body)
            .put("time", time)
            .put("outgoing", true)
            .put("timestamp", timestamp))
        while (messages.length() > 500) messages.remove(0)
        prefs.edit().putString(KEY_CHATS, chats.toString())
            .putString(KEY_MESSAGES, messages.toString()).apply()
    }

    @Synchronized
    fun markRead(context: Context, chatId: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chats = readArray(prefs.getString(KEY_CHATS, null))
        for (i in 0 until chats.length()) {
            val item = chats.optJSONObject(i) ?: continue
            if (item.optString("id") == chatId) {
                item.put("unreadCount", 0)
                break
            }
        }
        prefs.edit().putString(KEY_CHATS, chats.toString()).apply()
    }

    fun loadChats(context: Context): List<UnifiedChat> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = readArray(prefs.getString(KEY_CHATS, null))
        val result = mutableListOf<UnifiedChat>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val messenger = runCatching { Messenger.valueOf(item.optString("messenger")) }.getOrNull() ?: continue
            result.add(UnifiedChat(
                id = item.optString("id"),
                title = item.optString("title"),
                preview = item.optString("preview"),
                time = item.optString("time"),
                messenger = messenger,
                unreadCount = item.optInt("unreadCount"),
                isGroup = item.optBoolean("isGroup")
            ))
        }
        return result
    }

    fun loadMessages(context: Context, chatId: String): List<UnifiedMessage> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = readArray(prefs.getString(KEY_MESSAGES, null))
        val result = mutableListOf<Pair<Long, UnifiedMessage>>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("chatId") != chatId) continue
            result.add(item.optLong("timestamp") to UnifiedMessage(
                id = item.optString("id"),
                chatId = chatId,
                sender = item.optString("sender"),
                text = item.optString("text"),
                time = item.optString("time"),
                outgoing = item.optBoolean("outgoing", false)
            ))
        }
        return result.sortedBy { it.first }.map { it.second }
    }

    private fun readObject(value: String?): JSONObject =
        runCatching { if (value.isNullOrBlank()) JSONObject() else JSONObject(value) }.getOrDefault(JSONObject())

    private fun readArray(value: String?): JSONArray =
        runCatching { if (value.isNullOrBlank()) JSONArray() else JSONArray(value) }.getOrDefault(JSONArray())
}
