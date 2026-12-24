package com.vikash.mp3player.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.zip.ZipInputStream

/** One song from another app's playlist: names only, never the audio. */
data class ImportedTrack(val title: String, val artist: String = "", val album: String = "")

data class ImportedPlaylist(val name: String, val tracks: List<ImportedTrack>)

/** A streaming app the user may be leaving. Only its name is shown, never its logo. */
enum class StreamingApp(val label: String, val pkg: String) {
    Spotify("Spotify", "com.spotify.music"),
    Amazon("Amazon Music", "com.amazon.mp3"),
    YouTube("YouTube Music", "com.google.android.apps.youtube.music"),
}

/**
 * "Bring your playlists to Ampli": reads the list of songs a user exported from Spotify, Amazon
 * Music or YouTube Music (their own data file, a CSV, pasted text or a screenshot) and matches the
 * names against songs already on the phone. It never downloads, decrypts or records any audio:
 * those apps' offline downloads are DRM-locked and stay theirs.
 */
object PlaylistImport {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ---------------------------------------------------------------- reading files

    /**
     * Reads a picked file: a Spotify "Download your data" zip (or one JSON file from it), a CSV from
     * TuneMyMusic / Soundiiz / Exportify, an .m3u, or plain text. Empty when nothing is readable.
     */
    fun readFile(context: Context, uri: Uri): List<ImportedPlaylist> = runCatching {
        val name = displayName(context, uri)
        val base = name.substringBeforeLast('.').ifBlank { "Imported" }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return emptyList()
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        when {
            isZip -> readZip(bytes)
            name.endsWith(".json", true) -> parseJson(bytes.toString(Charsets.UTF_8))
            name.endsWith(".csv", true) || name.endsWith(".tsv", true) -> parseCsv(bytes.toString(Charsets.UTF_8), base)
            name.endsWith(".m3u", true) || name.endsWith(".m3u8", true) -> listOfNotNull(parseM3u(bytes.toString(Charsets.UTF_8), base))
            else -> {
                val text = bytes.toString(Charsets.UTF_8)
                val trimmed = text.trimStart('\uFEFF', ' ', '\n', '\r')
                when {
                    trimmed.startsWith("{") || trimmed.startsWith("[") -> parseJson(trimmed)
                    looksLikeCsv(text) -> parseCsv(text, base)
                    else -> listOfNotNull(parseText(text, base))
                }
            }
        }.filter { it.tracks.isNotEmpty() }
    }.getOrDefault(emptyList())

