package tz.uganilink.app

import android.media.MediaDataSource
import android.media.MediaPlayer
import android.text.Html
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.IOException

/** Bounded same-origin range reads. The player never receives a cookie-bearing external URL. */
private class VideoRangeSource(private val api: NativeApi, private val id: Int, private val size: Long) : MediaDataSource() {
    private var start = -1L
    private var cache = ByteArray(0)
    private var closed = false
    @Synchronized override fun readAt(position: Long, buffer: ByteArray, offset: Int, requested: Int): Int {
        if (closed) throw IOException("Video source closed")
        if (position >= size) return -1
        if (position < 0 || requested < 0 || offset < 0 || offset > buffer.size - requested) throw IOException("Invalid range")
        if (requested == 0) return 0
        try {
            if (start < 0 || position < start || position >= start + cache.size) {
                val amount = minOf(512L * 1024, size - position).toInt()
                cache = api.readVideoRange(id, position, amount)
                start = position
                if (cache.isEmpty()) throw IOException("Empty video range")
            }
            val cacheOffset = (position - start).toInt()
            val count = minOf(requested, cache.size - cacheOffset)
            System.arraycopy(cache, cacheOffset, buffer, offset, count)
            return count
        } catch (e: Exception) { throw IOException("Unable to read video", e) }
    }
    override fun getSize(): Long = size
    @Synchronized override fun close() { closed = true; cache = ByteArray(0) }
}

private data class VideoCue(val start: Long, val end: Long, val text: String)
private fun videoCues(vtt: String): List<VideoCue> {
    val timing = Regex("(?:(\\d{2,}):)?(\\d{2}):(\\d{2})\\.(\\d{3})\\s+-->\\s+(?:(\\d{2,}):)?(\\d{2}):(\\d{2})\\.(\\d{3})")
    fun stamp(h: String, m: String, s: String, ms: String): Long = ((h.toLongOrNull() ?: 0) * 3600 + (m.toLongOrNull() ?: 0) * 60 + (s.toLongOrNull() ?: 0)) * 1000 + (ms.toLongOrNull() ?: 0)
    val lines = vtt.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val cues = mutableListOf<VideoCue>(); var i = 0
    while (i < lines.size && cues.size < 2000) {
        val match = timing.find(lines[i])
        if (match == null) { i++; continue }
        val groups = match.groupValues
        val begin = stamp(groups[1], groups[2], groups[3], groups[4]); val end = stamp(groups[5], groups[6], groups[7], groups[8]); i++
        val text = StringBuilder()
        while (i < lines.size && lines[i].isNotBlank()) { if (text.isNotEmpty()) text.append('\n'); text.append(lines[i]); i++ }
        val cleaned = Html.fromHtml(text.toString(), Html.FROM_HTML_MODE_COMPACT).toString().trim()
        if (end > begin && cleaned.isNotEmpty()) cues += VideoCue(begin, end, cleaned)
    }
    return cues
}

