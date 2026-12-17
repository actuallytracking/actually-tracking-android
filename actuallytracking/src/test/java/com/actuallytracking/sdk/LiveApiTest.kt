package com.actuallytracking.sdk

import androidx.test.core.app.ApplicationProvider
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Sends real events to an Actually Tracking API. Skipped unless AT_E2E_API_URL,
 * AT_E2E_CLIENT_ID and AT_E2E_CLIENT_SECRET are set.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveApiTest {
    @Test
    fun sendsIdentifyScreenViewAndEvent() {
        val apiUrl = System.getenv("AT_E2E_API_URL")
        val clientId = System.getenv("AT_E2E_CLIENT_ID")
        val clientSecret = System.getenv("AT_E2E_CLIENT_SECRET")
        assumeTrue(apiUrl != null && clientId != null && clientSecret != null)

        val tracker = ActuallyTracking.create(
            ApplicationProvider.getApplicationContext(),
            ActuallyTracking.Options(
                clientId = clientId!!,
                clientSecret = clientSecret,
                apiUrl = apiUrl,
                verbose = true
            )
        )
        tracker.identify(
            "kotlin_e2e_user",
            mapOf("firstName" to "Kotlin", "lastName" to "Tester", "email" to "kotlin-e2e@example.com")
        )
        tracker.screenView("/onboarding/welcome")
        tracker.track("kotlin_sdk_e2e", mapOf("plan" to "pro", "seats" to 3))
        Thread.sleep(6000)
    }
}
