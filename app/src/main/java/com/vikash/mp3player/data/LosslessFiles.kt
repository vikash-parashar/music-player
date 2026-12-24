package com.vikash.mp3player.data

/**
 * Lossless songs, judged by the file type: FLAC, WAV and AIFF keep every bit of the original.
 * ALAC hides inside .m4a (same as lossy AAC), so the library can't tell it apart by name;
 * Now Playing still marks ALAC from the real codec once it plays.
 */
object LosslessFiles {
    private val tags = mapOf("flac" to "FLAC", "wav" to "WAV", "aif" to "AIFF", "aiff" to "AIFF")

    /** "FLAC", "WAV" or "AIFF" for a lossless file, null otherwise. */
    fun tag(song: Song): String? =
        if (song.isOnline) null else tags[song.fileName.substringAfterLast('.', "").lowercase()]

    fun isLossless(song: Song): Boolean = tag(song) != null
}
