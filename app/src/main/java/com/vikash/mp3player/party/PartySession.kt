package com.vikash.mp3player.party

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.vikash.mp3player.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt

enum class PartyRole { None, Host, Guest }

enum class PartyError { NotFound, WrongCode, FullFree, Full, Lost, Ended, Network, OldVersion }

data class PartyUi(
    val role: PartyRole = PartyRole.None,
    /** Host: opening the party. Guest: looking for the party and connecting. */
    val connecting: Boolean = false,
    /** Guest: the song is being copied from the host. */
    val loadingSong: Boolean = false,
    val error: PartyError? = null,
    val code: String = "",
    val address: String? = null,
    val title: String = "",
    val artist: String = "",
    val durationMs: Long = 0,
    val playing: Boolean = false,
    val phones: Int = 1,
    val limit: Int = PartyWire.FREE_LIMIT,
    val memberNames: List<String> = emptyList(),
    val hostOnly: Boolean = false,
    val volume: Int = 50,
    val nudgeMs: Int = 0,
    val hasNext: Boolean = false,
)

/**
 * Party mode: several phones play the same song at the same moment, like one big speaker.
 *
 * One phone is the host. It opens a small server on the local Wi-Fi or its own hotspot, and
 * guests find it by its 4-digit code (Android's network service discovery) or by typing its
 * address. The host copies each song to the guests, so only the host needs the music.
 *
 * The host's clock is the party clock. Each guest measures how far its own clock is from the
 * host's (ping/pong, keeping the quickest round trip), and every phone plays "position P at
 * host time T". A loop on every phone compares where its player is with where it should be,
 * and fixes small gaps by playing 4% faster or slower and large gaps with a seek.
 *
 * Everything that changes the party runs on the main thread; sockets have their own threads.
 */
@SuppressLint("StaticFieldLeak") // holds only the application context
object PartySession {

    private const val TICK_MS = 200L
    private const val START_LEAD_MS = 70L
    private const val SEEK_LEAD_MS = 50L
    private const val PREFS = "party"

    private val main = Handler(Looper.getMainLooper())
    private val TICK_TOKEN = Any()
    private val io = Executors.newSingleThreadExecutor()

    private val _ui = MutableStateFlow(PartyUi())
    val ui: StateFlow<PartyUi> = _ui.asStateFlow()

    private var app: Context? = null
    private var player: ExoPlayer? = null
    private var generation = 0

    // Shared party state, as the host last announced it.
    private var st = PartyMsg(t = "state")
    private var offset = 0L // host clock = elapsedRealtime() + offset
    private var loadedTrack = -1
    private var lastSeekAt = 0L
    private var lastVolApplied = -1
    private var lastSysIndex = -1
    private var speedNow = 1f

    // Host
    private class Member(val socket: Socket, val out: OutputStream, val name: String) {
        @Volatile var readyTrack = -1
    }
    private var server: ServerSocket? = null
    private val members = CopyOnWriteArrayList<Member>()
    @Volatile private var code = ""
    @Volatile private var token = ""
    @Volatile private var limit = PartyWire.FREE_LIMIT
    @Volatile private var tracks: List<Song> = emptyList()
    private var pendingStart = -1
    private var pendingSince = 0L
    private var nsd: NsdManager? = null
    private var registration: NsdManager.RegistrationListener? = null

    // Guest
    private var hostSocket: Socket? = null
    private var hostOut: OutputStream? = null
    private var hostAddr: InetSocketAddress? = null
    private var discovery: NsdManager.DiscoveryListener? = null
    private var multicast: WifiManager.MulticastLock? = null
    private var downloading = -1
    @Volatile private var leaving = false
    private val clockSamples = ArrayList<Pair<Long, Long>>() // rtt to offset

    val active: Boolean get() = _ui.value.role != PartyRole.None

    // ------------------------------------------------------------------ Start / join / leave

