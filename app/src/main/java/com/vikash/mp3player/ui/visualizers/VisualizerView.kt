package com.vikash.mp3player.ui.visualizers

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import com.vikash.mp3player.playback.VisualizerTap

/**
 * Full-screen drawing surface for one [Viz]. Hardware-accelerated View drawn at most 30 times a
 * second while music plays (20 in Lite mode, 10 while paused); nothing runs once it leaves the
 * screen or the display turns off. Sizes are in dp so every visualiser looks the same on any phone.
 */
class VisualizerView(context: Context) : View(context), Choreographer.FrameCallback {
    var viz: Viz = NeonSun()
        set(value) { field = value; invalidate() }
    var lite = false
    var isPlaying = false

    private val audio = Audio()
    private val g = G()
    private val start = SystemClock.uptimeMillis()
    private var lastDraw = 0L
    private var running = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        super.onDetachedFromWindow()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        val now = SystemClock.uptimeMillis()
        val every = when { !isPlaying -> 100L; lite -> 50L; else -> 33L }
        if (now - lastDraw >= every) { lastDraw = now; invalidate() }
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        audio.update(VisualizerTap.levels.value, VisualizerTap.wave.value, isPlaying, now)
        val d = resources.displayMetrics.density
        g.c = canvas
        g.lite = lite
        canvas.save()
        canvas.scale(d, d)
        viz.draw(g, width / d, height / d, (now - start) / 1000f, audio)
        g.additive(false)
        canvas.restore()
    }
}
