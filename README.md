# Actually Tracking for Android

Product analytics for Android apps: events, screen views, identified users and device details, sent to [Actually Tracking](https://actuallytracking.com).

## Install

Add JitPack to your repositories in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Then add the library to your app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.actuallytracking:actually-tracking-android:1.0.0")
}
```

## Set up

Create one instance when the app starts, for example in your `Application` class:

```kotlin
import com.actuallytracking.sdk.ActuallyTracking

class App : Application() {
    lateinit var analytics: ActuallyTracking

    override fun onCreate() {
        super.onCreate()
        analytics = ActuallyTracking.create(
            this,
            ActuallyTracking.Options(
                clientId = "YOUR_CLIENT_ID",
                clientSecret = "YOUR_CLIENT_SECRET",
                automaticTracking = true // app_opened and app_closed
            )
        )
    }
}
```

Create a client for the app in **Project settings → API keys**. A secret inside an app can be extracted, so use a client for the app alone.

## Use it

```kotlin
// A screen, counted like a page view
analytics.screenView("/settings")

// An event; it records the last screen too
analytics.track("plan_selected", mapOf("plan" to "pro"))

// The signed-in user
analytics.identify(user.id, mapOf("firstName" to user.firstName, "email" to user.email))

// Properties sent with every event
analytics.setGlobalProperties(mapOf("release_channel" to "beta"))

// On sign-out
analytics.clear()
```

Every event carries the app's version, build number and device details (OS version, brand, model, screen, network). Report revenue from your server, after it has verified the purchase.

Full documentation: [actuallytracking.com/docs/sdks/kotlin](https://actuallytracking.com/docs/sdks/kotlin)

## Requirements

Android 7.0 (API 24) or later.

## License

MIT
