package app.organicmaps.next

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import app.organicmaps.routing.NavigationService
import app.organicmaps.sdk.OrganicMaps

class NextApp : Application() {
    lateinit var sdk: OrganicMaps
        private set

    override fun onCreate() {
        super.onCreate()
        sdk = OrganicMaps(this, "next", BuildConfig.APPLICATION_ID, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)

        NavigationService.setOrganicMaps(sdk)
        NavigationService.createNotificationChannel(this)
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        NavigationService.setOpenAppPendingIntent(
            PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
    }
}
