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

    @Test
    fun acrMatch() {
        val r = SongRecognizer.parseAcr("""{"status":{"msg":"Success","code":0},"metadata":{"music":[{"title":"Chatak Matak","artists":[{"name":"Renuka Panwar"},{"name":"Sapna Choudhary"}],"album":{"name":"Chatak Matak"},"external_metadata":{"spotify":{"track":{"id":"abc123"}}}}]}}""")
        val m = (r as SongRecognizer.Result.Found).match
        assertEquals("Chatak Matak", m.title)
        assertEquals("Renuka Panwar, Sapna Choudhary", m.artist)
        assertEquals("https://open.spotify.com/track/abc123", m.spotifyUrl)
    }

    @Test
    fun acrNoResult() {
        assertEquals(SongRecognizer.Result.NotFound, SongRecognizer.parseAcr("""{"status":{"msg":"No result","code":1001}}"""))
    }

    @Test
    fun acrKeyErrorShowsCode() {
        assertEquals(
            SongRecognizer.Result.Failed(R.string.recognize_not_working, "ACR 3001"),
            SongRecognizer.parseAcr("""{"status":{"msg":"Missing/Invalid Access Key","code":3001}}"""),
        )
    }
}
