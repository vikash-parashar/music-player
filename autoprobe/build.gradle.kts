// A tiny test-only app that connects to Ampli the way Android Auto does (the legacy
// MediaBrowser API, from another process). CI installs it next to the R8 build to check that
// the car can open Ampli on a cold start with no music access. Never shipped.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.vikash.autoprobe"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.vikash.autoprobe"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
