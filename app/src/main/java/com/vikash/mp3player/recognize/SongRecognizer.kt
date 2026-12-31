package com.vikash.mp3player.recognize

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import androidx.annotation.StringRes
import com.vikash.mp3player.BuildConfig
import com.vikash.mp3player.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * "Name that song": records a few seconds through the mic and asks AudD which song it is.
 * Ampli only shows the name and links to official apps; nothing is downloaded.
 */
object SongRecognizer {

    data class Match(
        val title: String,
        val artist: String,
        val album: String?,
        val songLink: String?,
        val spotifyUrl: String?,
        val appleMusicUrl: String?,
    )

    sealed interface Result {
        data class Found(val match: Match) : Result
        data object NotFound : Result
        /** [messageRes] is a string resource, shown translated by the UI. */
        data class Failed(@StringRes val messageRes: Int, val code: String? = null) : Result
    }

    /** False in builds without the AudD key (added as a GitHub secret, never in the code). */
    val isConfigured: Boolean get() = acrConfigured || BuildConfig.AUDD_API_TOKEN.isNotBlank()

    /** ACRCloud (bigger catalogue incl. regional Indian music) is used when its 3 keys are set; else AudD. */
    private val acrConfigured: Boolean get() =
        BuildConfig.ACR_HOST.isNotBlank() && BuildConfig.ACR_ACCESS_KEY.isNotBlank() && BuildConfig.ACR_ACCESS_SECRET.isNotBlank()

    const val LISTEN_SECONDS = 10

