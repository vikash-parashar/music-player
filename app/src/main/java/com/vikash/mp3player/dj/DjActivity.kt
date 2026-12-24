package com.vikash.mp3player.dj

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vikash.mp3player.MusicApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Full-screen DJ Mode (Pro). Turns with the phone: portrait and landscape have their own layout. */
class DjActivity : ComponentActivity() {
    private val vm: DjViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as MusicApp
        setContent {
            val pro by app.proUnlocked.collectAsStateWithLifecycle()
            DjScreen(
                vm = vm,
                isPro = pro,
                onGetPro = { DjLaunch.askPro(); finish() },
                onBack = { finish() },
            )
        }
    }

    companion object {
        fun open(context: Context) {
            context.startActivity(Intent(context, DjActivity::class.java))
            com.vikash.mp3player.data.OwnerHooks.event("dj_open")
        }
    }
}

/** "Get Pro" on the DJ lock card: the main screen opens the Pro page when it comes back. */
object DjLaunch {
    private val _wantPro = MutableStateFlow(false)
    val wantPro: StateFlow<Boolean> = _wantPro
    fun askPro() { _wantPro.value = true }
    fun done() { _wantPro.value = false }
}
