package app.telemax.unified

import android.app.RemoteInput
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
}
