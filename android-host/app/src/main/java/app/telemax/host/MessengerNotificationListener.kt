package app.telemax.host

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MessengerNotificationListener : NotificationListenerService() {

    companion object {
        const val EXTRA_SOURCE = "app.telemax.host.EXTRA_NOTIFICATION_SOURCE"
        const val SOURCE_TELEGRAM = "telegram"
        const val SOURCE_MAX = "max"

        private const val CHANNEL_ID = "messenger_notifications"
        private const val MIRROR_NOTIFICATION_ID = 7101

        private val supportedPackages = mapOf(
            "org.telegram.messenger" to SOURCE_TELEGRAM,
            "org.telegram.messenger.beta" to SOURCE_TELEGRAM,
            "org.telegram.messenger.web" to SOURCE_TELEGRAM,
            "ru.oneme.app" to SOURCE_MAX
        )

        fun isAccessEnabled(context: Context): Boolean {
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            val component = ComponentName(context, MessengerNotificationListener::class.java)
            return enabled.split(':').any { it == component.flattenToString() }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        createNotificationChannel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val source = supportedPackages[sbn.packageName] ?: return
        val original = sbn.notification ?: return
        if ((original.flags and Notification.FLAG_GROUP_SUMMARY) != 0 ||
            (original.flags and Notification.FLAG_ONGOING_EVENT) != 0
        ) {
            cancelMirroredNotification(sbn)
            return
        }

        // Never mirror a notification explicitly marked as secret.
        if (original.visibility == Notification.VISIBILITY_SECRET) {
            cancelMirroredNotification(sbn)
            return
        }

        val extras = original.extras ?: run {
            cancelMirroredNotification(sbn)
            return
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()?.trim().orEmpty()
        val text = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            )?.toString()?.trim().orEmpty()

        if (title.isBlank() && text.isBlank()) {
            cancelMirroredNotification(sbn)
            return
        }

        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            cancelMirroredNotification(sbn)
            return
        }

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val appName = if (source == SOURCE_TELEGRAM) "Telegram" else "MAX"
        val contentTitle = title.ifBlank { appName }
        val contentText = text.ifBlank { "Новое уведомление" }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_SOURCE, source)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            sbn.key.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val mirrored = builder
            .setSmallIcon(applicationInfo.icon.takeIf { it != 0 } ?: android.R.drawable.ic_dialog_info)
            .setContentTitle("$appName · $contentTitle")
            .setContentText(contentText)
            .setStyle(Notification.BigTextStyle().bigText(contentText))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setWhen(sbn.postTime)
            .build()

        manager.notify(sbn.key, MIRROR_NOTIFICATION_ID, mirrored)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (supportedPackages.containsKey(sbn.packageName)) {
            cancelMirroredNotification(sbn)
        }
    }

    private fun cancelMirroredNotification(sbn: StatusBarNotification) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(sbn.key, MIRROR_NOTIFICATION_ID)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Уведомления мессенджеров",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Копии уведомлений Telegram и MAX"
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }
}
