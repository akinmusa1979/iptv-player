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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Ui.accent,
                    background = Ui.bg,
                    surface = Ui.bg
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = Ui.bg) { App() }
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

    var channels by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var queue by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var current by remember { mutableStateOf<Channel?>(null) }
    var favs by remember { mutableStateOf(prefs.favorites) }
    var recents by remember { mutableStateOf(prefs.recents) }

    var tab by remember { mutableStateOf(0) }
    var openShow by remember { mutableStateOf<Show?>(null) }
    var openSeason by remember { mutableStateOf<Int?>(null) }
    var openFolder by remember { mutableStateOf<Folder?>(null) }
    var folderQueue by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var favOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    var subtitle by remember { mutableStateOf<Uri?>(null) }
    var subBase by remember { mutableStateOf<File?>(null) }
    var subOffset by remember { mutableStateOf(0L) }
    var subScale by remember { mutableStateOf(1.0) }
    var subSize by remember { mutableStateOf(prefs.subtitleSize) }

    var showSource by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSubs by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var epg by remember { mutableStateOf<Map<String, List<Prog>>>(emptyMap()) }
    var epgTick by remember { mutableStateOf(0) }
    var progressTick by remember { mutableStateOf(0) }
    var hideAdult by remember { mutableStateOf(prefs.hideAdult) }
    var newUrls by remember { mutableStateOf(prefs.newUrls) }

    var hiddenTick by remember { mutableStateOf(0) }
    SideEffect { groupAlpha = prefs.groupAlpha; onHideGroup = { g -> prefs.hiddenGroups = prefs.hiddenGroups + g; hiddenTick++ } }
    var visible by remember { mutableStateOf<List<Channel>>(emptyList()) }
    var lib by remember { mutableStateOf(Library(emptyList())) }
    var building by remember { mutableStateOf(false) }
    LaunchedEffect(channels, hideAdult, hiddenTick) {
        building = true
        try {
            val hg = prefs.hiddenGroups
            val hide = hideAdult
            val src = channels
            val (v, l) = withContext(Dispatchers.Default) {
                val base = if (hide) src.filterNot { M3uParser.isAdult(it) } else src
                val vv = if (hg.isEmpty()) base else base.filterNot { it.group in hg }
                val ll = Library(vv)
                ll.movieFolders
                vv to ll
            }
            visible = v
            lib = l
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Toast.makeText(ctx, "Liste hazırlanamadı: ${e.message}", Toast.LENGTH_LONG).show()
        }
        building = false
    }
    val newItems = remember(lib, newUrls) { lib.all.filter { it.url in newUrls }.take(30) }

    LaunchedEffect(current) {
        activity.playerActive = current != null
        if (current == null) progressTick++
    }

    // Kanal programı (EPG): M3U başlığındaki ya da ayarlarda girilen adresten yüklenir.
    LaunchedEffect(channels, epgTick) {
        val url = prefs.epgUrl.ifBlank { prefs.m3uEpg }
        if (url.isNotBlank() && channels.any { it.tvgId.isNotBlank() }) {
            epg = try {
                withContext(Dispatchers.IO) { Epg.load(ctx, url) }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Throwable) {
                emptyMap()
            }
        }
    }

    fun applySub(base: File?, offset: Long, scale: Double = subScale) {
        subBase = base
        subOffset = offset
        subScale = scale
        current?.let { if (base != null) prefs.saveSubOffset(it.url, offset) }
        if (base == null) {
            subtitle = null
            return
        }
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                val dest = File(ctx.cacheDir, "shift_${offset}_${scale}_${base.name}")
                SrtShifter.shift(base, dest, offset, scale)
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
        subScale = 1.0
        current = ch
        recents = (listOf(ch.url) + recents.filter { it != ch.url }).take(30)
        prefs.recents = recents
    }

    fun zap(delta: Int) {
        val cur = current ?: return
        val q = if (queue.isEmpty()) channels else queue
        var i = q.indexOfFirst { it.url == cur.url }
        if (i < 0) {
            // Başka bir kaynak/sürüm açıksa aynı klasördeki karşılığını bul.
            i = if (cur.type == ContentType.SERIES) {
                q.indexOfFirst {
                    it.type == ContentType.SERIES && Grouping.key(it.show) == Grouping.key(cur.show) &&
                        it.season == cur.season && it.episode == cur.episode
                }
            } else {
                q.indexOfFirst { Grouping.key(it.name) == Grouping.key(cur.name) }
            }
        }
        if (i < 0 || q.isEmpty()) return
        play(q[(i + delta + q.size) % q.size], q)
    }

    fun openFolderOrPlay(f: Folder, queue: List<Channel>) {
        if (f.items.size == 1) {
            play(f.items[0], queue)
        } else {
            folderQueue = queue
            openFolder = f
        }
    }

    fun toggleFav(ch: Channel) {
        favs = if (ch.url in favs) favs - ch.url else favs + ch.url
        prefs.favorites = favs
    }

    fun importPlaylist(silent: Boolean = false, reader: (java.io.File) -> Unit) {
        scope.launch {
            loading = true
            try {
                val tmp = PlaylistStore.tmp(ctx)
                val list = withContext(Dispatchers.IO) {
                    if (tmp.exists()) tmp.delete()
                    reader(tmp)
                    M3uParser.parseFile(tmp)
                }
                if (lastDownloadPartial) {
                    if (PlaylistStore.main(ctx).let { it.exists() && it.length() > tmp.length() }) {
                        error("Sunucu bağlantıyı kesti; eski tam liste korundu. Biraz sonra tekrar deneyin.")
                    }
                    Toast.makeText(ctx, "Sunucu bağlantıyı kesti, liste eksik indi (${list.size} kayıt). ⟳ ile tekrar deneyebilirsiniz.", Toast.LENGTH_LONG).show()
                }
                if (list.isEmpty()) error("Listede kanal bulunamadı. Bağlantıyı/giriş bilgilerini kontrol edin.")
                withContext(Dispatchers.IO) {
                    prefs.m3uEpg = M3uParser.epgUrlOfFile(tmp)
                    PlaylistStore.commit(ctx)
                }

                // Önceki listeye göre yeni eklenenleri bul.
                val before = channels.map { it.url }.toHashSet()
                val added = if (before.isEmpty()) emptyList() else list.filter { it.url !in before }
                prefs.newUrls = added.take(200).map { it.url }.toSet()
                newUrls = prefs.newUrls
                prefs.lastUpdate = System.currentTimeMillis()
                prefs.lastCount = list.size

                channels = list
                openShow = null
                showSource = false
                if (!silent) {
                    Toast.makeText(
                        ctx,
                        "Liste güncellendi: ${list.size} kayıt, ${added.size} yeni",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                loading = false
                throw e
            } catch (e: Throwable) {
                val msg = if (e is OutOfMemoryError) "Liste çok büyük, bellek yetmedi" else (e.message ?: e.javaClass.simpleName)
                Toast.makeText(ctx, (if (silent) "Otomatik güncelleme başarısız: " else "Hata: ") + msg, Toast.LENGTH_LONG).show()
            }
            loading = false
        }
    }

    fun refreshNow() {
        val url = prefs.playlistUrl
        if (url.isBlank()) {
            Toast.makeText(
                ctx,
                "Kayıtlı liste bağlantısı yok. Ayarlar > Listeyi değiştir ile bir bağlantı girin.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            importPlaylist { f -> downloadTo(url, f) }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)!!.use { it.write(Backup.export(prefs).toByteArray()) }
                }
                Toast.makeText(ctx, "Yedek kaydedildi", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Yedekleme hatası: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                }
                Backup.import(prefs, text)
                favs = prefs.favorites
                recents = prefs.recents
                hideAdult = prefs.hideAdult
                subSize = prefs.subtitleSize
                Toast.makeText(ctx, "Yedek geri yüklendi", Toast.LENGTH_LONG).show()
                if (prefs.playlistUrl.isNotBlank()) refreshNow()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Geri yükleme hatası: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            prefs.playlistUrl = ""
            importPlaylist { f ->
                ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
        }
    }

    // Açılışta kayıtlı listeyi göster, bağlantı varsa arka planda yenile.
    LaunchedEffect(Unit) {
        loading = true
        prefs.migrateManualRefresh()
        val cached = withContext(Dispatchers.IO) { PlaylistStore.loadCached(ctx) }
        if (cached != null) {
            try {
                prefs.m3uEpg = withContext(Dispatchers.IO) { M3uParser.epgUrlOfFile(cached) }
                channels = withContext(Dispatchers.Default) { M3uParser.parseFile(cached) }
            } catch (e: Throwable) {
                Toast.makeText(ctx, "Kayıtlı liste okunamadı, yeniden yükleniyor", Toast.LENGTH_LONG).show()
            }
        }
        loading = false
        if (channels.isEmpty()) showSource = true
        val url = prefs.playlistUrl
        val due = when (prefs.refreshMode) {
            0 -> true
            1 -> System.currentTimeMillis() - prefs.lastUpdate > 24 * 3600_000L
            else -> false
        }
        if (url.isNotBlank() && (cached == null || channels.isEmpty() || due)) {
            importPlaylist(silent = true) { f -> downloadTo(url, f) }
        }
    }

    BackHandler(enabled = current == null && (openShow != null || favOpen)) {
        if (openSeason != null) {
            openSeason = null
        } else {
            openShow = null
            favOpen = false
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
            epgLine = Epg.line(epg, playing.tvgId),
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
                scale = subScale,
                onScale = { sc -> applySub(subBase, subOffset, sc) },
                onAlign = {
                    val first = subBase?.let { SrtShifter.firstCueMs(it) }
                    if (first == null) Toast.makeText(ctx, "Altyazıda satır bulunamadı", Toast.LENGTH_SHORT).show()
                    else applySub(subBase, playerPositionMs() - Math.round(first * subScale))
                },
                textSize = subSize,
                onDismiss = { showSubs = false },
                onPicked = { file -> applySub(file, prefs.subOffset(playing.url), 1.0); showSubs = false },
                onOffset = { delta -> applySub(subBase, subOffset + delta) },
                onSize = { delta ->
                    subSize = (subSize + delta).coerceIn(0.03f, 0.12f)
                    prefs.subtitleSize = subSize
                },
                onRemove = { applySub(null, 0L); showSubs = false }
            )
        }
    } else {
        Scaffold(
            containerColor = Ui.bg,
            contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
            topBar = {
                TopBar(
                    onRefresh = { refreshNow() },
                    onFav = { favOpen = true; openShow = null },
                    onSettings = { showSettings = true }
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = Ui.card,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(32.dp))
                ) {
                    val items = listOf(
                        "\uD83C\uDFE0" to "Ana",
                        "\uD83D\uDCFA" to "Canlı",
                        "\uD83C\uDFAC" to "Filmler",
                        "\uD83C\uDF9E" to "Diziler",
                        "\uD83D\uDD0D" to "Ara"
                    )
                    items.forEachIndexed { i, item ->
                        NavigationBarItem(
                            selected = tab == i && !favOpen && openShow == null,
                            onClick = { tab = i; openShow = null; openSeason = null; favOpen = false },
                            icon = { Text(item.first, fontSize = 20.sp) },
                            label = { Text(item.second) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = Ui.accent.copy(alpha = 0.3f)
                            )
                        )
                    }
                }
            }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                val show = openShow
                when {
                    channels.isEmpty() -> {
                        Column(
                            Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("Kanal listesi yok", style = MaterialTheme.typography.titleMedium)
                            Button(
                                onClick = { showSource = true },
                                modifier = Modifier.padding(top = 12.dp)
                            ) { Text("M3U listesi ekle") }
                        }
                    }
                    favOpen -> FavoritesScreen(
                        lib = lib,
                        favs = favs,
                        onBack = { favOpen = false },
                        onPlay = { ch, list -> play(ch, list) },
                        onFav = { toggleFav(it) }
                    )
                    show != null -> ShowScreen(
                        show = show,
                        season = openSeason,
                        onSeason = { openSeason = it },
                        onBack = { openShow = null; openSeason = null },
                        onPlay = { ch, list -> play(ch, list) },
                        onFolder = { f, q -> openFolderOrPlay(f, q) }
                    )
                    tab == 0 -> HomeScreen(
                        lib = lib,
                        prefs = prefs,
                        tick = progressTick,
                        newItems = newItems,
                        recents = recents,
                        onPlay = { ch, list -> play(ch, list) },
                        onFolder = { f, q -> openFolderOrPlay(f, q) },
                        onOpenShow = { openShow = it; openSeason = null },
                        onTab = { tab = it }
                    )
                    tab == 1 -> LiveScreen(
                        live = lib.live,
                        epg = epg,
                        favs = favs,
                        onPlay = { ch, list -> play(ch, list) },
                        onFolder = { f, q -> openFolderOrPlay(f, q) },
                        onFav = { toggleFav(it) }
                    )
                    tab == 2 -> MoviesScreen(
                        movies = lib.movies,
                        favs = favs,
                        recents = recents,
                        onFolder = { f, q -> openFolderOrPlay(f, q) }
                    )
                    tab == 3 -> SeriesScreen(
                        shows = lib.shows,
                        favs = favs,
                        recents = recents,
                        onOpen = { openShow = it; openSeason = null }
                    )
                    else -> SearchScreen(
                        lib = lib,
                        query = query,
                        onQuery = { query = it },
                        favs = favs,
                        onPlay = { ch, list -> play(ch, list) },
                        onFolder = { f, q -> openFolderOrPlay(f, q) },
                        onOpenShow = { openShow = it; openSeason = null },
                        onFav = { toggleFav(it) }
                    )
                }
                if (loading || building) {
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().align(Alignment.TopCenter)
                    )
                }
            }
        }
    }

    openFolder?.let { f ->
        FolderDialog(
            folder = f,
            onDismiss = { openFolder = null },
            onPick = { ch ->
                openFolder = null
                play(ch, folderQueue.ifEmpty { f.items })
            }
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
                importPlaylist { f -> downloadTo(url, f) }
            }
        )
    }
    if (showSettings) {
        SettingsDialog(
            prefs = prefs,
            onChangeList = { showSettings = false; showSource = true },
            onRefresh = { refreshNow() },
            onBackup = { backupLauncher.launch("iptv-yedek.json") },
            onRestore = { restoreLauncher.launch(arrayOf("*/*")) },
            onSaved = { epgTick++; hideAdult = prefs.hideAdult; hiddenTick++ },
            onDismiss = { showSettings = false }
        )
    }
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

