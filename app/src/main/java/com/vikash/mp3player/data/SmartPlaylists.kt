package com.vikash.mp3player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** How a smart playlist orders the songs that match. */
enum class SmartSort { Random, MostPlayed, NewestAdded, Title, LeastRecent }

/**
 * A playlist that fills itself from rules, such as "90s songs I haven't played in 30 days".
 * Every rule left at its default matches everything. Free users get one; Pro gets as many as they like.
 */
@Serializable
data class SmartPlaylist(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val genre: String = "",
    val artist: String = "",
    val folder: String = "",
    val yearFrom: Int = 0,
    val yearTo: Int = 0,
    val favoritesOnly: Boolean = false,
    val neverPlayed: Boolean = false,
    /** Only songs not played in the last N days (0 = any). */
    val notPlayedDays: Int = 0,
    /** Only songs added to the phone in the last N days (0 = any). */
    val addedDays: Int = 0,
    /** Only songs played at least N times (0 = any). */
    val minPlays: Int = 0,
    val sort: String = SmartSort.Random.name,
    /** Most songs to keep (0 = all). */
    val limit: Int = 100,
) {
    fun sortMode(): SmartSort = SmartSort.entries.firstOrNull { it.name == sort } ?: SmartSort.Random

    /** The songs that match, in order. [now] is passed in so tests can fix the clock. */
    fun apply(all: List<Song>, favorites: Collection<String>, stats: StatsData, now: Long = System.currentTimeMillis()): List<Song> {
        val favs = favorites.toHashSet()
        val day = 86_400_000L
        fun plays(s: Song) = stats.songs[s.id]?.plays ?: 0
        fun last(s: Song) = stats.songs[s.id]?.lastPlayedMs ?: 0L
        val matching = all.asSequence().filter { s ->
            !s.isOnline &&
                (genre.isBlank() || s.genre.contains(genre.trim(), ignoreCase = true)) &&
                (artist.isBlank() || s.artist.contains(artist.trim(), ignoreCase = true)) &&
                (folder.isBlank() || s.folder.contains(folder.trim(), ignoreCase = true)) &&
                (yearFrom == 0 || s.year >= yearFrom) &&
                (yearTo == 0 || (s.year in 1..yearTo)) &&
                (!favoritesOnly || s.id in favs) &&
                (!neverPlayed || plays(s) == 0) &&
                (minPlays == 0 || plays(s) >= minPlays) &&
                (notPlayedDays == 0 || now - last(s) >= notPlayedDays * day) &&
                (addedDays == 0 || (s.dateAddedSec > 0 && now - s.dateAddedSec * 1000 <= addedDays * day))
        }.toList()
        val ordered = when (sortMode()) {
            // Shuffled once per day, so the list doesn't jump around every time it is opened.
            SmartSort.Random -> matching.shuffled(java.util.Random(id.hashCode().toLong() * 31 + now / day))
            SmartSort.MostPlayed -> matching.sortedByDescending { plays(it) }
            SmartSort.NewestAdded -> matching.sortedByDescending { it.dateAddedSec }
            SmartSort.Title -> matching.sortedBy { it.title.lowercase() }
            SmartSort.LeastRecent -> matching.sortedBy { last(it) }
        }
        return if (limit > 0) ordered.take(limit) else ordered
    }
}

/** The smart playlists, saved as JSON in the app's files. */
class SmartPlaylistStore(context: Context) {
    private val file = File(context.filesDir, "smart_playlists.json")
    private val json = Json { ignoreUnknownKeys = true }

    private val _lists = MutableStateFlow(load())
    val lists: StateFlow<List<SmartPlaylist>> = _lists.asStateFlow()

    fun save(list: SmartPlaylist) {
        val clean = list.copy(name = list.name.trim().ifEmpty { "Smart playlist" })
        val current = _lists.value
        write(if (current.any { it.id == clean.id }) current.map { if (it.id == clean.id) clean else it } else current + clean)
    }

    fun delete(id: String) = write(_lists.value.filterNot { it.id == id })

    private fun load(): List<SmartPlaylist> =
        runCatching { json.decodeFromString<List<SmartPlaylist>>(file.readText()) }.getOrDefault(emptyList())

    private fun write(list: List<SmartPlaylist>) {
        _lists.value = list
        runCatching { file.writeText(json.encodeToString(list)) }
    }

    companion object {
        /** How many smart playlists a free user can keep. */
        const val FREE_LIMIT = 0 // one plan (Dec 2026): smart playlists are Pro
    }
}
