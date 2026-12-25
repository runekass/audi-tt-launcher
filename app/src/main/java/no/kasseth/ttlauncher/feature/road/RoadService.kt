package no.kasseth.ttlauncher.feature.road

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.app.LauncherApplication
import no.kasseth.ttlauncher.app.MainActivity
import no.kasseth.ttlauncher.feature.maps.hasLocationPermission

private const val Channel = "road"
private const val NotificationId = 7

/**
 * Keeps the road position and its alerts going while another app, such as Google Maps, is in front.
 * Android allows the position out of view only for a foreground service, which must show a notification;
 * it is the quietest kind, with no sound and no icon in the status bar.
 */
class RoadService : Service() {
    private val tracker get() = (application as LauncherApplication).road

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(Channel, getString(R.string.road_channel), NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
                setSound(null, null)
            },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasLocationPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, Channel)
            .setSmallIcon(R.drawable.ic_navigation)
            .setContentTitle(getString(R.string.road_notification))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        try {
            ServiceCompat.startForeground(this, NotificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (_: Exception) {
            // Not allowed now (as when started from the background): the position runs while the launcher is shown.
            stopSelf()
            return START_NOT_STICKY
        }
        tracker.start()
        return START_STICKY
    }

    // Nothing to stop on destroy: the tracker lives with the app, and Android gives it no position out of
    // view without this service anyway.

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /** Starts the service if the position may be used. Call while the launcher is in front. */
        fun start(context: Context) {
            if (!hasLocationPermission(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, RoadService::class.java))
            } catch (_: Exception) {
                // Not allowed from the background; tried again the next time the launcher is shown.
            }
        }
    }
}