    private fun readZip(bytes: ByteArray): List<ImportedPlaylist> {
        val out = mutableListOf<ImportedPlaylist>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val n = e.name.substringAfterLast('/')
                if (!e.isDirectory && n.endsWith(".json", true) &&
                    (n.startsWith("Playlist", true) || n.startsWith("YourLibrary", true))
                ) out += parseJson(zip.readBytes().toString(Charsets.UTF_8))
                else if (!e.isDirectory && n.endsWith(".csv", true)) out += parseCsv(zip.readBytes().toString(Charsets.UTF_8), n.substringBeforeLast('.'))
            }
        }
        return mergeSameName(out)
    }

    /**
     * Spotify's account data: Playlist1.json = {"playlists":[{"name", "items":[{"track":{"trackName",
     * "artistName","albumName"}}]}]}; YourLibrary.json = {"tracks":[{"artist","album","track"}]}.
     * Walks the tree loosely so small format changes don't break it.
     */
    fun parseJson(text: String): List<ImportedPlaylist> {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<ImportedPlaylist>()
        fun visit(el: JsonElement) {
            when (el) {
                is JsonObject -> {
                    val name = el.str("name") ?: el.str("title")
                    val items = el["items"] as? JsonArray ?: el["tracks"] as? JsonArray
                    if (items != null) {
                        val tracks = items.mapNotNull { trackOf(it) }
                        if (tracks.isNotEmpty()) {
                            out += ImportedPlaylist(name ?: if (el.containsKey("tracks")) "Liked Songs" else "Imported", tracks)
                            return
                        }
                    }
                    el.values.forEach(::visit)
                }
                is JsonArray -> el.forEach(::visit)
                else -> Unit
            }
        }
        visit(root)
        return mergeSameName(out)
    }

    private fun trackOf(el: JsonElement): ImportedTrack? {
        val o = el as? JsonObject ?: return null
        val t = (o["track"] as? JsonObject) ?: (o["localTrack"] as? JsonObject) ?: o
        val title = t.str("trackName") ?: t.str("track") ?: t.str("title") ?: t.str("name") ?: return null
        val artist = t.str("artistName") ?: t.str("artist") ?: t.str("artists") ?: ""
        val album = t.str("albumName") ?: t.str("album") ?: ""
        return ImportedTrack(title.trim(), artist.trim(), album.trim()).takeIf { it.title.isNotBlank() }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull ?: (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
                ?.joinToString(", ")?.takeIf { it.isNotBlank() }

    private fun looksLikeCsv(text: String): Boolean {
        val first = text.lineSequence().firstOrNull()?.lowercase() ?: return false
        return (first.contains(',') || first.contains(';') || first.contains('\t')) &&
            (first.contains("track") || first.contains("title") || first.contains("song")) && first.contains("artist")
    }

    /** CSV with a header row. Groups rows by a "Playlist" column when there is one. */
    fun parseCsv(text: String, fallbackName: String): List<ImportedPlaylist> {
        val clean = text.removePrefix("\uFEFF")
        val firstLine = clean.lineSequence().firstOrNull() ?: return emptyList()
        val sep = listOf('\t', ';', ',').maxBy { c -> firstLine.count { it == c } }
        val rows = csvRows(clean, sep)
        if (rows.size < 2) return emptyList()
        val header = rows.first().map { it.trim().lowercase() }
        fun col(vararg names: String): Int = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
            ?: names.firstNotNullOfOrNull { n -> header.indexOfFirst { it.contains(n) }.takeIf { it >= 0 } } ?: -1
        val ti = col("track name", "song name", "title", "track", "song", "name")
        val ai = col("artist name(s)", "artist name", "artists", "artist(s)", "artist")
        val bi = col("album name", "album")
        val pi = col("playlist name", "playlist")
        if (ti < 0) return emptyList()
        val groups = LinkedHashMap<String, MutableList<ImportedTrack>>()
        for (r in rows.drop(1)) {
            val title = r.getOrNull(ti)?.trim().orEmpty()
            if (title.isBlank()) continue
            val pl = r.getOrNull(pi)?.trim()?.takeIf { pi >= 0 && it.isNotBlank() } ?: fallbackName
            groups.getOrPut(pl) { mutableListOf() } += ImportedTrack(
                title,
                r.getOrNull(ai)?.trim().orEmpty().replace(";", ", "),
                r.getOrNull(bi)?.trim().orEmpty(),
            )
        }
        return groups.map { ImportedPlaylist(it.key, it.value) }
    }

    private fun csvRows(text: String, sep: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == sep -> { row += cell.toString(); cell.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    row += cell.toString(); cell.clear()
                    if (row.any { it.isNotBlank() }) rows += row
                    row = mutableListOf()
                }
                else -> cell.append(c)
            }
            i++
        }
        row += cell.toString()
        if (row.any { it.isNotBlank() }) rows += row
        return rows
    }

    private fun parseM3u(text: String, name: String): ImportedPlaylist? {
        val tracks = mutableListOf<ImportedTrack>()
        var label: String? = null
        for (raw in text.lines()) {
            val line = raw.trim().removePrefix("\uFEFF")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", true) -> label = line.substringAfter(',', "").trim()
                line.startsWith("#") -> Unit
                else -> {
                    val l = label
                    tracks += if (!l.isNullOrBlank() && " - " in l) {
                        ImportedTrack(l.substringAfter(" - ").trim(), l.substringBefore(" - ").trim())
                    } else {
                        ImportedTrack(Uri.decode(line.replace('\\', '/').substringAfterLast('/')).substringBeforeLast('.'))
                    }
                    label = null
                }
            }
        }
        return ImportedPlaylist(name, tracks).takeIf { tracks.isNotEmpty() }
    }

    /**
     * Pasted text, one song per line: "Song - Artist", "Artist - Song", "Song by Artist" or just
     * the song. Numbering and durations are dropped. The matcher tries both orders.
     */
    fun parseText(text: String, name: String): ImportedPlaylist? {
        val tracks = text.lines().mapNotNull { raw ->
            var l = raw.trim().replace(LEADING_NUMBER, "").replace(DURATION, "").trim()
            if (l.length < 2 || l.lowercase() in UI_WORDS) return@mapNotNull null
            l = l.trim('-', '•', '*', ' ')
            val parts = l.split(DASH, limit = 2)
            when {
                parts.size == 2 -> ImportedTrack(parts[0].trim(), parts[1].trim())
                " by " in l.lowercase() -> {
                    val at = l.lowercase().lastIndexOf(" by ")
                    ImportedTrack(l.substring(0, at).trim(), l.substring(at + 4).trim())
                }
                else -> ImportedTrack(l)
            }
        }
        return ImportedPlaylist(name, tracks).takeIf { tracks.isNotEmpty() }
    }

    /**
     * Lines read from a screenshot of a playlist. Streaming apps show each song as a title line
     * followed by a smaller artist line, so lines are paired in that order; a line that is itself
     * a song on the phone is kept on its own.
     */
    fun fromScreenshotLines(lines: List<String>, library: List<Song>, name: String): ImportedPlaylist? {
        val clean = lines.map { it.trim().replace(DURATION, "").replace(EXPLICIT, "").trim() }
            .filter { it.length >= 2 && it.lowercase() !in UI_WORDS && !it.all { c -> c.isDigit() || c in ":.,• " } }
        val titles = library.map { norm(it.title) }.toHashSet()
        val artists = library.flatMap { splitArtists(it.artist) }.toHashSet()
        val tracks = mutableListOf<ImportedTrack>()
        var i = 0
        while (i < clean.size) {
            val t = clean[i]
            val next = clean.getOrNull(i + 1)
            val nextIsArtist = next != null && (
                next.contains('•') || splitArtists(next.substringAfter('•')).any { it in artists } ||
                    (norm(next) !in titles && next.length <= t.length + 25)
                )
            if (nextIsArtist && next != null) {
                tracks += ImportedTrack(t, next.substringAfter("Song •").substringAfter('•').trim())
                i += 2
            } else {
                tracks += ImportedTrack(t)
                i += 1
            }
        }
        return ImportedPlaylist(name, tracks).takeIf { tracks.isNotEmpty() }
    }

    private fun mergeSameName(list: List<ImportedPlaylist>): List<ImportedPlaylist> =
        list.groupBy { it.name }.map { (n, ps) -> ImportedPlaylist(n, ps.flatMap { it.tracks }.distinct()) }

    // ---------------------------------------------------------------- matching

    enum class Match { Found, Maybe, Missing }

    data class Result(val track: ImportedTrack, val match: Match, val song: Song?)

    private class Entry(val song: Song, val title: String, val titleKey: String, val file: String, val artists: Set<String>)

    /** Matches every track against the phone's songs. Runs off the main thread. */
    fun match(tracks: List<ImportedTrack>, library: List<Song>): List<Result> {
        val entries = library.filter { !it.isOnline }.map { s ->
            val t = norm(s.title)
            Entry(s, t, HinglishSearch.key(t), norm(s.fileName.substringBeforeLast('.')), splitArtists(s.artist))
        }
        val used = HashSet<String>()
        return tracks.map { tr ->
            val best = bestFor(tr, entries)
                ?: if (tr.artist.isNotBlank()) bestFor(ImportedTrack(tr.artist, tr.title), entries) else null
            val (entry, score) = best ?: return@map Result(tr, Match.Missing, null)
            val m = when {
                entry.song.id in used -> Match.Missing
                score >= 0.86 -> Match.Found
                score >= 0.66 -> Match.Maybe
                else -> Match.Missing
            }
            if (m != Match.Missing) used += entry.song.id
            Result(tr, m, entry.song.takeIf { m != Match.Missing })
        }
    }

    private fun bestFor(tr: ImportedTrack, entries: List<Entry>): Pair<Entry, Double>? {
        val t = norm(tr.title)
        if (t.isBlank()) return null
        val tk = HinglishSearch.key(t)
        val artists = splitArtists(tr.artist)
        var best: Entry? = null
        var bestScore = 0.0
        for (e in entries) {
            var ts = maxOf(similarity(t, e.title), similarity(tk, e.titleKey) * 0.95)
            if (e.file.isNotBlank() && t.length >= 4 && e.file.contains(t)) ts = maxOf(ts, 0.88)
            if (t.length >= 5 && (e.title.startsWith(t) || t.startsWith(e.title)) && e.title.length >= 4) ts = maxOf(ts, 0.85)
            if (ts < 0.6) continue
            val score = if (artists.isEmpty() || e.artists.isEmpty()) {
                if (artists.isNotEmpty() && e.file.isNotBlank() && artists.any { e.file.contains(it) }) ts else ts * 0.93
            } else {
                val hit = artists.any { a -> e.artists.any { b -> a == b || similarity(a, b) > 0.85 } } ||
                    artists.any { e.file.contains(it) }
                ts * 0.78 + (if (hit) 0.22 else 0.0)
            }
            if (score > bestScore) { bestScore = score; best = e }
        }
        return best?.let { it to bestScore }
    }

    /** Lower case, no "(From …)", "feat.", "Remastered", punctuation or extra spaces. */
    fun norm(s: String): String {
        var x = s.lowercase()
        x = BRACKETS.replace(x) { m -> if (NOISE.containsMatchIn(m.value)) " " else m.value }
        x = x.replace(FEAT, " ").replace(AFTER_DASH_NOISE, " ").replace("&", " and ")
        x = x.replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
        return x.replace(LEADING_TRACK_NO, "")
    }

    private fun splitArtists(s: String): Set<String> =
        s.split(',', '&', '/', ';', '•').flatMap { it.split(" and ", " x ", " feat ", " ft ") }
            .map { norm(it) }.filter { it.length >= 2 }.toSet()

    /** 0..1, from edit distance; cheap enough for a few thousand songs. */
    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val longer = maxOf(a.length, b.length)
        if (kotlin.math.abs(a.length - b.length) > longer / 2) return 0.0
        return 1.0 - levenshtein(a, b).toDouble() / longer
    }

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")
    private val NOISE = Regex("from|feat|ft\\.|remaster|version|lyric|official|audio|video|live|edit|remix|mix|reprise|unplugged|explicit|original|soundtrack|ost|kbps", RegexOption.IGNORE_CASE)
    private val FEAT = Regex("\\s(feat\\.?|ft\\.?|featuring)\\s.*$")
    private val AFTER_DASH_NOISE = Regex("\\s-\\s.*(remaster|version|from|edit|live|mono|stereo).*$")
    private val LEADING_TRACK_NO = Regex("^\\d{1,3}\\s")
    private val LEADING_NUMBER = Regex("^\\s*\\d{1,4}[.)\\]:-]?\\s+")
    private val DURATION = Regex("\\b\\d{1,2}:\\d{2}\\b")
    private val EXPLICIT = Regex("^E\\s+|\\s+E$")
    private val DASH = Regex("\\s[-–—]\\s")
    private val UI_WORDS = setOf(
        "shuffle", "play", "download", "downloaded", "liked songs", "add", "add songs", "playlist", "songs",
        "search", "home", "library", "your library", "premium", "sort", "filter", "edit", "share", "more",
        "recommended", "made for you", "back", "follow", "public playlist", "private playlist", "song",
    )

    // ---------------------------------------------------------------- installed apps, help links

    fun installedApps(context: Context): List<StreamingApp> = StreamingApp.entries.filter { app ->
        runCatching { context.packageManager.getLaunchIntentForPackage(app.pkg) != null }.getOrDefault(false)
    }

    const val SPOTIFY_DATA_URL = "https://www.spotify.com/account/privacy/"
    const val CSV_HELP_URL = "https://www.tunemymusic.com/"

    fun buyLinks(t: ImportedTrack): List<Pair<String, String>> {
        val q = Uri.encode(listOf(t.title, t.artist).filter { it.isNotBlank() }.joinToString(" "))
        return listOf(
            "iTunes" to "https://music.apple.com/in/search?term=$q",
            "Bandcamp" to "https://bandcamp.com/search?q=$q",
            "Qobuz" to "https://www.qobuz.com/search?q=$q",
            "7digital" to "https://www.7digital.com/search?q=$q",
        )
    }

    fun listenFreeLinks(t: ImportedTrack): List<Pair<String, String>> {
        val q = Uri.encode(listOf(t.title, t.artist).filter { it.isNotBlank() }.joinToString(" "))
        return listOf(
            "Spotify" to "https://open.spotify.com/search/$q",
            "YouTube Music" to "https://music.youtube.com/search?q=$q",
        )
    }

    private fun displayName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
}

