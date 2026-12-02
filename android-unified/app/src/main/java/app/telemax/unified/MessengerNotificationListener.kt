package app.telemax.unified

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MessengerNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val messenger = when (sbn.packageName) {
            "org.telegram.messenger", "org.telegram.messenger.beta", "org.telegram.messenger.web" -> Messenger.TELEGRAM
            "ru.oneme.app" -> Messenger.MAX
            else -> return
        }
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        if (extras.getBoolean("android.isGroupSummary", false)) return

        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence("android.bigText")?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence("android.text")?.toString()?.trim().orEmpty()
        if (title.isBlank() || text.isBlank()) return

        val conversation = extras.getCharSequence("android.conversationTitle")?.toString()
            ?.trim()?.takeIf { it.isNotBlank() } ?: title
        val sender = title
        if (messenger == Messenger.MAX) {
            val actions = notification.actions.orEmpty()
            val remoteInputs = actions.flatMap { it.remoteInputs.orEmpty().toList() }
            val replyAction = actions.firstOrNull { action ->
                action.remoteInputs.orEmpty().any { it.allowFreeFormInput }
            }
            if (replyAction != null) {
                val inputs = replyAction.remoteInputs.orEmpty()
                    .filter { it.allowFreeFormInput }.toTypedArray()
                if (inputs.isNotEmpty()) {
                    replyTargets[Messenger.MAX.name + "|" + conversation] =
                        ReplyTarget(replyAction.actionIntent, inputs)
                }
            } else {
                replyTargets.remove(Messenger.MAX.name + "|" + conversation)
            }
            NotificationInboxStore.recordReplyDiagnostics(
                applicationContext,
                Messenger.MAX.name + "|" + conversation,
                actions.size,
                remoteInputs.map { input ->
                    val label = input.label?.toString()?.takeIf { it.isNotBlank() } ?: "Без подписи"
                    label + if (input.allowFreeFormInput) " · свободный ввод" else " · выбор"
                }
            )
        }
        NotificationInboxStore.add(
            applicationContext,
            messenger,
            conversation,
            sender,
            text,
            sbn.postTime
        )
    }
    private data class ReplyTarget(
        val pendingIntent: PendingIntent,
        val remoteInputs: Array<RemoteInput>
    )

    companion object {
        private val replyTargets = ConcurrentHashMap<String, ReplyTarget>()

        fun canReply(chatId: String): Boolean = replyTargets.containsKey(chatId)

        fun sendReply(context: android.content.Context, chatId: String, text: String): Boolean {
            if (text.isBlank()) return false
            val target = replyTargets[chatId] ?: return false
            return try {
                val fillInIntent = Intent()
                val results = Bundle()
                target.remoteInputs.forEach { input ->
                    results.putCharSequence(input.resultKey, text)
                }
                RemoteInput.addResultsToIntent(target.remoteInputs, fillInIntent, results)
                target.pendingIntent.send(context, 0, fillInIntent)
                true
            } catch (_: PendingIntent.CanceledException) {
                replyTargets.remove(chatId, target)
                false
            } catch (_: RuntimeException) {
                false
            }
        }
    }
}
