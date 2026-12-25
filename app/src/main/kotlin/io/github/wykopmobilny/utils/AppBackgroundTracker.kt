package io.github.wykopmobilny.utils

import android.app.Activity
import android.app.Application
import android.os.Bundle

object AppBackgroundTracker : Application.ActivityLifecycleCallbacks {
    private const val STALE_AFTER_MILLIS = 30 * 60 * 1000L

    private var startedActivities = 0
    private var backgroundedAtMillis = 0L

    @Volatile
    var staleReturnAtMillis = 0L
        private set

    fun register(application: Application) {
        application.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityStarted(activity: Activity) {
        startedActivities++
        if (startedActivities == 1 && backgroundedAtMillis != 0L) {
            val now = System.currentTimeMillis()
            if (now - backgroundedAtMillis >= STALE_AFTER_MILLIS) staleReturnAtMillis = now
            backgroundedAtMillis = 0L
        }
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities == 0) backgroundedAtMillis = System.currentTimeMillis()
    }

    override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
    ) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
    ) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
