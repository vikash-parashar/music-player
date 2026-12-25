package com.vikash.mp3player

import com.vikash.mp3player.data.ColorProfile
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.vikash.mp3player.monetization.Ads
import com.vikash.mp3player.monetization.BillingManager
import com.vikash.mp3player.play.AppUpdates
import com.vikash.mp3player.play.PlayReview
import com.vikash.mp3player.ui.CarLaunch
import com.vikash.mp3player.ui.LocalLiteMode
import com.vikash.mp3player.ui.MainViewModel
import com.vikash.mp3player.ui.MusicPlayerApp
import com.vikash.mp3player.ui.theme.Mp3PlayerTheme

class MainActivity : ComponentActivity() {

    // Android 12 and older: show this screen in the language picked in Ampli's Settings.
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.vikash.mp3player.AppLanguage.wrap(newBase))
    }

    private val vm: MainViewModel by viewModels()

    // Flexible update flow: Play shows its own sheet; the download runs in the background.
    private val updateLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) CarLaunch.handle(intent)
        if (savedInstanceState == null && com.vikash.mp3player.playback.MusicAlarm.handle(this, intent)) wakeForAlarm()
        if (savedInstanceState == null) com.vikash.mp3player.widget.WidgetLaunch.handle(intent)

        val billing = (application as MusicApp).billing
        billing.start()
        // Users who paid never see the consent form or load the ads SDK.
        if (!billing.adsRemoved.value) Ads.gatherConsentAndInit(this)

        if (savedInstanceState == null) {
            val engagement = (application as MusicApp).engagement
            engagement.recordLaunch()
            if (engagement.shouldCheckUpdate()) {
                engagement.markUpdateChecked()
                AppUpdates.check(this, updateLauncher)
            }
            // Only ask people who have really listened: at least 10 counted plays.
            val plays = (application as MusicApp).playStats.data.value.songs.values.sumOf { it.plays }
            if (plays >= 10 && engagement.shouldAskReview()) {
                // Ask after the user has had time to enjoy the app, never on the first screen.
                window.decorView.postDelayed({
                    if (!isFinishing && !isDestroyed) PlayReview.ask(this) { engagement.markReviewAsked() }
                }, 30_000)
            }
        }

        setContent {
            val app = application as MusicApp
            val themeMode by app.prefs.themeMode.collectAsState()
            // The looks follow the Cassette & Themes Pack as well as Pro.
            val pro by app.looksUnlocked.collectAsState()
            val amoled by app.prefs.amoledBlack.collectAsState()
            val wallpaper by app.prefs.wallpaperColors.collectAsState()
            val profile by app.prefs.colorProfile.collectAsState()
            val lite by app.prefs.liteMode.collectAsState()
            val chosenSkin by app.prefs.uiSkin.collectAsState()
            val skinTrial by com.vikash.mp3player.ui.skin.SkinTrial.active.collectAsState()
            val haptics by app.prefs.skinHaptics.collectAsState()
            val keyColor by app.prefs.keyColor.collectAsState()
            val cataclysm by app.billing.cataclysm.collectAsState()
            // Pro looks fall back to the brand theme if Pro (or the trial) ends.
            val skin = skinTrial ?: when {
                // The Cataclysm looks follow the plan; a refund falls back to the brand look.
                chosenSkin in com.vikash.mp3player.data.UiSkin.cataclysmOnly -> if (cataclysm) chosenSkin else com.vikash.mp3player.data.UiSkin.Default
                pro || chosenSkin.free -> chosenSkin
                else -> com.vikash.mp3player.data.UiSkin.Default
            }
            Mp3PlayerTheme(
                // A night-only look always runs in night mode, also on Auto, so text and icons
                // (and the status bar) follow its dark colours.
                if (skin.hasDay) themeMode else com.vikash.mp3player.data.ThemeMode.Dark,
                amoledBlack = pro && amoled, wallpaperColors = pro && wallpaper,
                profile = if (pro) profile else ColorProfile.Ampli,
                skin = skin,
                skinHaptics = haptics,
                keyColor = if (pro) keyColor else com.vikash.mp3player.data.KeyColor.Theme,
            ) {
                CompositionLocalProvider(LocalLiteMode provides lite) {
                MusicPlayerApp(vm, onBuy = { product ->
                    val result = when (product) {
                        BillingManager.SUPPORTER_ID -> billing.purchaseSupporter(this)
                        BillingManager.LOOKS_PACK_ID -> billing.purchaseLooksPack(this)
                        BillingManager.CATACLYSM_ID, BillingManager.CATACLYSM_UPGRADE_ID -> billing.purchaseCataclysm(this)
                        else -> billing.purchaseRemoveAds(this)
                    }
                    when (result) {
                        BillingManager.Buy.OPENED -> Unit
                        BillingManager.Buy.LOADING -> Toast.makeText(this, R.string.billing_loading, Toast.LENGTH_SHORT).show()
                        BillingManager.Buy.UNAVAILABLE -> Toast.makeText(
                            this,
                            getString(if (BuildConfig.DEBUG) R.string.pro_purchase_test_build else R.string.pro_purchase_failed),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                })
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CarLaunch.handle(intent)
        com.vikash.mp3player.widget.WidgetLaunch.handle(intent)
        if (com.vikash.mp3player.playback.MusicAlarm.handle(this, intent)) wakeForAlarm()
    }

    /** The music alarm: show over the lock screen and turn the screen on. */
    private fun wakeForAlarm() {
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        com.vikash.mp3player.playback.CarAutoOpen.appVisible = true
        AppUpdates.refresh()
        // Re-check free Pro time against the clock (a trial may have ended, or the clock was moved).
        com.vikash.mp3player.monetization.ProTrial.refresh(this)
        (application as MusicApp).billing.refresh()
    }

    override fun onPause() {
        com.vikash.mp3player.playback.CarAutoOpen.appVisible = false
        super.onPause()
    }
}
