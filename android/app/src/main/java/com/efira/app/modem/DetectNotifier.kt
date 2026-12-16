package com.efira.app.modem

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.efira.app.MainActivity
import com.efira.app.R

/** Posts a notification for a detection-filter hit, on its own channel so it can be silenced separately. */
object DetectNotifier {
    private const val CHANNEL = "detect"
    const val EXTRA_DETECT_AT = "detectAt"
    const val EXTRA_DETECT_LOG = "detectLog"

    fun notify(context: Context, detection: Detection, logPath: String? = null) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.detect_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = PendingIntent.getActivity(
            context, (detection.at / 1000).toInt(),
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_DETECT_AT, detection.at)
                .putExtra(EXTRA_DETECT_LOG, logPath),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = detection.rule.name.ifEmpty { context.getString(R.string.detect_title) }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_signal_full)
            .setContentTitle(title)
            .setContentText(detection.detail)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .build()
        runCatching { manager.notify(1000 + (detection.rule.id % 1000).toInt(), notification) }
    }
}
