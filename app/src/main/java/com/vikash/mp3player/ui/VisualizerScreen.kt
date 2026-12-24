package com.vikash.mp3player.ui

import android.app.Activity
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vikash.mp3player.R
import com.vikash.mp3player.playback.VisualizerTap
import com.vikash.mp3player.ui.theme.Ampli
import com.vikash.mp3player.ui.visualizers.VisualizerView
import com.vikash.mp3player.ui.visualizers.VizCatalog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PREFS = "ampli_prefs"
private const val KEY = "visualizer_id"
private const val TRIAL_SECONDS = 30
private const val CONTROLS_MS = 3000L

/**
 * Full-screen visualiser: only the picture is on screen (system bars hidden too). A tap shows the
 * controls and the picker for 3 seconds. Neon Sun is free; the other 29 need Pro, and free users
 * can try any of them for 30 seconds.
 */
@Composable
fun VisualizerScreen(
    title: String,
    artist: String,
    isPlaying: Boolean,
    isPro: Boolean,
    onTogglePlay: () -> Unit,
    onGetPro: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    DisposableEffect(Unit) {
        VisualizerTap.acquire()
        onDispose { VisualizerTap.release() }
    }
    ImmersiveWhileShown()

    val saved = remember { VizCatalog.byId(prefs.getString(KEY, null)) }
    var current by rememberSaveable { mutableStateOf(if (saved.free || isPro) saved.id else VizCatalog.DEFAULT_FREE) }
    var trialLeft by remember { mutableIntStateOf(0) }
    var trialEnded by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var hideJob by remember { mutableStateOf<Job?>(null) }
    var trialJob by remember { mutableStateOf<Job?>(null) }
    val lite = LocalLiteMode.current

    fun peek() {
        showControls = true
        hideJob?.cancel()
        hideJob = scope.launch { delay(CONTROLS_MS); if (!trialEnded) showControls = false }
    }

    fun pick(id: String) {
        val e = VizCatalog.byId(id)
        trialEnded = false
        if (e.free || isPro) {
            trialJob?.cancel(); trialLeft = 0
            current = e.id
            prefs.edit().putString(KEY, e.id).apply()
        } else {
            current = e.id
            trialJob?.cancel()
            trialJob = scope.launch {
                for (s in TRIAL_SECONDS downTo 1) { trialLeft = s; delay(1000) }
                trialLeft = 0
                current = VizCatalog.DEFAULT_FREE
                trialEnded = true
                showControls = true
            }
        }
        peek()
    }

    LaunchedEffect(Unit) { peek() }
    val entry = VizCatalog.byId(current)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { VisualizerView(it).apply { keepScreenOn = true } },
            update = { v ->
                if (v.tag != entry.id) { v.tag = entry.id; v.viz = entry.make() }
                v.lite = lite
                v.isPlaying = isPlaying
            },
            modifier = Modifier.fillMaxSize(),
        )
        // Tap anywhere: show the controls, or hide them early.
        Box(
            Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (showControls && !trialEnded) { hideJob?.cancel(); showControls = false } else peek()
            },
        )

        // Small trial timer, the only thing shown while a free user tries a Pro visualiser.
        if (trialLeft > 0 && !showControls) {
            Text(
                stringResource(R.string.viz_trial_left, trialLeft),
                color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp,
                modifier = Modifier.systemBarsPadding().align(Alignment.TopEnd).padding(14.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }

        AnimatedVisibility(visible = showControls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .systemBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, stringResource(R.string.common_close), tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text(artist, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                IconButton(onClick = { onTogglePlay(); peek() }) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, stringResource(if (isPlaying) R.string.viz_pause else R.string.viz_play), tint = Color.White)
                }
            }
        }

        AnimatedVisibility(visible = showControls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))))
                    .systemBarsPadding().padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (trialEnded) {
                    Text(stringResource(R.string.viz_trial_over), color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.viz_get_pro), color = Color.White, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(Ampli.Rose)
                            .clickable { onClose(); onGetPro() }.padding(horizontal = 22.dp, vertical = 10.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                }
                Text(stringResource(entry.name), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                val listState = rememberLazyListState(initialFirstVisibleItemIndex = (VizCatalog.all.indexOf(entry) - 1).coerceAtLeast(0))
                LazyRow(state = listState, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(VizCatalog.all, key = { _, e -> e.id }) { _, e ->
                        val selected = e.id == current
                        val locked = !e.free && !isPro
                        Row(
                            Modifier.height(40.dp).clip(RoundedCornerShape(50))
                                .background(if (selected) Ampli.Rose else Color.White.copy(alpha = 0.10f))
                                .border(1.dp, if (selected) Ampli.Rose else Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                                .clickable { pick(e.id) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (locked) {
                                Icon(Icons.Default.Lock, stringResource(R.string.viz_pro_badge), tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(stringResource(e.name), color = Color.White, fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Hides the status and navigation bars while the visualiser is open; a swipe shows them briefly. */
@Composable
private fun ImmersiveWhileShown() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val ctrl = window?.let { WindowCompat.getInsetsController(it, view) }
        ctrl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { ctrl?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
