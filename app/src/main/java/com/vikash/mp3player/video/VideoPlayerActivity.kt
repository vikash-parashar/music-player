package com.vikash.mp3player.video

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.vikash.mp3player.R
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import android.content.ComponentName
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.vikash.mp3player.MusicApp
import com.vikash.mp3player.playback.PlaybackService
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/**
 * Full-screen video player. Plays a list (the folder the user opened) so next/previous work,
 * or a single file handed over by another app through "Open with".
 * Music in Ampli pauses automatically because both players request audio focus.
 */
class VideoPlayerActivity : ComponentActivity() {

    // Android 12 and older: show this screen in the language picked in Ampli's Settings.
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.vikash.mp3player.AppLanguage.wrap(newBase))
    }

    private var player: ExoPlayer? = null
    private var uris: List<Uri> = emptyList()
    private var subtitleScale = 1f
    private var handedOff = false

    /** Subtitles (owner, 2026-12-19): pick a .srt / .vtt / .ass file; Ampli remembers it for the video. */
    private val pickSubtitle = registerForActivityResult(ActivityResultContracts.OpenDocument()) { sub ->
        val p = player ?: return@registerForActivityResult
        val video = p.currentMediaItem?.localConfiguration?.uri ?: return@registerForActivityResult
        if (sub == null) return@registerForActivityResult
        runCatching { contentResolver.takePersistableUriPermission(sub, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        subPrefs().edit().putString(video.toString(), sub.toString()).apply()
        reloadCurrent()
        Toast.makeText(this, R.string.video_subs_loaded, Toast.LENGTH_SHORT).show()
    }

    private fun subPrefs() = getSharedPreferences("video_subtitles", MODE_PRIVATE)

    private fun mediaItemFor(uri: Uri): MediaItem {
        val b = MediaItem.Builder().setUri(uri)
        val sub = subPrefs().getString(uri.toString(), null)?.let(Uri::parse)
        if (sub != null) {
            val name = sub.lastPathSegment.orEmpty().lowercase()
            val mime = when {
                name.endsWith(".vtt") -> MimeTypes.TEXT_VTT
                name.endsWith(".ass") || name.endsWith(".ssa") -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            b.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(sub).setMimeType(mime)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).setLanguage("und").build(),
                ),
            )
        }
        return b.build()
    }

    private fun reloadCurrent() {
        val p = player ?: return
        val i = p.currentMediaItemIndex
        val pos = p.currentPosition
        p.setMediaItems(uris.map(::mediaItemFor), i, pos)
        p.prepare()
        p.play()
    }

    private fun showSubtitleMenu(anchor: android.view.View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.video_subs_load)
            menu.add(0, 2, 1, R.string.video_subs_bigger)
            menu.add(0, 3, 2, R.string.video_subs_smaller)
            menu.add(0, 4, 3, R.string.video_subs_off)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                menu.add(0, 5, 4, if (VideoBackground.isOn(this@VideoPlayerActivity)) R.string.video_bg_turn_off else R.string.video_bg_turn_on)
            }
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> pickSubtitle.launch(arrayOf("application/x-subrip", "text/*", "application/octet-stream", "*/*"))
                    2 -> { subtitleScale = (subtitleScale + 0.2f).coerceAtMost(2.2f); applySubtitleSize() }
                    3 -> { subtitleScale = (subtitleScale - 0.2f).coerceAtLeast(0.6f); applySubtitleSize() }
                    4 -> {
                        val video = player?.currentMediaItem?.localConfiguration?.uri
                        if (video != null) { subPrefs().edit().remove(video.toString()).apply(); reloadCurrent() }
                    }
                    5 -> {
                        val pro = (application as MusicApp).proUnlocked.value
                        if (!pro) Toast.makeText(this@VideoPlayerActivity, R.string.video_bg_pro, Toast.LENGTH_LONG).show()
                        else {
                            val on = !VideoBackground.isOn(this@VideoPlayerActivity)
                            VideoBackground.set(this@VideoPlayerActivity, on)
                            Toast.makeText(this@VideoPlayerActivity, if (on) R.string.video_bg_on else R.string.video_bg_off, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                true
            }
            show()
        }
    }

    private fun applySubtitleSize() {
        view.subtitleView?.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * subtitleScale)
    }
    private lateinit var view: PlayerView
    private lateinit var zoom: ZoomLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::zoom.isInitialized) zoom.reset() // the frame changed size; start again from 100%
    }

    private val listener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            // Landscape videos open sideways, portrait ones (Reels, camera) stay upright.
            if (videoSize.width > 0 && videoSize.height > 0) {
                requestedOrientation = if (videoSize.width > videoSize.height)
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            zoom.reset() // each video starts at normal size
        }

        override fun onPlaybackStateChanged(state: Int) {
            val p = player ?: return
            if (state == Player.STATE_ENDED && !p.hasNextMediaItem()) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        view = (layoutInflater.inflate(R.layout.video_player_view, null) as PlayerView).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setShowNextButton(true)
            setShowPreviousButton(true)
            setShowShuffleButton(false)
            keepScreenOn = true
            setFullscreenButtonClickListener { toggleOrientation() }
        }
        // Pinch to zoom: only the picture scales, the controls stay where they are.
        val hint = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(0x99000000.toInt()) }
            alpha = 0f
        }
        zoom = ZoomLayout(this).apply {
            addView(view)
            addView(hint, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(48) })
            target = view.findViewById(androidx.media3.ui.R.id.exo_content_frame)
            onZoom = { pct ->
                hint.text = getString(R.string.video_zoom, pct)
                hint.animate().cancel()
                hint.alpha = 1f
                hint.animate().alpha(0f).setStartDelay(700).setDuration(300).start()
            }
        }
        val cc = TextView(this).apply {
            text = getString(R.string.video_subs_button)
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(0x99000000.toInt()) }
            setOnClickListener { showSubtitleMenu(it) }
        }
        zoom.addView(cc, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { topMargin = dp(40); marginEnd = dp(16) })
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> cc.visibility = v })
        setContentView(zoom)
        start(intent, savedInstanceState?.getLong(KEY_POSITION) ?: 0L, savedInstanceState?.getInt(KEY_INDEX) ?: -1)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        start(intent, 0L, -1)
    }

    private fun start(intent: Intent, positionMs: Long, savedIndex: Int) {
        val uris: List<Uri> = intent.getStringArrayListExtra(EXTRA_URIS)?.map(Uri::parse)
            ?: listOfNotNull(intent.data)
        this.uris = uris
        handedOff = false
        if (uris.isEmpty()) { finish(); return }
        val index = (if (savedIndex >= 0) savedIndex else intent.getIntExtra(EXTRA_INDEX, 0)).coerceIn(0, uris.lastIndex)

        val p = player ?: ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { player = it; view.player = it; it.addListener(listener) }
        p.setMediaItems(uris.map(::mediaItemFor), index, positionMs)
        p.prepare()
        p.play()
    }

    private fun toggleOrientation() {
        requestedOrientation = if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    /** Home button while a video plays: keep watching in a small floating window. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val p = player ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && p.isPlaying) {
            val size = p.videoSize
            val ratio = if (size.width > 0 && size.height > 0)
                Rational(size.width, size.height).coerceRatio() else Rational(16, 9)
            runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build()) }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        view.useController = !isInPictureInPictureMode
        if (isInPictureInPictureMode) zoom.reset()
    }

    override fun onStop() {
        super.onStop()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (inPip) return
        val p = player
        // Pro: keep listening with the screen off. The sound moves to the music player (it has the
        // notification and lock-screen controls); the picture stops.
        if (p != null && p.isPlaying && !isChangingConfigurations && VideoBackground.isOn(this) &&
            (application as MusicApp).proUnlocked.value && !handedOff
        ) {
            handedOff = true
            handOffToMusic(p.currentMediaItemIndex, p.currentPosition)
        }
        p?.pause()
    }

    private fun handOffToMusic(index: Int, positionMs: Long) {
        val items = uris.mapIndexed { i, u ->
            val name = u.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: getString(R.string.video_bg_title)
            MediaItem.Builder().setMediaId("video:$u").setUri(u)
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(u).build())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(videoTitle(u) ?: name).setArtist(getString(R.string.video_bg_title)).setIsPlayable(true).setIsBrowsable(false).build())
                .build()
        }
        val app = applicationContext
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            c.setMediaItems(items, index.coerceIn(0, items.lastIndex), positionMs)
            c.prepare()
            c.play()
            c.release()
        }, ContextCompat.getMainExecutor(app))
    }

    /** The video's file name from the media store, without the extension. */
    private fun videoTitle(u: Uri): String? = runCatching {
        contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null
        }
    }.getOrNull()

    override fun onStart() {
        super.onStart()
        handedOff = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        player?.let {
            outState.putLong(KEY_POSITION, it.currentPosition)
            outState.putInt(KEY_INDEX, it.currentMediaItemIndex)
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    /** Android only allows PiP ratios between 1:2.39 and 2.39:1. */
    private fun Rational.coerceRatio(): Rational {
        val v = toFloat()
        return when {
            v > 2.39f -> Rational(239, 100)
            v < 1 / 2.39f -> Rational(100, 239)
            else -> this
        }
    }

    /** Pro: video sound keeps playing in the background. On by default for Pro owners. */
    object VideoBackground {
        private const val KEY = "video_bg"
        fun isOn(context: Context) = context.getSharedPreferences("video_prefs", MODE_PRIVATE).getBoolean(KEY, true)
        fun set(context: Context, on: Boolean) = context.getSharedPreferences("video_prefs", MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }

    companion object {
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_INDEX = "index"
        private const val KEY_POSITION = "position"
        private const val KEY_INDEX = "index"

        fun start(context: Context, uris: List<Uri>, index: Int) {
            context.startActivity(
                Intent(context, VideoPlayerActivity::class.java)
                    .putStringArrayListExtra(EXTRA_URIS, ArrayList(uris.map(Uri::toString)))
                    .putExtra(EXTRA_INDEX, index)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }
    }
}
