package com.example.iptvplayer

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) { App() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var current by remember { mutableStateOf<Channel?>(null) }
    var subtitle by remember { mutableStateOf<Uri?>(null) }
    var showSource by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSubs by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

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
        if (uri != null) importPlaylist {
            ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        }
    }

    LaunchedEffect(Unit) {
        val cached = withContext(Dispatchers.IO) { PlaylistStore.loadCached(ctx) }
        if (cached != null) channels = withContext(Dispatchers.Default) { M3uParser.parse(cached) }
        if (channels.isEmpty()) showSource = true
    }

    val playing = current
    if (playing != null) {
        BackHandler { current = null; subtitle = null }
        PlayerScreen(
            channel = playing,
            subtitle = subtitle,
            onBack = { current = null; subtitle = null },
            onSubtitleClick = { showSubs = true }
        )
        if (showSubs) {
            SubtitleDialog(
                channel = playing,
                prefs = prefs,
                onDismiss = { showSubs = false },
                onPicked = { subtitle = it; showSubs = false }
            )
        }
    } else {
        ChannelListScreen(
            channels = channels,
            loading = loading,
            onPlay = { current = it },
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

private fun fetchText(url: String): String {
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

// ---------------------------------------------------------------- Kanal listesi

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelListScreen(
    channels: List<Channel>,
    loading: Boolean,
    onPlay: (Channel) -> Unit,
    onSource: () -> Unit,
    onSettings: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    val groups = remember(channels) { channels.map { it.group }.distinct().sorted() }
    val filtered = remember(channels, query, group) {
        channels.filter {
            (group == null || it.group == group) &&
                (query.isBlank() || it.name.contains(query, ignoreCase = true))
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Kanal / film ara (${filtered.size})") }
            )
            TextButton(onClick = onSource) { Text("Liste") }
            TextButton(onClick = onSettings) { Text("Ayarlar") }
        }

        if (groups.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(selected = group == null, onClick = { group = null }, label = { Text("Tümü") })
                }
                items(groups) { g ->
                    FilterChip(selected = group == g, onClick = { group = g }, label = { Text(g) })
                }
            }
        }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))

        LazyColumn(Modifier.fillMaxSize()) {
            items(filtered, key = { it.url + it.name }) { ch ->
                ListItem(
                    headlineContent = { Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(ch.group, maxLines = 1) },
                    modifier = Modifier.clickable { onPlay(ch) }
                )
                HorizontalDivider()
            }
        }
    }
}

// ---------------------------------------------------------------- Oynatıcı

@Composable
fun PlayerScreen(
    channel: Channel,
    subtitle: Uri?,
    onBack: () -> Unit,
    onSubtitleClick: () -> Unit
) {
    val ctx = LocalContext.current
    val player = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    // Kanal veya altyazı değişince yeniden hazırla; altyazı eklenince konumu koru.
    LaunchedEffect(channel.url, subtitle) {
        val sameStream = player.currentMediaItem?.localConfiguration?.uri?.toString() == channel.url
        val position = if (sameStream) player.currentPosition else 0L

        val item = MediaItem.Builder().setUri(channel.url).apply {
            if (subtitle != null) {
                setSubtitleConfigurations(
                    listOf(
                        MediaItem.SubtitleConfiguration.Builder(subtitle)
                            .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                )
            }
        }.build()
        player.setMediaItem(item, position)
        player.prepare()
        player.playWhenReady = true
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { PlayerView(it).apply { this.player = player } }
        )
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            FilledTonalButton(onClick = onBack) { Text("← Geri") }
            FilledTonalButton(onClick = onSubtitleClick) {
                Text(if (subtitle == null) "Altyazı" else "Altyazı ✓")
            }
        }
    }
}

// ---------------------------------------------------------------- Altyazı arama

private fun cleanTitle(name: String): String =
    name.replace(Regex("""[\[(].*?[\])]"""), " ")
        .replace(Regex("""(?i)\b(hd|fhd|uhd|4k|tr|dublaj|altyazılı|vod)\b"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

@Composable
fun SubtitleDialog(
    channel: Channel,
    prefs: Prefs,
    onDismiss: () -> Unit,
    onPicked: (Uri) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { OpenSubtitlesClient(prefs.apiKey, prefs.username, prefs.password) }

    var query by remember { mutableStateOf(cleanTitle(channel.name)) }
    var lang by remember { mutableStateOf("tr") }
    var results by remember { mutableStateOf<List<SubResult>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun search() {
        scope.launch {
            busy = true; message = null
            try {
                results = withContext(Dispatchers.IO) { client.search(query, lang) }
                if (results.isEmpty()) message = "Sonuç bulunamadı. Başlığı sadeleştirip tekrar deneyin."
            } catch (e: Exception) {
                message = e.message
            }
            busy = false
        }
    }

    fun download(r: SubResult) {
        scope.launch {
            busy = true; message = null
            try {
                val file = withContext(Dispatchers.IO) {
                    client.download(r.fileId, File(ctx.cacheDir, "sub_${r.fileId}.srt"))
                }
                onPicked(Uri.fromFile(file))
            } catch (e: Exception) {
                message = e.message
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Altyazı ara") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Film / dizi adı") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = lang, onValueChange = { lang = it },
                        label = { Text("Dil (tr, en…)") }, singleLine = true,
                        modifier = Modifier.width(120.dp)
                    )
                    Button(onClick = { search() }, enabled = !busy && query.isNotBlank()) { Text("Ara") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(results) { r ->
                        ListItem(
                            headlineContent = { Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text("${r.release} · ${r.language} · ${r.downloads} indirme", maxLines = 2)
                            },
                            modifier = Modifier.clickable(enabled = !busy) { download(r) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    )
}

// ---------------------------------------------------------------- Diğer diyaloglar

@Composable
fun SourceDialog(
    initialUrl: String,
    canDismiss: Boolean,
    onDismiss: () -> Unit,
    onPickFile: () -> Unit,
    onLoadUrl: (String) -> Unit
) {
    var url by remember { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        title = { Text("M3U listesi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = url, onValueChange = { url = it },
                    label = { Text("M3U bağlantısı (URL)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) {
                    Text("Telefondan .m3u dosyası seç")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onLoadUrl(url.trim()) }, enabled = url.isNotBlank()) { Text("Yükle") }
        },
        dismissButton = { if (canDismiss) TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}

@Composable
fun SettingsDialog(prefs: Prefs, onDismiss: () -> Unit) {
    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var user by remember { mutableStateOf(prefs.username) }
    var pass by remember { mutableStateOf(prefs.password) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("OpenSubtitles ayarları") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("opensubtitles.com'da ücretsiz hesap açıp API anahtarı alın.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API anahtarı") }, singleLine = true)
                OutlinedTextField(user, { user = it }, label = { Text("Kullanıcı adı") }, singleLine = true)
                OutlinedTextField(
                    pass, { pass = it }, label = { Text("Şifre") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                prefs.apiKey = apiKey; prefs.username = user; prefs.password = pass
                onDismiss()
            }) { Text("Kaydet") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}
