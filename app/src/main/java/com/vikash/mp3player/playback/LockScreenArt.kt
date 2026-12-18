package com.vikash.mp3player.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.session.CacheBitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors

/**
 * Artwork for the notification and the lock screen. Songs with a cover show it as before; songs
 * without one (or whose cover can't be read) get an Ampli cover in the app's palette instead of a
 * blank grey square: deep night base, a record ring, the title's first letter and the word AMPLI.
 */
@OptIn(UnstableApi::class)
class LockScreenArtLoader(context: Context) : BitmapLoader {
    private val inner: BitmapLoader = CacheBitmapLoader(DataSourceBitmapLoader(context))
    private val covers = LruCache<String, Bitmap>(12)

    override fun supportsMimeType(mimeType: String): Boolean = inner.supportsMimeType(mimeType)
    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = inner.decodeBitmap(data)
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = inner.loadBitmap(uri)

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap> {
        val real = try { inner.loadBitmapFromMetadata(metadata) } catch (_: Throwable) { null }
            ?: return Futures.immediateFuture(cover(metadata))
        return Futures.catching(real, Throwable::class.java, { cover(metadata) }, MoreExecutors.directExecutor())
    }

    private fun cover(md: MediaMetadata): Bitmap {
        val title = (md.title ?: md.displayTitle ?: "").toString().trim()
        val key = title + "|" + (md.artist ?: "")
        covers.get(key)?.let { return it }
        return drawCover(title, key.hashCode()).also { covers.put(key, it) }
    }

    companion object {
        private const val SIZE = 512
        private val BASE_TOP = 0xFF1E1A2B.toInt()
        private val BASE_BOTTOM = 0xFF14111D.toInt()
        private val INK = 0xFFEEEAF7.toInt()
        // One accent per cover, from the day (orange) or night (lilac) look.
        private val ACCENTS = intArrayOf(0xFFA88DFF.toInt(), 0xFFFF5A1F.toInt())

        fun drawCover(title: String, seed: Int): Bitmap {
            val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val s = SIZE.toFloat()
            val accent = ACCENTS[Math.floorMod(seed, ACCENTS.size)]
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, s, s, BASE_TOP, BASE_BOTTOM, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, s, s, p)
            p.shader = null

            // Record: thin grooves and an accent label.
            val cx = s * 0.5f
            val cy = s * 0.46f
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2f
            for (i in 0 until 6) {
                p.color = INK
                p.alpha = 22 + i * 6
                c.drawCircle(cx, cy, s * (0.40f - i * 0.045f), p)
            }
            p.style = Paint.Style.FILL
            p.color = accent
            c.drawCircle(cx, cy, s * 0.15f, p)

            // First letter of the title on the label.
            val letter = title.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "♪"
            p.color = BASE_BOTTOM
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            p.textSize = s * 0.15f
            c.drawText(letter, cx, cy - (p.descent() + p.ascent()) / 2f, p)

            // Brand line.
            p.color = INK
            p.alpha = 200
            p.textSize = s * 0.052f
            p.letterSpacing = 0.35f
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            c.drawText("AMPLI", cx, s * 0.93f, p)
            return bmp
        }
    }
}
