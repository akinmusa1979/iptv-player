package com.example.iptvplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun ChannelRow(ch: Channel, subtitle: String, fav: Boolean, onClick: () -> Unit, onFav: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            AsyncImage(
                model = ch.logo,
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
            )
        },
        headlineContent = { Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            IconButton(onClick = onFav) {
                Text(if (fav) "\u2665" else "\u2661", color = Ui.accent, style = MaterialTheme.typography.titleLarge)
            }
        },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

var groupAlpha: Boolean = true
var onHideGroup: ((String) -> Unit)? = null

@Composable
fun GroupChips(groups: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("Tümü") }) }
        items(groups) { g ->
            FilterChip(selected = selected == g, onClick = { onSelect(g) }, label = { Text(g) })
        }
        if (selected != null && onHideGroup != null) {
            item {
                AssistChip(onClick = { val g = selected; onSelect(null); onHideGroup?.invoke(g) },
                    label = { Text("\uD83D\uDE48 Bu kategoriyi gizle") })
            }
        }
    }
}

@Composable
fun FolderRow(f: Folder, subtitle: String, onClick: () -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            AsyncImage(
                model = f.logo,
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
            )
        },
        headlineContent = {
            Text("\uD83D\uDCC1 ${f.title}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Text("\u203A", style = MaterialTheme.typography.titleLarge) },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

/** Klasörün içindeki kaynakları/sürümleri listeler. */
@Composable
fun FolderDialog(folder: Folder, onDismiss: () -> Unit, onPick: (Channel) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("\uD83D\uDCC1 ${folder.title}") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                folder.items.forEachIndexed { i, ch ->
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text("Kaynak ${i + 1} · ${ch.group}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable { onPick(ch) }
                    )
                    HorizontalDivider()
                }
            }
        }
    )
}

private val prefixRe = Regex("^[\\[|(\\s]*([A-Za-z0-9 ]{1,10}?)\\s*[\\]|)]\\s*[-:]?\\s*(.+)$")

private val smartDefs = listOf(
    "\u26BD Spor" to Regex("spor|sport|bein|nba|nfl|nhl|mlb|football|futbol|soccer|dazn|tivibu spor|s sport|eurosport|ufc|wwe|f1|tennis|golf"),
    "\uD83D\uDCF0 Haber" to Regex("haber|news|cnn|bbc|ntv|a haber|tgrt|halk tv|sözcü|sozcu"),
    "\uD83C\uDFAC Sinema / Dizi" to Regex("sinema|cinema|movie|film|dizi|series|hbo|cine"),
    "\uD83D\uDC76 Çocuk" to Regex("çocuk|cocuk|kids|child|cartoon|disney|nick|trt çocuk|minika"),
    "\uD83C\uDFB5 Müzik" to Regex("müzik|muzik|music|mtv|kral|power|number1"),
    "\uD83C\uDF0D Belgesel" to Regex("belgesel|documentary|discovery|nat geo|national geographic|history|animal")
)

/** "TR| ...", "[TR] ..." veya "TÜRK..." ile başlayan kategoriler her zaman en üstte. */
internal fun isTrGroup(g: String): Boolean {
    val s = g.trimStart('|', '[', '(', ' ').uppercase()
    return (s.startsWith("TR") && (s.length == 2 || !s[2].isLetterOrDigit())) || s.startsWith("TÜRK") || s.startsWith("TURK")
}

private data class Cat(val group: String, val prefix: String, val label: String, val count: Int)

private fun buildCats(items: List<Channel>): List<Cat> {
    val counts = LinkedHashMap<String, Int>()
    for (c in items) counts[c.group] = (counts[c.group] ?: 0) + 1
    return counts.map { (g, n) ->
        val m = prefixRe.find(g)
        if (m != null) Cat(g, m.groupValues[1].trim().uppercase(), m.groupValues[2].trim(), n)
        else Cat(g, "", g, n)
    }
}

@Composable
private fun CatRow(title: String, count: Int, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text("\uD83D\uDCC1 $title", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
        trailingContent = { Text("$count") }
    )
}

