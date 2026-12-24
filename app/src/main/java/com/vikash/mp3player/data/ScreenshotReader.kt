package com.vikash.mp3player.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Reads the lines of text in playlist screenshots, on the phone (ML Kit through Google Play
 * services; nothing is uploaded). Devanagari is read too, for Hindi song names.
 */
object ScreenshotReader {

    /** Lines top to bottom, screenshot after screenshot. Empty if nothing could be read. */
    suspend fun readLines(context: Context, uris: List<Uri>): List<String> {
        val out = mutableListOf<String>()
        for (uri in uris) {
            val image = runCatching { InputImage.fromFilePath(context, uri) }.getOrNull() ?: continue
            val latin = read(image, false)
            val hindi = read(image, true)
            // Prefer whichever reader saw more Devanagari; otherwise the Latin one.
            val useHindi = hindi.sumOf { l -> l.second.count { it in '\u0900'..'\u097F' } } > hindi.sumOf { it.second.length } / 3
            out += (if (useHindi) hindi else latin).sortedBy { it.first }.map { it.second }
        }
        return out
    }

    private suspend fun read(image: InputImage, devanagari: Boolean): List<Pair<Int, String>> {
        val recognizer = if (devanagari) TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        else TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { text ->
                        val lines = text.textBlocks.flatMap { b -> b.lines }
                            .map { (it.boundingBox?.top ?: 0) to it.text }
                        if (cont.isActive) cont.resume(lines)
                    }
                    .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
            }
        } finally {
            recognizer.close()
        }
    }
}
