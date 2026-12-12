package app.organicmaps.next.record

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import app.organicmaps.next.MainActivity
import app.organicmaps.next.R
import app.organicmaps.next.route.formatAltitude
import app.organicmaps.next.route.formatLength

/** Keeps the process and its location updates alive while a track is recorded, with the screen off. */
class RecordingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SAVE) {
            if (!Recording.save(this, "")) Toast.makeText(this, R.string.record_nothing, Toast.LENGTH_SHORT).show()
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel(this)
        val type = if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.Q
        ) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, build(this), type)
        } catch (e: RuntimeException) {
            // Android 14+ refuses a location service without location access.
            stopSelf()
            return START_NOT_STICKY
        }
        running = this
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (running === this) running = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "RECORDING"
        private const val NOTIFICATION_ID = 23456789
        private const val ACTION_SAVE = "save"
        private var running: RecordingService? = null

        fun intent(context: Context) = Intent(context, RecordingService::class.java)

        /** Shows the latest statistics in the notification. */
        @SuppressLint("MissingPermission")
        fun refresh() {
            val service = running ?: return
            val manager = NotificationManagerCompat.from(service)
            if (manager.areNotificationsEnabled()) manager.notify(NOTIFICATION_ID, build(service))
        }

        private fun createChannel(context: Context) {
            val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.record_channel))
                .setShowBadge(false)
                .build()
            NotificationManagerCompat.from(context).createNotificationChannel(channel)
        }

        private fun build(context: Context): Notification {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                flags,
            )
            val save = PendingIntent.getService(context, 1, intent(context).setAction(ACTION_SAVE), flags)
            val stats = Recording.stats
            val text = "${formatLength(stats.meters, context)} · ↑ ${formatAltitude(stats.ascent)}"
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setSmallIcon(R.drawable.ic_fernweh_monochrome)
                .setContentTitle(context.getString(R.string.record_active))
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setWhen(
                    System.currentTimeMillis() -
                        Recording.elapsedSeconds(android.os.SystemClock.elapsedRealtime()) * 1000,
                )
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.record_save_stop), save)
                .build()
        }
    }
}
