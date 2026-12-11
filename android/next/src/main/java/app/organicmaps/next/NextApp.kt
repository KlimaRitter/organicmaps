package app.organicmaps.next

import android.app.Application
import app.organicmaps.sdk.OrganicMaps

class NextApp : Application() {
    lateinit var sdk: OrganicMaps
        private set

    override fun onCreate() {
        super.onCreate()
        sdk = OrganicMaps(this, "next", BuildConfig.APPLICATION_ID, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
    }
}
