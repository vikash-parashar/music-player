package com.vikash.mp3player.recognize

import com.vikash.mp3player.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongRecognizerTest {
    @Test
    fun matchIsFound() {
        val r = SongRecognizer.parse("""{"status":"success","result":{"title":"Kesariya","artist":"Arijit Singh","song_link":"https://lis.tn/x"}}""")
        assertTrue(r is SongRecognizer.Result.Found)
        assertEquals("Kesariya", (r as SongRecognizer.Result.Found).match.title)
    }

    @Test
    fun emptyResultIsNotFound() {
        assertEquals(SongRecognizer.Result.NotFound, SongRecognizer.parse("""{"status":"success","result":null}"""))
    }

    @Test
    fun tokenErrorShowsAuddCode() {
        val r = SongRecognizer.parse("""{"status":"error","error":{"error_code":900,"error_message":"Wrong API token"}}""")
        assertEquals(SongRecognizer.Result.Failed(R.string.recognize_not_working, "AudD 900"), r)
    }
}
