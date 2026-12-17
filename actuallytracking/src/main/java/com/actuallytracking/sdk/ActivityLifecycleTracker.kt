package com.actuallytracking.sdk

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** Tracks `app_opened` when the first activity starts and `app_closed` when the last one stops. */
class ActivityLifecycleTracker(
    private val tracker: ActuallyTracking
) : Application.ActivityLifecycleCallbacks {
    private var startedActivities = 0

    override fun onActivityStarted(activity: Activity) {
        if (startedActivities == 0) {
            tracker.track("app_opened")
        }
        startedActivities++
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities--
        if (startedActivities == 0) {
            tracker.track("app_closed")
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
