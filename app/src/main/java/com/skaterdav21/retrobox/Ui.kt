package com.skaterdav21.retrobox

import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

val Navy = Color(0xFF1B1238)
val Navy2 = Color(0xFF2A1E55)
val Amber = Color(0xFFF3A712)
val Teal = Color(0xFF29B6A8)
val Coral = Color(0xFFE4572E)
val Sky = Color(0xFF669BBC)
val Mono = FontFamily.Monospace

@Composable
fun RetroApp(c: TvController) {
    when (c.screen) {
        Screen.Setup -> SetupScreen(c)
        Screen.Watch -> WatchScreen(c)
    }
}

/** A clock that ticks every second so banners, countdowns and progress bars move. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
fun WatchScreen(c: TvController) {
    val now = rememberNow()
    val t = c.tune
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    keepScreenOn = true
                    player = c.player
                }
            },
        )
        when {
            t?.mode == "intermission" -> Intermission(c, t)
            c.status.isNotEmpty() && (t == null || t.mode == "offair" || c.status.startsWith("Signal")) ->
                StandBy(c.status, c.current)
            c.status.isNotEmpty() -> Tuning(c.status)
        }
        if (c.channelBug && t?.mode == "program" && !c.buffering) ChannelBug(c.current, Modifier.align(Alignment.TopEnd))
        if (c.numberEntry.isNotEmpty()) {
            Text(c.numberEntry, color = Amber, fontFamily = Mono, fontSize = 64.sp, fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.TopEnd).padding(36.dp))
        }
        if (now < c.bannerUntil && c.overlay == Overlay.None) {
            Banner(c, Modifier.align(Alignment.BottomCenter))
        }
        if (c.overlay == Overlay.Guide) Guide(c, now)
        if (c.overlay == Overlay.Settings) Settings(c)
        c.toast?.let {
            Text(it, color = Color.White, fontSize = 18.sp, modifier = Modifier.align(Alignment.TopCenter)
                .padding(top = 28.dp).clip(RoundedCornerShape(10.dp)).background(Navy.copy(alpha = .92f))
                .border(2.dp, Amber, RoundedCornerShape(10.dp)).padding(horizontal = 20.dp, vertical = 12.dp))
        }
        c.updateProgress?.let { p ->
            Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Navy)
                .padding(24.dp).width(360.dp)) {
                Text("Downloading update...", color = Color.White, fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(progress = { p }, color = Amber, trackColor = Navy2,
                    modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun ChannelBug(ch: Channel?, modifier: Modifier) {
    ch ?: return
    Text("${ch.num} ${ch.name.uppercase()}", color = Color.White.copy(alpha = .45f), fontFamily = Mono,
        fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = modifier.padding(22.dp))
}

@Composable
fun Tuning(msg: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(msg.uppercase(), color = Amber, fontFamily = Mono, fontSize = 22.sp)
    }
}

@Composable
fun StandBy(msg: String, ch: Channel?) {
    val bars = listOf(Color(0xFFC0C0C0), Color(0xFFC0C000), Color(0xFF00C0C0), Color(0xFF00C000),
        Color(0xFFC000C0), Color(0xFFC00000), Color(0xFF0000C0))
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().weight(1f)) {
            bars.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
        }
        Box(Modifier.fillMaxWidth().height(170.dp).background(Navy), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ch?.let { "${it.num}  ${it.name.uppercase()}" } ?: "RETROBOX", color = Amber, fontFamily = Mono,
                    fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text("PLEASE STAND BY", color = Color.White, fontFamily = Mono, fontSize = 34.sp,
                    fontWeight = FontWeight.Black)
                Text(msg, color = Color.White.copy(alpha = .7f), fontSize = 16.sp)
            }
        }
    }
}

@Composable
fun Intermission(c: TvController, t: Tune) {
    val nxt = t.next ?: t.program
    val secs = c.secondsUntil(t.resumeAt)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Navy2, Navy)))) {
        nxt?.backdrop?.let {
            AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(), alpha = .25f)
        }
        Row(Modifier.align(Alignment.Center).padding(48.dp), verticalAlignment = Alignment.CenterVertically) {
            nxt?.poster?.let {
                AsyncImage(model = it, contentDescription = null, modifier = Modifier.width(220.dp).height(330.dp)
                    .clip(RoundedCornerShape(10.dp)).border(3.dp, Amber, RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(40.dp))
            }
            Column(Modifier.width(560.dp)) {
                Text("${c.current?.num ?: ""}  ${c.current?.name?.uppercase() ?: ""}", color = Amber, fontFamily = Mono,
                    fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("UP NEXT", color = Color.White, fontFamily = Mono, fontSize = 46.sp, fontWeight = FontWeight.Black)
                if (t.next != null) {
                    Text(t.next.title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(t.next.episodeTag, t.next.year, t.next.rating).filter { it.isNotBlank() }
                        .joinToString("  ·  "), color = Teal, fontSize = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(t.next.overview, color = Color.White.copy(alpha = .8f), fontSize = 16.sp, maxLines = 4,
                        overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(20.dp))
                Text("Starts at ${Fmt.time(t.resumeAt)}  ·  ${Fmt.mins(secs)}", color = Amber, fontFamily = Mono,
                    fontSize = 22.sp)
            }
        }
    }
}

@Composable
fun Banner(c: TvController, modifier: Modifier) {
    val ch = c.current ?: return
    val t = c.tune
    val p = t?.program
    val now = System.currentTimeMillis() / 1000.0
    Row(modifier.fillMaxWidth().padding(28.dp).clip(RoundedCornerShape(14.dp))
        .background(Brush.horizontalGradient(listOf(Navy.copy(alpha = .96f), Navy2.copy(alpha = .9f))))
        .border(2.dp, Amber.copy(alpha = .7f), RoundedCornerShape(14.dp)).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(120.dp)) {
            Text(ch.num.toString(), color = Amber, fontFamily = Mono, fontSize = 52.sp, fontWeight = FontWeight.Black)
            Text(ch.name.uppercase(), color = Color.White, fontFamily = Mono, fontSize = 12.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(18.dp))
        p?.poster?.let {
            AsyncImage(model = it, contentDescription = null, modifier = Modifier.width(74.dp).height(110.dp)
                .clip(RoundedCornerShape(6.dp)))
            Spacer(Modifier.width(18.dp))
        }
        Column(Modifier.weight(1f)) {
            if (p != null && t?.mode != "offair") {
                Text(p.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(listOf(p.episodeTag, p.year, p.rating, "${Fmt.short(p.start)} - ${Fmt.time(p.stop)}")
                    .filter { it.isNotBlank() }.joinToString("  ·  "), color = Teal, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                val frac = ((now - p.start) / (p.stop - p.start)).toFloat().coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { frac }, color = Amber, trackColor = Color.White.copy(alpha = .15f),
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                Spacer(Modifier.height(8.dp))
                Text(p.overview, color = Color.White.copy(alpha = .75f), fontSize = 14.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            } else {
                Text(if (t == null) "Tuning..." else "Stand by", color = Color.White, fontSize = 24.sp)
            }
            t?.next?.let {
                Text("Next at ${Fmt.short(it.start)}: ${it.label}", color = Amber, fontSize = 15.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(Fmt.clock(), color = Color.White, fontFamily = Mono, fontSize = 22.sp)
            Text("◀ GUIDE   ▲▼ CH   ☰ SETTINGS", color = Color.White.copy(alpha = .5f), fontFamily = Mono,
                fontSize = 11.sp)
        }
    }
}

// ------------------------------------------------------------------ guide
private const val WINDOW = 2 * 3600.0

@Composable
fun Guide(c: TvController, nowMs: Long) {
    val now = nowMs / 1000.0
    LaunchedEffect(Unit) {
        while (true) {
            delay(5 * 60_000)
            c.loadGuide()
        }
    }
    Column(Modifier.fillMaxSize().background(Navy.copy(alpha = .94f)).padding(horizontal = 32.dp, vertical = 22.dp)) {
        // selected program details
        val sel = c.guideSelected()
        Row(Modifier.fillMaxWidth().height(150.dp)) {
            sel?.second?.poster?.let {
                AsyncImage(model = it, contentDescription = null, modifier = Modifier.width(100.dp).fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp)))
                Spacer(Modifier.width(20.dp))
            }
            Column(Modifier.weight(1f)) {
                val p = sel?.second
                Text(p?.title ?: (sel?.first?.name ?: "Loading guide..."), color = Color.White, fontSize = 28.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p != null) {
                    Text(listOf("${sel!!.first.num} ${sel.first.name}", p.episodeTag, p.year, p.rating,
                        "${Fmt.short(p.start)} - ${Fmt.time(p.stop)}").filter { it.isNotBlank() }.joinToString("  ·  "),
                        color = Teal, fontSize = 16.sp)
                    Text(p.overview, color = Color.White.copy(alpha = .8f), fontSize = 15.sp, maxLines = 3,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("RETROBOX", color = Amber, fontFamily = Mono, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text(Fmt.clock(), color = Color.White, fontFamily = Mono, fontSize = 20.sp)
                Text("OK watch  ·  BACK close", color = Color.White.copy(alpha = .5f), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val chCol = 200.dp
            val lineW = maxWidth - chCol
            val perSec: Dp = lineW / WINDOW.toFloat()
            val areaH = maxHeight
            Column {
                // time header
                Row(Modifier.height(30.dp)) {
                    Box(Modifier.width(chCol)) {
                        Text(java.time.LocalDate.now().dayOfWeek.name.take(3), color = Amber, fontFamily = Mono,
                            fontSize = 16.sp)
                    }
                    Box(Modifier.width(lineW).fillMaxHeight()) {
                        for (i in 0 until 4) {
                            val ts = c.guideStart + i * 1800
                            Text(Fmt.time(ts), color = Amber, fontFamily = Mono, fontSize = 16.sp,
                                modifier = Modifier.offset(x = perSec * (i * 1800f)).padding(start = 6.dp))
                        }
                        if (now >= c.guideStart && now < c.guideStart + WINDOW) {
                            Box(Modifier.offset(x = perSec * (now - c.guideStart).toFloat()).width(3.dp)
                                .fillMaxHeight().background(Coral))
                        }
                    }
                }
                val rowH = 58.dp
                val visible = ((areaH - 30.dp) / rowH).toInt().coerceAtLeast(3)
                val first = (c.guideRow - visible / 2).coerceIn(0, (c.guide.size - visible).coerceAtLeast(0))
                c.guide.drop(first).take(visible).forEachIndexed { i, ch ->
                    val row = first + i
                    GuideRow(c, ch, row == c.guideRow, chCol, lineW, perSec, rowH, now)
                }
            }
        }
    }
}

@Composable
fun GuideRow(c: TvController, ch: Channel, selected: Boolean, chCol: Dp, lineW: Dp, perSec: Dp, rowH: Dp, now: Double) {
    Row(Modifier.height(rowH).padding(vertical = 3.dp)) {
        Row(Modifier.width(chCol).fillMaxHeight().padding(end = 6.dp).clip(RoundedCornerShape(6.dp))
            .background(if (selected) Amber else Navy2).padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(ch.num.toString(), color = if (selected) Navy else Amber, fontFamily = Mono, fontSize = 20.sp,
                fontWeight = FontWeight.Black, modifier = Modifier.width(44.dp))
            Text(ch.name, color = if (selected) Navy else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.width(lineW).fillMaxHeight()) {
            val ws = c.guideStart
            val we = ws + WINDOW
            ch.programs.filter { it.stop > ws && it.start < we }.forEach { p ->
                val a = maxOf(p.start, ws)
                val b = minOf(p.stop, we)
                val isSel = selected && p.start <= c.guideCursor && c.guideCursor < p.stop
                val airing = p.start <= now && now < p.stop
                Box(Modifier.offset(x = perSec * (a - ws).toFloat()).width(perSec * (b - a).toFloat())
                    .fillMaxHeight().padding(end = 3.dp).clip(RoundedCornerShape(6.dp))
                    .background(when {
                        isSel -> Amber
                        airing -> Sky.copy(alpha = .45f)
                        else -> Color.White.copy(alpha = .08f)
                    })
                    .padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
                    Column {
                        Text((if (p.start < ws) "◀ " else "") + p.title, color = if (isSel) Navy else Color.White,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOf(p.episodeTag, if (p.status == "bad") "off air" else "").filter { it.isNotBlank() }
                        if (sub.isNotEmpty()) Text(sub.joinToString("  "), color = if (isSel) Navy else Teal,
                            fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ settings
@Composable
fun Settings(c: TvController) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(560.dp).clip(RoundedCornerShape(16.dp)).background(Navy)
            .border(2.dp, Amber, RoundedCornerShape(16.dp)).padding(26.dp)) {
            Text("SETTINGS", color = Amber, fontFamily = Mono, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text("RetroBox build ${BuildConfig.VERSION_CODE}" + (c.update?.let { "  ·  build ${it.build} is out" } ?: ""),
                color = Color.White.copy(alpha = .6f), fontSize = 14.sp)
            Spacer(Modifier.height(16.dp))
            c.settingsItems.forEachIndexed { i, label ->
                val on = i == c.settingsRow
                Text(label, color = if (on) Navy else Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (on) Amber else Navy2).padding(horizontal = 16.dp, vertical = 12.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(c.prefs.base ?: "", color = Color.White.copy(alpha = .4f), fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

// ------------------------------------------------------------------ setup / pairing
@Composable
fun SetupScreen(c: TvController) {
    val pair = remember { PairServer { link -> c.setLink(link) } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    DisposableEffect(Unit) {
        pair.start(scope)
        onDispose { pair.stop() }
    }
    val addr = remember { pair.address() }
    var typed by remember { mutableStateOf("") }
    Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Navy2, Navy))).padding(56.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        Column(Modifier.weight(1f)) {
            Text("RETROBOX", color = Amber, fontFamily = Mono, fontSize = 54.sp, fontWeight = FontWeight.Black)
            Text("Retro TV channels from your TorBox", color = Color.White, fontSize = 22.sp)
            Spacer(Modifier.height(28.dp))
            Text("1. On your phone, open your PlayBox page and copy your RetroBox link.", color = Color.White, fontSize = 18.sp)
            Text("2. Scan the code with your phone (same Wi-Fi) and paste it there.", color = Color.White, fontSize = 18.sp)
            Text("Or type the link below with the remote.", color = Color.White.copy(alpha = .7f), fontSize = 16.sp,
                modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true,
                placeholder = { Text("https://playbox.your-tailnet.ts.net/u/...") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { Api.normalize(typed)?.let(c::setLink) }),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Amber), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                val l = Api.normalize(typed)
                if (l != null) c.setLink(l) else c.error = "That doesn't look like a RetroBox link"
            }, colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Navy)) {
                Text("Connect", fontWeight = FontWeight.Bold)
            }
            c.error?.let { Text(it, color = Coral, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp)) }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (addr != null) {
                val bmp = remember(addr) { Qr.bitmap(addr).asImageBitmap() }
                Image(bmp, contentDescription = "Pairing code", modifier = Modifier.size(300.dp)
                    .clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.height(10.dp))
                Text(addr, color = Amber, fontFamily = Mono, fontSize = 20.sp)
            } else {
                Text("Connect the TV to your network to pair with a phone", color = Color.White, fontSize = 16.sp)
            }
        }
    }
}
