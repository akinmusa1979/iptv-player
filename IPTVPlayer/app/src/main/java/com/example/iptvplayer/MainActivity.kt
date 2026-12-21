package com.example.iptvplayer

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    var playerActive by mutableStateOf(false)
    var inPip by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) { App() }
            }
        }
    }

    // Oynatırken ana ekrana çıkınca küçük pencerede devam eder.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (playerActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                )
            } catch (_: Exception) {
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val activity = ctx as MainActivity
    val prefs = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var queue by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var current by remember { mutableStateOf<Channel?>(null) }
    var favs by remember { mutableStateOf(prefs.favorites) }
    var recents by remember { mutableStateOf(prefs.recents) }
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }

    var subtitle by remember { mutableStateOf<Uri?>(null) }
    var subBase by remember { mutableStateOf<File?>(null) }
    var subOffset by remember { mutableStateOf(0L) }
    var subSize by remember { mutableStateOf(prefs.subtitleSize) }

    var showSource by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSubs by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(current) { activity.playerActive = current != null }

    fun applySub(base: File?, offset: Long) {
        subBase = base
        subOffset = offset
        if (base == null) {
            subtitle = null
            return
        }
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                val dest = File(ctx.cacheDir, "shift_${offset}_${base.name}")
                SrtShifter.shift(base, dest, offset)
                Uri.fromFile(dest)
            }
            subtitle = uri
        }
    }

    fun play(ch: Channel, list: List<Channel>) {
        queue = list
        subtitle = null
        subBase = null
        subOffset = 0L
        current = ch
        recents = (listOf(ch.url) + recents.filter { it != ch.url }).take(30)
        prefs.recents = recents
    }

    fun zap(delta: Int) {
        val cur = current ?: return
        val q = if (queue.isEmpty()) channels else queue
        val i = q.indexOfFirst { it.url == cur.url }
        if (i < 0 || q.isEmpty()) return
        play(q[(i + delta + q.size) % q.size], q)
    }

    fun toggleFav(ch: Channel) {
        favs = if (ch.url in favs) favs - ch.url else favs + ch.url
        prefs.favorites = favs
    }

    fun importPlaylist(reader: () -> String) {
        scope.launch {
            loading = true
            try {
                val text = withContext(Dispatchers.IO) { reader() }
                val list = withContext(Dispatchers.Default) { M3uParser.parse(text) }
                if (list.isEmpty()) error("Listede kanal bulunamadı")
                withContext(Dispatchers.IO) { PlaylistStore.save(ctx, text) }
                channels = list
                showSource = false
            } catch (e: Exception) {
                Toast.makeText(ctx, "Hata: ${e.message}", Toast.LENGTH_LONG).show()
            }
            loading = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            prefs.playlistUrl = ""
            importPlaylist {
                ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            }
        }
    }

    // Açılışta kayıtlı listeyi göster, bağlantı varsa arka planda yenile.
    LaunchedEffect(Unit) {
        val cached = withContext(Dispatchers.IO) { PlaylistStore.loadCached(ctx) }
        if (cached != null) channels = withContext(Dispatchers.Default) { M3uParser.parse(cached) }
        if (channels.isEmpty()) showSource = true
        val url = prefs.playlistUrl
        if (url.isNotBlank() && cached != null) {
            try {
                val text = withContext(Dispatchers.IO) { fetchText(url) }
                val list = withContext(Dispatchers.Default) { M3uParser.parse(text) }
                if (list.isNotEmpty()) {
                    withContext(Dispatchers.IO) { PlaylistStore.save(ctx, text) }
                    channels = list
                }
            } catch (_: Exception) {
            }
        }
    }

    val playing = current
    if (playing != null) {
        BackHandler { current = null }
        PlayerScreen(
            channel = playing,
            subtitle = subtitle,
            subtitleSize = subSize,
            prefs = prefs,
            isFav = playing.url in favs,
            inPip = activity.inPip,
            onBack = { current = null },
            onSubtitle = { showSubs = true },
            onFav = { toggleFav(playing) },
            onPrev = { zap(-1) },
            onNext = { zap(1) }
        )
        if (showSubs) {
            SubtitleDialog(
                channel = playing,
                prefs = prefs,
                active = subtitle != null,
                offsetMs = subOffset,
                textSize = subSize,
                onDismiss = { showSubs = false },
                onPicked = { file -> applySub(file, 0L); showSubs = false },
                onOffset = { delta -> applySub(subBase, subOffset + delta) },
                onSize = { delta ->
                    subSize = (subSize + delta).coerceIn(0.03f, 0.12f)
                    prefs.subtitleSize = subSize
                },
                onRemove = { applySub(null, 0L); showSubs = false }
            )
        }
    } else {
        ChannelListScreen(
            channels = channels,
            favs = favs,
            recents = recents,
            loading = loading,
            query = query,
            onQuery = { query = it },
            group = group,
            onGroup = { group = it },
            listState = listState,
            onPlay = { ch, list -> play(ch, list) },
            onFav = { toggleFav(it) },
            onSource = { showSource = true },
            onSettings = { showSettings = true }
        )
    }

    if (showSource) {
        SourceDialog(
            initialUrl = prefs.playlistUrl,
            canDismiss = channels.isNotEmpty(),
            onDismiss = { showSource = false },
            onPickFile = { picker.launch(arrayOf("*/*")) },
            onLoadUrl = { url ->
                prefs.playlistUrl = url
                importPlaylist { fetchText(url) }
            }
        )
    }
    if (showSettings) SettingsDialog(prefs) { showSettings = false }
}

internal fun fetchText(url: String): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 15_000
    conn.readTimeout = 60_000
    conn.setRequestProperty("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
    try {
        if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}
