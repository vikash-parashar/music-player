package com.vikash.mp3player.party

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * What the phones in a party say to each other: one JSON object per line over a plain TCP
 * socket on the local Wi-Fi or hotspot. Nothing goes over the internet.
 *
 * Types (field [t]):
 *  - hello   guest -> host: party code and phone name
 *  - welcome host -> guest: you're in (file token, phone limit)
 *  - deny    host -> guest: wrong code or party full ([reason])
 *  - ping    guest -> host: [t0] = guest clock;  pong host -> guest: [t0] echoed, [th] = host clock
 *  - state   host -> everyone: song, play/pause, position [pos] at host time [at], volume, members
 *  - req     guest -> host: [action] play / pause / seek / vol / next / prev
 *  - ready   guest -> host: song [track] is downloaded and loaded
 *  - file    guest -> host on a second socket: send song [track]; host answers with [size] then raw bytes
 */
@Serializable
internal data class PartyMsg(
    val t: String,
    val ver: Int = PROTOCOL,
    val code: String? = null,
    val name: String? = null,
    val reason: String? = null,
    val token: String? = null,
    val t0: Long = 0,
    val th: Long = 0,
    val track: Int = -1,
    val title: String? = null,
    val artist: String? = null,
    val dur: Long = 0,
    val size: Long = 0,
    val playing: Boolean = false,
    val pos: Long = 0,
    val at: Long = 0,
    val vol: Int = -1,
    val members: Int = 0,
    val limit: Int = 0,
    val hostOnly: Boolean = false,
    val action: String? = null,
) {
    companion object {
        const val PROTOCOL = 1
    }
}

internal object PartyWire {
    const val SERVICE_TYPE = "_ampliparty._tcp."
    const val SERVICE_PREFIX = "AmpliParty-"
    const val PORT = 47821
    const val FREE_LIMIT = 3
    const val PRO_LIMIT = 10

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    fun encode(m: PartyMsg): String = json.encodeToString(PartyMsg.serializer(), m)
    fun decode(line: String): PartyMsg? = runCatching { json.decodeFromString(PartyMsg.serializer(), line) }.getOrNull()

    fun write(out: OutputStream, m: PartyMsg) {
        synchronized(out) {
            out.write((encode(m) + "\n").toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    /** Reads one line without buffering past it, so raw file bytes after a header stay in the stream. */
    fun readLine(input: BufferedInputStream, max: Int = 64 * 1024): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString("UTF-8")
            if (b == '\n'.code) return buf.toString("UTF-8")
            buf.write(b)
            if (buf.size() > max) return null
        }
    }

    /**
     * This phone's address on the local network. With the hotspot on, the hotspot interface
     * (often 192.168.43.1) is the one friends reach, so Wi-Fi and hotspot interfaces come first.
     */
    fun localAddress(): String? {
        val all = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }.getOrDefault(emptyList())
        val candidates = all.filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name to it } }
            .filter { (_, a) -> a.isSiteLocalAddress }
        val preferred = candidates.firstOrNull { (n, _) -> n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan") }
        return (preferred ?: candidates.firstOrNull())?.second?.hostAddress
    }
}