@Composable
fun NativeVideoPlayer(api: NativeApi, lang: String, mediaId: Int, courseId: Int, lessonId: Int, languages: List<String>) {
    val context = LocalView.current.context
    val lifecycleOwner = LocalLifecycleOwner.current
    var player by remember(mediaId) { mutableStateOf<MediaPlayer?>(null) }
    var surfaceHolder by remember(mediaId) { mutableStateOf<SurfaceHolder?>(null) }
    var prepared by remember(mediaId) { mutableStateOf(false) }
    var playing by remember(mediaId) { mutableStateOf(false) }
    var position by remember(mediaId) { mutableFloatStateOf(0f) }
    var duration by remember(mediaId) { mutableFloatStateOf(1f) }
    var seeking by remember(mediaId) { mutableStateOf(false) }
    var message by remember(mediaId) { mutableStateOf("") }
    var selected by remember(mediaId) { mutableStateOf(if (lang in languages) lang else "off") }
    var cues by remember(mediaId) { mutableStateOf<List<VideoCue>>(emptyList()) }
    val connecting = if (lang == "sw") "Inapakia video…" else "Loading video…"
    val unable = if (lang == "sw") "Video haikupatikana. Jaribu tena baadaye." else "Video is unavailable. Please try again later."
    LaunchedEffect(api, mediaId) {
        try {
            val size = api.videoSize(mediaId)
            val instance = MediaPlayer()
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { instance.setDataSource(VideoRangeSource(api, mediaId, size)) }
                instance.setOnPreparedListener { duration = it.duration.coerceAtLeast(1).toFloat(); prepared = true; message = "" }
                instance.setOnCompletionListener { playing = false; position = duration }
                instance.setOnErrorListener { _, _, _ -> message = unable; playing = false; true }
                player = instance
                instance.prepareAsync()
            } catch (e: Exception) { player = null; instance.release(); throw e }
        } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; message = unable }
    }
    LaunchedEffect(player, surfaceHolder) { try { surfaceHolder?.let { player?.setDisplay(it) } } catch (_: IllegalStateException) { message = unable } }
    LaunchedEffect(selected, mediaId, courseId, lessonId) {
        cues = emptyList()
        if (selected in listOf("en", "sw") && selected in languages) {
            try { cues = videoCues(api.captions(courseId, lessonId, selected)) }
            catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; message = if (lang == "sw") "Manukuu hayapatikani." else "Captions unavailable." }
        }
    }
    LaunchedEffect(player, prepared, playing) {
        while (prepared && playing) {
            if (!seeking) try { position = player?.currentPosition?.toFloat() ?: 0f } catch (_: IllegalStateException) { playing = false }
            delay(250)
        }
    }
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                try { if (player?.isPlaying == true) player?.pause() } catch (_: IllegalStateException) { }
                playing = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(mediaId) { onDispose { try { player?.release() } catch (_: Exception) { }; player = null; surfaceHolder = null } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AndroidView(factory = { SurfaceView(context).apply {
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(surface: SurfaceHolder) { surfaceHolder = surface }
                override fun surfaceChanged(surface: SurfaceHolder, format: Int, width: Int, height: Int) { }
                override fun surfaceDestroyed(surface: SurfaceHolder) { try { player?.setDisplay(null) } catch (_: IllegalStateException) { }; surfaceHolder = null }
            })
        } }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        if (!prepared && message.isBlank()) Text(connecting)
        val active = cues.filter { position.toLong() >= it.start && position.toLong() < it.end }.joinToString("\n") { it.text }
        if (active.isNotBlank()) Text(active, style = MaterialTheme.typography.bodyLarge)
        Slider(value = position.coerceIn(0f, duration), onValueChange = { seeking = true; position = it }, onValueChangeFinished = { try { player?.seekTo(position.toInt()) } catch (_: IllegalStateException) { message = unable }; seeking = false }, valueRange = 0f..duration, enabled = prepared)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = prepared, onClick = { try { if (playing) player?.pause() else player?.start(); playing = !playing } catch (_: IllegalStateException) { message = unable } }) { Text(if (playing) { if (lang == "sw") "Sitisha" else "Pause" } else { if (lang == "sw") "Cheza" else "Play" }) }
            Text("${(position / 1000).toInt() / 60}:${((position / 1000).toInt() % 60).toString().padStart(2, '0')}")
        }
        if (languages.isNotEmpty()) {
            Text(if (lang == "sw") "Manukuu" else "Captions", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selected == "off", onClick = { selected = "off" }, label = { Text(if (lang == "sw") "Zima" else "Off") })
                if ("en" in languages) FilterChip(selected = selected == "en", onClick = { selected = "en" }, label = { Text("English") })
                if ("sw" in languages) FilterChip(selected = selected == "sw", onClick = { selected = "sw" }, label = { Text("Kiswahili") })
            }
        }
        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
    }
}