internal var lastDownloadPartial = false

/**
 * Büyük listelerde sunucu bağlantıyı yarıda kesebilir. Kalınan yerden devam etmeyi (Range) dener;
 * sunucu desteklemezse baştan başlar. Hiç tamamlanmazsa büyük bir kısmi indirmeyi kabul eder.
 */
internal fun downloadTo(url: String, dest: java.io.File) {
    lastDownloadPartial = false
    if (dest.exists()) dest.delete()
    var last: Throwable? = null
    for (attempt in 0 until 3) {
        var offset = if (dest.exists()) dest.length() else 0L
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 20_000
            conn.readTimeout = 120_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
            conn.setRequestProperty("Accept-Encoding", if (attempt == 0) "gzip" else "identity")
            if (attempt > 0 && offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
            try {
                val code = conn.responseCode
                if (code != 200 && code != 206) error("Sunucu yanıtı: HTTP $code")
                val append = code == 206 && offset > 0
                if (!append && dest.exists()) dest.delete()
                conn.inputStream.use { i ->
                    java.io.FileOutputStream(dest, append).use { o -> i.copyTo(o) }
                }
                return
            } finally {
                conn.disconnect()
            }
        } catch (e: Throwable) {
            last = e
            if (e is OutOfMemoryError) throw e
        }
        try { Thread.sleep(1500L * (attempt + 1)) } catch (_: InterruptedException) {}
    }
    if (dest.exists() && dest.length() >= 200_000L) {
        lastDownloadPartial = true
        return
    }
    throw last ?: IllegalStateException("İndirilemedi")
}
