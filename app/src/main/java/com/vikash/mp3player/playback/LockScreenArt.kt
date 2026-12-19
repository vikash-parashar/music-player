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
    private val app = context.applicationContext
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
        val style = LockArtStyle.current(app)
        val key = title + "|" + (md.artist ?: "") + "|" + style.id
        covers.get(key)?.let { return it }
        return drawCover(title, key.hashCode(), style).also { covers.put(key, it) }
    }

    companion object {
        private const val SIZE = 512
        private val BASE_TOP = 0xFF1E1A2B.toInt()
        private val BASE_BOTTOM = 0xFF14111D.toInt()
        private val INK = 0xFFEEEAF7.toInt()
        // One accent per cover, from the day (orange) or night (lilac) look.
        private val ACCENTS = intArrayOf(0xFFA88DFF.toInt(), 0xFFFF5A1F.toInt())

        fun drawCover(title: String, seed: Int, style: LockArtStyle = LockArtStyle.Vinyl, size: Int = SIZE): Bitmap {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val s = size.toFloat()
            val accent = ACCENTS[Math.floorMod(seed, ACCENTS.size)]
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val letter = title.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "♪"
            when (style) {
                LockArtStyle.Vinyl -> Unit
                LockArtStyle.Cassette -> { drawCassette(c, s, p, accent, title); return bmp }
                LockArtStyle.Gradient -> { drawGradient(c, s, p, accent, title, letter); return bmp }
                LockArtStyle.Minimal -> { drawMinimal(c, s, p, accent, title, letter); return bmp }
            }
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

        private fun brand(c: Canvas, s: Float, p: Paint, color: Int, y: Float) {
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = color
            p.alpha = 200
            p.textAlign = Paint.Align.CENTER
            p.textSize = s * 0.052f
            p.letterSpacing = 0.35f
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            c.drawText("AMPLI", s / 2f, y, p)
            p.letterSpacing = 0f
        }

        private fun fitTitle(c: Canvas, s: Float, p: Paint, title: String, color: Int, y: Float, size: Float) {
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = color
            p.alpha = 255
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            p.textSize = s * size
            var t = title.ifBlank { "Ampli" }
            while (p.measureText(t) > s * 0.84f && t.length > 4) t = t.dropLast(2).trimEnd() + "…"
            c.drawText(t, s / 2f, y, p)
        }

        /** A tape: shell, window with two reels, a label strip with the title. */
        private fun drawCassette(c: Canvas, s: Float, p: Paint, accent: Int, title: String) {
            p.color = BASE_BOTTOM
            c.drawRect(0f, 0f, s, s, p)
            val l = s * 0.1f; val t = s * 0.22f; val r = s * 0.9f; val b = s * 0.74f
            p.color = 0xFF2A2440.toInt()
            c.drawRoundRect(l, t, r, b, s * 0.05f, s * 0.05f, p)
            p.color = accent
            c.drawRoundRect(l + s * 0.05f, t + s * 0.05f, r - s * 0.05f, t + s * 0.17f, s * 0.02f, s * 0.02f, p)
            fitTitle(c, s, p, title, BASE_BOTTOM, t + s * 0.135f, 0.055f)
            p.color = 0xFF14111D.toInt()
            c.drawRoundRect(s * 0.24f, t + s * 0.23f, s * 0.76f, t + s * 0.42f, s * 0.09f, s * 0.09f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.012f; p.color = INK
            c.drawCircle(s * 0.35f, t + s * 0.325f, s * 0.06f, p)
            c.drawCircle(s * 0.65f, t + s * 0.325f, s * 0.06f, p)
            p.style = Paint.Style.FILL
            brand(c, s, p, INK, s * 0.9f)
        }

        /** Soft two-tone wash with the letter large and the title under it. */
        private fun drawGradient(c: Canvas, s: Float, p: Paint, accent: Int, title: String, letter: String) {
            p.shader = LinearGradient(0f, 0f, s, s, accent, BASE_BOTTOM, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, s, s, p)
            p.shader = null
            p.color = INK; p.alpha = 235
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            p.textSize = s * 0.42f
            c.drawText(letter, s / 2f, s * 0.58f, p)
            fitTitle(c, s, p, title, INK, s * 0.78f, 0.06f)
            brand(c, s, p, INK, s * 0.92f)
        }

        /** Studio White: off-white page, one accent bar, the title in black. */
        private fun drawMinimal(c: Canvas, s: Float, p: Paint, accent: Int, title: String, letter: String) {
            p.color = 0xFFF4F4F1.toInt()
            c.drawRect(0f, 0f, s, s, p)
            p.color = 0xFFFF5A1F.toInt()
            c.drawRect(s * 0.1f, s * 0.12f, s * 0.24f, s * 0.15f, p)
            p.color = 0xFF111111.toInt()
            p.textAlign = Paint.Align.LEFT
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            p.textSize = s * 0.3f
            c.drawText(letter, s * 0.09f, s * 0.48f, p)
            fitTitle(c, s, p, title, 0xFF111111.toInt(), s * 0.72f, 0.065f)
            brand(c, s, p, 0xFF111111.toInt(), s * 0.9f)
        }
    }
}

/** Look of the generated cover on the lock screen. Vinyl is free; the others are Pro looks. */
enum class LockArtStyle(val id: String, val pro: Boolean) {
    Vinyl("vinyl", false), Cassette("cassette", true), Gradient("gradient", true), Minimal("minimal", true);

    companion object {
        private const val PREFS = "ampli_lockart"

        /** The chosen style, or Vinyl when the Pro looks are not unlocked. */
        fun current(context: Context): LockArtStyle {
            val app = context.applicationContext as? com.vikash.mp3player.MusicApp
            val picked = entries.firstOrNull { it.id == context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("style", null) } ?: Vinyl
            return if (picked.pro && app?.looksUnlocked?.value != true) Vinyl else picked
        }

        fun chosen(context: Context): LockArtStyle =
            entries.firstOrNull { it.id == context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("style", null) } ?: Vinyl

        fun set(context: Context, style: LockArtStyle) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("style", style.id).apply()
    }
}
