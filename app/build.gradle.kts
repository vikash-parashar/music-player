import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Keys live in local.properties (never committed). Debug (sideload) builds always use Google's
// public test ad IDs so they never show real ads. Release (Play) builds use Ampli's own AdMob
// app and banner IDs; these are public identifiers (they ship inside every APK), not secrets.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun prop(name: String, default: String = "") = localProps.getProperty(name) ?: default

android {
    namespace = "com.vikash.mp3player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vikash.ampli"
        minSdk = 24
        targetSdk = 36
        // CI passes the run number so each test build installs as an update over the last one.
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"

        buildConfigField("String", "JAMENDO_CLIENT_ID", "\"${prop("JAMENDO_CLIENT_ID")}\"")
        // Trimmed and unquoted: a pasted secret with a trailing space or quotes makes AudD answer 900 (wrong token).
        buildConfigField("String", "AUDD_API_TOKEN", "\"${prop("AUDD_API_TOKEN").trim().trim('"', '\'').trim()}\"")
        buildConfigField("String", "ACR_HOST", "\"${prop("ACR_HOST").trim().trim('"', '\'').trim().ifBlank { "identify-ap-southeast-1.acrcloud.com" }}\"")
        buildConfigField("String", "ACR_ACCESS_KEY", "\"${prop("ACR_ACCESS_KEY").trim().trim('"', '\'').trim()}\"")
        buildConfigField("String", "ACR_ACCESS_SECRET", "\"${prop("ACR_ACCESS_SECRET").trim().trim('"', '\'').trim()}\"")
        buildConfigField("String", "LASTFM_API_KEY", "\"${prop("LASTFM_API_KEY")}\"")
        buildConfigField("String", "LASTFM_API_SECRET", "\"${prop("LASTFM_API_SECRET")}\"")
        // Help & feedback: the Ampli Owner server (empty = send by email to SUPPORT_EMAIL instead; defaults to support@ampliapps.in, repo variable overrides).
        buildConfigField("String", "OWNER_API_URL", "\"${prop("OWNER_API_URL")}\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"${prop("SUPPORT_EMAIL").ifBlank { "support@ampliapps.in" }}\"")
        buildConfigField("String", "REMOVE_ADS_PRODUCT_ID", "\"${prop("REMOVE_ADS_PRODUCT_ID", "ampli_pro")}\"")
        // Consumable "buy the developer a chai" tips; create both in Play Console as in-app products.
        buildConfigField("String", "TIP_SMALL_ID", "\"${prop("TIP_SMALL_ID").ifBlank { "ampli_tip_49" }}\"")
        buildConfigField("String", "TIP_LARGE_ID", "\"${prop("TIP_LARGE_ID").ifBlank { "ampli_tip_99" }}\"")
        buildConfigField("String", "TIP_XL_ID", "\"${prop("TIP_XL_ID").ifBlank { "ampli_tip_199" }}\"")
        // Closed-test period only: the repo variable TESTER_PRO=true unlocks Pro for testers with no
        // purchase. Off unless it says exactly "true" (production is live). CI refuses a production
        // upload while it is on, and it switches itself off after TESTER_PRO_UNTIL (1 Dec 2026, 00:00 IST).
        buildConfigField("boolean", "TESTER_PRO", if (prop("TESTER_PRO") == "true") "true" else "false")
        // Play's public licence key (Play Console > Monetization setup), used to check purchase
        // signatures. Not a secret. Empty = trust the billing library as before.
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"${prop("PLAY_LICENSE_KEY").filterNot { it.isWhitespace() }}\"")
        buildConfigField("long", "TESTER_PRO_UNTIL", "1796063400000L")
        // Firebase Analytics, Play builds only (see release below). Test builds never send.
        buildConfigField("boolean", "FIREBASE_ON", "false")
    }

    // One fixed key for test APKs. Without it every CI machine signs with a new random key,
    // and Android refuses to install the next build over the previous one.
    // For test builds only: Play Store releases use your own upload key.
    signingConfigs {
        getByName("debug") {
            storeFile = file("test-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Play upload key. CI writes it from the UPLOAD_KEYSTORE_B64 / UPLOAD_* repo secrets;
        // without them no release bundle is signed, so the public test key never reaches Play.
        if (prop("UPLOAD_STORE_FILE").isNotEmpty()) {
            create("upload") {
                storeFile = file(prop("UPLOAD_STORE_FILE"))
                storePassword = prop("UPLOAD_STORE_PASSWORD")
                keyAlias = prop("UPLOAD_KEY_ALIAS")
                keyPassword = prop("UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_NATIVE_ID", "\"ca-app-pub-3940256099942544/2247696110\"")
            buildConfigField("boolean", "ONLINE_MUSIC", "true")
        }
        // The fast test APK: same as debug (test ads, same signing key so it installs over earlier
        // builds) but not debuggable. A debuggable app runs Compose and its animations several times
        // slower, which is why test builds felt sluggish on the phone. BuildConfig.DEBUG is false here,
        // so the test "unlock Pro" switch is hidden in this build.
        create("qa") {
            initWith(getByName("debug"))
            isDebuggable = false
            isJniDebuggable = false
            matchingFallbacks += listOf("debug")
        }
        release {
            signingConfig = signingConfigs.findByName("upload")
            // R8 shrinks, optimises and obfuscates the code and drops unused resources. Keep rules
            // for our own reflection users are in proguard-rules.pro; Media3, Billing, AdMob, Cast,
            // Coil and kotlinx.serialization ship their own. The mapping file goes into the AAB, so
            // Play shows readable crash reports; CI also attaches it to the GitHub release.
            isMinifyEnabled = true
            isShrinkResources = true
            // Jamendo needs a paid licence for an ad-supported app, so v1 ships without it.
            buildConfigField("boolean", "ONLINE_MUSIC", prop("ONLINE_MUSIC_IN_RELEASE", "false"))
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            manifestPlaceholders["admobAppId"] = prop("ADMOB_APP_ID", "ca-app-pub-8097353665002950~8534221783")
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${prop("ADMOB_BANNER_ID", "ca-app-pub-8097353665002950/5945560776")}\"")
            // Blank until a Rewarded ad unit exists in AdMob; the "try Pro for 24 hours" button hides itself then.
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"${prop("ADMOB_REWARDED_ID")}\"")
            // Blank until a Native ad unit exists in AdMob; the ad card under the Now Playing controls hides itself then.
            buildConfigField("String", "ADMOB_NATIVE_ID", "\"${prop("ADMOB_NATIVE_ID")}\"")
            // Firebase Analytics (anonymous purchase timing, see data/UsageStats.kt). The values come
            // from the Firebase console (Project settings > Your apps) as repo variables; they are
            // public identifiers that ship inside every APK, not secrets. These resources are what
            // the google-services plugin would generate, written here so no google-services.json is
            // needed. Without FIREBASE_APP_ID nothing is set up and the app sends nothing.
            val firebaseAppId = prop("FIREBASE_APP_ID").trim()
            if (firebaseAppId.isNotEmpty()) {
                resValue("string", "google_app_id", firebaseAppId)
                resValue("string", "google_api_key", prop("FIREBASE_API_KEY").trim())
                resValue("string", "project_id", prop("FIREBASE_PROJECT_ID").trim())
                resValue("string", "gcm_defaultSenderId", prop("FIREBASE_SENDER_ID").trim())
                buildConfigField("boolean", "FIREBASE_ON", "true")
            }
        }
        // Same R8 settings as release, but test ads and the debug key so it installs over the test
        // APK on a phone: the build for checking that R8 removed nothing the app needs (Ampli-N-r8.apk).
        create("r8") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_NATIVE_ID", "\"ca-app-pub-3940256099942544/2247696110\"")
            // A test build: never sends analytics, even though it copies release.
            buildConfigField("boolean", "FIREBASE_ON", "false")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    // Installs the baseline profiles that Compose and other AndroidX libraries ship, so a sideloaded
    // APK gets its hot paths compiled ahead of time instead of running interpreted.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.media3.cast)
    implementation(libs.media3.hls) // internet radio streams in HLS
    implementation(libs.smbj) // network folders (SMB / Windows shares)
    implementation(libs.androidx.mediarouter)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.billing.ktx)
    implementation(libs.installreferrer)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(libs.glance.appwidget)
    implementation(libs.androidx.palette.ktx)
    implementation(libs.play.review.ktx)
    implementation(libs.play.app.update.ktx)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.text.recognition.devanagari)

    // JVM unit tests (./gradlew testQaUnitTest): Pro trial clock rules and purchase signatures.
    testImplementation("junit:junit:4.13.2")
}
