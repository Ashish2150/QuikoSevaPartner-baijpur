package com.quikoseva.quikosevapartner

import android.app.Application
import com.quikoseva.quikosevapartner.core.notifications.NotificationHelper
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PartnerApplication : Application() {
    @Inject lateinit var currentActivity: CurrentActivity

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(currentActivity)
        NotificationHelper.createChannels(this)
    }
}
