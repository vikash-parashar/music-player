package com.vikash.mp3player.ui

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the file really is: format, bitrate, sample rate, channels, size and where it lives. */
data class SongTech(
    val format: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channels: Int = 0,
    val bitsPerSample: Int = 0,
)

private fun readTech(context: Context, song: Song): SongTech = runCatching {
    var format = ""
    var bitrate = 0
    var rate = 0
    var channels = 0
    var bits = 0
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(context, song.uri)
        bitrate = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
        format = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            rate = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
            bits = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0
        }
    } finally {
        runCatching { r.release() }
    }
    val ex = MediaExtractor()
    try {
        ex.setDataSource(context, song.uri, null)
        for (i in 0 until ex.trackCount) {
            val f = ex.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
            if (!mime.startsWith("audio/")) continue
            if (format.isEmpty()) format = mime
            if (rate == 0 && f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            break
        }
    } finally {
        runCatching { ex.release() }
    }
    SongTech(prettyFormat(format, song.fileName), bitrate, rate, channels, bits)
}.getOrDefault(SongTech(prettyFormat("", song.fileName)))

private fun prettyFormat(mime: String, fileName: String): String {
    val ext = fileName.substringAfterLast('.', "").uppercase()
    return when {
        mime.contains("flac") -> "FLAC"
        mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
        mime.contains("mp4a") || mime.contains("aac") -> if (ext == "M4A") "M4A (AAC)" else "AAC"
        mime.contains("opus") -> "Opus"
        mime.contains("vorbis") || mime.contains("ogg") -> "OGG Vorbis"
        mime.contains("wav") || mime.contains("raw") -> "WAV"
        mime.contains("alac") -> "ALAC"
        ext.isNotEmpty() -> ext
        else -> mime
    }
}

/** "Song info" from the song menu: free for everyone. */
@Composable
fun SongInfoDialog(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val tech by produceState(SongTech(), song.id) { value = withContext(Dispatchers.IO) { readTech(context, song) } }
    val dash = "—"
    val rows = listOf(
        R.string.songinfo_title_row to song.title,
        R.string.songinfo_artist to song.artist,
        R.string.songinfo_album to song.album,
        R.string.songinfo_year to (if (song.year > 0) song.year.toString() else dash),
        R.string.songinfo_genre to song.genre.ifBlank { dash },
        R.string.songinfo_length to formatDuration(song.durationMs),
        R.string.songinfo_format to tech.format.ifBlank { dash },
        R.string.songinfo_bitrate to (if (tech.bitrateKbps > 0) "${tech.bitrateKbps} kbps" else dash),
        R.string.songinfo_sample_rate to (if (tech.sampleRateHz > 0) "%.1f kHz".format(tech.sampleRateHz / 1000f) + (if (tech.bitsPerSample > 0) " · ${tech.bitsPerSample}-bit" else "") else dash),
        R.string.songinfo_channels to when (tech.channels) { 0 -> dash; 1 -> "Mono"; 2 -> "Stereo"; else -> "${tech.channels}" },
        R.string.songinfo_size to (if (song.sizeBytes > 0) "%.1f MB".format(song.sizeBytes / 1_048_576f) else dash),
        R.string.songinfo_path to listOf(song.folder, song.fileName).filter { it.isNotBlank() }.joinToString("/").ifBlank { dash },
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.songinfo_title)) },
        text = {
            SelectionContainer {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(stringResource(label), Modifier.width(104.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) } },
    )
}