/** Kategori klasörleri: önce ülke/önek (TR, US...), sonra kategori, sonra içerik. */
@Composable
private fun CategoryTree(items: List<Channel>, smart: Boolean = false, leaf: @Composable (List<Channel>) -> Unit) {
    var prefix by remember { mutableStateOf<String?>(null) }
    var group by remember { mutableStateOf<String?>(null) }
    val cats = remember(items) { buildCats(items) }
    val byPrefix = remember(cats) { cats.groupBy { it.prefix } }
    val sortedCats = remember(cats) { if (groupAlpha) cats.sortedBy { it.label.lowercase() } else cats }

    androidx.activity.compose.BackHandler(enabled = group != null || prefix != null) {
        if (group != null) group = null else prefix = null
    }

    if (items.isEmpty()) {
        Text("Bu bölümde içerik yok.", modifier = Modifier.padding(16.dp))
        return
    }
    val g = group
    if (g != null) {
        val list = remember(items, g) { items.filter { it.group == g } }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { group = null }) { Text("\u2190 Geri") }
                Text(
                    cats.firstOrNull { it.group == g }?.label ?: g,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onHideGroup != null) {
                    TextButton(onClick = { group = null; onHideGroup?.invoke(g) }) { Text("\uD83D\uDE48 Gizle") }
                }
            }
            leaf(list)
        }
        return
    }
    val p = prefix
    if (p != null) {
        val sm = smartDefs.firstOrNull { it.first == p }?.second
        val inP = (if (sm != null) cats.filter { sm.containsMatchIn((it.label + " " + it.prefix).lowercase()) } else (byPrefix[p] ?: emptyList())).let { l -> (if (groupAlpha) l.sortedBy { it.label.lowercase() } else l).sortedBy { if (it.prefix == "TR") 0 else 1 } }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { prefix = null }) { Text("\u2190 Geri") }
                Text(p, style = MaterialTheme.typography.titleMedium)
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(inP) { c -> CatRow(if (sm != null && c.prefix.isNotEmpty()) "${c.prefix} · ${c.label}" else c.label, c.count) { group = c.group } }
            }
        }
        return
    }
    // Üst seviye: birden çok kategorisi olan önekler klasör, diğerleri doğrudan kategori.
    val prefixFolders = remember(byPrefix, sortedCats) {
        byPrefix.filter { it.key.isNotEmpty() && it.value.size >= 2 }.map { (k, v) -> k to v.sumOf { it.count } }
            .let { l -> (if (groupAlpha) l.sortedBy { it.first } else l).sortedBy { if (it.first == "TR") 0 else 1 } }
    }
    val direct = remember(sortedCats, prefixFolders) {
        val pf = prefixFolders.map { it.first }.toSet()
        sortedCats.filter { it.prefix !in pf }
    }
    val smartRows = remember(cats, smart) {
        if (!smart) emptyList()
        else smartDefs.mapNotNull { (name, re) ->
            val n = cats.filter { re.containsMatchIn((it.label + " " + it.prefix).lowercase()) }.sumOf { it.count }
            if (n > 0) name to n else null
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(prefixFolders.filter { it.first == "TR" }) { (k, n) -> CatRow(k, n) { prefix = k } }
        items(direct.filter { isTrGroup(it.group) }) { c -> CatRow(if (c.prefix.isNotEmpty()) "${c.prefix} · ${c.label}" else c.label, c.count) { group = c.group } }
        items(smartRows) { (k, n) -> CatRow(k, n) { prefix = k } }
        items(prefixFolders.filter { it.first != "TR" }) { (k, n) -> CatRow(k, n) { prefix = k } }
        items(direct.filter { !isTrGroup(it.group) }) { c -> CatRow(if (c.prefix.isNotEmpty()) "${c.prefix} · ${c.label}" else c.label, c.count) { group = c.group } }
    }
}

