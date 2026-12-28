package com.quikoseva.quikosevapartner

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.lang.ref.WeakReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gives non-UI classes (the Google sign-in service) the foreground Activity that Credential Manager needs.
 * Holds a weak reference only, so it never leaks the Activity.
 */
@Singleton
class CurrentActivity @Inject constructor() : Application.ActivityLifecycleCallbacks {
    private var ref: WeakReference<Activity>? = null
    val activity: Activity? get() = ref?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    override fun onActivityResumed(activity: Activity) { ref = WeakReference(activity) }
    override fun onActivityPaused(activity: Activity) { if (ref?.get() === activity) ref = null }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
