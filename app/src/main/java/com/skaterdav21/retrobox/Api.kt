package com.skaterdav21.retrobox

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Program(
    val id: Long,
    val title: String,
    val label: String,
    val kind: String,
    val season: Int?,
    val episode: Int?,
    val year: String,
    val rating: String,
    val overview: String,
    val poster: String?,
    val backdrop: String?,
    val start: Double,
    val stop: Double,
    val contentEnd: Double,
    val status: String,
) {
    val episodeTag: String get() = if (season != null && episode != null) "S%02d E%02d".format(season, episode) else ""

    companion object {
        fun from(o: JSONObject?): Program? {
            if (o == null) return null
            return Program(
                id = o.optLong("id"),
                title = o.optString("title"),
                label = o.optString("label", o.optString("title")),
                kind = o.optString("kind"),
                season = if (o.has("season") && !o.isNull("season")) o.optInt("season") else null,
                episode = if (o.has("episode") && !o.isNull("episode")) o.optInt("episode") else null,
                year = o.optString("year"),
                rating = o.optString("rating"),
                overview = o.optString("overview"),
                poster = o.optString("poster_url").takeIf { it.startsWith("http") },
                backdrop = o.optString("backdrop_url").takeIf { it.startsWith("http") },
                start = o.optDouble("start"),
                stop = o.optDouble("stop"),
                contentEnd = o.optDouble("content_end"),
                status = o.optString("status"),
            )
        }
    }
}

data class Channel(
    val slug: String,
    val num: Int,
    val name: String,
    val group: String,
    val kind: String,
    val kids: Boolean,
    val now: Program? = null,
    val next: Program? = null,
    val programs: List<Program> = emptyList(),
) {
    companion object {
        fun from(o: JSONObject): Channel {
            val progs = o.optJSONArray("programs")
            return Channel(
                slug = o.getString("slug"),
                num = o.optInt("num"),
                name = o.optString("name"),
                group = o.optString("group"),
                kind = o.optString("kind"),
                kids = o.optBoolean("kids"),
                now = Program.from(o.optJSONObject("now")),
                next = Program.from(o.optJSONObject("next")),
                programs = progs?.let { a -> (0 until a.length()).mapNotNull { Program.from(a.optJSONObject(it)) } }
                    ?: emptyList(),
            )
        }
    }
}

/** What the server says to play right now on a channel. */
data class Tune(
    val mode: String,               // program | intermission | offair
    val program: Program?,
    val next: Program?,
    val url: String?,
    val offsetSec: Double,
    val resumeAt: Double,
    val serverNow: Double,
    val receivedAtMs: Long,
)

class ApiError(msg: String) : Exception(msg)

/** base is the user's private link, like https://playbox.tail1234.ts.net/u/AbC123 */
class Api(private val base: String) {

    private suspend fun get(path: String, method: String = "GET"): String = withContext(Dispatchers.IO) {
        val c = URL(base.trimEnd('/') + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 10_000
        c.readTimeout = 45_000
        c.setRequestProperty("User-Agent", "RetroBox/${BuildConfig.VERSION_NAME}")
        try {
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
            if (code !in 200..299) throw ApiError(if (code == 404) "Link not recognized (404)" else "Server said $code")
            body
        } finally {
            c.disconnect()
        }
    }

    suspend fun info(): JSONObject = JSONObject(get("/tv/api/info"))

    suspend fun lineup(): List<Channel> {
        val a = JSONObject(get("/tv/api/lineup")).getJSONArray("channels")
        return (0 until a.length()).map { Channel.from(a.getJSONObject(it)) }
    }

    suspend fun guide(hours: Int, start: Double): Pair<Double, List<Channel>> {
        val o = JSONObject(get("/tv/api/guide?hours=$hours&start=$start"))
        val a: JSONArray = o.getJSONArray("channels")
        return o.optDouble("now") to (0 until a.length()).map { Channel.from(a.getJSONObject(it)) }
    }

    suspend fun tune(slug: String): Tune {
        val o = JSONObject(get("/tv/api/tune/$slug"))
        return Tune(
            mode = o.optString("mode", "offair"),
            program = Program.from(o.optJSONObject("program")),
            next = Program.from(o.optJSONObject("next")),
            url = o.optString("url").takeIf { it.startsWith("http") },
            offsetSec = o.optDouble("offset", 0.0).let { if (it.isNaN()) 0.0 else it },
            resumeAt = o.optDouble("resume_at", 0.0).let { if (it.isNaN()) 0.0 else it },
            serverNow = o.optDouble("now"),
            receivedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun heartbeat(slug: String) {
        runCatching { get("/tv/api/heartbeat/$slug", "POST") }
    }

    companion object {
        /** Accepts the /me page link, the RetroBox link, or an M3U link and returns https://host/u/TOKEN */
        fun normalize(raw: String): String? {
            val s = raw.trim().trimEnd('/')
            val m = Regex("""(https?://[^/\s]+)(?:/me|/u)/([A-Za-z0-9_\-]+)""").find(s) ?: return null
            return "${m.groupValues[1]}/u/${m.groupValues[2]}"
        }
    }
}