@Composable
fun LiveScreen(
    live: List<Channel>,
    epg: Map<String, List<Prog>>,
    favs: Set<String>,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFolder: (Folder, List<Channel>) -> Unit,
    onFav: (Channel) -> Unit
) {
    CategoryTree(live, smart = true) { shown ->
        val folders = remember(shown) { Grouping.fold(shown) }
        val queue = remember(folders) { folders.map { it.items[0] } }
        LazyColumn(Modifier.fillMaxSize()) {
            items(folders) { f ->
                val first = f.items[0]
                val epgLine = Epg.line(epg, first.tvgId)
                if (f.items.size == 1) {
                    ChannelRow(first, epgLine ?: first.group, first.url in favs, { onPlay(first, queue) }, { onFav(first) })
                } else {
                    FolderRow(f, "${f.items.size} kaynak" + (epgLine?.let { " · $it" } ?: "")) { onFolder(f, queue) }
                }
            }
        }
    }
}

/** Üstte süzgeç çipleri, altta kategori başına yatay raflar ("Tümünü gör" ile tam liste). */
@Composable
private fun ChipBar(options: List<Pair<String, String>>, selected: String?, onSelect: (String?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(options) { (key, label) ->
            FilterChip(
                selected = selected == key,
                onClick = { onSelect(if (selected == key) null else key) },
                label = { Text(label, maxLines = 1) }
            )
        }
    }
}

@Composable
private fun RailHeader(title: String, count: Int, onAll: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
        )
        Text("  $count", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onAll) { Text("Tümünü gör", color = Ui.accent) }
    }
}

@Composable
fun MoviesScreen(
    movies: List<Channel>,
    favs: Set<String>,
    recents: List<String>,
    onFolder: (Folder, List<Channel>) -> Unit
) {
    var sel by remember { mutableStateOf<String?>(null) }
    val cats = remember(movies) {
        val m = LinkedHashMap<String, MutableList<Channel>>()
        for (c in movies) m.getOrPut(c.group) { mutableListOf() }.add(c)
        val l = m.entries.map { it.key to it.value as List<Channel> }
        (if (groupAlpha) l.sortedBy { it.first.lowercase() } else l).sortedBy { if (isTrGroup(it.first)) 0 else 1 }
    }
    androidx.activity.compose.BackHandler(enabled = sel != null) { sel = null }
    val options = remember(cats) {
        listOf("\u2605fav" to "Favoriler", "\u23F1hist" to "İzleme geçmişi") + cats.map { it.first to it.first }
    }
    Column(Modifier.fillMaxSize()) {
        ChipBar(options, sel) { sel = it }
        if (movies.isEmpty()) {
            Text("Listede film bulunamadı.", modifier = Modifier.padding(16.dp))
            return@Column
        }
        val s = sel
        if (s == null) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    OutlinedButton(
                        onClick = {
                            val l = cats.randomOrNull()?.second
                            val f = l?.let { Grouping.fold(it.take(300)).randomOrNull() }
                            if (f != null) onFolder(f, listOf(f.items[0]))
                        },
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                    ) { Text("\uD83C\uDFB2 Bana bir film seç") }
                }
                items(cats) { (name, list) ->
                    val top = remember(list) { Grouping.fold(list.take(40)).take(20) }
                    val queue = remember(top) { top.map { it.items[0] } }
                    RailHeader(name, list.size) { sel = name }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(top) { f ->
                            PosterCard(
                                f.title, f.logo, modifier = Modifier.width(110.dp),
                                badge = if (f.items.size > 1) "${f.items.size}" else null
                            ) { onFolder(f, queue) }
                        }
                    }
                }
            }
        } else {
            val list = remember(sel, movies, favs, recents) {
                when (s) {
                    "\u2605fav" -> movies.filter { it.url in favs }
                    "\u23F1hist" -> recents.mapNotNull { u -> movies.firstOrNull { it.url == u } }
                    else -> cats.firstOrNull { it.first == s }?.second ?: emptyList()
                }
            }
            val folders = remember(list) { Grouping.fold(list) }
            val queue = remember(folders) { folders.map { it.items[0] } }
            if (folders.isEmpty()) Text("Burada henüz bir şey yok.", modifier = Modifier.padding(16.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(folders) { f ->
                    PosterCard(f.title, f.logo, badge = if (f.items.size > 1) "${f.items.size}" else null) { onFolder(f, queue) }
                }
            }
        }
    }
}

