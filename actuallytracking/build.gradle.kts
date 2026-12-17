plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    `maven-publish`
}

/** Kept in step with ActuallyTracking.SDK_VERSION and the release tag. */
val sdkVersion = "1.0.0"

android {
    namespace = "com.actuallytracking.sdk"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // The live test reads where to send events from the environment.
        unitTests.all { test ->
            listOf("AT_E2E_API_URL", "AT_E2E_CLIENT_ID", "AT_E2E_CLIENT_SECRET").forEach { name ->
                System.getenv(name)?.let { test.environment(name, it) }
            }
        }
    }
    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    // Android's own org.json is a stub in local unit tests.
    testImplementation(libs.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                groupId = "com.github.actuallytracking"
                artifactId = "actually-tracking-android"
                version = sdkVersion
            }
        }
    }
}
