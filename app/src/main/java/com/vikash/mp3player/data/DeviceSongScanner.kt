package com.vikash.mp3player.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * "Scan your local songs" on Home: walks the phone's storage (and SD card) for audio files that
 * Android has not indexed yet, for example a song just downloaded or copied over, and asks
 * Android's media scanner to add them. The caller then reloads the library.
 */
object DeviceSongScanner {

    private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "ogg", "oga", "opus", "wav", "wma", "amr", "mka", "aiff", "aif", "ape")
    private const val MAX_DEPTH = 8
    private const val MAX_FILES = 30_000

    /** Returns how many not-yet-indexed audio files Android was asked to add. */
    suspend fun scan(context: Context): Int = withContext(Dispatchers.IO) {
        val known = knownPaths(context)
        val missing = ArrayList<String>()
        var visited = 0
        fun walk(dir: File, depth: Int) {
            if (depth > MAX_DEPTH || visited > MAX_FILES) return
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (f in children) {
                if (++visited > MAX_FILES) return
                val name = f.name
                if (name.startsWith(".")) continue
                if (f.isDirectory) {
                    // App-private data: not music, and slow to walk.
                    if (depth == 0 && name.equals("Android", ignoreCase = true)) continue
                    walk(f, depth + 1)
                } else if (name.substringAfterLast('.', "").lowercase() in AUDIO_EXT && f.length() > 0) {
                    if (f.absolutePath !in known) missing += f.absolutePath
                }
            }
        }
        roots(context).forEach { walk(it, 0) }
        if (missing.isEmpty()) return@withContext 0
        val done = AtomicInteger(0)
        withTimeoutOrNull(45_000) {
            suspendCancellableCoroutine<Unit> { cont ->
                MediaScannerConnection.scanFile(context, missing.toTypedArray(), null) { _, _ ->
                    if (done.incrementAndGet() == missing.size && cont.isActive) cont.resume(Unit)
                }
            }
        }
        missing.size
    }

    /** Internal storage plus every SD card / USB volume the app can see. */
    private fun roots(context: Context): List<File> {
        val out = LinkedHashSet<File>()
        runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { out += it }
        context.getExternalFilesDirs(null).filterNotNull().forEach { dir ->
            val path = dir.absolutePath
            val cut = path.indexOf("/Android/data/")
            if (cut > 0) out += File(path.substring(0, cut))
        }
        return out.filter { it.canRead() }
    }

    /** Files Android already knows, so only new ones go to the scanner. */
    @Suppress("DEPRECATION")
    private fun knownPaths(context: Context): HashSet<String> {
        val set = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media.DATA), null, null, null,
            )?.use { c ->
                val col = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                while (c.moveToNext()) c.getString(col)?.let { set += it }
            }
        }
        return set
    }
}
