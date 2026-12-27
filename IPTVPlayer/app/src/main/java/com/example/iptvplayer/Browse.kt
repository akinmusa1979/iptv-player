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
        items(smartRows) { (k, n) -> CatRow(k, n) { prefix = k } }
        items(prefixFolders) { (k, n) -> CatRow(k, n) { prefix = k } }
        items(direct) { c -> CatRow(if (c.prefix.isNotEmpty()) "${c.prefix} · ${c.label}" else c.label, c.count) { group = c.group } }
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

@Composable
fun MoviesScreen(movies: List<Channel>, onFolder: (Folder, List<Channel>) -> Unit) {
    CategoryTree(movies) { shown ->
        val folders = remember(shown) { Grouping.fold(shown) }
        val queue = remember(folders) { folders.map { it.items[0] } }
        Column(Modifier.fillMaxSize()) {
            OutlinedButton(
                onClick = { val f = folders.randomOrNull(); if (f != null) onFolder(f, queue) },
                modifier = Modifier.padding(start = 16.dp, top = 4.dp)
            ) { Text("\uD83C\uDFB2 Bana bir film seç") }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(16.dp),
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
fun SeriesScreen(shows: List<Show>, onOpen: (Show) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        if (shows.isEmpty()) {
            Text("Listede dizi bulunamadı.", modifier = Modifier.padding(16.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(shows) { s ->
                PosterCard(
                    s.name, s.poster,
                    badge = if (s.seasons.size > 1) "${s.seasons.size} sezon" else null
                ) { onOpen(s) }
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
