package pl.kozaps.netwatcher.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import pl.kozaps.netwatcher.MainActivity
import pl.kozaps.netwatcher.R
import pl.kozaps.netwatcher.monitor.domain.bytesToMb
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Posts high-usage alerts. */
interface AlertNotifier {
    /**
     * Posts a notification for [totalBytes] in the last [windowMinutes] minutes.
     *
     * @return `true` if the notification was posted, `false` if notifications are not permitted.
     */
    fun notifyHighUsage(totalBytes: Long, windowMinutes: Int, wifiActive: Boolean): Boolean
}

/** [AlertNotifier] using [NotificationCompat] on the [CHANNEL_ID] channel. */
@Singleton
class SystemAlertNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AlertNotifier {

    /** Creates the notification channel. Idempotent and cheap; call from Application.onCreate. */
    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.notification_channel_description) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    override fun notifyHighUsage(totalBytes: Long, windowMinutes: Int, wifiActive: Boolean): Boolean {
        if (!canPost()) return false
        ensureChannel()
        val mb = String.format(Locale.getDefault(), "%.1f", bytesToMb(totalBytes))
        val wifiText = context.getString(if (wifiActive) R.string.notification_wifi_on else R.string.notification_wifi_off)
        val text = context.getString(R.string.notification_text, mb, windowMinutes, wifiText)
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_data_usage)
            .setContentTitle(context.getString(R.string.notification_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun canPost(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    companion object {
        const val CHANNEL_ID = "usage_alerts"
        const val NOTIFICATION_ID = 1001
    }
}
