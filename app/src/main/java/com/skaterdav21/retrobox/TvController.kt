package com.skaterdav21.retrobox

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max

enum class Screen { Setup, Watch }
enum class Overlay { None, Guide, Settings }

class TvController(private val ctx: Context, private val scope: CoroutineScope) {
    val prefs = Prefs(ctx)
    val player: ExoPlayer = ExoPlayer.Builder(ctx)
        .setRenderersFactory(DefaultRenderersFactory(ctx).setEnableDecoderFallback(true))
        // start after 1.5 s of buffer: channel surfing should feel like TV, not a download
        .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 40_000, 1_500, 3_000).build())
        .build().apply {
            setAudioAttributes(androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            setHandleAudioBecomingNoisy(true)
        }

    var api: Api? = prefs.base?.let { Api(it) }
        private set

    // ---- observable state
    var screen by mutableStateOf(if (prefs.base == null) Screen.Setup else Screen.Watch)
    var overlay by mutableStateOf(Overlay.None)
    var channels by mutableStateOf<List<Channel>>(emptyList())
    var index by mutableStateOf(0)
    var tune by mutableStateOf<Tune?>(null)
    var status by mutableStateOf("Warming up the tubes...")   // what the screen says while nothing plays
    var buffering by mutableStateOf(true)
    var bannerUntil by mutableStateOf(0L)
    var numberEntry by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var update by mutableStateOf<UpdateInfo?>(null)
    var updateProgress by mutableStateOf<Float?>(null)
    var toast by mutableStateOf<String?>(null)

    // guide
    var guide by mutableStateOf<List<Channel>>(emptyList())
    var guideStart by mutableStateOf(0.0)
    var guideRow by mutableStateOf(0)
    var guideCursor by mutableStateOf(0.0)          // a time; the selected cell is the one covering it
    var settingsRow by mutableStateOf(0)
    var kidsOnly by mutableStateOf(prefs.kidsOnly)
    var channelBug by mutableStateOf(prefs.channelBug)

    private var tuneJob: Job? = null
    private var numberJob: Job? = null
    private var toastJob: Job? = null
    private var watchJob: Job? = null
    private var retried = false

    val current: Channel? get() = channels.getOrNull(index)

    init {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING || state == Player.STATE_IDLE
                if (state == Player.STATE_ENDED) onProgramEnded()
            }

            override fun onPlayerError(e: PlaybackException) {
                if (!retried) {
                    retried = true
                    retune(0)
                } else {
                    standBy("Technical difficulties", 30)
                }
            }
        })
        scope.launch {
            while (isActive) {       // heartbeat keeps the next program pre-warmed on the server
                delay(4 * 60_000)
                current?.let { c -> if (screen == Screen.Watch) api?.heartbeat(c.slug) }
            }
        }
        scope.launch {
            while (isActive) {
                if (System.currentTimeMillis() - prefs.lastUpdateCheck > 6 * 3600_000L) {
                    prefs.lastUpdateCheck = System.currentTimeMillis()
                    update = Updater.check()
                }
                delay(3600_000)
            }
        }
        if (screen == Screen.Watch) start()
    }

    // ------------------------------------------------------------ setup
    fun setLink(link: String) {
        scope.launch {
            val a = Api(link)
            error = null
            try {
                a.info()
                prefs.base = link
                api = a
                screen = Screen.Watch
                start()
            } catch (e: Exception) {
                error = "Couldn't reach that link: ${e.message}"
            }
        }
    }

    fun forgetLink() {
        player.stop()
        prefs.base = null
        api = null
        channels = emptyList()
        overlay = Overlay.None
        screen = Screen.Setup
    }

    // ------------------------------------------------------------ channels
    private fun visible(all: List<Channel>) = if (kidsOnly) all.filter { it.kids }.ifEmpty { all } else all

    fun start() {
        scope.launch {
            status = "Finding channels..."
            try {
                val all = visible(api!!.lineup())
                channels = all
                if (all.isEmpty()) {
                    status = "No channels yet. Open PlayBox > Channels and press Build guide now."
                    return@launch
                }
                index = all.indexOfFirst { it.slug == prefs.lastChannel }.takeIf { it >= 0 } ?: 0
                retune(0)
            } catch (e: Exception) {
                status = "Can't reach PlayBox: ${e.message}. Retrying..."
                delay(10_000)
                start()
            }
        }
    }

    fun reloadLineup() {
        scope.launch {
            runCatching { api!!.lineup() }.onSuccess { all ->
                val slug = current?.slug
                channels = visible(all)
                index = channels.indexOfFirst { it.slug == slug }.takeIf { it >= 0 } ?: 0
                retune(0)
            }
        }
    }

    fun flip(delta: Int) {
        if (channels.isEmpty()) return
        index = (index + delta).mod(channels.size)
        retune(550)      // short wait so you can flip through several channels quickly
    }

    fun goTo(slug: String) {
        val i = channels.indexOfFirst { it.slug == slug }
        if (i >= 0) {
            index = i
            retune(0)
        }
    }

    fun digit(d: Int) {
        numberEntry = (numberEntry + d).takeLast(3)
        showBanner()
        numberJob?.cancel()
        numberJob = scope.launch {
            delay(1400)
            val n = numberEntry.toIntOrNull()
            numberEntry = ""
            val i = channels.indexOfFirst { it.num == n }
            if (i >= 0) {
                index = i
                retune(0)
            } else showToast("No channel $n")
        }
    }

    fun showBanner(ms: Long = 5000) {
        bannerUntil = System.currentTimeMillis() + ms
    }

    fun showToast(msg: String) {
        toast = msg
        toastJob?.cancel()
        toastJob = scope.launch { delay(3000); toast = null }
    }

    /** Ask the server what's on, then play it from where it "is" right now. */
    fun retune(waitMs: Long) {
        val ch = current ?: return
        prefs.lastChannel = ch.slug
        showBanner()
        tuneJob?.cancel()
        watchJob?.cancel()
        tuneJob = scope.launch {
            if (waitMs > 0) delay(waitMs)
            player.stop()
            buffering = true
            status = "Tuning ${ch.num}..."
            val t = try {
                api!!.tune(ch.slug)
            } catch (e: Exception) {
                standBy("Signal lost: ${e.message}", 15)
                return@launch
            }
            tune = t
            when (t.mode) {
                "program" -> play(t)
                "intermission" -> intermission(t)
                else -> standBy("Technical difficulties. Please stand by.", secondsUntil(t.resumeAt))
            }
        }
    }

    private fun play(t: Tune) {
        val url = t.url ?: return standBy("Technical difficulties", 20)
        retried = false
        // skew-free offset: the program started (receive time - server offset) ago in client time
        val startMs = t.receivedAtMs - (t.offsetSec * 1000).toLong()
        val pos = max(0L, System.currentTimeMillis() - startMs)
        player.setMediaItem(MediaItem.fromUri(url), pos)
        player.prepare()
        player.playWhenReady = true
        status = ""
        val p = t.program ?: return
        // hard stop at the end of the slot in case the file runs long
        watchJob = scope.launch {
            delay(max(5_000L, ((p.stop - t.serverNow) * 1000).toLong() - (System.currentTimeMillis() - t.receivedAtMs)))
            retune(0)
        }
    }

    private fun intermission(t: Tune) {
        player.stop()
        status = ""
        watchJob = scope.launch {
            delay(max(2_000L, secondsUntil(t.resumeAt) * 1000L))
            retune(0)
        }
    }

    private fun standBy(msg: String, seconds: Int) {
        player.stop()
        tune = tune?.copy(mode = "offair")
        status = msg
        watchJob?.cancel()
        watchJob = scope.launch {
            delay(max(5, seconds) * 1000L)
            retune(0)
        }
    }

    private fun onProgramEnded() {
        val t = tune ?: return retune(0)
        val p = t.program ?: return retune(0)
        // the file ended before the slot did: show "up next" until the top of the next slot
        tune = t.copy(mode = "intermission", resumeAt = p.stop)
        intermission(tune!!)
    }

    fun recover(msg: String) = standBy("Technical difficulties ($msg)", 10)

    fun secondsUntil(epoch: Double): Int = ((epoch * 1000 - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0)

    // ------------------------------------------------------------ guide
    fun openGuide() {
        overlay = Overlay.Guide
        val now = System.currentTimeMillis() / 1000.0
        guideStart = now - now % 1800
        guideCursor = now
        guideRow = index
        loadGuide()
    }

    fun loadGuide() {
        scope.launch {
            runCatching { api!!.guide(4, guideStart) }.onSuccess { (_, list) ->
                val keep = channels.map { it.slug }.toSet()
                guide = list.filter { it.slug in keep }.sortedBy { ch -> channels.indexOfFirst { it.slug == ch.slug } }
            }.onFailure {
                showToast("Couldn't load the guide. Trying again...")
                delay(8_000)
                if (overlay == Overlay.Guide && guide.isEmpty()) loadGuide()
            }
        }
    }

    fun guideSelected(): Pair<Channel, Program?>? {
        val ch = guide.getOrNull(guideRow) ?: return null
        val p = ch.programs.firstOrNull { it.start <= guideCursor && guideCursor < it.stop }
        return ch to p
    }

    fun guideMove(dRow: Int, dCol: Int) {
        if (guide.isEmpty()) return
        if (dRow != 0) guideRow = (guideRow + dRow).coerceIn(0, guide.size - 1)
        if (dCol != 0) {
            val ch = guide[guideRow]
            val cur = ch.programs.indexOfFirst { it.start <= guideCursor && guideCursor < it.stop }
            val now = System.currentTimeMillis() / 1000.0
            val target = ch.programs.getOrNull(cur + dCol)
            if (target != null) {
                guideCursor = max(target.start, now)
                // slide the window so the selection stays on screen
                val windowEnd = guideStart + 2 * 3600
                if (target.start >= windowEnd - 900) guideStart += 1800
                if (target.start < guideStart && guideStart - 1800 >= now - now % 1800) guideStart -= 1800
            }
        }
    }

    fun guideOk() {
        val (ch, p) = guideSelected() ?: return
        val now = System.currentTimeMillis() / 1000.0
        if (p == null || p.start <= now) {
            overlay = Overlay.None
            goTo(ch.slug)
        } else {
            showToast("${p.title} starts at ${Fmt.time(p.start)} on ${ch.num} ${ch.name}")
        }
    }

    // ------------------------------------------------------------ settings
    val settingsItems: List<String>
        get() = listOf(
            if (update != null) "Install update (build ${update!!.build})" else "Check for updates",
            "Kids channels only: " + if (kidsOnly) "On" else "Off",
            "Channel logo in corner: " + if (channelBug) "On" else "Off",
            "Re-pair with a different PlayBox",
            "Close",
        )

    fun settingsOk() {
        when (settingsRow) {
            0 -> scope.launch {
                val u = update ?: Updater.check().also { update = it }
                if (u == null) {
                    showToast("You're on the latest build (${BuildConfig.VERSION_CODE})")
                } else {
                    updateProgress = 0f
                    runCatching { Updater.install(ctx, u) { updateProgress = it } }
                        .onFailure { showToast("Update failed: ${it.message}") }
                    updateProgress = null
                }
            }
            1 -> { kidsOnly = !kidsOnly; prefs.kidsOnly = kidsOnly; reloadLineup() }
            2 -> { channelBug = !channelBug; prefs.channelBug = channelBug }
            3 -> forgetLink()
            else -> overlay = Overlay.None
        }
    }

    fun release() {
        player.release()
    }
}