    /** Records [LISTEN_SECONDS] seconds. Needs the RECORD_AUDIO permission. */
    suspend fun record(context: Context): File? = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "recognize.m4a").apply { delete() }
        @Suppress("DEPRECATION")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            // MIC can run noise suppression / AGC that removes music on many phones (OnePlus, Xiaomi):
            // use the raw source when the phone has one, else VOICE_RECOGNITION (no AGC/NS by spec).
            recorder.setAudioSource(rawSource(context))
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioChannels(1)
            recorder.setAudioSamplingRate(44_100)
            recorder.setAudioEncodingBitRate(128_000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            delay(LISTEN_SECONDS * 1000L)
            recorder.stop()
            file.takeIf { it.length() > 0 }
        } catch (e: Exception) {
            null
        } finally {
            recorder.release()
        }
    }

    private fun rawSource(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        val unprocessed = am?.getProperty(android.media.AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        return if (unprocessed) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION
    }

    suspend fun identify(sample: File): Result =
        if (acrConfigured) identifyAcr(sample) else identifyAudd(sample)

    /** ACRCloud identify API v1 (HMAC-SHA1 signed multipart upload). */
    private suspend fun identifyAcr(sample: File): Result = withContext(Dispatchers.IO) {
        val host = BuildConfig.ACR_HOST.removePrefix("https://").removePrefix("http://").trimEnd('/')
        val key = BuildConfig.ACR_ACCESS_KEY
        val timestamp = (System.currentTimeMillis() / 1000).toString()
        val toSign = "POST\n/v1/identify\n$key\naudio\n1\n$timestamp"
        val mac = javax.crypto.Mac.getInstance("HmacSHA1").apply {
            init(javax.crypto.spec.SecretKeySpec(BuildConfig.ACR_ACCESS_SECRET.toByteArray(), "HmacSHA1"))
        }
        val signature = android.util.Base64.encodeToString(mac.doFinal(toSign.toByteArray()), android.util.Base64.NO_WRAP)
        val boundary = "----ampli" + UUID.randomUUID().toString().replace("-", "")
        val conn = (URL("https://$host/v1/identify").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            DataOutputStream(conn.outputStream).use { out ->
                fun field(name: String, value: String) {
                    out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
                }
                field("access_key", key)
                field("sample_bytes", sample.length().toString())
                field("timestamp", timestamp)
                field("signature", signature)
                field("data_type", "audio")
                field("signature_version", "1")
                out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"sample\"; filename=\"sample.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n")
                sample.inputStream().use { it.copyTo(out) }
                out.writeBytes("\r\n--$boundary--\r\n")
            }
            if (conn.responseCode !in 200..299) return@withContext Result.Failed(R.string.recognize_service_error, "HTTP ${conn.responseCode}")
            parseAcr(conn.inputStream.bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            Result.Failed(R.string.recognize_no_internet, e.javaClass.simpleName)
        } finally {
            conn.disconnect()
            sample.delete()
        }
    }

    /** 0 = match, 1001 = no match; 3001/3003/3014 etc. = key, limit or signature problems. */
    internal fun parseAcr(body: String): Result {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return Result.Failed(R.string.recognize_bad_answer)
        val code = (root["status"] as? JsonObject)?.str("code")
        if (code == "1001") return Result.NotFound
        if (code != "0") return Result.Failed(R.string.recognize_not_working, "ACR ${code ?: "?"}")
        val music = runCatching { root["metadata"]!!.jsonObject["music"]!!.jsonArray.first().jsonObject }.getOrNull()
            ?: return Result.NotFound
        val title = music.str("title") ?: return Result.NotFound
        val artists = runCatching { music["artists"]!!.jsonArray.mapNotNull { (it as? JsonObject)?.str("name") } }.getOrDefault(emptyList())
        val ext = music["external_metadata"] as? JsonObject
        val spotifyId = runCatching { ext!!["spotify"]!!.jsonObject["track"]!!.jsonObject.str("id") }.getOrNull()
        return Result.Found(
            Match(
                title = title,
                artist = artists.joinToString(", "),
                album = (music["album"] as? JsonObject)?.str("name"),
                songLink = null,
                spotifyUrl = spotifyId?.let { "https://open.spotify.com/track/$it" },
                appleMusicUrl = null,
            )
        )
    }

    private suspend fun identifyAudd(sample: File): Result = withContext(Dispatchers.IO) {
        if (BuildConfig.AUDD_API_TOKEN.isBlank()) return@withContext Result.Failed(R.string.recognize_coming_soon_short)
        val boundary = "----ampli" + UUID.randomUUID().toString().replace("-", "")
        val conn = (URL("https://api.audd.io/").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            DataOutputStream(conn.outputStream).use { out ->
                fun field(name: String, value: String) {
                    out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
                }
                field("api_token", BuildConfig.AUDD_API_TOKEN)
                field("return", "apple_music,spotify")
                out.writeBytes("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"sample.m4a\"\r\nContent-Type: audio/mp4\r\n\r\n")
                sample.inputStream().use { it.copyTo(out) }
                out.writeBytes("\r\n--$boundary--\r\n")
            }
            if (conn.responseCode !in 200..299) return@withContext Result.Failed(R.string.recognize_service_error, "HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parse(body)
        } catch (e: Exception) {
            Result.Failed(R.string.recognize_no_internet, e.javaClass.simpleName)
        } finally {
            conn.disconnect()
            sample.delete()
        }
    }

    internal fun parse(body: String): Result {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return Result.Failed(R.string.recognize_bad_answer)
        if (root.str("status") != "success") {
            // AudD error codes: 900/901 = bad or used-up API token, 300 = audio couldn't be read, etc.
            val code = (root["error"] as? JsonObject)?.str("error_code")
            return Result.Failed(R.string.recognize_not_working, code?.let { "AudD $it" })
        }
        val result = root["result"] as? JsonObject ?: return Result.NotFound
        val title = result.str("title") ?: return Result.NotFound
        return Result.Found(
            Match(
                title = title,
                artist = result.str("artist").orEmpty(),
                album = result.str("album"),
                songLink = result.str("song_link"),
                spotifyUrl = (result["spotify"] as? JsonObject)?.let { (it["external_urls"] as? JsonObject)?.str("spotify") },
                appleMusicUrl = (result["apple_music"] as? JsonObject)?.str("url"),
            )
        )
    }

    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()?.takeIf { it.isNotBlank() }
}