@Composable
fun SeriesScreen(
    shows: List<Show>,
    favs: Set<String>,
    recents: List<String>,
    onOpen: (Show) -> Unit
) {
    var sel by remember { mutableStateOf<String?>(null) }
    val cats = remember(shows) {
        val m = LinkedHashMap<String, MutableList<Show>>()
        for (s in shows) m.getOrPut(s.episodes.firstOrNull()?.group ?: "Diğer") { mutableListOf() }.add(s)
        val l = m.entries.map { it.key to it.value as List<Show> }
        (if (groupAlpha) l.sortedBy { it.first.lowercase() } else l).sortedBy { if (isTrGroup(it.first)) 0 else 1 }
    }
    androidx.activity.compose.BackHandler(enabled = sel != null) { sel = null }
    val options = remember(cats) {
        listOf("\u2605fav" to "Favoriler", "\u23F1hist" to "İzleme geçmişi", "\u2630all" to "Tüm diziler") +
            cats.map { it.first to it.first }
    }
    Column(Modifier.fillMaxSize()) {
        ChipBar(options, sel) { sel = it }
        if (shows.isEmpty()) {
            Text("Listede dizi bulunamadı.", modifier = Modifier.padding(16.dp))
            return@Column
        }
        val s = sel
        if (s == null) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(cats) { (name, list) ->
                    RailHeader(name, list.size) { sel = name }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(list.take(20)) { sh ->
                            PosterCard(
                                sh.name, sh.poster, modifier = Modifier.width(110.dp),
                                badge = if (sh.seasons.size > 1) "${sh.seasons.size} sezon" else null
                            ) { onOpen(sh) }
                        }
                    }
                }
            }
        } else {
            val list = remember(sel, shows, favs, recents) {
                when (s) {
                    "\u2605fav" -> shows.filter { sh -> sh.episodes.any { it.url in favs } }
                    "\u23F1hist" -> {
                        val rs = recents.toHashSet()
                        shows.filter { sh -> sh.episodes.any { it.url in rs } }
                    }
                    "\u2630all" -> shows
                    else -> cats.firstOrNull { it.first == s }?.second ?: emptyList()
                }
            }
            if (list.isEmpty()) Text("Burada henüz bir şey yok.", modifier = Modifier.padding(16.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(list) { sh ->
                    PosterCard(
                        sh.name, sh.poster,
                        badge = if (sh.seasons.size > 1) "${sh.seasons.size} sezon" else null
                    ) { onOpen(sh) }
                }
            }
        }
    }
}