    /** Starts a party with [songs] (the host's queue), beginning at [startIndex] / [startPosMs]. */
    fun host(context: Context, songs: List<Song>, startIndex: Int, startPosMs: Long, isPro: Boolean) {
        leave()
        val ctx = context.applicationContext
        app = ctx
        val gen = ++generation
        leaving = false
        tracks = songs
        limit = if (isPro) PartyWire.PRO_LIMIT else PartyWire.FREE_LIMIT
        code = (1000..9999).random().toString()
        token = UUID.randomUUID().toString().replace("-", "")
        offset = 0L
        _ui.value = PartyUi(role = PartyRole.Host, connecting = true, code = code, limit = limit, nudgeMs = savedNudge(ctx))
        thread(name = "ampli-party-host", isDaemon = true) {
            val socket = runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    runCatching { bind(InetSocketAddress(PartyWire.PORT)) }.onFailure { bind(InetSocketAddress(0)) }
                }
            }.getOrNull()
            val address = PartyWire.localAddress()
            main.post {
                if (gen != generation) { runCatching { socket?.close() }; return@post }
                if (socket == null || address == null) {
                    runCatching { socket?.close() }
                    fail(PartyError.Network)
                    return@post
                }
                server = socket
                register(ctx, socket.localPort)
                ensurePlayer(ctx)
                val index = startIndex.coerceIn(0, songs.lastIndex)
                val song = songs[index]
                st = PartyMsg(
                    t = "state", track = index, title = song.title, artist = song.artist, dur = song.durationMs,
                    playing = true, pos = startPosMs.coerceAtLeast(0), at = hostNow() + 400, vol = systemVolume(ctx),
                    limit = limit, members = 1,
                )
                loadLocal(index)
                _ui.value = _ui.value.copy(
                    connecting = false,
                    address = if (socket.localPort == PartyWire.PORT) address else "$address:${socket.localPort}",
                )
                publish()
                startTicking(gen)
                acceptLoop(socket, gen)
            }
        }
    }

    /**
     * Joins the party with this 4-digit [partyCode]. The phone finds the host by itself; if the
     * network blocks that, the guest can type the [address] the host's screen shows.
     */
    fun join(context: Context, partyCode: String, address: String? = null) {
        leave()
        val ctx = context.applicationContext
        app = ctx
        val gen = ++generation
        leaving = false
        val c = partyCode.trim()
        _ui.value = PartyUi(role = PartyRole.Guest, connecting = true, code = c, nudgeMs = savedNudge(ctx))
        ensurePlayer(ctx)
        val typed = address?.trim().orEmpty()
        if (typed.isNotEmpty()) {
            val host = typed.substringBefore(':')
            val port = typed.substringAfter(':', "").toIntOrNull() ?: PartyWire.PORT
            connect(InetSocketAddress(host, port), c, gen)
        } else {
            discover(ctx, c, gen)
        }
    }

    /** Leaves the party (a guest) or ends it for everyone (the host). */
    fun leave() {
        leaving = true
        generation++
        main.removeCallbacksAndMessages(null)
        val wasHost = _ui.value.role == PartyRole.Host
        if (wasHost) {
            val end = PartyMsg(t = "end")
            val list = members.toList()
            io.execute {
                list.forEach { m -> runCatching { PartyWire.write(m.out, end) }; runCatching { m.socket.close() } }
            }
        }
        members.clear()
        runCatching { server?.close() }
        server = null
        runCatching { hostSocket?.close() }
        hostSocket = null
        hostOut = null
        hostAddr = null
        unregister()
        stopDiscovery()
        player?.release()
        player = null
        loadedTrack = -1
        downloading = -1
        pendingStart = -1
        lastVolApplied = -1
        lastSysIndex = -1
        speedNow = 1f
        synchronized(clockSamples) { clockSamples.clear() }
        st = PartyMsg(t = "state")
        app?.let { ctx -> io.execute { File(ctx.cacheDir, "party").deleteRecursively() } }
        val keepError = _ui.value.error
        _ui.value = PartyUi(error = keepError)
    }

    fun clearError() { _ui.value = _ui.value.copy(error = null) }

    // ------------------------------------------------------------------ Controls (any phone)

    fun togglePlay() = request(if (st.playing) "pause" else "play")
    fun seekTo(ms: Long) = request("seek", pos = ms)
    fun setVolume(percent: Int) = request("vol", vol = percent.coerceIn(0, 100))
    fun next() = request("next")
    fun previous() = request("prev")

    fun setHostOnly(on: Boolean) {
        if (_ui.value.role != PartyRole.Host) return
        st = st.copy(hostOnly = on)
        publish()
    }

    /** Moves this phone's sound earlier (+) or later (-), for Bluetooth delay or a slow speaker. */
    fun setNudge(ms: Int) {
        val v = ms.coerceIn(-300, 300)
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putInt("nudge", v)?.apply()
        _ui.value = _ui.value.copy(nudgeMs = v)
        lastSeekAt = 0L
    }

    /** Where the song is right now on the party clock, for the seek bar. */
    fun positionMs(): Long {
        val p = expectedPosition(hostNow())
        return if (st.dur > 0) p.coerceIn(0, st.dur) else p.coerceAtLeast(0)
    }

    val canControl: Boolean get() = _ui.value.role == PartyRole.Host || !st.hostOnly

    private fun request(action: String, pos: Long = 0, vol: Int = -1) {
        when (_ui.value.role) {
            PartyRole.Host -> hostApply(action, pos, vol)
            PartyRole.Guest -> {
                if (st.hostOnly) return
                // Show the change at once on this phone; the host's answer follows a moment later.
                if (action == "vol" && vol >= 0) { _ui.value = _ui.value.copy(volume = vol); applyVolume(vol) }
                val out = hostOut ?: return
                val msg = PartyMsg(t = "req", action = action, pos = pos, vol = vol)
                io.execute { runCatching { PartyWire.write(out, msg) } }
            }
            PartyRole.None -> Unit
        }
    }

    // ------------------------------------------------------------------ Host

    private fun hostApply(action: String, pos: Long, vol: Int) {
        val now = hostNow()
        when (action) {
            "play" -> if (!st.playing) {
                val from = if (st.dur > 0 && st.pos >= st.dur - 500) 0L else st.pos
                st = st.copy(playing = true, pos = from, at = now + 400)
            }
            "pause" -> if (st.playing) st = st.copy(playing = false, pos = expectedPosition(now).coerceAtLeast(0), at = now)
            "seek" -> {
                val p = if (st.dur > 0) pos.coerceIn(0, st.dur) else pos.coerceAtLeast(0)
                st = st.copy(pos = p, at = if (st.playing) now + 300 else now)
            }
            "vol" -> if (vol in 0..100) st = st.copy(vol = vol)
            "next" -> if (st.track < tracks.lastIndex) { changeTrack(st.track + 1); return }
            "prev" -> {
                if (expectedPosition(now) > 3_000 || st.track == 0) st = st.copy(pos = 0, at = if (st.playing) now + 300 else now)
                else { changeTrack(st.track - 1); return }
            }
            else -> return
        }
        publish()
    }

    /** New song: everyone stops, guests copy it, then all start together (or after 15 s). */
    private fun changeTrack(index: Int) {
        val song = tracks.getOrNull(index) ?: return
        st = st.copy(track = index, title = song.title, artist = song.artist, dur = song.durationMs, playing = false, pos = 0, at = hostNow())
        pendingStart = index
        pendingSince = SystemClock.elapsedRealtime()
        loadLocal(index)
        publish()
    }

    private fun checkPendingStart() {
        if (pendingStart < 0 || pendingStart != st.track) return
        val allReady = members.all { it.readyTrack == pendingStart }
        val localReady = player?.playbackState == Player.STATE_READY
        val waited = SystemClock.elapsedRealtime() - pendingSince
        if ((allReady && localReady) || waited > 15_000) {
            pendingStart = -1
            st = st.copy(playing = true, pos = 0, at = hostNow() + 500)
            publish()
        }
    }

    private fun acceptLoop(socket: ServerSocket, gen: Int) {
        thread(name = "ampli-party-accept", isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(name = "ampli-party-client", isDaemon = true) { runCatching { serveClient(client, gen) }; runCatching { client.close() } }
            }
        }
    }

    private fun serveClient(client: Socket, gen: Int) {
        client.tcpNoDelay = true
        client.soTimeout = 0
        val input = BufferedInputStream(client.getInputStream())
        val out = client.getOutputStream()
        val first = PartyWire.readLine(input)?.let(PartyWire::decode) ?: return
        when (first.t) {
            "file" -> if (first.token == token) serveFile(out, first.track)
            "hello" -> {
                if (first.ver != PartyMsg.PROTOCOL) { PartyWire.write(out, PartyMsg(t = "deny", reason = "version")); return }
                if (first.code != code) { PartyWire.write(out, PartyMsg(t = "deny", reason = "code")); return }
                val member: Member
                synchronized(members) {
                    if (members.size + 1 >= limit) {
                        PartyWire.write(out, PartyMsg(t = "deny", reason = if (limit < PartyWire.PRO_LIMIT) "full_free" else "full"))
                        return
                    }
                    member = Member(client, out, first.name.orEmpty().take(40))
                    members.add(member)
                }
                PartyWire.write(out, PartyMsg(t = "welcome", token = token, limit = limit))
                main.post { if (gen == generation) publish() }
                try {
                    while (true) {
                        val msg = PartyWire.readLine(input)?.let(PartyWire::decode) ?: break
                        when (msg.t) {
                            // Answer at once, on this thread: a slow answer makes the clock guess worse.
                            "ping" -> PartyWire.write(out, PartyMsg(t = "pong", t0 = msg.t0, th = SystemClock.elapsedRealtime()))
                            "ready" -> { member.readyTrack = msg.track; main.post { if (gen == generation) checkPendingStart() } }
                            "req" -> main.post {
                                if (gen == generation && _ui.value.role == PartyRole.Host && !st.hostOnly) {
                                    hostApply(msg.action.orEmpty(), msg.pos, msg.vol)
                                }
                            }
                        }
                    }
                } finally {
                    members.remove(member)
                    main.post { if (gen == generation) { publish(); checkPendingStart() } }
                }
            }
        }
    }

    private fun serveFile(out: OutputStream, track: Int) {
        val ctx = app ?: return
        val song = tracks.getOrNull(track) ?: return
        val uri: Uri = song.uri
        val size = runCatching { ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull()
            ?.takeIf { it > 0 } ?: song.sizeBytes.takeIf { it > 0 } ?: return
        val stream = runCatching { ctx.contentResolver.openInputStream(uri) }.getOrNull() ?: return
        stream.use { s ->
            PartyWire.write(out, PartyMsg(t = "file", track = track, size = size))
            val buf = ByteArray(64 * 1024)
            var left = size
            while (left > 0) {
                val n = s.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n < 0) break
                out.write(buf, 0, n)
                left -= n
            }
            out.flush()
        }
    }

    private fun register(ctx: Context, port: Int) {
        val manager = ctx.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsd = manager
        val info = NsdServiceInfo().apply {
            serviceName = PartyWire.SERVICE_PREFIX + code
            serviceType = PartyWire.SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) = Unit // the typed address still works
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
        }
        registration = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun unregister() {
        val l = registration ?: return
        registration = null
        runCatching { nsd?.unregisterService(l) }
    }

    /** Sends the current state to every guest and shows it on this phone. */
    private fun publish() {
        if (_ui.value.role == PartyRole.Host) {
            st = st.copy(members = members.size + 1, limit = limit)
            val msg = st
            val list = members.toList()
            io.execute { list.forEach { m -> runCatching { PartyWire.write(m.out, msg) }.onFailure { runCatching { m.socket.close() } } } }
            _ui.value = _ui.value.copy(
                memberNames = list.map { it.name },
                hasNext = st.track < tracks.lastIndex,
            )
        }
        val u = _ui.value
        _ui.value = u.copy(
            title = st.title.orEmpty(), artist = st.artist.orEmpty(), durationMs = st.dur, playing = st.playing,
            phones = st.members.coerceAtLeast(1), limit = if (st.limit > 0) st.limit else u.limit,
            hostOnly = st.hostOnly, volume = if (st.vol >= 0) st.vol else u.volume,
        )
        if (st.vol >= 0) applyVolume(st.vol)
        tick()
    }

    // ------------------------------------------------------------------ Guest

    private fun discover(ctx: Context, wanted: String, gen: Int) {
        val manager = ctx.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (manager == null) { fail(PartyError.NotFound); return }
        nsd = manager
        multicast = runCatching {
            (ctx.getSystemService(Context.WIFI_SERVICE) as WifiManager).createMulticastLock("ampli-party").apply {
                setReferenceCounted(false); acquire()
            }
        }.getOrNull()
        var resolving = false
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { main.post { if (gen == generation) fail(PartyError.NotFound) } }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onServiceLost(info: NsdServiceInfo) = Unit
            override fun onServiceFound(info: NsdServiceInfo) {
                if (info.serviceName != PartyWire.SERVICE_PREFIX + wanted) return
                main.post {
                    if (gen != generation || resolving) return@post
                    resolving = true
                    @Suppress("DEPRECATION")
                    runCatching {
                        manager.resolveService(info, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) { main.post { resolving = false } }
                            override fun onServiceResolved(info: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = info.host ?: return
                                main.post {
                                    if (gen != generation) return@post
                                    stopDiscovery()
                                    connect(InetSocketAddress(host, info.port), wanted, gen)
                                }
                            }
                        })
                    }.onFailure { resolving = false }
                }
            }
        }
        discovery = listener
        runCatching { manager.discoverServices(PartyWire.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { fail(PartyError.NotFound); return }
        main.postDelayed({ if (gen == generation && hostSocket == null && _ui.value.connecting) fail(PartyError.NotFound) }, 15_000)
    }

    private fun stopDiscovery() {
        discovery?.let { l -> runCatching { nsd?.stopServiceDiscovery(l) } }
        discovery = null
        runCatching { multicast?.release() }
        multicast = null
    }

    private fun connect(addr: InetSocketAddress, partyCode: String, gen: Int) {
        val name = Build.MODEL.orEmpty()
        thread(name = "ampli-party-guest", isDaemon = true) {
            val socket = Socket()
            val ok = runCatching { socket.tcpNoDelay = true; socket.connect(addr, 6_000) }.isSuccess
            if (!ok) { runCatching { socket.close() }; main.post { if (gen == generation) fail(PartyError.NotFound) }; return@thread }
            val out = socket.getOutputStream()
            val input = BufferedInputStream(socket.getInputStream())
            runCatching { PartyWire.write(out, PartyMsg(t = "hello", code = partyCode, name = name)) }
            main.post {
                if (gen != generation) { runCatching { socket.close() }; return@post }
                hostSocket = socket; hostOut = out; hostAddr = addr
            }
            var endedByHost = false
            try {
                while (true) {
                    val msg = PartyWire.readLine(input)?.let(PartyWire::decode) ?: break
                    if (msg.t == "pong") { clockSample(msg); continue }
                    if (msg.t == "end") { endedByHost = true; break }
                    main.post { if (gen == generation) onHostMessage(msg, gen) }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { socket.close() }
                val ended = endedByHost
                main.post { if (gen == generation && !leaving) fail(if (ended) PartyError.Ended else PartyError.Lost) }
            }
        }
    }

    private fun onHostMessage(msg: PartyMsg, gen: Int) {
        when (msg.t) {
            "deny" -> fail(
                when (msg.reason) {
                    "code" -> PartyError.WrongCode
                    "full_free" -> PartyError.FullFree
                    "full" -> PartyError.Full
                    "version" -> PartyError.OldVersion
                    else -> PartyError.Lost
                },
            )
            "welcome" -> {
                token = msg.token.orEmpty()
                _ui.value = _ui.value.copy(connecting = false, limit = msg.limit)
                startPinging(gen)
                startTicking(gen)
            }
            "state" -> {
                st = msg
                if (msg.track >= 0 && msg.track != loadedTrack && msg.track != downloading) download(msg.track, gen)
                publish()
            }
        }
    }

    private fun startPinging(gen: Int) {
        thread(name = "ampli-party-clock", isDaemon = true) {
            var n = 0
            while (gen == generation) {
                val out = hostOut ?: break
                if (runCatching { PartyWire.write(out, PartyMsg(t = "ping", t0 = SystemClock.elapsedRealtime())) }.isFailure) break
                n++
                // Quick burst first, so the clock is right before the music starts; then a gentle check.
                Thread.sleep(if (n < 10) 120 else 2_000)
            }
        }
    }

    private fun clockSample(pong: PartyMsg) {
        val now = SystemClock.elapsedRealtime()
        val rtt = now - pong.t0
        if (rtt < 0 || rtt > 2_000) return
        val sampleOffset = pong.th - (pong.t0 + rtt / 2)
        val best = synchronized(clockSamples) {
            clockSamples.add(rtt to sampleOffset)
            if (clockSamples.size > 16) clockSamples.removeAt(0)
            clockSamples.minByOrNull { it.first }!!.second
        }
        main.post { offset = best }
    }

    private fun download(track: Int, gen: Int) {
        val ctx = app ?: return
        val addr = hostAddr ?: return
        val tok = token
        downloading = track
        _ui.value = _ui.value.copy(loadingSong = true)
        thread(name = "ampli-party-file", isDaemon = true) {
            val dir = File(ctx.cacheDir, "party").apply { mkdirs() }
            val file = File(dir, "t$track")
            val ok = runCatching {
                Socket().use { s ->
                    s.connect(addr, 6_000)
                    s.soTimeout = 30_000
                    val out = s.getOutputStream()
                    PartyWire.write(out, PartyMsg(t = "file", token = tok, track = track))
                    val input = BufferedInputStream(s.getInputStream())
                    val head = PartyWire.readLine(input)?.let(PartyWire::decode) ?: error("no header")
                    var left = head.size
                    require(left > 0)
                    FileOutputStream(file).use { f ->
                        val buf = ByteArray(64 * 1024)
                        while (left > 0) {
                            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                            if (n < 0) error("cut short")
                            f.write(buf, 0, n)
                            left -= n
                        }
                    }
                }
            }.isSuccess
            main.post {
                if (gen != generation) return@post
                if (downloading == track) downloading = -1
                if (!ok) {
                    // Try again on the next state message.
                    _ui.value = _ui.value.copy(loadingSong = false)
                    return@post
                }
                if (st.track != track) return@post // the host moved on while we were copying
                val p = player ?: return@post
                p.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                p.playWhenReady = false
                p.prepare()
                loadedTrack = track
                lastSeekAt = 0L
                // Old songs are not needed any more.
                dir.listFiles()?.filter { it.name != file.name }?.forEach { it.delete() }
                _ui.value = _ui.value.copy(loadingSong = false)
                val out = hostOut ?: return@post
                io.execute { runCatching { PartyWire.write(out, PartyMsg(t = "ready", track = track)) } }
            }
        }
    }

    // ------------------------------------------------------------------ Playback on every phone

    private fun ensurePlayer(ctx: Context) {
        if (player != null) return
        // Our own player, so the main queue is left alone; taking audio focus pauses it.
        player = ExoPlayer.Builder(ctx).setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ true,
        ).build()
    }

    private fun loadLocal(index: Int) {
        val p = player ?: return
        val song = tracks.getOrNull(index) ?: return
        p.setMediaItem(MediaItem.fromUri(song.uri))
        p.playWhenReady = false
        p.prepare()
        loadedTrack = index
        lastSeekAt = 0L
    }

    private fun startTicking(gen: Int) {
        main.removeCallbacksAndMessages(TICK_TOKEN)
        val loop = object : Runnable {
            override fun run() {
                if (gen != generation) return
                tick()
                main.postAtTime(this, TICK_TOKEN, SystemClock.uptimeMillis() + TICK_MS)
            }
        }
        main.postAtTime(loop, TICK_TOKEN, SystemClock.uptimeMillis() + TICK_MS)
    }

    private fun hostNow(): Long = SystemClock.elapsedRealtime() + offset

    private fun expectedPosition(hostNow: Long): Long = if (st.playing) st.pos + (hostNow - st.at) else st.pos

    /** Keeps this phone's player where the party clock says it should be. */
    private fun tick() {
        val p = player ?: return
        val role = _ui.value.role
        if (role == PartyRole.Host) {
            checkPendingStart()
            // Song over: move on to the next one in the queue, or stop at the end.
            if (st.playing && st.dur > 0 && expectedPosition(hostNow()) >= st.dur) {
                if (st.track < tracks.lastIndex) { changeTrack(st.track + 1); return }
                st = st.copy(playing = false, pos = st.dur, at = hostNow())
                publish()
                return
            }
        }
        watchVolumeKeys()
        if (loadedTrack != st.track || st.track < 0) { if (p.playWhenReady) p.playWhenReady = false; return }
        val now = hostNow()
        val expected = expectedPosition(now)
        val target = expected + _ui.value.nudgeMs
        if (!st.playing || expected < 0) {
            if (p.playWhenReady) p.playWhenReady = false
            if (p.playbackState == Player.STATE_READY && abs(p.currentPosition - st.pos) > 150) p.seekTo(st.pos)
            setSpeed(p, 1f)
            return
        }
        if (st.dur > 0 && target >= st.dur) { if (p.playWhenReady) p.playWhenReady = false; return }
        val clock = SystemClock.elapsedRealtime()
        if (!p.playWhenReady) {
            p.seekTo(target.coerceAtLeast(0) + START_LEAD_MS)
            p.playWhenReady = true
            lastSeekAt = clock
            return
        }
        if (p.playbackState != Player.STATE_READY || clock - lastSeekAt < 800) return
        val diff = p.currentPosition - target
        when {
            abs(diff) > 90 -> { setSpeed(p, 1f); p.seekTo(target.coerceAtLeast(0) + SEEK_LEAD_MS); lastSeekAt = clock }
            abs(diff) > 12 -> setSpeed(p, if (diff > 0) 0.96f else 1.04f)
            else -> setSpeed(p, 1f)
        }
    }

    private fun setSpeed(p: ExoPlayer, speed: Float) {
        if (speed == speedNow) return
        speedNow = speed
        p.playbackParameters = PlaybackParameters(speed)
    }

    // ------------------------------------------------------------------ Volume

    private fun audio(): AudioManager? = app?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private fun systemVolume(ctx: Context): Int {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 50
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max).roundToInt()
    }

    private fun applyVolume(percent: Int) {
        if (percent == lastVolApplied) return
        val am = audio() ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val index = (percent * max / 100f).roundToInt().coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0) }
        lastVolApplied = percent
        lastSysIndex = am.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    /** The phone's own volume buttons change the party volume on every phone too. */
    private fun watchVolumeKeys() {
        val am = audio() ?: return
        val index = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (lastSysIndex < 0) { lastSysIndex = index; return }
        if (index == lastSysIndex) return
        lastSysIndex = index
        if (!canControl) return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val percent = (index * 100f / max).roundToInt()
        lastVolApplied = percent
        request("vol", vol = percent)
    }

    // ------------------------------------------------------------------ Helpers

    private fun fail(error: PartyError) {
        _ui.value = _ui.value.copy(error = error)
        leave()
    }

    private fun savedNudge(ctx: Context): Int = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("nudge", 0)
}
