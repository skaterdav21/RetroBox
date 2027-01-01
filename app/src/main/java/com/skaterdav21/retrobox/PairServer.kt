package com.skaterdav21.retrobox

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

/**
 * Tiny web page on the TV (port 8799) so you can paste your RetroBox link from your phone instead of
 * typing it with the remote. Scan the QR the TV shows, paste, done.
 */
class PairServer(private val onLink: (String) -> Unit) {
    private var server: ServerSocket? = null
    private var job: Job? = null
    val port = 8799

    fun address(): String? {
        val ips = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .map { it.hostAddress }
        }.getOrDefault(emptyList())
        val ip = ips.firstOrNull { it!!.startsWith("192.168.") || it.startsWith("10.") || it.startsWith("172.") }
            ?: ips.firstOrNull()
        return ip?.let { "http://$it:$port" }
    }

    fun start(scope: CoroutineScope) {
        if (job != null) return
        job = scope.launch(Dispatchers.IO) {
            val s = runCatching { ServerSocket(port) }.getOrNull() ?: return@launch
            server = s
            while (isActive) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                launch(Dispatchers.IO) { runCatching { handle(c) }; runCatching { c.close() } }
            }
        }
    }

    fun stop() {
        runCatching { server?.close() }
        job?.cancel()
        job = null
        server = null
    }

    private fun handle(c: Socket) {
        c.soTimeout = 8000
        val input = c.getInputStream().bufferedReader()
        val requestLine = input.readLine() ?: return
        var length = 0
        while (true) {
            val h = input.readLine() ?: break
            if (h.isEmpty()) break
            if (h.lowercase().startsWith("content-length:")) length = h.substringAfter(":").trim().toIntOrNull() ?: 0
        }
        var message = ""
        if (requestLine.startsWith("POST")) {
            val buf = CharArray(length.coerceAtMost(8192))
            var read = 0
            while (read < buf.size) {
                val n = input.read(buf, read, buf.size - read)
                if (n < 0) break
                read += n
            }
            val form = String(buf, 0, read).split("&").associate {
                val k = it.substringBefore("=")
                k to URLDecoder.decode(it.substringAfter("=", ""), "UTF-8")
            }
            val link = Api.normalize(form["link"] ?: "")
            message = if (link != null) {
                onLink(link)
                "<p class=ok>Sent to your TV. You can close this page.</p>"
            } else {
                "<p class=bad>That doesn't look like a RetroBox link. It looks like https://playbox.something.ts.net/u/abc123</p>"
            }
        }
        val html = """<!doctype html><html><head><meta name=viewport content="width=device-width,initial-scale=1">
<title>RetroBox pairing</title><style>body{font-family:system-ui,sans-serif;background:#1b1238;color:#fff;padding:24px;max-width:560px;margin:auto}
h1{color:#f3a712}input{width:100%;padding:14px;font-size:16px;border-radius:10px;border:0;margin:12px 0}
button{background:#f3a712;color:#1b1238;font-weight:800;border:0;border-radius:10px;padding:14px 22px;font-size:16px}
.ok{color:#7CFFB2}.bad{color:#ff8fa8}</style></head><body><h1>RetroBox</h1>
<p>Paste your RetroBox link from your PlayBox page (the one that ends in <b>/u/</b> and your code).</p>
$message<form method=post><input name=link placeholder="https://playbox.your-tailnet.ts.net/u/..." autofocus>
<button>Send to TV</button></form></body></html>"""
        val bytes = html.toByteArray()
        val out = c.getOutputStream()
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n").toByteArray())
        out.write(bytes)
        out.flush()
    }
}