/** Dizi klasörü: önce sezon klasörleri, sezona girince bölümler. Aynı bölümün birden çok kaynağı varsa alt klasör açılır. */
@Composable
fun ShowScreen(
    show: Show,
    season: Int?,
    onSeason: (Int?) -> Unit,
    onBack: () -> Unit,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFolder: (Folder, List<Channel>) -> Unit
) {
    val seasons = remember(show) { show.seasons }
    val current = season ?: if (seasons.size == 1) seasons[0] else null
    val seasonLabel = { n: Int -> if (n > 0) "Sezon $n" else "Bölümler" }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (current != null && seasons.size > 1) onSeason(null) else onBack() }) {
                Text("\u2190 Geri")
            }
            Text(
                if (current != null && seasons.size > 1) "${show.name} · ${seasonLabel(current)}" else show.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (current == null) {
            LazyColumn(Modifier.fillMaxSize()) {
                items(seasons) { n ->
                    val count = remember(show, n) {
                        show.unique.count { it.season == n }
                    }
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = {
                            Text("\uD83D\uDCC1 ${seasonLabel(n)}", fontWeight = FontWeight.SemiBold)
                        },
                        supportingContent = { Text("$count bölüm") },
                        trailingContent = { Text("\u203A", style = MaterialTheme.typography.titleLarge) },
                        modifier = Modifier.clickable { onSeason(n) }
                    )
                    HorizontalDivider()
                }
            }
        } else {
            val groups = remember(show, current) {
                val m = LinkedHashMap<String, MutableList<Channel>>()
                for (e in show.episodes) {
                    if (e.season == current) {
                        m.getOrPut(if (e.episode > 0) "e${e.episode}" else e.url) { mutableListOf() }.add(e)
                    }
                }
                m.values.toList()
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(groups) { versions ->
                    val ep = versions[0]
                    val title = if (ep.episode > 0) "Bölüm ${ep.episode}" else ep.name
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(title, maxLines = 1) },
                        supportingContent = {
                            Text(
                                ep.name + if (versions.size > 1) "  \uD83D\uDCC1 ${versions.size} kaynak" else "",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.clickable {
                            if (versions.size == 1) onPlay(ep, show.unique)
                            else onFolder(Folder(title, versions), show.unique)
                        }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun typeLabel(c: Channel): String = when (c.type) {
    ContentType.LIVE -> "Canlı · ${c.group}"
    ContentType.MOVIE -> "Film · ${c.group}"
    ContentType.SERIES -> "Dizi · ${c.show}" +
        (if (c.season > 0) " S${c.season}" else "") + (if (c.episode > 0) " E${c.episode}" else "")
}

@Composable
fun SearchScreen(
    lib: Library,
    query: String,
    onQuery: (String) -> Unit,
    favs: Set<String>,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFolder: (Folder, List<Channel>) -> Unit,
    onOpenShow: (Show) -> Unit,
    onFav: (Channel) -> Unit
) {
    val q = query.trim()
    val shows = remember(lib, q) {
        if (q.length < 2) emptyList() else lib.shows.filter { it.name.contains(q, ignoreCase = true) }.take(100)
    }
    val movieFolders = remember(lib, q) {
        if (q.length < 2) emptyList()
        else Grouping.fold(lib.movies.filter { it.name.contains(q, ignoreCase = true) }.take(600)).take(100)
    }
    val liveFolders = remember(lib, q) {
        if (q.length < 2) emptyList()
        else Grouping.fold(lib.live.filter { it.name.contains(q, ignoreCase = true) }.take(600)).take(100)
    }
    val movieQueue = remember(movieFolders) { movieFolders.map { it.items[0] } }
    val liveQueue = remember(liveFolders) { liveFolders.map { it.items[0] } }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            label = { Text("Kanal, film veya dizi ara") },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
        LazyColumn(Modifier.fillMaxSize()) {
            if (shows.isNotEmpty()) {
                item { SectionLabel("Diziler") }
                items(shows) { s ->
                    FolderRow(Folder(s.name, s.episodes), "Dizi · ${s.seasons.size} sezon · ${s.unique.size} bölüm") { onOpenShow(s) }
                }
            }
            if (movieFolders.isNotEmpty()) {
                item { SectionLabel("Filmler") }
                items(movieFolders) { f ->
                    if (f.items.size == 1) {
                        ChannelRow(f.items[0], "Film", f.items[0].url in favs, { onPlay(f.items[0], movieQueue) }, { onFav(f.items[0]) })
                    } else {
                        FolderRow(f, "Film · ${f.items.size} kaynak") { onFolder(f, movieQueue) }
                    }
                }
            }
            if (liveFolders.isNotEmpty()) {
                item { SectionLabel("Canlı kanallar") }
                items(liveFolders) { f ->
                    if (f.items.size == 1) {
                        ChannelRow(f.items[0], f.items[0].group, f.items[0].url in favs, { onPlay(f.items[0], liveQueue) }, { onFav(f.items[0]) })
                    } else {
                        FolderRow(f, "Canlı · ${f.items.size} kaynak") { onFolder(f, liveQueue) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = Ui.accent,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
fun FavoritesScreen(
    lib: Library,
    favs: Set<String>,
    onBack: () -> Unit,
    onPlay: (Channel, List<Channel>) -> Unit,
    onFav: (Channel) -> Unit
) {
    val list = remember(lib, favs) { lib.all.filter { it.url in favs } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("\u2190 Geri") }
            Text("Favoriler", style = MaterialTheme.typography.titleLarge)
        }
        if (list.isEmpty()) {
            Text("Henüz favori yok. Kanalların yanındaki \u2661 işaretine dokunun.", modifier = Modifier.padding(16.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list) { ch ->
                ChannelRow(ch, typeLabel(ch), true, { onPlay(ch, list) }, { onFav(ch) })
            }
        }
    }
}