/** A song a user wants but doesn't have yet. Added to [playlistId] as soon as it shows up on the phone. */
@Serializable
data class WishItem(val title: String, val artist: String = "", val playlistId: String, val playlistName: String = "")

/** Wishlist and "seen the Home card" state for the import feature. */
class ImportStore(context: Context) {
    private val file = File(context.filesDir, "import_wishlist.json")
    private val prefs = context.getSharedPreferences("playlist_import", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    var homeCardDismissed: Boolean
        get() = prefs.getBoolean("home_dismissed", false)
        set(v) = prefs.edit().putBoolean("home_dismissed", v).apply()

    var importsDone: Int
        get() = prefs.getInt("imports_done", 0)
        set(v) = prefs.edit().putInt("imports_done", v).apply()

    fun wishlist(): List<WishItem> = runCatching { json.decodeFromString<List<WishItem>>(file.readText()) }.getOrDefault(emptyList())

    fun saveWishlist(list: List<WishItem>) {
        runCatching { file.writeText(json.encodeToString(list.distinct())) }
    }

    fun addWishes(items: List<WishItem>) = saveWishlist(wishlist() + items)

    fun removeWish(item: WishItem) = saveWishlist(wishlist() - item)

    /**
     * Songs that have since arrived on the phone go into their playlists and leave the wishlist.
     * Returns how many were added.
     */
    fun resolve(library: List<Song>, playlists: PlaylistStore): Int {
        val wish = wishlist()
        if (wish.isEmpty() || library.isEmpty()) return 0
        val existing = playlists.playlists.value.map { it.id }.toSet()
        val alive = wish.filter { it.playlistId in existing }
        val results = PlaylistImport.match(alive.map { ImportedTrack(it.title, it.artist) }, library)
        var added = 0
        val left = mutableListOf<WishItem>()
        alive.zip(results).forEach { (w, r) ->
            if (r.match == PlaylistImport.Match.Found && r.song != null) added += playlists.add(w.playlistId, listOf(r.song.id))
            else left += w
        }
        if (left.size != wish.size) saveWishlist(left)
        return added
    }
}
